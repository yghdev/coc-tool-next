package cococr

/** OCR 行文本的断点缓存抽象；由平台层提供落盘实现。 */
interface WarOcrCheckpoint {
    fun read(key: String): String?
    fun write(key: String, value: String)
}
