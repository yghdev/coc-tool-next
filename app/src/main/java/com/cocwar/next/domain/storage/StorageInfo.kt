package com.cocwar.next.domain.storage

/**
 * 本地存储占用（PRD FR-8.7 存储信息）。
 *
 * 只统计**本机占用**，不含网盘/外部备份：
 * - [databaseBytes]：Room 数据库（含 `-wal` / `-shm`）；
 * - [backupBytes]：应用私有备份目录（手动导出留档 + 自动备份）；
 * - [screenshotBytes]：截图图库占用；未启用图库时为 0。
 *
 * 界面必须同时说明「截图原图**不在**备份 ZIP 内」（PRD 7.8），
 * 否则用户会误以为备份能恢复原图。
 */
data class StorageInfo(
    val databaseBytes: Long = 0L,
    val backupBytes: Long = 0L,
    val screenshotBytes: Long = 0L,
    /** 上传行溯源图占用（PRD FR-7.7）；没识别过就是 0。 */
    val traceBytes: Long = 0L,
) {
    init {
        require(
            databaseBytes >= 0 && backupBytes >= 0 && screenshotBytes >= 0 && traceBytes >= 0,
        ) {
            "存储占用不能为负：$this"
        }
    }

    /** 合计占用（用于一行概括展示）。 */
    val totalBytes: Long get() = databaseBytes + backupBytes + screenshotBytes + traceBytes
}

/** 存储信息的读取契约；实现负责真实文件系统探测，UI 不碰 File。 */
interface StorageInfoRepository {
    suspend fun load(): StorageInfo
}
