package com.cocwar.next.feature.imports

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.imports.IdentityMatchGate
import com.cocwar.next.domain.imports.ImportDraft
import com.cocwar.next.domain.imports.ImportDraftAttack
import com.cocwar.next.domain.imports.ImportDraftRow
import com.cocwar.next.domain.imports.ImportRowIdentityMatch
import com.cocwar.next.domain.imports.MemberSuggestion
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 导入页预览内容层的 Compose 渲染冒烟测试（Robolectric，JVM 真组合）。
 *
 * 只喂临时 [ImportUiState] 给无状态内容层，不依赖 ViewModel / 数据库：
 * 校验「看不清红条 / 行表 / 身份 chip / 联赛满场禁用保存 / 无障碍描述」确实渲染出来。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ImportContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `预览渲染看不清红条行表与身份 chip`() {
        renderPreview(previewState(leagueFull = false, unclearCount = 3))

        composeRule.onNodeWithText("需处理（1 行）").assertIsDisplayed()
        composeRule.onNodeWithText("#2 余味2").assertIsDisplayed()
        composeRule.onNodeWithText("新成员").assertIsDisplayed()
        composeRule.onAllNodesWithText("已有「余味」").assertCountEquals(0)
        composeRule.onNodeWithText("保存战报（共 2 行）").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").assertIsDisplayed()
    }

    @Test
    fun `联赛满 7 场时显示红条并禁用保存`() {
        renderPreview(previewState(leagueFull = true, unclearCount = 0))

        composeRule.onNodeWithText("本月联赛已满 7 场，不能再保存联赛").assertIsDisplayed()
        composeRule.onNodeWithText("保存战报（共 2 行）").assertIsNotEnabled()
    }

    private fun renderPreview(state: ImportUiState) {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                ImportContent(
                    state = state,
                    prompt = null,
                    snackbarHostState = SnackbarHostState(),
                    onNavigateBack = {},
                    onBackToInput = {},
                    onCsvTextChange = {},
                    onTypeSelected = {},
                    onParseClicked = {},
                    onPasteClipboard = {},
                    onChooseFile = {},
                    onSave = {},
                    onSelectSuggested = {},
                    onSelectExistingMember = { _, _ -> },
                    onCreateNewMember = { _, _ -> },
                    onFuzzyConfirmed = {},
                    onFuzzyCancelled = {},
                    onLoadPrompt = {},
                    onDismissPrompt = {},
                    onCopyPrompt = {},
                )
            }
        }
    }

    private fun previewState(leagueFull: Boolean, unclearCount: Int): ImportUiState.Preview {
        val draft = ImportDraft(
            type = WarType.WAR,
            createdAt = FIXED_NOW,
            rows = listOf(
                ImportDraftRow(
                    rank = 1,
                    rawName = "余味",
                    totalStars = 3,
                    attacks = listOf(
                        ImportDraftAttack(order = 1, destruction = 100, opponentRank = 1),
                        ImportDraftAttack(order = 2, destruction = 0, opponentRank = null),
                    ),
                ),
                ImportDraftRow(
                    rank = 2,
                    rawName = "余味",
                    totalStars = -1,
                    attacks = listOf(
                        ImportDraftAttack(order = 1, destruction = -1, opponentRank = null),
                        ImportDraftAttack(order = 2, destruction = 0, opponentRank = null),
                    ),
                ),
            ),
            unclearCellCount = unclearCount,
        )
        val exactMatch = ImportRowIdentityMatch(
            rowIndex = 0,
            rawName = "余味",
            gate = IdentityMatchGate.EXACT_UNIQUE,
            suggestions = listOf(MemberSuggestion(1L, "余味", 1.0, inRoster = true)),
            bestSuggestion = MemberSuggestion(1L, "余味", 1.0, inRoster = true),
            recommendedLinkStatus = LinkStatus.CONFIRMED,
            alternativeCandidateCount = 0,
        )
        val fuzzyMatch = ImportRowIdentityMatch(
            rowIndex = 1,
            rawName = "余味",
            gate = IdentityMatchGate.FUZZY_CONFIRM,
            suggestions = listOf(MemberSuggestion(1L, "余味", 0.55, inRoster = true)),
            bestSuggestion = MemberSuggestion(1L, "余味", 0.55, inRoster = true),
            recommendedLinkStatus = LinkStatus.PENDING,
            alternativeCandidateCount = 1,
        )
        return ImportUiState.Preview(
            type = WarType.WAR,
            csvText = "ignored",
            data = ImportPreviewData(
                draft = draft,
                rows = listOf(
                    ImportRowUi(
                        rank = 1,
                        rawName = "余味",
                        playerName = "余味",
                        totalStars = 3,
                        attacks = listOf(
                            ImportAttackRowUi(order = 1, destruction = 100, opponentRank = 1),
                            ImportAttackRowUi(order = 2, destruction = 0, opponentRank = null),
                        ),
                        match = exactMatch,
                        identity = RowIdentityChoice.UseExisting(1L, "余味", LinkStatus.CONFIRMED),
                    ),
                    ImportRowUi(
                        rank = 2,
                        rawName = "余味",
                        playerName = "余味2",
                        totalStars = -1,
                        attacks = listOf(
                            ImportAttackRowUi(order = 1, destruction = -1, opponentRank = null),
                            ImportAttackRowUi(order = 2, destruction = 0, opponentRank = null),
                        ),
                        match = fuzzyMatch,
                        identity = RowIdentityChoice.CreateNew("余味2"),
                    ),
                ),
                candidates = listOf(candidateProfile(1L, "余味")),
                warnings = listOf("排名列与行序不一致"),
                unclearCount = unclearCount,
                leagueFull = leagueFull,
                nextNameHint = null,
            ),
        )
    }
}
