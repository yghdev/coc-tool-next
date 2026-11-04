package com.cocwar.next.domain.identity

/**
 * 全局改名校验（PRD FR-6.6）。
 *
 * 只做纯校验，不写库：调用方先读出 [MemberOperationImpact] 与全库 canonicalName 集合，
 * 再把结果拿到 UI 二次确认（影响面 + 自动备份，FR-8.8）。
 *
 * 改名只改 `Member.canonicalName`；历史 `WarMember.rawName` / `playerName` 永不改动（FR-6.6）。
 */
object RenameMemberValidator {

    /**
     * 校验改名请求。
     *
     * 判定顺序（PRD FR-6.6）：
     * 1. 身份不存在 ⇒ [RenameValidation.MemberNotFound]；
     * 2. `trim` 后为空 ⇒ [RenameValidation.EmptyName]；
     * 3. 与当前名字相同（trim 后比较）⇒ [RenameValidation.UnchangedName]；
     * 4. 被其他身份占用 ⇒ [RenameValidation.NameOccupied]（带规范化后的名字）；
     * 5. 否则 ⇒ [RenameValidation.Ready]，返回 trim 后的名字。
     *
     * @param occupiedNames 调用方从**全部 Member** 的 `canonicalName` 构建；保持大小写敏感
     *   （与数据库 UNIQUE 索引口径一致）。集合里可以包含本人当前名字——
     *   「未变化」在上一步已经返回，不会误判为占用。
     */
    fun validate(
        impact: MemberOperationImpact?,
        newName: String,
        occupiedNames: Set<String>,
    ): RenameValidation {
        if (impact == null) return RenameValidation.MemberNotFound
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return RenameValidation.EmptyName
        if (trimmed == impact.member.canonicalName) return RenameValidation.UnchangedName
        if (trimmed in occupiedNames) return RenameValidation.NameOccupied(trimmed)
        return RenameValidation.Ready(impact = impact, newName = trimmed)
    }
}
