package com.cocwar.next.feature.imports.cloud

import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.repository.RosterRepository
import kotlinx.coroutines.flow.first

/**
 * 云端识别前的配置预检：active profile + API Key + 提示词设置 + 名单规模。
 *
 * 两个云通道（战报 / 花名册）共用同一套预检——它们的分歧只在识别产物（CSV 形态），
 * 不在「能不能上传」的判断上。抽出来以后，隐私闸门只在一处可审。
 */
internal class CloudImportPrecheck(
    private val configRepository: CloudConfigRepository,
    private val rosterRepository: RosterRepository,
) {
    sealed interface Result {
        data class Ready(
            val profile: CloudProviderProfile,
            val promptSettings: CloudPromptSettings,
            val rosterNameCount: Int,
        ) : Result

        /** 预检不通过：直接给用户看对应错误，不发起任何网络请求。 */
        data class Rejected(val kind: CloudImportErrorKind) : Result
    }

    suspend fun run(): Result {
        val profile = resolveActiveProfile() ?: return Result.Rejected(CloudImportErrorKind.NO_PROFILE)
        if (!configRepository.hasApiKey(profile.id)) {
            return Result.Rejected(CloudImportErrorKind.NO_API_KEY)
        }
        val settings = configRepository.observePromptSettings().first()
        val rosterNameCount = if (settings.includeRoster) {
            rosterRepository.observeRoster().first().size.coerceAtMost(MAX_INJECTED_ROSTER_NAMES)
        } else {
            0
        }
        return Result.Ready(
            profile = profile,
            promptSettings = settings,
            rosterNameCount = rosterNameCount,
        )
    }

    private suspend fun resolveActiveProfile(): CloudProviderProfile? {
        val activeProfileId = configRepository.observeActiveProfileId().first() ?: return null
        return configRepository.getProfile(activeProfileId)
    }

    private companion object {
        /** 名单注入上限（PRD FR-9.3）：两个通道的隐私弹层只报会真正注入的名字数。 */
        const val MAX_INJECTED_ROSTER_NAMES = 60
    }
}
