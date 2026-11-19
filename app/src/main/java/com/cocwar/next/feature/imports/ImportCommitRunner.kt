package com.cocwar.next.feature.imports

import com.cocwar.next.domain.repository.DuplicateSourceBatchException
import com.cocwar.next.domain.repository.ImportCommitException
import com.cocwar.next.domain.repository.LeagueMonthFullException
import com.cocwar.next.domain.repository.MemberNameConflictException
import com.cocwar.next.domain.repository.WarEventValidationException
import com.cocwar.next.domain.repository.WarImportRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 保存执行器（PRD FR-1.6）：把预览数据折叠成请求、调用事务、把异常翻译成 [ImportFailure]。
 *
 * 抽成独立类有两个原因：
 * 1. ViewModel 只管状态机，异常映射集中在一处（LeagueMonthFull / Validation / MemberNameConflict / Commit）；
 * 2. 「保存中」状态在进入协程**之前**就发布，重复点击天然被 ViewModel 的状态机挡住。
 */
internal class ImportCommitRunner(
    private val warImportRepository: WarImportRepository,
    private val scope: CoroutineScope,
    private val publish: (ImportUiState) -> Unit,
    private val onImported: (eventId: String) -> Unit,
) {

    /** 请求构建失败（理论上只可能是预览层校验漏网）时也不会进入保存中状态。 */
    fun run(
        preview: ImportUiState.Preview,
        data: ImportPreviewData,
        sourceBatchId: String? = null,
    ) {
        val request = try {
            ImportRequestBuilder.build(data, preview.type, sourceBatchId)
        } catch (e: IllegalArgumentException) {
            publish(
                preview.copy(
                    data = data.copy(saveFailure = ImportFailure.Validation(listOfNotNull(e.message))),
                ),
            )
            return
        }
        publish(ImportUiState.Saving(preview.type, preview.csvText, data))
        scope.launch {
            try {
                val result = warImportRepository.commitImport(request)
                onImported(result.eventId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: LeagueMonthFullException) {
                publish(preview.copy(data = failureData(data, ImportFailure.LeagueMonthFull(e.year, e.month))))
            } catch (e: WarEventValidationException) {
                val messages = e.violations.filter { it.isError }.map { it.message }
                    .ifEmpty { e.violations.map { it.message } }
                publish(preview.copy(data = failureData(data, ImportFailure.Validation(messages))))
            } catch (e: MemberNameConflictException) {
                publish(preview.copy(data = failureData(data, ImportFailure.MemberNameConflict(e.canonicalName))))
            } catch (e: DuplicateSourceBatchException) {
                publish(
                    preview.copy(
                        data = failureData(data, ImportFailure.DuplicateBatch(e.eventName, e.ordinal)),
                    ),
                )
            } catch (e: ImportCommitException) {
                publish(preview.copy(data = failureData(data, ImportFailure.Commit(e.message))))
            } catch (e: Exception) {
                publish(preview.copy(data = failureData(data, ImportFailure.Commit(e.message))))
            }
        }
    }

    private fun failureData(data: ImportPreviewData, failure: ImportFailure): ImportPreviewData = when (failure) {
        is ImportFailure.LeagueMonthFull -> data.copy(
            leagueFull = true,
            nextNameHint = null,
            saveFailure = failure,
        )

        else -> data.copy(saveFailure = failure)
    }
}
