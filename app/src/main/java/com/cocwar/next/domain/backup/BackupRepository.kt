package com.cocwar.next.domain.backup

import java.io.InputStream
import java.io.OutputStream

/**
 * 备份仓储（PRD FR-8.1 / 8.2 / 8.3 / 8.8）。
 *
 * 职责边界：
 * - 纯编解码/ZIP 读写由 `domain/backup` 的纯实现完成（可 JVM 单测）；
 * - 本接口的实现负责「DB ↔ 备份行模型」映射与所有写库事务；
 * - 界面只负责 SAF 选流与预览交互，不直接拼 CSV/ZIP。
 *
 * 两条硬约束：
 * 1. 任何导入失败都不得改动本地数据（先完整解析校验，再写入）。
 * 2. 导入写库前若有本地数据，必须先自动备份到私有目录；写失败则中止导入。
 */
interface BackupRepository {

    /** 本地战报条数；为空库时导入不需要自动备份。 */
    suspend fun countLocalEvents(): Int

    /**
     * 当前全部业务内容的逻辑指纹（PRD 7.7 / FR-8.6）。
     *
     * 与最近一次导出记录的 `lastExportHash` 比较，用于判断「期间是否有数据变动」；
     * 不依赖时间戳，避免仅打开页面就误报。空库也返回稳定 hash。
     */
    suspend fun currentLogicalHash(): String

    /**
     * 导出当前全部数据为备份 ZIP（四文件，PRD 7.1）。
     *
     * @param output 由调用方（SAF / 私有文件）提供的输出流；实现内部完成 ZIP 写入。
     * @param appVersion 写入 meta.json 的诊断信息。
     */
    suspend fun exportBackup(output: OutputStream, appVersion: String): BackupExportResult

    /**
     * 读取并完整校验备份（不写库）。返回的 [BackupParseOutcome] 失败时调用方不得继续写入。
     * 防御式读取规则按 PRD 7.1：只取四个固定条目、重复条目拒绝、缺 events.csv 拒绝、
     * 缺 members/roster 允许、meta 缺失/损坏可忽略、大小与路径穿越限制。
     */
    suspend fun readBackup(input: InputStream): BackupParseOutcome

    /**
     * 预览导入（只读本地数据，不写库）。
     *
     * @param adoptBackupEventKeys 用户已选择「采用备份」的冲突事件 externalKey 集合；
     *   默认空集 = 全部冲突保留本机（PRD FR-8.2「不静默覆盖」）。
     */
    suspend fun previewImport(
        content: BackupContent,
        adoptBackupEventKeys: Set<String> = emptySet(),
    ): BackupImportPreview

    /**
     * 正式导入（两段式的第二段），整体一个事务。
     *
     * - 事件按 PRD 8.2 四步匹配：externalKey → 本机 id → type+createdAt（秒）+ 标准名 → 新增；
     * - 匹配且业务字段全等 → 跳过（幂等：第二次导入零变化）；
     * - 匹配且内容不同 → 默认保留本机，只有传入 [adoptBackupEventKeys] 的场次才替换；
     * - [clearExisting] = true 时先自动导出备份、再清空本地战报/成员/花名册，然后导入
     *   （隐藏维护动作，PRD FR-8.2「清空后导入」）；
     * - 有本地数据时先写 `pre_import_<ts>.zip` 自动备份（保留最近 5 份），失败则抛
     *   [AutoBackupFailedException] 且不写库（PRD FR-8.3 / 8.8）。
     */
    suspend fun importBackup(
        content: BackupContent,
        adoptBackupEventKeys: Set<String> = emptySet(),
        clearExisting: Boolean = false,
    ): BackupImportResult

    /**
     * 危险操作前自动备份（PRD FR-8.8）。空库返回 null。
     *
     * M1 已用于备份导入 / 清空后导入；M3 的改名、合并、批量更新在实现时必须复用本方法。
     */
    suspend fun autoBackupBeforeDangerousOperation(): AutoBackupInfo?
}

/** 导入写入失败（事务已回滚，本地数据未改变）。 */
class BackupImportException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/** 导入前自动备份失败：按 PRD FR-8.3 必须中止导入，本地数据不动。 */
class AutoBackupFailedException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)
