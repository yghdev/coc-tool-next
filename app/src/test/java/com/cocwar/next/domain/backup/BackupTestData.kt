package com.cocwar.next.domain.backup

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 备份纯领域测试的共享 fixture（PRD 7.1–7.8 冻结格式）。
 *
 * 期望值全部来自 PRD 第 7 章明文规则；不使用历史实现导出的样本。
 */
internal object BackupTestData {

    const val NOW: Long = 1_764_000_000_000L
    const val NOW2: Long = NOW + 86_400_000L

    const val EVENTS_HEADER = "事件ID,事件名,类型,轮次,总星数,总摧毁率,是否样例,创建时间"
    const val MEMBERS_HEADER = "事件ID,排名,成员名,职位,总星数,进攻1摧毁率,进攻2摧毁率," +
        "进攻1对手序号,进攻2对手序号,成员ID,原始名字,进攻1原始星数,进攻2原始星数,关联状态"
    const val ROSTER_HEADER = "昵称,职位,在册,加入时间,成员ID,排序"

    fun warEvent(
        eventKey: String = "evt-war-1",
        eventName: String = "0261101",
        clanTotalStars: Int = 6,
        damage: String = "87.5%",
        createdAt: Long = NOW,
    ): EventsCsvRow = EventsCsvRow(
        eventKey = eventKey,
        eventName = eventName,
        type = WarType.WAR,
        round = 0,
        clanTotalStars = clanTotalStars,
        clanTotalDestruction = damage,
        isSample = false,
        createdAt = createdAt,
    )

    fun leagueEvent(
        eventKey: String = "evt-league-1",
        eventName: String = "1260701",
        clanTotalStars: Int = 3,
        createdAt: Long = NOW2,
    ): EventsCsvRow = EventsCsvRow(
        eventKey = eventKey,
        eventName = eventName,
        type = WarType.LEAGUE,
        round = 1,
        clanTotalStars = clanTotalStars,
        clanTotalDestruction = "100.0%",
        isSample = true,
        createdAt = createdAt,
    )

    fun warMember(
        eventKey: String = "evt-war-1",
        rank: Int = 1,
        playerName: String = "余味",
        totalStars: Int = 3,
        attack1: BackupAttackRow? = BackupAttackRow(100, 1, 3),
        attack2: BackupAttackRow? = BackupAttackRow(0, null, null),
        memberKey: String? = "member-key-1",
        rawName: String? = "余味",
        linkStatus: LinkStatus = LinkStatus.CONFIRMED,
    ): MembersCsvRow = MembersCsvRow(
        eventKey = eventKey,
        rank = rank,
        playerName = playerName,
        role = Role.MEMBER,
        totalStars = totalStars,
        attack1 = attack1,
        attack2 = attack2,
        memberKey = memberKey,
        rawName = rawName,
        linkStatus = linkStatus,
    )

    fun leagueMember(
        eventKey: String = "evt-league-1",
        rank: Int = 1,
        playerName: String = "张三",
        totalStars: Int = 2,
        attack1: BackupAttackRow? = BackupAttackRow(80, 1, null),
    ): MembersCsvRow = MembersCsvRow(
        eventKey = eventKey,
        rank = rank,
        playerName = playerName,
        role = Role.ELDER,
        totalStars = totalStars,
        attack1 = attack1,
        attack2 = null,
        memberKey = "member-key-2",
        rawName = playerName,
        linkStatus = LinkStatus.CONFIRMED,
    )

    fun rosterRow(
        nickname: String = "余味",
        role: Role = Role.MEMBER,
        inRoster: Boolean = true,
        joinedAt: Long? = NOW,
        memberKey: String? = "member-key-1",
        sortOrder: Int? = 1024,
    ): RosterCsvRow = RosterCsvRow(
        nickname = nickname,
        role = role,
        inRoster = inRoster,
        joinedAt = joinedAt,
        memberKey = memberKey,
        sortOrder = sortOrder,
    )

