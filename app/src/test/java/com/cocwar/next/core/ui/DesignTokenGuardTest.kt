package com.cocwar.next.core.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 全局 Design Token 守卫（UI-DESIGN-SPEC 2 / 3 / 4 / 6.3 / 8）。
 *
 * 目的：把「页面与组件不得绕过 Token」从文档约定变成**可执行的回归锁**。
 * 之前 feature 层出现过 13 处 `RoundedCornerShape(12.dp)`、64 处裸 dp 间距、
 * 6 个页面自绘 TopAppBar，靠人工 review 反复漏检；本测试在每次 `testDebugUnitTest`
 * 时扫描源码，任何回潮都会让构建变红。
 *
 * 只做**文本级**约束（不编译、不依赖 lint）：
 * - 先剥离 KDoc / 行注释 / 块注释，避免注释里举例的写法误报；
 * - 只扫描 `feature/` 下的业务代码，`core/ui/theme` 是 Token 的唯一合法定义处；
 * - 不禁止 `dp` 本身：无 Token 对应的尺寸（如 6.dp 间距、36.dp 列宽）允许保留。
 */
class DesignTokenGuardTest {

    private val featureRoot = File("src/main/java/com/cocwar/next/feature")

    @Test
    fun `feature 层不得硬编码圆角`() {
        val violations = scan(ROUNDED_CORNER_SHAPE)
        assertTrue(
            "圆角必须用 LocalCocWarShapes（UI-DESIGN-SPEC 4.3）：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature 层不得硬编码字号`() {
        val violations = scan(FONT_SIZE)
        assertTrue(
            "字号必须用 MaterialTheme.typography / CocWarNumericStyles（spec 3.2）：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature 层不得硬编码颜色`() {
        val violations = scan(HARDCODED_COLOR)
        assertTrue(
            "颜色必须用 MaterialTheme.colorScheme / LocalCocWarColors（spec 2.2）：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature 层不得自绘 TopAppBar`() {
        val violations = scan(RAW_TOP_BAR)
        assertTrue(
            "页面标题栏必须复用 AppTopBar（spec 6.3 / 8）：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature 层不得硬编码中文界面文案`() {
        // 只抓 Text("中文…") 这一类直接写在组合函数里的字面量；注解/日志/协议串不受影响。
        val violations = scan(HARDCODED_CHINESE_TEXT)
        assertTrue(
            "界面文案必须走 stringResource（spec 附录 A 用词统一）：\n${violations.joinToString("\n")}",
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature 层不得使用命名色常量`() {
        // Color.White / Color.Black 这类命名色绕过 ColorScheme：浅色下正常，深色下就瞎了。
        val violations = scan(NAMED_COLOR)
        assertTrue(
            "颜色必须用 MaterialTheme.colorScheme / LocalCocWarColors（spec 2.2）：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature 层不得硬编码动画时长`() {
        val violations = scan(HARDCODED_TWEEN_DURATION)
        assertTrue(
            "动效时长/缓动必须用 LocalCocWarMotion（UI-DESIGN-SPEC v2.6 10.6）：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun `feature 层不得硬编码 sp 字号`() {
        // 只写 .sp 而不写 fontSize 也能绕过上一条规则（例如 lineHeight = 22.sp）。
        val violations = scan(HARDCODED_SP)
        assertTrue(
            "字号/行高必须用 MaterialTheme.typography（spec 3.2）：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun `含输入框的弹层必须禁用点遮罩关闭`() {
        // spec 坑点九：输入型浮层点遮罩就关，会把用户刚敲进去的内容静默丢掉。
        // 只要文件里同时出现 AlertDialog 与 OutlinedTextField，就必须显式关闭遮罩关闭。
        val violations = featureRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .mapNotNull { file ->
                val source = stripComments(file.readText())
                val hasDialog = source.contains("AlertDialog(")
                val hasField = source.contains("OutlinedTextField(")
                if (hasDialog && hasField && !source.contains("dismissOnClickOutside = false")) {
                    file.relativeTo(featureRoot).path
                } else {
                    null
                }
            }
            .sorted()
            .toList()
        assertTrue(
            "含输入框的弹层必须 properties = DialogProperties(dismissOnClickOutside = false)：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun `含输入框的弹层必须避让软键盘`() {
        // Dialog 与 ModalBottomSheet 都是独立窗口，页面级 IME 避让传不进来，必须自己 imePadding。
        val violations = featureRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .mapNotNull { file ->
                val source = stripComments(file.readText())
                val hasField = source.contains("OutlinedTextField(")
                val hasDialogWindow = source.contains("AlertDialog(") || source.contains("ModalBottomSheet(")
                if (hasField && hasDialogWindow && !source.contains("imePadding()")) {
                    file.relativeTo(featureRoot).path
                } else {
                    null
                }
            }
            .sorted()
            .toList()
        assertTrue(
            "含输入框的 Dialog / ModalBottomSheet 必须 Modifier.imePadding()（spec 坑点五）：\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    /** 返回 `相对路径:行号: 命中行`，便于直接定位。 */
    private fun scan(pattern: Regex): List<String> {
        if (!featureRoot.isDirectory) return emptyList()
        return featureRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { file ->
                stripComments(file.readText())
                    .lineSequence()
                    .mapIndexedNotNull { index, line ->
                        if (pattern.containsMatchIn(line)) {
                            "${file.relativeTo(featureRoot).path}:${index + 1}: ${line.trim()}"
                        } else {
                            null
                        }
                    }
            }
            .sorted()
            .toList()
    }

    /** 去掉块注释与行注释，保留换行以便行号仍然准确。 */
    private fun stripComments(source: String): String {
        val withoutBlock = BLOCK_COMMENT.replace(source) { match ->
            "\n".repeat(match.value.count { it == '\n' })
        }
        return withoutBlock.lineSequence()
            .joinToString("\n") { line ->
                val index = line.indexOf("//")
                if (index >= 0) line.substring(0, index) else line
            }
    }

    private companion object {
        /** `RoundedCornerShape(12.dp)` / `RoundedCornerShape(percent = 50)` 只抓数值 dp 写法。 */
        val ROUNDED_CORNER_SHAPE = Regex("""RoundedCornerShape\(\s*\d+(\.\d+)?\.dp""")

        /** `fontSize = 14.sp` 等直接指定字号。 */
        val FONT_SIZE = Regex("""\bfontSize\s*=""")

        /** `Color(0xFF...)` 直接写色值。 */
        val HARDCODED_COLOR = Regex("""Color\(0x[0-9A-Fa-f]{6,8}\)""")

        /** 裸 `TopAppBar(`（`AppTopBar` 是允许的公共组件）。 */
        val RAW_TOP_BAR = Regex("""(?<![A-Za-z])TopAppBar\s*\(""")

        /** `Color.White` / `Color.Black` 等命名色（`Color.Transparent` 是合法遮罩用法，不抓）。 */
        val NAMED_COLOR = Regex(
            """\bColor\.(White|Black|Red|Green|Blue|Gray|LightGray|DarkGray|Yellow|Cyan|Magenta)\b""",
        )

        /** 裸 `tween(300)` / `tween(durationMillis = 300)`：动效时长必须走 Motion Token。 */
        val HARDCODED_TWEEN_DURATION = Regex("""\btween\(\s*(durationMillis\s*=\s*)?\d+""")

        /** 裸 `.sp` 数值：绕过 fontSize 的间接写法。 */
        val HARDCODED_SP = Regex("""\b\d+(\.\d+)?\.sp\b""")

        /** `Text("中文…")`：中文字符直接写在组合函数里。 */
        val HARDCODED_CHINESE_TEXT = Regex("""Text\(\s*"[^"]*[\u4e00-\u9fa5]""")

        val BLOCK_COMMENT = Regex("""/\*[\s\S]*?\*/""")
    }
}
