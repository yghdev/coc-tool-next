package com.cocwar.next.domain.model

import java.util.UUID

/**
 * 战报（PRD 4.2.1）。
 *
 * 关键约束：
 * - [id] 是本地主键，不含业务语义；[externalKey] 是备份里的「事件ID」，
 *   本机创建时写入且等于 [id]，此后永不修改（重复导入幂等的根基）。
 *   从其他设备的备份恢复时，[externalKey] 保留文件里的值，因此恢复后的
 *   [externalKey] 不一定等于新分配的 [id] —— 这是允许的。
 * - [createdAt] 是业务时间（决定归档月份），不是录入时刻；录入时刻是 [importedAt]。
 * - [clanTotalDestruction] 是字符串（形如 `"87.5%"`），禁止当数值参与运算，
 *   需要数值时按 PRD 6.9 用逐条进攻现算。
 * - 归档月份只看 [createdAt] 的东八区自然月（PRD 4.3.1 / 6.10）。
 */
data class WarEvent(
    val id: String,
    val externalKey: String,
    val name: String,
    val type: WarType,
    /** war 必须为 0；league 为 1..7（PRD 4.2.1）。 */
    val round: Int,
    /** 全队有效贡献星数之和（推导值，PRD 6.9）。 */
    val clanTotalStars: Int,
    /** 全部已使用进攻的摧毁率均值，格式 `"87.5%"`；无已使用进攻为 `"0%"`。 */
    val clanTotalDestruction: String,
    val isSample: Boolean = false,
    /** epoch millis：业务时间，决定归档月份与列表排序。 */
    val createdAt: Long,
    /** epoch millis：录入时刻，仅诊断用，不参与备份。 */
    val importedAt: Long,
    /**
     * 截图批次 id（阶段3：一个批次最多落一场，1:1）。
     *
     * 可空：CSV 导入 / 本机新建 / 备份恢复都没有批次来源；不参与备份 ZIP（PRD 7.8）。
     */
    val sourceBatchId: String? = null,
) {
    init {
        require(id.isNotBlank()) { "WarEvent.id 不能为空" }
        require(externalKey.isNotBlank()) { "WarEvent.externalKey 不能为空" }
        require(name.isNotBlank()) { "WarEvent.name 不能为空" }
        require(clanTotalStars >= 0) { "clanTotalStars 不能为负：$clanTotalStars" }
        require(createdAt > 0L) { "createdAt 必须是正数毫秒时间戳：$createdAt" }
        require(importedAt > 0L) { "importedAt 必须是正数毫秒时间戳：$importedAt" }
        require(
            when (type) {
                WarType.WAR -> round == 0
                WarType.LEAGUE -> round in 1..7
            },
        ) {
            "类型与场次不一致：type=$type, round=$round（war 必须为 0，league 必须为 1..7）"
        }
    }

    companion object {
        /**
         * 本机新建一场战报：生成 UUID，并把 [externalKey] 固定为同一值（PRD 4.2.1）。
         * 这只是「本机新建」的路径；备份恢复会保留原 [externalKey]。
         */
        fun createLocal(
            name: String,
            type: WarType,
            round: Int,
            createdAt: Long,
            importedAt: Long = System.currentTimeMillis(),
            isSample: Boolean = false,
            sourceBatchId: String? = null,
        ): WarEvent {
            val id = UUID.randomUUID().toString()
            return WarEvent(
                id = id,
                externalKey = id,
                name = name,
                type = type,
                round = round,
                clanTotalStars = 0,
                clanTotalDestruction = "0%",
                isSample = isSample,
                createdAt = createdAt,
                importedAt = importedAt,
                sourceBatchId = sourceBatchId,
            )
        }
    }
}
