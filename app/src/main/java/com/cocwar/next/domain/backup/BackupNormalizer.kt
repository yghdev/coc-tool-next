package com.cocwar.next.domain.backup

import com.cocwar.next.domain.model.WarType
import java.time.Instant
import java.time.ZoneId

/** 迁移时对历史数据做的一处规范化（必须出现在迁移报告里，PRD 第 248 行同类要求）。 */
data class BackupRepair(
    val kind: RepairKind,
    val eventKey: String,
    val detail: String,
)

enum class RepairKind {
    /** 联赛轮次按创建时间重排。 */
    LEAGUE_ROUND,

    /** 场内排名重排为 1..N。 */
    MEMBER_RANK,
}

/** 规范化结果：修好的数据 + 改动清单。 */
data class NormalizedBackup(
    val events: List<EventsCsvRow>,
    val members: List<MembersCsvRow>,
    val repairs: List<BackupRepair>,
)

/**
 * 历史数据规范化（PRD 第 10 章历史迁移）。
 *
 * 旧版本导出时有两处已知缺陷，直接导入会失败或错乱：
 *
 * 1. **联赛轮次错位**：旧格式转换把「轮次」写成了别的字段值（实测 2026-07 的 6 场联赛
 *    记录是 4,5,6,0,5,0，而正确值是按创建时间的 1..6）。因此按**自然月 + 创建时间**
 *    重排为 1..N —— 与 8/9/10 月原始数据（1..7 且与时间顺序一致）完全吻合。
 * 2. **场内排名跳号/重复**：PRD 第 248 行要求「按文件行序重排为 1..N 并列入报告」。
 *
 * 两处改动都会产出 [BackupRepair]，由界面在导入后展示，绝不静默修改。
 */
object BackupNormalizer {

    /** 联赛一月最多 7 场（PRD 6.10）；超过的月份不强行重排，避免造出第 8 场。 */
    private const val MAX_LEAGUE_ROUNDS = 7

    private val UTC8: ZoneId = ZoneId.of("Asia/Shanghai")

    /**
     * @param repairRanks 是否重排排名。只在读**历史备份**时打开：
     *   自家 v1 备份里出现重复排名属于真错误，应当报错而不是悄悄改掉。
     */
    fun normalize(
        events: List<EventsCsvRow>,
        members: List<MembersCsvRow>,
        repairRanks: Boolean = false,
    ): NormalizedBackup {
        val repairs = mutableListOf<BackupRepair>()
        val fixedEvents = reSequenceLeagueRounds(events, repairs)
        val fixedMembers = if (repairRanks) {
            reSequenceMemberRanks(members, repairs)
        } else {
            members
        }
        return NormalizedBackup(fixedEvents, fixedMembers, repairs)
    }

    /** 联赛按「创建时间」重排轮次；部落战轮次恒为 0，不参与。 */
    private fun reSequenceLeagueRounds(
        events: List<EventsCsvRow>,
        repairs: MutableList<BackupRepair>,
    ): List<EventsCsvRow> {
        val byMonth = events
            .filter { it.type == WarType.LEAGUE }
            .groupBy { monthKey(it.createdAt) }

        val fixed = events.toMutableList()
        val indexOf = events.withIndex().associate { (index, row) -> row.eventKey to index }

        for ((month, sameMonth) in byMonth) {
            if (sameMonth.size > MAX_LEAGUE_ROUNDS) continue
            val ordered = sameMonth.sortedWith(compareBy({ it.createdAt }, { it.eventKey }))
            ordered.forEachIndexed { position, row ->
                val expected = position + 1
                if (row.round == expected) return@forEachIndexed
                val index = indexOf[row.eventKey] ?: return@forEachIndexed
                fixed[index] = row.copy(round = expected)
                repairs += BackupRepair(
                    kind = RepairKind.LEAGUE_ROUND,
                    eventKey = row.eventKey,
                    detail = "$month 联赛「${row.eventName}」轮次 ${row.round} → $expected（按创建时间重排）",
                )
            }
        }
        return fixed
    }

    /** 场内排名按文件行序重排为 1..N。 */
    private fun reSequenceMemberRanks(
        members: List<MembersCsvRow>,
        repairs: MutableList<BackupRepair>,
    ): List<MembersCsvRow> {
        val fixed = members.toMutableList()
        val changedEvents = mutableSetOf<String>()
        val byEvent = members.withIndex().groupBy { it.value.eventKey }
        for ((eventKey, indexedRows) in byEvent) {
            indexedRows.forEachIndexed { position, entry ->
                val expected = position + 1
                if (entry.value.rank == expected) return@forEachIndexed
                fixed[entry.index] = entry.value.copy(rank = expected)
                changedEvents += eventKey
            }
        }
        changedEvents.sorted().forEach { eventKey ->
            repairs += BackupRepair(
                kind = RepairKind.MEMBER_RANK,
                eventKey = eventKey,
                detail = "事件 $eventKey 成员排名按行序重排为 1..N（PRD 7.2 / 第 248 行）",
            )
        }
        return fixed
    }

    /** 月份键固定东八区（PRD 6.10：不读设备时区）。 */
    private fun monthKey(createdAt: Long): String =
        Instant.ofEpochMilli(createdAt).atZone(UTC8).toLocalDate().let { date ->
            "%04d-%02d".format(date.year, date.monthValue)
        }
}
