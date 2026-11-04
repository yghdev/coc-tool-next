package com.cocwar.next.feature.identity

import com.cocwar.next.domain.identity.KeepRoster
import com.cocwar.next.domain.identity.MergeSuggestion
import com.cocwar.next.domain.model.Member

/**
 * 成员身份页的交互回调集合。
 *
 * 用数据类承载而不是把 ViewModel 直接传进无状态内容层：
 * - Compose 渲染测试可以只覆盖需要验证的少数回调；
 * - 屏幕与 ViewModel 的接线集中在一处，避免子组件各自引用 ViewModel。
 *
 * 所有回调默认空实现只是为了测试方便；生产接线在 [IdentityScreen] 中显式传入。
 */
internal data class IdentityActions(
    val onNavigateBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSelectTab: (IdentityTab) -> Unit = {},
    val onTogglePendingSelection: (Long) -> Unit = {},
    val onClearPendingSelection: () -> Unit = {},
    val onOpenPendingTargetPicker: () -> Unit = {},
    val onSelectPendingTarget: (Long) -> Unit = {},
    val onMemberSearchChange: (String) -> Unit = {},
    val onOpenRename: (Member) -> Unit = {},
    val onRenameInputChange: (String) -> Unit = {},
    val onConfirmRename: () -> Unit = {},
    val onOpenMergeTargetPicker: (Member) -> Unit = {},
    val onSelectMergeTarget: (Long) -> Unit = {},
    val onOpenSuggestionMerge: (MergeSuggestion) -> Unit = {},
    val onChooseKeepRoster: (KeepRoster) -> Unit = {},
    val onConfirmMerge: () -> Unit = {},
    val onDismissDialog: () -> Unit = {},
)
