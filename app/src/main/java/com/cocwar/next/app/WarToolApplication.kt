package com.cocwar.next.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * 应用入口。
 *
 * 本产品是纯本地单机应用：Application 中不做网络、同步或账号初始化，
 * 数据权威只有 Room（PRD 1.1 D3）。
 */
@HiltAndroidApp
class WarToolApplication : Application()
