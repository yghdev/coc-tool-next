package com.cocwar.next.support

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

/**
 * 本机素材定位。
 *
 * `Material/` 在 .gitignore 里（真机截图有隐私，不入库），CI 上不存在；
 * 这里只负责找，找不到返回 null，由调用方用 `Assume.assumeTrue` 跳过而不是判失败。
 * 起点是 `user.dir`（Gradle 单测的工作目录是 module 目录 app/），逐级向上找仓库根。
 */
object MaterialLocator {

    /** 仓库根下的 `Material` 目录；找不到返回 null。 */
    fun root(): Path? {
        var dir: Path? = Paths.get(System.getProperty("user.dir")).toAbsolutePath().normalize()
        while (dir != null) {
            val candidate = dir.resolve("Material")
            if (Files.isDirectory(candidate)) return candidate
            dir = dir.parent
        }
        return null
    }

    /** `Material/<relative>`；不存在返回 null。 */
    fun dir(relative: String): Path? {
        val root = root() ?: return null
        val dir = root.resolve(relative)
        return if (Files.isDirectory(dir)) dir else null
    }

    /** `Material/<relative>/shots` 下的 jpg/png，按文件名升序（与 crop_shots.py 的 sorted 一致）。 */
    fun shots(relative: String): List<Path>? {
        val shotsDir = dir(relative)?.resolve("shots") ?: return null
        if (!Files.isDirectory(shotsDir)) return null
        val files = Files.list(shotsDir).use { stream ->
            stream.filter { Files.isRegularFile(it) }.toList()
        }
        return files
            .filter { path ->
                val name = path.fileName.toString().lowercase()
                name.endsWith(".jpg") || name.endsWith(".png")
            }
            .sortedBy { it.fileName.toString() }
            .ifEmpty { null }
    }
}
