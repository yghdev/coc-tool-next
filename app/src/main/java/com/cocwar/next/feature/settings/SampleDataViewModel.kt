package com.cocwar.next.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 调试入口的 ViewModel：只在 debug 构建的设置页出现。 */
@HiltViewModel
class SampleDataViewModel @Inject constructor(
    private val warEventRepository: WarEventRepository,
    private val memberRepository: MemberRepository,
    private val rosterRepository: RosterRepository,
) : ViewModel() {

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private var running = false

    fun seed() {
        if (running) return
        running = true
        viewModelScope.launch {
            runCatching {
                SampleDataSeeder.seed(
                    warEventRepository = warEventRepository,
                    memberRepository = memberRepository,
                    rosterRepository = rosterRepository,
                    nowMillis = System.currentTimeMillis(),
                )
            }.onSuccess { count ->
                _message.value = "已生成 $count 场示例战报"
            }.onFailure { throwable ->
                _message.value = "生成失败：${throwable.message ?: "未知错误"}"
            }
            running = false
        }
    }
}
