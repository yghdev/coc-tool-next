package com.cocwar.next.domain.rule.stars

/**
 * 一次「针对某个对手目标的进攻」（PRD 6.12 的输入形态）。
 *
 * - [memberId]：发起这次进攻的成员身份 id，用于按成员聚合有效贡献；
 * - [targetId]：被打的对手位置（对应 `Attack.opponentRank` 的排名体系），
 *   同一个 [targetId] 表示同一个目标；
 * - [rawStars]：这一刀本身打掉的原始星数（0..3），**不是**有效贡献。
 *
 * 列表顺序即攻击发生顺序——本规则依赖顺序计算「本次攻击前该目标的历史最高星」。
 */
data class AttackOnTarget(
    val memberId: Long,
    val targetId: Int,
    val rawStars: Int,
) {
    init {
        require(memberId > 0L) { "AttackOnTarget.memberId 必须指向已存在的成员身份：$memberId" }
        require(targetId >= 1) { "AttackOnTarget.targetId 必须 ≥ 1（对手排名从 1 开始）：$targetId" }
        require(rawStars in 0..3) { "AttackOnTarget.rawStars 必须为 0..3：$rawStars" }
    }
}

/**
 * 有效贡献星数计算（PRD 4.7 / 6.12）。
 *
 * 公式（对同一目标的进攻序列按发生先后计算）：
 * ```
 * 本次有效贡献 = max(0, 本次攻击星数 − 本次攻击前该目标的历史最高星数)
 * 成员有效贡献 = 该成员全部进攻的有效贡献之和
 * ```
 *
 * 使用边界（PRD 4.7 / 6.12）：本产品的导入路径**直接采用游戏显示的成员总星数**
 * （`WarMember.totalStars`），不从逐刀星数重算；本规则只用于校验/对账、
 * 未来能确定攻击时序的场景（如 OCR 逐刀读取）与单元测试。
 *
 * ⚠️ 禁止把成员总星数算成「各次进攻星数之和」：`Attack.rawStars` 不参与任何求和。
 */
object EffectiveStarsCalculator {

    /**
     * 单次进攻的有效贡献（PRD 6.12 公式）。
     *
     * @param rawStars 本次进攻打掉的星数，必须为 0..3；
     * @param previousBestStars 本次进攻**之前**该目标已打到的最高星数，必须为 0..3。
     */
    fun effectiveContribution(rawStars: Int, previousBestStars: Int): Int {
        require(rawStars in 0..3) { "rawStars 必须为 0..3：$rawStars" }
        require(previousBestStars in 0..3) { "previousBestStars 必须为 0..3：$previousBestStars" }
        return maxOf(0, rawStars - previousBestStars)
    }

    /**
     * 按发生顺序逐次计算有效贡献（PRD 6.12）。
     *
     * 逐目标维护「历史最高星数」，因此补刀（重复打同一目标）只在超过既有最高星时
     * 产生新星；返回列表与 [attacks] 一一对应、顺序相同。
     */
    fun contributionsInOrder(attacks: List<AttackOnTarget>): List<Int> {
        val bestStarsByTarget = HashMap<Int, Int>()
        return attacks.map { attack ->
            val previousBestStars = bestStarsByTarget[attack.targetId] ?: 0
            val contribution = effectiveContribution(attack.rawStars, previousBestStars)
            if (attack.rawStars > previousBestStars) {
                bestStarsByTarget[attack.targetId] = attack.rawStars
            }
            contribution
        }
    }

    /**
     * 按成员聚合有效贡献（PRD 6.12「成员有效贡献 = 该成员全部进攻的有效贡献之和」）。
     *
     * 返回的 Map 保持成员在 [attacks] 中首次出现的顺序；同一成员出现多次时累加。
     * 这是**测试/对账**口径，不是导入落库口径（导入落库用游戏显示的 `totalStars`）。
     */
    fun memberContributionsInOrder(attacks: List<AttackOnTarget>): Map<Long, Int> {
        val contributions = contributionsInOrder(attacks)
        val byMember = LinkedHashMap<Long, Int>()
        attacks.forEachIndexed { index, attack ->
            byMember[attack.memberId] = (byMember[attack.memberId] ?: 0) + contributions[index]
        }
        return byMember
    }
}
