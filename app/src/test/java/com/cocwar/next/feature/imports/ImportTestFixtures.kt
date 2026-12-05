package com.cocwar.next.feature.imports

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.cocwar.next.core.datastore.SettingsDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.EventSignature
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

/**
 * 导入页测试公共夹具：固定时钟、CSV fixtures、ViewModel 工厂与「解析到预览」快捷方法。
 *
 * 只放测试数据与接线，不放断言；解析器 / 匹配器 / 消歧都是 domain 的真实现。
 */
internal const val FIXED_NOW: Long = 1_800_000_000_000L

/** 含 3 处 `-1`：星数、第 1 刀摧毁率、第 1 刀对手序号。 */
internal const val UNCLEAR_CSV: String = "甲,1,-1,-1,50,-1,3"

/** 三行部落战，含表头与一个 -1 星数的成员。 */
internal val WAR_CSV: String = """
    成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号
    余味,1,5,100,80,1,2
    阿强,2,3,90,0,2,3
    小花,3,-1,0,0,-1,-1
""".trimIndent()

/** 只到第 4 列，同一份文本对部落战 / 联赛都合法，用来验证 FR-1.8 切类型重新解析槽位。 */
internal val DUAL_TYPE_CSV: String = """
    余味,1,3,90
    阿强,2,2,70
""".trimIndent()

/** 联赛行：只有一个进攻槽位（4 列即止，PRD 7.4）。 */
internal const val LEAGUE_CSV: String = "乙,1,2,50"

/**
 * App 内识别（ocr-kit）真实产出的联赛 CSV：7 列齐全，缺失的第 2 刀写 `-1`。
 *
 * 回归锁：旧解析器把「第 5 / 第 7 列非空」当成「填了第二刀」，整份拒绝，
 * 用户在真机上表现为「联赛战报导不进来」。
 */
internal val LEAGUE_OCR_CSV: String = """
    成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号
    乙,1,2,50,-1,7,-1
    丙,2,3,100,-1,9,-1
""".trimIndent()

/** 三档闸门 fixture：唯一命中 / 相似 ≥0.6 / 相似 0.5–0.6 / 无匹配。 */
internal val GATE_CSV: String = """
    Nova,1,3,80
    Orion,2,2,70
    Siriusx,3,1,60
    Capella,4,0,0
""".trimIndent()

internal val GATE_CANDIDATES: List<MemberCandidateProfile> = listOf(
    candidateProfile(1, "Nova"),
    candidateProfile(2, "Orionx"),
    candidateProfile(3, "Sirzzzx"),
    candidateProfile(4, "Unrelated", inRoster = false),
)

internal fun createImportViewModel(
    candidates: List<MemberCandidateProfile> = emptyList(),
    roster: List<RosterMember> = emptyList(),
    importRepository: FakeWarImportRepository = FakeWarImportRepository(),
    eventSignatures: List<EventSignature> = emptyList(),
): ImportViewModel {
    val viewModel = ImportViewModel(
        memberRepository = FakeMemberRepository(candidates),
        rosterRepository = FakeRosterRepository(roster),
        warEventRepository = FakeWarEventRepository(eventSignatures = eventSignatures),
        warImportRepository = importRepository,
        settingsDataStore = fakeSettingsDataStore(),
        traceRepository = FakeRecognitionTraceRepository(),
    )
    viewModel.clock = { FIXED_NOW }
    return viewModel
}

/** 输入文本 → 解析 → 推进调度器，直接落到预览态（仅用于已确定解析成功的用例）。 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.parseToPreview(
    viewModel: ImportViewModel,
    csv: String,
    type: WarType = WarType.WAR,
): ImportPreviewData {
    viewModel.onCsvTextChange(csv)
    if (viewModel.state.value.type != type) viewModel.onTypeSelected(type)
    viewModel.onParseClicked()
    advanceUntilIdle()
    return viewModel.previewData()
}

internal fun ImportViewModel.previewData(): ImportPreviewData =
    (state.value as ImportUiState.Preview).data

/**
 * 所有导入页 ViewModel 测试的基类：把 `Dispatchers.Main` 换成可控测试调度器，
 * 使 `viewModelScope.launch` 的协程只在 `advanceUntilIdle()` 时推进。
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class ImportViewModelTestBase {

    protected val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setUpImportMainDispatcher() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDownImportMainDispatcher() {
        Dispatchers.resetMain()
    }
}
/** 内存版偏好存储：导入 ViewModel 只需要「记住上次模式」这一条偏好。 */
internal fun fakeSettingsDataStore(): SettingsDataStore =
    SettingsDataStore(InMemoryPreferencesDataStore())

private class InMemoryPreferencesDataStore : DataStore<Preferences> {

    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        val next = transform(state.value)
        state.value = next
        return next
    }
}
