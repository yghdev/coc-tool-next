package com.cocwar.next.feature.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.Role
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.LocalCocWarSizes

/**
 * 身份编辑弹层（PRD FR-1.5 三种处理 / FR-1.10 可见与可纠正）。
 *
 * 三种选择：
 * 1. 使用建议「X」——采纳相似度最高的已有身份（手动确认 → confirmed）；
 * 2. 从在册名单选择——搜索 + 列表，含已离队成员；已被其他行选中的身份禁止选择；
 * 3. 作为新成员导入——可改名，非空校验且不允许与既有身份/本场其他新成员重名。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IdentityEditorSheet(
    row: ImportRowUi,
    candidates: List<MemberCandidateProfile>,
    takenMemberIds: Set<Long>,
    takenNewNames: Set<String>,
    onDismiss: () -> Unit,
    onSelectSuggested: (Int) -> Unit,
    onSelectExistingMember: (Int, Long) -> Unit,
    onCreateNewMember: (Int, String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var mode by rememberSaveable { mutableIntStateOf(MODE_MENU) }
    val suggestion = row.match.bestSuggestion
    val existingNames = remember(candidates) { candidates.map { it.canonicalName.trim() }.toSet() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = LocalSpacing.current.x5, end = LocalSpacing.current.x5, bottom = LocalSpacing.current.x6),
            verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x3),
        ) {
            Text(
                text = stringResource(R.string.imports_identity_sheet_title, row.rawName),
                style = MaterialTheme.typography.titleMedium,
            )
            if (mode == MODE_MENU) {
                IdentityMenu(
                    suggestionName = suggestion?.canonicalName,
                    onUseSuggestion = {
                        onSelectSuggested(row.rank)
                        onDismiss()
                    },
                    onSearchRoster = { mode = MODE_ROSTER },
                    onCreateNew = { mode = MODE_NEW_NAME },
                )
            }
            if (mode == MODE_ROSTER) {
                RosterPicker(
                    candidates = candidates,
                    takenMemberIds = takenMemberIds,
                    onSelect = { memberId ->
                        onSelectExistingMember(row.rank, memberId)
                        onDismiss()
                    },
                )
            }
            if (mode == MODE_NEW_NAME) {
                NewMemberEditor(
                    initialName = currentNewName(row),
                    forbiddenNames = existingNames + takenNewNames,
                    onConfirm = { name ->
                        onCreateNewMember(row.rank, name)
                        onDismiss()
                    },
                )
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.imports_identity_cancel))
            }
        }
    }
}

@Composable
private fun IdentityMenu(
    suggestionName: String?,
    onUseSuggestion: () -> Unit,
    onSearchRoster: () -> Unit,
    onCreateNew: () -> Unit,
) {
    if (suggestionName != null) {
        FilledTonalButton(
            onClick = onUseSuggestion,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.imports_identity_use_suggestion, suggestionName))
        }
    }
    OutlinedButton(
        onClick = onSearchRoster,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
    ) {
        Text(text = stringResource(R.string.imports_identity_search))
    }
    OutlinedButton(
        onClick = onCreateNew,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
    ) {
        Text(text = stringResource(R.string.imports_identity_create_new))
    }
}

@Composable
private fun RosterPicker(
    candidates: List<MemberCandidateProfile>,
    takenMemberIds: Set<Long>,
    onSelect: (Long) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val filtered = remember(query, candidates) {
        val keyword = query.trim()
        candidates
            .filter { keyword.isEmpty() || it.canonicalName.contains(keyword, ignoreCase = true) }
            .take(MAX_CANDIDATES)
    }
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(text = stringResource(R.string.imports_identity_search_hint)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.imports_identity_search),
            )
        },
    )
    if (candidates.isEmpty()) {
        Text(
            text = stringResource(R.string.imports_identity_empty_candidates),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    if (filtered.isEmpty()) {
        Text(
            text = stringResource(R.string.imports_identity_no_search_result),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    LazyColumn(modifier = Modifier.heightIn(max = LocalCocWarSizes.current.rowTwoLine * PICKER_MAX_ROWS.toFloat())) {
        itemsIndexed(items = filtered, key = { _, candidate -> candidate.memberId }) { index, candidate ->
            CandidateRow(
                candidate = candidate,
                takenByOtherRow = candidate.memberId in takenMemberIds,
                onSelect = { onSelect(candidate.memberId) },
            )
            if (index != filtered.lastIndex) {
                SectionDivider()
            }
        }
    }
}

/**
 * 候选行：无卡行 + 1px 分隔线（UISpec 4.1.1）。
 *
 * 三段信息：名字（主）/ 职位或「已离队」（次）/ 被其他行占用时的状态标签。
 * 被占用时整行禁用，只降文字档位，不用整行底色表达不可用。
 */
@Composable
private fun CandidateRow(
    candidate: MemberCandidateProfile,
    takenByOtherRow: Boolean,
    onSelect: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.rowSingleLine)
            .clickable(enabled = !takenByOtherRow, onClick = onSelect)
            .padding(vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = candidate.canonicalName,
                style = MaterialTheme.typography.bodyLarge,
                color = if (takenByOtherRow) colors.textTertiary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val detail = candidateDetail(candidate)
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        if (takenByOtherRow) {
            StatusChip(
                label = stringResource(R.string.imports_identity_used_by_other),
                tone = StatusTone.Neutral,
            )
        }
    }
}

@Composable
private fun candidateDetail(candidate: MemberCandidateProfile): String? {
    val parts = mutableListOf<String>()
    if (candidate.inRoster) {
        roleLabel(candidate.role)?.let { parts += it }
    } else {
        parts += stringResource(R.string.imports_identity_left_roster)
    }
    return parts.joinToString(separator = " · ").ifEmpty { null }
}

@Composable
private fun roleLabel(role: Role?): String? = when (role) {
    Role.LEADER -> stringResource(R.string.imports_role_leader)
    Role.CO_LEADER -> stringResource(R.string.imports_role_co_leader)
    Role.ELDER -> stringResource(R.string.imports_role_elder)
    Role.MEMBER -> stringResource(R.string.imports_role_member)
    null -> null
}

@Composable
private fun NewMemberEditor(
    initialName: String,
    forbiddenNames: Set<String>,
    onConfirm: (String) -> Unit,
) {
    var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
    var touched by rememberSaveable { mutableStateOf(false) }
    val trimmed = name.trim()
    val error = when {
        trimmed.isEmpty() -> stringResource(R.string.imports_identity_new_name_empty)
        trimmed in forbiddenNames -> stringResource(R.string.imports_identity_new_name_duplicate)
        else -> null
    }
    OutlinedTextField(
        value = name,
        onValueChange = {
            name = it
            touched = true
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(text = stringResource(R.string.imports_identity_new_name_hint)) },
        isError = touched && error != null,
        supportingText = {
            if (touched && error != null) {
                Text(text = error)
            }
        },
    )
    FilledTonalButton(
        onClick = {
            touched = true
            if (error == null) onConfirm(trimmed)
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
    ) {
        Text(text = stringResource(R.string.imports_identity_confirm))
    }
}

private fun currentNewName(row: ImportRowUi): String = when (val identity = row.identity) {
    is RowIdentityChoice.CreateNew -> identity.canonicalName
    is RowIdentityChoice.UseExisting -> identity.memberName
}

private const val MODE_MENU = 0
private const val MODE_ROSTER = 1
private const val MODE_NEW_NAME = 2
private const val MAX_CANDIDATES = 50

/** 候选列表最多显示几行（超出内部滚动，不把弹层顶到全屏）。 */
private const val PICKER_MAX_ROWS = 5
