package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterMember

/**
 * 手动加人计划（PRD FR-6.2）。
 *
 * 输入是弹层里「每行一个名字」的原始文本，输出一份**可预览的加人计划**：
 * - 每行 trim、丢空行、同批按名字去重（保留首次出现）；
 * - 名字先按 `canonicalName` **精确**匹配已有 [Member]（唯一命中即复用身份，FR-6.2/4.6.3）；
 * - 已有 Member 但不在册 → 复用身份；没有 Member → 新建身份（`existingMemberId = null`）；
 * - 已在花名册的名字只记入 `alreadyInRoster`，**不计入净增**；
 * - 按**净增人数**校验上限（默认 50，PRD FR-6.2 / 4.2.6）。
 *
 * 本对象只做纯计算，不写库；真正落库由 `RosterCommandRepository.addMembers` 在一个事务内完成。
 */
object RosterAddPlanner {

    /** 花名册人数上限（PRD 4.2.6 / FR-6.2）。 */
    const val DEFAULT_LIMIT: Int = 50

    /**
     * 生成加人计划。
     *
     * @param rawText 弹层原始文本，每行一个名字（可带首尾空白与空行）；
     * @param members 全库已有成员身份（按 `canonicalName` 精确匹配）；
     * @param roster 当前在册记录；
     * @param limit 花名册人数上限，默认 50。
     */
    fun plan(
        rawText: String,
        members: List<Member>,
        roster: List<RosterMember>,
        limit: Int = DEFAULT_LIMIT,
    ): RosterAddOutcome {
        require(limit >= 0) { "花名册上限不能为负：$limit" }

        val names = namesOf(rawText)
        if (names.isEmpty()) return RosterAddOutcome.Empty()

        // 身份按 canonicalName 精确匹配；在册成员也参与匹配（花名册是 Member 的子集）。
        val memberByName = LinkedHashMap<String, Member>()
        roster.forEach { memberByName.putIfAbsent(it.member.canonicalName, it.member) }
        members.forEach { memberByName.putIfAbsent(it.canonicalName, it) }
        val rosterMemberIds = roster.mapTo(HashSet()) { it.member.id }

        val targets = mutableListOf<RosterAddTarget>()
        val alreadyInRoster = mutableListOf<String>()
        names.forEach { name ->
            val existing = memberByName[name]
            when {
                existing != null && existing.id in rosterMemberIds -> alreadyInRoster += name
                else -> targets += RosterAddTarget(name, existing?.id)
            }
        }

        if (targets.isEmpty()) return RosterAddOutcome.Empty(alreadyInRoster)

        if (roster.size + targets.size > limit) {
            return RosterAddOutcome.LimitExceeded(
                limit = limit,
                currentCount = roster.size,
                netNewCount = targets.size,
            )
        }
        return RosterAddOutcome.Ready(
            RosterAddPlan(targets = targets, alreadyInRoster = alreadyInRoster),
        )
    }

    /**
     * 解析出待处理的名字列表：逐行 trim、丢空行、同批精确去重（保留首次出现）。
     *
     * 同批去重按「trim 后完全相同的名字」判定，**不做大小写折叠**：
     * `Member.canonicalName` 的匹配口径是精确匹配，大小写不同视为不同名字。
     */
    private fun namesOf(rawText: String): List<String> {
        val seen = HashSet<String>()
        return rawText
            .replace("\uFEFF", "")
            .split(LINE_BREAK)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filter { seen.add(it) }
    }

    private val LINE_BREAK = Regex("\\r\\n|\\r|\\n")
}
