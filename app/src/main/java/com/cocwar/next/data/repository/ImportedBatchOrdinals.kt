package com.cocwar.next.data.repository

import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.scope.YearMonth

/**
 * 截图批次 → 「第 N 场」场次号（阶段3A，PRD 4.3 / 6.10）。
 *
 * 口径：场次号 = 该战报在**同一东八区自然月 + 同一类型**内的自然序号
 * （按 `createdAt` 升序，同一时刻再按主键升序，1-based），也就是列表页看到的「第 N 场」。
 *
 * 为什么不直接用现成字段：`WarEvent.round` 只对联赛有意义（部落战恒 0），
 * 标准 SAABBCC 名的 CC 也只有标准名才有（自定义名解析为 null）；
 * 「同月同类型自然序号」对两种类型、标准名 / 自定义名一律成立，且与 PRD 4.3 的取号顺序一致。
 *
 * 纯函数（不碰数据库），便于 JVM 单测。
 */
internal object ImportedBatchOrdinals {

    /**
     * @param entities **全部**战报（含没有批次的场次）。只传有批次的行会把序号算小：
     *   没有批次的场次同样占用同月同类型里的一个序号。
     * @return 批次 id → 场次号（1-based）；没有批次的场次不出现。
     */
    fun compute(entities: List<WarEventEntity>): Map<String, Int> {
        val sorted = entities.sortedWith(compareBy({ it.createdAt }, { it.id }))
        val ordinalByEventId = HashMap<String, Int>(sorted.size)
        val usedPerGroup = HashMap<Pair<YearMonth, String>, Int>()
        sorted.forEach { entity ->
            val group = MonthWindow.yearMonthOf(entity.createdAt) to entity.type
            val ordinal = (usedPerGroup[group] ?: 0) + 1
            usedPerGroup[group] = ordinal
            ordinalByEventId[entity.id] = ordinal
        }
        return sorted
            .mapNotNull { entity ->
                entity.sourceBatchId?.let { batchId -> batchId to ordinalByEventId.getValue(entity.id) }
            }
            .toMap()
    }
}
