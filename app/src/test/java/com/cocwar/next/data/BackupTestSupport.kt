package com.cocwar.next.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.domain.backup.BackupAttackRow
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.EventsCsvRow
import com.cocwar.next.domain.backup.MembersCsvRow
import com.cocwar.next.domain.backup.RosterCsvRow
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.cocwar.next.support.FakeTraceStore

/**
 * 备份仓储测试支撑：固定时钟、内存 Room、导出/读取小工具与固定 fixture。
 *
 * fixture 覆盖 PRD 7.8 的业务字段：war 两刀（空刀占位）、league 一刀、pending、
 * rawStars 有/无、opponentRank 有/无、roster 的 joinedAt null/非 null 与 sortOrder 不连续。
 */
internal object BackupTestSupport {

    /** 固定导出时刻（epoch ms，2027-01-15T08:00:00Z 附近，与测试数据月份无关）。 */
    const val FIXED_NOW: Long = 1_800_000_000_000L

    const val APP_VERSION: String = "0.2.0-test"

    val context: Context
        get() = ApplicationProvider.getApplicationContext()

    /** Robolectric 每个测试类共享 filesDir：先清空自动备份目录，避免测试互相污染。 */
    fun cleanAutoBackupDir() {
        File(context.filesDir, "backups").deleteRecursively()
    }

    fun backupDirectory(): File = File(context.filesDir, "backups")

    fun repository(db: WarToolDatabase, clock: () -> Long = { FIXED_NOW }): BackupRepositoryImpl =
        BackupRepositoryImpl(
            context = context,
            database = db,
            warEventDao = db.warEventDao(),
            memberDao = db.memberDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            rosterDao = db.rosterDao(),
            recognitionTraceDao = db.recognitionTraceDao(),
            clock = clock,
        )

    suspend fun exportBytes(
        repository: BackupRepositoryImpl,
        appVersion: String = APP_VERSION,
    ): ByteArray = ByteArrayOutputStream().use { output ->
        repository.exportBackup(output, appVersion)
        output.toByteArray()
    }

    suspend fun exportContent(
        repository: BackupRepositoryImpl,
        appVersion: String = APP_VERSION,
    ): BackupContent = readSuccess(repository, ByteArrayInputStream(exportBytes(repository, appVersion)))

    suspend fun readOutcome(
        repository: BackupRepositoryImpl,
        bytes: ByteArray,
    ): BackupParseOutcome = repository.readBackup(ByteArrayInputStream(bytes))

    suspend fun readSuccess(
        repository: BackupRepositoryImpl,
        input: InputStream,
    ): BackupContent {
        val outcome = repository.readBackup(input)
        require(outcome is BackupParseOutcome.Success) {
            "期望备份读取成功，实际：${(outcome as BackupParseOutcome.Failure).reason} ${outcome.message}"
        }
        return outcome.content
    }

    /** 业务内容比较：忽略 meta 与 formatVersionWarning（诊断信息，不属于 7.8 业务字段）。 */
    fun stripMeta(content: BackupContent): BackupContent =
        content.copy(meta = null, formatVersionWarning = null)

