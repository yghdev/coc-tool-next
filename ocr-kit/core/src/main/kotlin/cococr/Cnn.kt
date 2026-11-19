package cococr

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** 导出的折叠权重（BN 已折入卷积）。 */
@Serializable
data class ConvLayer(val w: List<List<List<List<Double>>>>, val b: List<Double>)

@Serializable
data class FcLayer(val w: List<List<Double>>, val b: List<Double>)

@Serializable
data class CnnWeights(
    val c1: ConvLayer,
    val c2: ConvLayer,
    val c3: ConvLayer,
    val fc: FcLayer,
    val meta: CnnMeta = CnnMeta(),
)

@Serializable
data class CnnMeta(val note: String = "", val eps: Double = 1e-5)

/** 星数分类 CNN：纯 Kotlin 实现，权重来自资源文件 star_cnn.json。 */
class StarCnn(weightsJson: String) {
    private val w1: Array<Array<FloatArray>> // (16,1,9)
    private val b1: FloatArray
    private val w2: Array<Array<FloatArray>> // (32,16,9)
    private val b2: FloatArray
    private val w3: Array<Array<FloatArray>> // (64,32,9)
    private val b3: FloatArray
    private val wfc: Array<FloatArray> // (3,64)
    private val bfc: FloatArray

    init {
        val wt = Json { ignoreUnknownKeys = true }.decodeFromString<CnnWeights>(weightsJson)
        // JSON 权重布局是 out×in×3×3（w[o][c][ky][kx]），这里按行序拍平成 out×in×9
        fun flatKernels(w: List<List<List<List<Double>>>>): Array<Array<FloatArray>> =
            w.map { o -> o.map { ch -> FloatArray(9) { i -> ch[i / 3][i % 3].toFloat() } }.toTypedArray() }.toTypedArray()
        w1 = flatKernels(wt.c1.w)
        b1 = wt.c1.b.map { it.toFloat() }.toFloatArray()
        w2 = flatKernels(wt.c2.w)
        b2 = wt.c2.b.map { it.toFloat() }.toFloatArray()
        w3 = flatKernels(wt.c3.w)
        b3 = wt.c3.b.map { it.toFloat() }.toFloatArray()
        wfc = wt.fc.w.map { row -> FloatArray(64) { j -> row[j].toFloat() } }.toTypedArray()
        bfc = wt.fc.b.map { it.toFloat() }.toFloatArray()
    }

    companion object {
        /** 从 classpath 资源加载。 */
        fun fromResource(path: String = "/cococr/star_cnn.json"): StarCnn {
            val bytes = StarCnn::class.java.getResourceAsStream(path)
                ?.readBytes() ?: error("resource not found: " + path)
            return StarCnn(bytes.toString(Charsets.UTF_8))
        }
    }

    /** 输入 32x32 [0,1] 灰度，返回 3 类 softmax 概率。 */
    fun probs(input32: FloatArray): FloatArray {
        // conv1 16x32x32 + relu + maxpool2 -> 16x16x16
        val c1out = FloatArray(16 * 32 * 32)
        conv3x3pad1(input32, 32, 1, w1, b1, c1out)
        reluMaxPool2(c1out, 16, 32) // 原地缩半
        // conv2 32x16x16 + relu + maxpool2 -> 32x8x8
        val c2in = c1out
        val c2out = FloatArray(32 * 16 * 16)
        conv3x3pad1FromHalf(c2in, 16, w2, b2, c2out, 16, 32 * 32)
        reluMaxPool2(c2out, 32, 16) // 原地缩半 -> (32,8,8)
        // conv3 64x8x8 + relu -> 64x8x8
        val c3out = FloatArray(64 * 8 * 8)
        conv3x3pad1FromHalf(c2out, 32, w3, b3, c3out, 8, 16 * 16)
        relu(c3out)
        // adaptive avg pool -> 64
        val pooled = pooledOf(c3out)
        // fc
        val logits = FloatArray(3)
        for (o in 0 until 3) {
            var s = bfc[o]
            val row = wfc[o]
            for (i in 0 until 64) s += row[i] * pooled[i]
            logits[o] = s
        }
        val m = maxOf(logits[0], logits[1], logits[2])
        var e0 = kotlin.math.exp(logits[0] - m)
        val e1 = kotlin.math.exp(logits[1] - m)
        val e2 = kotlin.math.exp(logits[2] - m)
        val sum = e0 + e1 + e2
        return floatArrayOf(e0 / sum, e1 / sum, e2 / sum)
    }

    /** 诊断：返回 pooled 特征（64）与 logits（3）。 */
    fun debugForward(input32: FloatArray): Pair<FloatArray, FloatArray> {
        val c1out = FloatArray(16 * 32 * 32)
        conv3x3pad1(input32, 32, 1, w1, b1, c1out)
        reluMaxPool2(c1out, 16, 32)
        val c2out = FloatArray(32 * 16 * 16)
        conv3x3pad1FromHalf(c1out, 16, w2, b2, c2out, 16, 32 * 32)
        reluMaxPool2(c2out, 32, 16)
        val c3out = FloatArray(64 * 8 * 8)
        conv3x3pad1FromHalf(c2out, 32, w3, b3, c3out, 8, 16 * 16)
        relu(c3out)
        val pooled = pooledOf(c3out)
        val logits = FloatArray(3)
        for (o in 0 until 3) {
            var s = bfc[o]
            val row = wfc[o]
            for (i in 0 until 64) s += row[i] * pooled[i]
            logits[o] = s
        }
        return pooled to logits
    }

