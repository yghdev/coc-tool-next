pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "coc-war-tool"
include(":app")

// OCR 识别模块（独立 Gradle 工程，见 ocr-kit/README.md）：composite 接入，
// app 以坐标 cococr:core / cococr:android 依赖，替换为本工程对应子项目。
includeBuild("ocr-kit") {
    dependencySubstitution {
        substitute(module("cococr:core")).using(project(":core"))
        substitute(module("cococr:android")).using(project(":android"))
        substitute(module("cococr:roster")).using(project(":roster"))
    }
}
