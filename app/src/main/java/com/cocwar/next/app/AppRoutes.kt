package com.cocwar.next.app

import kotlinx.serialization.Serializable

/**
 * 类型安全路由（PRD 9.1：Navigation Compose + 类型安全路由，2.8+）。
 *
 * 路由是 `@Serializable` 类型而不是字符串：路由拼错、参数漏传在编译期就报错。
 * 从 `WarToolApp.kt` 拆出：导航图本身只负责装配，路由表单独成文件便于查阅与复用。
 */

@Serializable
data object EventListRoute

/**
 * 导入页（PRD FR-1 / FR-11.7）。
 *
 * [batchId] 非空 = 从截屏完成通知进来：直达本页并预选该批次。
 * 默认 null 时与原无参路由等价（底栏 / 战报页 / 统计页入口）。
 */
@Serializable
data class ImportRoute(val batchId: String? = null)

@Serializable
data class EventDetailRoute(val eventId: String)

/** 统计三视图（总览 / 成员数据 / 预警）。 */
@Serializable
data object StatsRoute

/** 联赛赛季视图（某年某月 1~7 场）。 */
@Serializable
data class SeasonRoute(val year: Int, val month: Int)

/** 花名册（FR-6.1–6.5 / 6.8 / 6.9）。 */
@Serializable
data object RosterRoute

/** 成员详情（FR-6.5 / UI-DESIGN-SPEC §7.5）：从花名册行进入的二级页。 */
@Serializable
data class MemberDetailRoute(val memberId: Long)

/** 成员身份管理（FR-6.6 / 6.7 / 6.10）。 */
@Serializable
data object IdentityRoute

@Serializable
data object SettingsRoute

/** 设置 → 数据管理（备份导出/导入）。 */
@Serializable
data object DataManagementRoute

/** 设置 → 数据与安全 → 数据概览（库内计数，v3.3 由首页迁入）。 */
@Serializable
data object DataOverviewRoute

/** 设置 → 使用说明（PRD FR-12 唯一入口）。 */
@Serializable
data object GuideRoute

/**
 * 设置 → 截图工具（悬浮球 / 无障碍截屏 / 图库入口）。
 *
 * [highlight] 非空 = 从战报页「去截屏」（PRD FR-11.6）带缺项进来，
 * 工具页据此滚动 + 高亮那一项；null = 从设置页正常进入。
 * 用枚举名而不是枚举类型传参：类型安全路由的参数以基础类型最稳。
 */
@Serializable
data class ScreenshotToolsRoute(val highlight: String? = null)

/** 设置 → 截图工具 → 截图图库（PRD FR-11.5）。 */
@Serializable
data object ScreenshotGalleryRoute

/**
 * 上传行溯源图查看（PRD FR-7.7，v3.8）。
 *
 * 三种进入方式共用一个页面：按批次（识别刚完成）、按战报（事后回查）、按 traceId。
 * 三者都可空，ViewModel 按 traceId → batchId → eventId 的顺序取第一个非空的查。
 */
@Serializable
data class TraceViewerRoute(
    val batchId: String? = null,
    val eventId: String? = null,
    val traceId: String? = null,
)

/** 设置 → 在线识别 Key（v3.5 FR-7：云端识别的两家引擎 Key 配置）。 */
@Serializable
data object OcrKeysRoute
