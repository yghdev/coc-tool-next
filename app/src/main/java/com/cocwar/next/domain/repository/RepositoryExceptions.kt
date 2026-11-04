package com.cocwar.next.domain.repository

import com.cocwar.next.domain.rule.war.WarAggregateRules

/** 战报保存前的聚合校验失败；[violations] 中 `isError = true` 的条目为阻断原因。 */
class WarEventValidationException(
    val violations: List<WarAggregateRules.Violation>,
) : IllegalArgumentException(
    violations.joinToString("；") { it.message },
)

/** `externalKey` 已存在：同一场战报不能重复创建（备份幂等由调用方按 事件ID 判断）。 */
class DuplicateWarEventException(val externalKey: String) :
    IllegalStateException("externalKey 已存在：$externalKey")
