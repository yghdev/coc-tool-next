package com.cocwar.next.domain.capture

/**
 * 「去截屏」的权限体检结果（PRD FR-11.6）。
 *
 * 只描述「系统现在是什么状态」，不含任何 Android API 调用：探测在
 * `core/platform/capture/CaptureReadinessProbe`，判断在 [decideCaptureLaunch]，
 * 界面只执行结果。这样整套入口决策可以 100% 在 JVM 单测里跑完。
 */
data class CaptureReadiness(
    /** 悬浮窗（显示在其他应用上层）是否已授权：没有它悬浮球根本起不来。 */
    val overlayGranted: Boolean,
    /** 系统「无障碍」里是否已启用本应用的截屏服务。 */
    val accessibilityEnabled: Boolean,
    /** 无障碍服务实例是否已连接：启用了但还没连上时同样截不了。 */
    val accessibilityConnected: Boolean,
    /** Android 13+ 的通知权限是否已授予（更低版本恒为 true）。 */
    val notificationsGranted: Boolean,
    /** 是否已经问过一次通知权限：问过就不再反复弹，避免每次点「去截屏」都拦一道。 */
    val notificationRequested: Boolean,
    /** 本机是否装了任一渠道的《部落冲突》（PRD FR-11.3 三个包名）。 */
    val gameInstalled: Boolean,
)

/** 体检缺的项；声明顺序 = 阻塞优先级（与 PRD FR-11.6 的体检顺序一致）。 */
enum class CaptureMissing {
    /** 没有「显示在其他应用上层」。 */
    OVERLAY,

    /** 系统无障碍里没启用截屏服务。 */
    ACCESSIBILITY,

    /** 无障碍已启用但服务还没连上（通常是刚开或刚被系统回收）。 */
    ACCESSIBILITY_CONNECTION,

    /** 没找到可启动的《部落冲突》。 */
    GAME,

    /** 没有通知权限：只影响「截好了」的提醒，不阻塞截屏（工具页有兜底卡）。 */
    NOTIFICATIONS,
}

/** 「去截屏」按下的下一步动作。 */
enum class CaptureNextAction {
    /** 去系统「显示在其他应用上层」授权页。 */
    REQUEST_OVERLAY,

    /** 去系统无障碍设置页开启截屏服务。 */
    OPEN_ACCESSIBILITY,

    /** 无障碍已启用但服务实例尚未连上：先等待系统重绑定，不跳设置页。 */
    WAIT_ACCESSIBILITY,

    /** 本机没有游戏：只能提示用户先装（应用不做安装/跳商店）。 */
    INSTALL_GAME,

    /** 首次申请 POST_NOTIFICATIONS。 */
    REQUEST_NOTIFICATION,

    /** 全部齐备：启动悬浮球并拉起游戏。 */
    START_CAPTURE,
}

/**
 * 界面文案 key。
 *
 * domain 不依赖 Android 资源，只给语义 key，由 UI 映射到 stringResource；
 * 这样同一份决策既能驱动战报页跳转，也能驱动工具页的说明条。
 */
enum class CaptureHint {
    OVERLAY_MISSING,
    ACCESSIBILITY_DISABLED,
    ACCESSIBILITY_NOT_CONNECTED,
    GAME_MISSING,
    NOTIFICATION_MISSING,
    READY,
}

/**
 * 截图工具页里可被高亮的区块（PRD FR-11.6：缺哪项就滚到哪项并加描边 + 说明条）。
 *
 * 放在 domain 是因为决策要返回它；工具页按同一套枚举定位区块，
 * 避免「决策说缺通知、界面高亮别处」这种两套口径。
 */
enum class ScreenshotToolItem {
    /** 悬浮球开关 + 悬浮窗权限。 */
    OVERLAY_BALL,

    /** 无障碍截屏（开服务 / 测截屏）。 */
    ACCESSIBILITY_CAPTURE,

    /** 截屏完成通知的兜底卡。 */
    NOTIFICATION,

    /** 游戏未安装提示（工具页唯一的动作是「装好再回来」）。 */
    GAME_INSTALL,
}

/**
 * 一次体检的结论：**下一步动作 + 缺失项 + 文案 key + 要高亮的项**。
 *
 * 界面不做任何 if 链：拿到 [action] 就执行，拿到 [highlight] 就把工具页滚过去。
 */
data class CaptureLaunchDecision(
    val action: CaptureNextAction,
    val missing: List<CaptureMissing>,
    val hint: CaptureHint,
    val highlight: ScreenshotToolItem?,
) {
    /** true = 这次不启动截屏，改走「截图工具」页引导。 */
    val opensTools: Boolean get() = highlight != null
}

/**
 * 「去截屏」的下一步（PRD FR-11.6）。
 *
 * 优先级：**悬浮窗 → 无障碍 → 服务连接 → 游戏 → 通知 → 启动**。
 *
 * 两个刻意的取舍：
 * - 通知排在最后，且只在「从没问过」时打断：它是软权限，被拒不阻塞截屏
 *   （工具页有「最近一批 N 张 · 去导入」兜底），不值得每次都拦一道；
 * - 游戏排在通知之前：游戏没装时先要通知权限只会让人白点一次系统弹窗。
 */
fun decideCaptureLaunch(readiness: CaptureReadiness): CaptureLaunchDecision {
    val missing = buildList {
        if (!readiness.overlayGranted) add(CaptureMissing.OVERLAY)
        if (readiness.accessibilityEnabled) {
            if (!readiness.accessibilityConnected) add(CaptureMissing.ACCESSIBILITY_CONNECTION)
        } else {
            add(CaptureMissing.ACCESSIBILITY)
        }
        if (!readiness.gameInstalled) add(CaptureMissing.GAME)
        if (!readiness.notificationsGranted) add(CaptureMissing.NOTIFICATIONS)
    }
    return when {
        !readiness.overlayGranted -> CaptureLaunchDecision(
            action = CaptureNextAction.REQUEST_OVERLAY,
            missing = missing,
            hint = CaptureHint.OVERLAY_MISSING,
            highlight = ScreenshotToolItem.OVERLAY_BALL,
        )

        !readiness.accessibilityEnabled -> CaptureLaunchDecision(
            action = CaptureNextAction.OPEN_ACCESSIBILITY,
            missing = missing,
            hint = CaptureHint.ACCESSIBILITY_DISABLED,
            highlight = ScreenshotToolItem.ACCESSIBILITY_CAPTURE,
        )

        !readiness.accessibilityConnected -> CaptureLaunchDecision(
            action = CaptureNextAction.WAIT_ACCESSIBILITY,
            missing = missing,
            hint = CaptureHint.ACCESSIBILITY_NOT_CONNECTED,
            highlight = null,
        )

        !readiness.gameInstalled -> CaptureLaunchDecision(
            action = CaptureNextAction.INSTALL_GAME,
            missing = missing,
            hint = CaptureHint.GAME_MISSING,
            highlight = ScreenshotToolItem.GAME_INSTALL,
        )

        !readiness.notificationsGranted && !readiness.notificationRequested -> CaptureLaunchDecision(
            action = CaptureNextAction.REQUEST_NOTIFICATION,
            missing = missing,
            hint = CaptureHint.NOTIFICATION_MISSING,
            highlight = ScreenshotToolItem.NOTIFICATION,
        )

        else -> CaptureLaunchDecision(
            action = CaptureNextAction.START_CAPTURE,
            missing = missing,
            hint = CaptureHint.READY,
            highlight = null,
        )
    }
}