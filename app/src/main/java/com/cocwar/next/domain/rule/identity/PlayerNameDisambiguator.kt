package com.cocwar.next.domain.rule.identity

/**
 * 同场同名成员编号（PRD 4.6.1，回归锁 RL-15）。
 *
 * 前提事实：游戏内名字不唯一，同一个部落里出现两个「余味」是正常的。
 * 编号只用于**本场展示**，不是身份；跨场关联一律看 `Member`（PRD 4.6.2）。
 *
 * 算法（同场、按 [disambiguate] 入参顺序 = `rank` 升序处理）：
 * 1. 先收集本场全部 `rawName`，得到集合 R；
 * 2. 相同 `rawName` 的第 1 个出现：`playerName = rawName`；
 * 3. 第 2 个及以后：从 `k = 1` 开始尝试 `rawName + k`，
 *    **跳过所有与 R 或已分配的 playerName 冲突的候选**，取第一个可用的；
 * 4. `rawName` 原样保存，不受编号影响。
 *
 * 反例（必须避免，PRD 4.6.1）：原始名字 `余味, 余味, 余味1`
 * ⇒ 结果是 `余味, 余味2, 余味1`，而不是朴素编号会得到的 `余味, 余味1, 余味1`。
 */
object PlayerNameDisambiguator {

    /**
     * 把一场里的原始名字转换为两两不同的展示名（PRD 4.6.1）。
     *
     * - 返回列表与 [rawNames] 等长、同序；
     * - 原始名字里的数字**不被回退或改写**：真实存在的 `余味1` 仍叫 `余味1`；
     * - 空列表返回空列表。
     */
    fun disambiguate(rawNames: List<String>): List<String> {
        require(rawNames.all { it.isNotBlank() }) {
            "原始名字不能为空：同名编号的前提是每条参战记录都有非空 rawName"
        }

        // 集合 R：本场全部原始名字，编号候选不得与其中任何一个碰撞。
        val reservedRawNames = rawNames.toHashSet()
        val seenRawNames = HashSet<String>()
        val assignedPlayerNames = HashSet<String>()
        val playerNames = ArrayList<String>(rawNames.size)

        rawNames.forEach { rawName ->
            if (rawName !in seenRawNames) {
                // 第 1 个出现：直接用原名（R 的成员，天然不会与已分配名冲突）。
                seenRawNames += rawName
                assignedPlayerNames += rawName
                playerNames += rawName
            } else {
                // 第 2 个及以后：从 1 开始找第一个不与 R / 已分配名冲突的后缀。
                var suffix = 1
                while (true) {
                    val candidate = rawName + suffix
                    if (candidate !in reservedRawNames && candidate !in assignedPlayerNames) {
                        assignedPlayerNames += candidate
                        playerNames += candidate
                        break
                    }
                    suffix++
                }
            }
        }
        return playerNames
    }
}
