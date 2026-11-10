package com.cocwar.next.feature.cloudsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 提示词设置区（M4），一张分组卡：
 * - 战报/花名册两段提示词都可编辑，占位符说明常驻在字段上方；
 * - includeRoster / appendOutputContract / autoCrop 三个开关走标准行规格（分隔线分组）；
 * - 「恢复默认」只填充编辑框，仍需点「保存提示词」才持久化。
 */
@Composable
internal fun CloudPromptSection(
    editor: PromptEditor,
    saving: Boolean,
    actions: CloudSettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current

    SectionCard(
        modifier = modifier,
        title = stringResource(R.string.cloud_section_prompts),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x4)) {
            Text(
                text = stringResource(R.string.cloud_prompt_placeholders_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
            CloudFormField(
                value = editor.warPrompt,
                onValueChange = actions.onWarPromptChange,
                label = stringResource(R.string.cloud_prompt_war_label),
                singleLine = false,
                minLines = 5,
                maxLines = 10,
            )
            CloudFormField(
                value = editor.rosterPrompt,
                onValueChange = actions.onRosterPromptChange,
                label = stringResource(R.string.cloud_prompt_roster_label),
                singleLine = false,
                minLines = 4,
                maxLines = 8,
            )
        }
        SectionDivider(modifier = Modifier.padding(vertical = spacing.x3))
        Column {
            CloudSwitchRow(
                label = stringResource(R.string.cloud_prompt_include_roster),
                checked = editor.includeRoster,
                onCheckedChange = actions.onIncludeRosterChange,
            )
            SectionDivider()
            CloudSwitchRow(
                label = stringResource(R.string.cloud_prompt_append_contract),
                checked = editor.appendOutputContract,
                onCheckedChange = actions.onAppendOutputContractChange,
            )
            SectionDivider()
            CloudSwitchRow(
                label = stringResource(R.string.cloud_prompt_auto_crop),
                checked = editor.autoCrop,
                onCheckedChange = actions.onAutoCropChange,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = spacing.x4),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            SecondaryButton(
                text = stringResource(R.string.cloud_action_restore_defaults),
                onClick = actions.onRestoreDefaultPrompts,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = stringResource(R.string.cloud_action_save_prompts),
                onClick = actions.onSavePrompts,
                loading = saving,
                enabled = !saving,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