    /** 诊断：各阶段 mean/std。 */
    fun debugStats(input32: FloatArray): String {
        val sb = StringBuilder()
        val c1out = FloatArray(16 * 32 * 32)
        conv3x3pad1(input32, 32, 1, w1, b1, c1out)
        stat("conv1", c1out, sb)
        reluMaxPool2(c1out, 16, 32)
        stat("pool1", FloatArray(16 * 256) { i -> c1out[(i / 256) * 1024 + (i % 256)] }, sb)
        val c2out = FloatArray(32 * 16 * 16)
        conv3x3pad1FromHalf(c1out, 16, w2, b2, c2out, 16, 32 * 32)
        stat("conv2", c2out, sb)
        reluMaxPool2(c2out, 32, 16)
        stat("pool2", FloatArray(32 * 64) { i -> c2out[(i / 64) * 256 + (i % 64)] }, sb)
        val c3out = FloatArray(64 * 8 * 8)
        conv3x3pad1FromHalf(c2out, 32, w3, b3, c3out, 8, 16 * 16)
        stat("conv3", c3out, sb)
        relu(c3out)
        stat("relu3", c3out, sb)
        val pooled = pooledOf(c3out)
        stat("pooled", pooled, sb)
        return sb.toString()
    }

    private fun stat(name: String, a: FloatArray, sb: StringBuilder) {
        var s = 0.0
        var mn = Double.MAX_VALUE
        var mx = -Double.MAX_VALUE
        for (v in a) {
            s += v
            if (v < mn) mn = v.toDouble()
            if (v > mx) mx = v.toDouble()
        }
        val mean = s / a.size
        var vs = 0.0
        for (v in a) vs += (v - mean) * (v - mean)
        sb.append(name).append(" mean=").append("%.4f".format(mean)).append(" std=").append("%.4f".format(kotlin.math.sqrt(vs / a.size))).append(" min=").append("%.4f".format(mn)).append(" max=").append("%.4f".format(mx)).append("; ")
    }

    private fun pooledOf(c3out: FloatArray): FloatArray {
        val pooled = FloatArray(64)
        for (o in 0 until 64) {
            var s = 0f
            for (i in 0 until 64) s += c3out[o * 64 + i]
            pooled[o] = s / 64f
        }
        return pooled
    }

    private fun relu(a: FloatArray) {
        for (i in a.indices) if (a[i] < 0f) a[i] = 0f
    }

    /** 单通道 32x32 输入的 3x3 conv(pad=1)，输出 (out,32,32) 原地布局 out*1024。 */
    private fun conv3x3pad1(input: FloatArray, size: Int, inCh: Int, w: Array<Array<FloatArray>>, b: FloatArray, out: FloatArray) {
        for (o in w.indices) {
            val kernel = w[o][0]
            var acc = b[o]
            // 直接扫描
            for (y in 0 until size) {
                for (x in 0 until size) {
                    var s = 0f
                    for (ky in 0 until 3) {
                        val sy = y + ky - 1
                        if (sy < 0 || sy >= size) continue
                        for (kx in 0 until 3) {
                            val sx = x + kx - 1
                            if (sx < 0 || sx >= size) continue
                            s += kernel[ky * 3 + kx] * input[sy * size + sx]
                        }
                    }
                    out[o * size * size + y * size + x] = s + acc
                }
            }
        }
    }

    /** 多通道输入 conv(pad=1)：通道步长 inStride（原地 maxpool 后数据仍按原 stride 存放）。 */
    private fun conv3x3pad1FromHalf(input: FloatArray, inCh: Int, w: Array<Array<FloatArray>>, b: FloatArray, out: FloatArray, size: Int, inStride: Int) {
        for (o in w.indices) {
            var acc = b[o]
            for (y in 0 until size) {
                for (x in 0 until size) {
                    var s = 0f
                    for (c in 0 until inCh) {
                        val kernel = w[o][c]
                        val base = c * inStride
                        for (ky in 0 until 3) {
                            val sy = y + ky - 1
                            if (sy < 0 || sy >= size) continue
                            val rowOff = sy * size
                            for (kx in 0 until 3) {
                                val sx = x + kx - 1
                                if (sx < 0 || sx >= size) continue
                                s += kernel[ky * 3 + kx] * input[base + rowOff + sx]
                            }
                        }
                    }
                    out[o * size * size + y * size + x] = s + acc
                }
            }
        }
    }

    /** relu + maxpool2，原地把 (ch, n, n) 缩成 (ch, n/2, n/2)。 */
    private fun reluMaxPool2(a: FloatArray, ch: Int, n: Int) {
        val half = n / 2
        for (c in 0 until ch) {
            val base = c * n * n
            for (y in 0 until half) {
                for (x in 0 until half) {
                    val v00 = a[base + 2 * y * n + 2 * x]
                    val v10 = a[base + 2 * y * n + 2 * x + 1]
                    val v01 = a[base + (2 * y + 1) * n + 2 * x]
                    val v11 = a[base + (2 * y + 1) * n + 2 * x + 1]
                    val m0 = if (v00 > v10) v00 else v10
                    val m1 = if (v01 > v11) v01 else v11
                    val m = if (m0 > m1) m0 else m1
                    a[base + y * half + x] = if (m > 0f) m else 0f
                }
            }
        }
    }
}
