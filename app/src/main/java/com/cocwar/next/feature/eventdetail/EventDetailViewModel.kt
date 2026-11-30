package com.cocwar.next.feature.eventdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.export.CsvExportFormatter
import com.cocwar.next.domain.export.CsvExportRepository
import com.cocwar.next.domain.di.DefaultDispatcher
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberAlreadyInEventException
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.repository.WarMemberNameConflictException
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.stats.OpponentRelation
import com.cocwar.next.domain.rule.stats.SingleEventStatsCalculator
import com.cocwar.next.domain.rule.stats.emptyAttackMembers
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 战报详情 ViewModel（FR-3.1 ~ FR-3.5、FR-1.10 单条纠正）。
 *
 * 数据流严格按 PRD 9.3：`Room Flow → Repository（domain 接口）→ ViewModel → UI`；
 * 统计、职位覆盖、空刀名单全部来自 domain 纯函数，Composable 不做业务计算。
 *
 * `eventId` 通过 [load] 注入（页面用路由参数调用），避免在 ViewModel 里耦合导航类型。
 */
@HiltViewModel
class EventDetailViewModel @Inject constructor(
    private val warEventRepository: WarEventRepository,
    memberRepository: MemberRepository,
    rosterRepository: RosterRepository,
    private val csvExportRepository: CsvExportRepository,
    private val traceRepository: RecognitionTraceRepository,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val eventId = MutableStateFlow<String?>(null)

    private val uiEvents = Channel<EventDetailUiEvent>(Channel.BUFFERED)

    /** 一次性事件：错误提示、身份纠正成功（带撤销快照）。 */
    val events: Flow<EventDetailUiEvent> = uiEvents.receiveAsFlow()

    /** 单场 CSV 导出结果（FR-3.6）；界面负责写剪贴板，ViewModel 不碰 Android。 */
    private val csvExportsFlow = MutableSharedFlow<String>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val csvExports: SharedFlow<String> = csvExportsFlow.asSharedFlow()

    private var exportJob: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<EventDetailUiState> = eventId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(EventDetailUiState.Loading)
            } else {
                combine(
                    warEventRepository.observeEventDetail(id),
                    rosterRepository.observeRoster(),
                    memberRepository.observeMembers(),
                    // PRD FR-7.7：有溯源图才显示「查看上传行」；查不到就是 null，界面自动隐藏。
                    traceRepository.observeTraceBatchId(id),
                ) { detail, roster, members, traceBatchId ->
                    buildState(detail, roster, members, traceBatchId)
                }
            }
        }
        // 读取失败要落到明确的错误态，否则 stateIn 上游终止、页面卡在加载中。
        .catch { throwable ->
            emit(EventDetailUiState.Failed(throwable.message ?: "读取战报详情失败"))
        }
        // 状态合并与三态换算搬离主线程，首帧组合不再与重计算抢 Main。
        .flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = EventDetailUiState.Loading,
        )

    /** 删除整场战报（PRD FR-2.3）：先记录 id，再在事务里删库，完成后发一次性事件让界面返回。 */
    fun deleteEvent() {
        val id = eventId.value ?: return
        viewModelScope.launch {
            val deleted = runCatching { warEventRepository.deleteEvent(id) }.isSuccess
            uiEvents.trySend(
                if (deleted) EventDetailUiEvent.EventDeleted else EventDetailUiEvent.EventDeleteFailed,
            )
        }
    }

    /** 绑定要展示的战报；重复调用同一 id 不会重订阅（StateFlow 去重）。 */
    fun load(id: String) {
        eventId.value = id
    }

    // ------------------------------------------------------------------
    // 头部操作（FR-3.1）
    // ------------------------------------------------------------------

    fun renameEvent(newName: String) {
        val content = state.value as? EventDetailUiState.Content ?: return
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            emitError(EventDetailError.BlankEventName)
            return
        }
        launchOperation { warEventRepository.renameEvent(content.event.id, trimmed) }
    }

    /** 改业务日期：保留原时刻，只替换东八区自然日（PRD 6.10）。 */
    fun updateEventDate(newDate: LocalDate) {
        val content = state.value as? EventDetailUiState.Content ?: return
        val oldDateTime = Instant.ofEpochMilli(content.event.createdAt).atOffset(MonthWindow.OFFSET)
        val newMillis = EventDetailFormat.epochMillisAt(newDate, oldDateTime.toLocalTime())
        if (newMillis <= 0L) {
            emitError(EventDetailError.InvalidDate)
            return
        }
        launchOperation { warEventRepository.updateEventDate(content.event.id, newMillis) }
    }

    // ------------------------------------------------------------------
    // 成员 / 进攻编辑（FR-3.3 / FR-3.4）
    // ------------------------------------------------------------------

    /** 本场改名；同场重名由 Repository 拒绝（不自动编号、不合并）。 */
    fun renameWarMember(warMemberId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            emitError(EventDetailError.BlankMemberName)
            return
        }
        viewModelScope.launch {
            try {
                warEventRepository.renameWarMember(warMemberId, trimmed)
            } catch (e: WarMemberNameConflictException) {
                emitError(EventDetailError.MemberNameConflict(e.conflictName))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitError(EventDetailError.OperationFailed(e.message))
            }
        }
    }

    /** 编辑进攻：只改伤害率与对手序号，**不反推星数**（PRD FR-3.4）。 */
    fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) {
        if (!attackId.isPersistedId()) {
            emitError(EventDetailError.AttackNotPersisted)
            return
        }
        if (destruction !in 0..100) {
            emitError(EventDetailError.InvalidDestruction)
            return
        }
        if (opponentRank != null && opponentRank !in 1..50) {
            emitError(EventDetailError.InvalidOpponentRank)
            return
        }
        launchOperation { warEventRepository.updateAttack(attackId, destruction, opponentRank) }
    }

    // ------------------------------------------------------------------
    // 单场 CSV 导出（FR-3.6）
    // ------------------------------------------------------------------

    /**
     * 生成本场单事件 CSV 并通过 [csvExports] 交给界面复制到剪贴板。
     *
     * - 未加载战报 / 战报不存在 / 读取失败分别发可展示的错误事件；
     * - 导出中再次点击不会重复读取（防重入）；协程取消时安全退出；
     * - 错误事件不携带 CSV 内容或原始异常文本，避免泄露数据。
     */
    fun exportCsv() {
        if (exportJob?.isActive == true) return
        val currentId = eventId.value
        if (currentId == null) {
            emitError(EventDetailError.ExportNotLoaded)
            return
        }
        exportJob = viewModelScope.launch {
            try {
                val exportEvent = csvExportRepository.loadEvent(currentId)
                if (exportEvent == null) {
                    emitError(EventDetailError.ExportEventNotFound)
                    return@launch
                }
                csvExportsFlow.emit(CsvExportFormatter.formatSingle(exportEvent))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitError(EventDetailError.ExportFailed)
            } finally {
                exportJob = null
            }
        }
    }

    // ------------------------------------------------------------------
    // 身份纠正与撤销（FR-1.10）
    // ------------------------------------------------------------------

    /** 把某条参战记录关联到另一个成员身份；成功后发事件供界面展示「撤销」。 */
    fun correctIdentity(warMemberId: Long, targetMemberId: Long) {
        val content = state.value as? EventDetailUiState.Content ?: return
        val row = content.rows.firstOrNull { it.warMember.id == warMemberId } ?: return
        if (row.warMember.memberId == targetMemberId) return
        val targetName = content.allMembers.firstOrNull { it.id == targetMemberId }?.canonicalName ?: return
        val snapshot = IdentitySnapshot(
            warMemberId = warMemberId,
            memberId = row.warMember.memberId,
            linkStatus = row.warMember.linkStatus,
        )
        viewModelScope.launch {
            try {
                warEventRepository.updateWarMemberIdentity(
                    warMemberId = warMemberId,
                    targetMemberId = targetMemberId,
                    linkStatus = LinkStatus.CONFIRMED,
                )
                uiEvents.send(EventDetailUiEvent.IdentityCorrected(targetName, snapshot))
            } catch (e: MemberAlreadyInEventException) {
                emitError(EventDetailError.MemberAlreadyInEvent(targetName))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitError(EventDetailError.OperationFailed(e.message))
            }
        }
    }

    /** 撤销身份纠正：还原原 memberId 与 linkStatus（含原 pending 状态）。 */
    fun undoIdentityCorrection(snapshot: IdentitySnapshot) {
        viewModelScope.launch {
            try {
                warEventRepository.updateWarMemberIdentity(
                    warMemberId = snapshot.warMemberId,
                    targetMemberId = snapshot.memberId,
                    linkStatus = snapshot.linkStatus,
                )
                uiEvents.send(EventDetailUiEvent.IdentityUndone)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitError(EventDetailError.OperationFailed(e.message))
            }
        }
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private fun launchOperation(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitError(EventDetailError.OperationFailed(e.message))
            }
        }
    }

    private fun emitError(error: EventDetailError) {
        uiEvents.trySend(EventDetailUiEvent.Error(error))
    }

    private fun buildState(
        detail: WarEventDetail?,
        roster: List<RosterMember>,
        members: List<Member>,
        traceBatchId: String? = null,
    ): EventDetailUiState {
        if (detail == null) return EventDetailUiState.NotFound

        val rosterRoles = roster.associate { it.member.id to it.entry.role }
        val sortedMembers = detail.members.sortedBy { it.warMember.rank }
        val rows = sortedMembers.map { memberWithAttacks ->
            val warMember = memberWithAttacks.warMember
            EventMemberRow(
                warMember = warMember,
                displayRole = rosterRoles[warMember.memberId] ?: warMember.roleSnapshot,
                attacks = buildAttackSlots(detail.event.type, memberWithAttacks),
            )
        }

        return EventDetailUiState.Content(
            event = detail.event,
            stats = SingleEventStatsCalculator.calculate(detail.event.type, sortedMembers),
            rows = rows,
            emptyAttackers = emptyAttackMembers(detail.event.type, sortedMembers).map { memberWithAttacks ->
                EmptyAttacker(
                    rank = memberWithAttacks.warMember.rank,
                    memberName = memberWithAttacks.warMember.playerName,
                )
            },
            pendingCount = sortedMembers.count { it.warMember.linkStatus == LinkStatus.PENDING },
            allMembers = members.sortedBy { it.canonicalName },
            traceBatchId = traceBatchId,
        )
    }

    /** 按类型补全槽位（部落战 2 个、联赛 1 个），空刀槽位保留为「有进攻行但 destruction = 0」。 */
    private fun buildAttackSlots(
        type: WarType,
        memberWithAttacks: WarMemberWithAttacks,
    ): List<EventAttackSlot> = (1..type.attackSlots).map { order ->
        val attack = memberWithAttacks.attacks.firstOrNull { it.order == order }
        EventAttackSlot(
            order = order,
            attack = attack,
            relation = attack
                ?.takeIf { it.destruction > 0 }
                ?.let { OpponentRelation.of(memberWithAttacks.warMember.rank, it.opponentRank) },
        )
    }

    /** attack id 是数据库自增主键（> 0）；0 表示尚未落库，不能编辑。 */
    private fun Long.isPersistedId(): Boolean = this > 0L

    private companion object {
        /** 短暂退后台/旋转时保持订阅，避免详情闪回 Loading。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
