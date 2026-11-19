// composite includeBuild 接入：app 通过 cococr:core / cococr:android 引用本工程子项目。
allprojects {
    group = "cococr"
}

plugins {
    kotlin("jvm") version "2.1.21" apply false
    kotlin("plugin.serialization") version "2.1.21" apply false
    kotlin("android") version "2.1.21" apply false
    id("com.android.library") version "8.9.2" apply false
}