    /** 手拼 ZIP（用于构造「缺 meta / 缺 members / 损坏 CSV」等异常备份）。 */
    fun zipEntries(entries: List<Pair<String, String>>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    /** 构造一行 events.csv 数据（默认部落战 0 汇总，测试按需覆盖）。 */
    fun backupEvent(
        eventKey: String,
        eventName: String = "0260301",
        type: WarType = WarType.WAR,
        round: Int = if (type == WarType.WAR) 0 else 1,
        clanTotalStars: Int = 0,
        clanTotalDestruction: String = "0%",
        isSample: Boolean = false,
        createdAt: Long = TestData.MARCH_2026_START,
    ): EventsCsvRow = EventsCsvRow(
        eventKey = eventKey,
        eventName = eventName,
        type = type,
        round = round,
        clanTotalStars = clanTotalStars,
        clanTotalDestruction = clanTotalDestruction,
        isSample = isSample,
        createdAt = createdAt,
    )

    fun backupMember(
        eventKey: String,
        rank: Int = 1,
        playerName: String = "余味",
        role: Role = Role.MEMBER,
        totalStars: Int = 0,
        attack1: BackupAttackRow? = BackupAttackRow(0, null, null),
        attack2: BackupAttackRow? = BackupAttackRow(0, null, null),
        memberKey: String? = "backup-key-$playerName",
        rawName: String? = playerName,
        linkStatus: LinkStatus = LinkStatus.CONFIRMED,
    ): MembersCsvRow = MembersCsvRow(
        eventKey = eventKey,
        rank = rank,
        playerName = playerName,
        role = role,
        totalStars = totalStars,
        attack1 = attack1,
        attack2 = attack2,
        memberKey = memberKey,
        rawName = rawName,
        linkStatus = linkStatus,
    )

    fun backupRoster(
        nickname: String,
        role: Role = Role.MEMBER,
        inRoster: Boolean = true,
        joinedAt: Long? = null,
        memberKey: String? = "backup-key-$nickname",
        sortOrder: Int? = null,
    ): RosterCsvRow = RosterCsvRow(
        nickname = nickname,
        role = role,
        inRoster = inRoster,
        joinedAt = joinedAt,
        memberKey = memberKey,
        sortOrder = sortOrder,
    )
}

/** 固定 fixture 的关键 id，供测试断言。 */
internal data class BackupFixture(
    val memberA: Long,
    val memberB: Long,
    val warEventId: String,
    val leagueEventId: String,
    val warExternalKey: String,
    val leagueExternalKey: String,
)

/**
 * 固定 fixture：2 场战报 + 2 个成员 + 2 条在册记录。
 *
 * - 部落战「0260301」：rank1 余味 / leader / 3 星 / 两刀（100% 对手1 原始3星 + 空刀占位）、
 *   rank2 余味1 / elder / 2 星 / pending / 两刀（75% 对手2 原始2星 + 50% 无对手序号）；
 * - 联赛「1260301」：rank1 余味 / 1 星 / 一刀（60% 对手3 原始1星）；
 * - 在册：余味 coLeader joinedAt=MARCH_START sortOrder=1024；余味1 elder joinedAt=null sortOrder=4096。
 */
internal suspend fun seedBackupFixture(db: WarToolDatabase): BackupFixture {
    val eventRepository = WarEventRepositoryImpl(
        database = db,
        warEventDao = db.warEventDao(),
        warMemberDao = db.warMemberDao(),
        attackDao = db.attackDao(),
        memberDao = db.memberDao(),
        traceDao = db.recognitionTraceDao(),

        store = FakeTraceStore(),
    )
    val memberA = db.insertMember(TestData.member(canonicalName = "余味", key = "key-yuwei"))
    val memberB = db.insertMember(TestData.member(canonicalName = "余味1", key = "key-yuwei1"))
    db.rosterDao().insert(
        RosterEntryEntity(
            memberId = memberA,
            role = Role.CO_LEADER.wireValue,
            joinedAt = TestData.MARCH_2026_START,
            sortOrder = 1024,
        ),
    )
    db.rosterDao().insert(
        RosterEntryEntity(
            memberId = memberB,
            role = Role.ELDER.wireValue,
            joinedAt = null,
            sortOrder = 4096,
        ),
    )

    val warEvent = TestData.warEvent(id = "0260301", createdAt = TestData.MARCH_2026_START)
    eventRepository.saveWarEvent(
        warEvent,
        listOf(
            TestData.withAttacks(
                TestData.warMember(
                    warEvent.id,
                    memberA,
                    rank = 1,
                    rawName = "余味",
                    playerName = "余味",
                    role = Role.LEADER,
                    totalStars = 3,
                ),
                TestData.attack(order = 1, destruction = 100, opponentRank = 1, rawStars = 3),
                TestData.attack(order = 2, destruction = 0, opponentRank = null, rawStars = null),
            ),
            TestData.withAttacks(
                TestData.warMember(
                    warEvent.id,
                    memberB,
                    rank = 2,
                    rawName = "余味1",
                    playerName = "余味1",
                    role = Role.ELDER,
                    totalStars = 2,
                    linkStatus = LinkStatus.PENDING,
                ),
                TestData.attack(order = 1, destruction = 75, opponentRank = 2, rawStars = 2),
                TestData.attack(order = 2, destruction = 50, opponentRank = null, rawStars = null),
            ),
        ),
    )

    val leagueEvent = TestData.warEvent(
        id = "1260301",
        createdAt = TestData.MARCH_2026_MID,
        type = WarType.LEAGUE,
        round = 1,
        name = "1260301",
    )
    eventRepository.saveWarEvent(
        leagueEvent,
        listOf(
            TestData.withAttacks(
                TestData.warMember(
                    leagueEvent.id,
                    memberA,
                    rank = 1,
                    rawName = "余味",
                    playerName = "余味",
                    role = Role.LEADER,
                    totalStars = 1,
                ),
                TestData.attack(order = 1, destruction = 60, opponentRank = 3, rawStars = 1),
            ),
        ),
    )

    return BackupFixture(
        memberA = memberA,
        memberB = memberB,
        warEventId = warEvent.id,
        leagueEventId = leagueEvent.id,
        warExternalKey = warEvent.externalKey,
        leagueExternalKey = leagueEvent.externalKey,
    )
}