    fun meta(content: BackupContent, formatVersion: Int = 1): BackupMeta = BackupMeta(
        formatVersion = formatVersion,
        app = "coc-war-tool",
        appVersion = "0.2.0",
        exportedAt = NOW,
        counts = content.counts,
        logicalHash = BackupLogicalHash.compute(content),
    )

    /** 一份覆盖 war + league + 花名册的最小合法备份内容。 */
    fun content(meta: BackupMeta? = null): BackupContent {
        val events = listOf(warEvent(), leagueEvent())
        val members = listOf(warMember(), leagueMember())
        val roster = listOf(rosterRow())
        val base = BackupContent(events = events, members = members, roster = roster, meta = null)
        return base.copy(meta = meta ?: meta(base))
    }

    fun csvBytes(text: String): ByteArray = text.toByteArray(Charsets.UTF_8)

    fun zipOf(entries: List<Pair<String, ByteArray>>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, bytes) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    fun zipOf(vararg entries: Pair<String, ByteArray>): ByteArray = zipOf(entries.toList())

    /**
     * 手写「stored」ZIP，允许**同名条目**（Java ZipOutputStream 会拒绝重名，
     * 而 PRD 7.1 的重复条目拒绝对应的是外部生成的 ZIP，必须能构造出来测）。
     */
    fun rawZip(entries: List<Pair<String, ByteArray>>): ByteArray {
        val output = ByteArrayOutputStream()
        val central = ByteArrayOutputStream()
        entries.forEach { (name, data) ->
            val nameBytes = name.toByteArray(Charsets.UTF_8)
            val crc = java.util.zip.CRC32().apply { update(data) }.value
            val offset = output.size()
            output.writeIntLe(0x04034b50)
            output.writeShortLe(20)
            output.writeShortLe(0x0800)
            output.writeShortLe(0)
            output.writeShortLe(0)
            output.writeShortLe(0)
            output.writeIntLe(crc.toInt())
            output.writeIntLe(data.size)
            output.writeIntLe(data.size)
            output.writeShortLe(nameBytes.size)
            output.writeShortLe(0)
            output.write(nameBytes)
            output.write(data)

            central.writeIntLe(0x02014b50)
            central.writeShortLe(20)
            central.writeShortLe(20)
            central.writeShortLe(0x0800)
            central.writeShortLe(0)
            central.writeShortLe(0)
            central.writeShortLe(0)
            central.writeIntLe(crc.toInt())
            central.writeIntLe(data.size)
            central.writeIntLe(data.size)
            central.writeShortLe(nameBytes.size)
            central.writeShortLe(0)
            central.writeShortLe(0)
            central.writeShortLe(0)
            central.writeShortLe(0)
            central.writeIntLe(0)
            central.writeIntLe(offset)
            central.write(nameBytes)
        }
        val centralOffset = output.size()
        output.write(central.toByteArray())
        output.writeIntLe(0x06054b50)
        output.writeShortLe(0)
        output.writeShortLe(0)
        output.writeShortLe(entries.size)
        output.writeShortLe(entries.size)
        output.writeIntLe(central.size())
        output.writeIntLe(centralOffset)
        output.writeShortLe(0)
        return output.toByteArray()
    }

    private fun ByteArrayOutputStream.writeShortLe(value: Int) {
        write(value and 0xFF)
        write((value ushr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeIntLe(value: Int) {
        write(value and 0xFF)
        write((value ushr 8) and 0xFF)
        write((value ushr 16) and 0xFF)
        write((value ushr 24) and 0xFF)
    }

    /** 解析 ZIP 字节为「条目名 → 内容」列表（保留顺序与重名）。 */
    fun unzip(bytes: ByteArray): List<Pair<String, ByteArray>> {
        val result = ArrayList<Pair<String, ByteArray>>()
        java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result += entry.name to zip.readBytes()
                zip.closeEntry()
            }
        }
        return result
    }
}
