package cococr.jvm

import cococr.Geometry
import cococr.StarCnn
import cococr.Stars
import cococr.jvm.JvmImage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** 数星对齐：原图 cropRegion -> Stars.detectStars 对照 geometry_reference.json 的 stars。 */
class StarsAlignTest {
    private fun json(name: String) = Json.parseToJsonElement(
        javaClass.getResourceAsStream("/vectors/" + name)!!.readBytes().decodeToString())

    @Test
    fun starsMatchPython() {
        val root = System.getenv("OCR_TEST_ROOT") ?: "E:/projects/OCR"
        val cnn = StarCnn.fromResource()
        val frames = json("geometry_reference.json").jsonArray
        var checked = 0
        for (f in frames) {
            val o = f.jsonObject
            val expStars = o["stars"]!!.jsonArray.map { it.jsonPrimitive.int }
            if (expStars.isEmpty()) continue // 检测失败帧（Python 返回 [], None）
            val name = o["file"]!!.jsonPrimitive.content
            val src = findFile(java.io.File(root), name) ?: continue
            val im = JvmImage.load(src.absolutePath)
            val (box, _) = Geometry.cropRegion(im) ?: continue
            val crop = im.crop(box[0], box[1], box[2] - 1, box[3] - 1)
            val got = Stars.detectStars(cnn, crop)
            assertEquals(expStars, got?.first, "stars " + name)
            checked++
        }
        println("stars align: " + checked + " frames")
    }

    /** 递归在 root 下找名为 name 的文件（跳过 ocr-kit 自身目录）。 */
    private fun findFile(root: java.io.File, name: String): java.io.File? {
        if (!root.isDirectory) return null
        for (f in root.listFiles() ?: emptyArray()) {
            if (f.isFile && f.name == name) return f
            val hit = findFile(f, name)
            if (hit != null) return hit
        }
        return null
    }
}
