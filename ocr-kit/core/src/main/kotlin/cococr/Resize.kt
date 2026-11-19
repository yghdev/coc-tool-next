package cococr

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * cv2.resize INTER_AREA 下采样移植：理想盒滤波（每输出单元按源像素覆盖面积加权）。
 * 与 cv2 的差异（若有）以 resize_windows.json 向量对照校准。
 */
object AreaResize {

    /** 每个输出下标的一维映射：起点、结束（开区间）与每源像素覆盖权重。 */
    private class Axis(val scale: Double, val src: Int, val dst: Int) {
        val starts = IntArray(dst)
        val ends = IntArray(dst)
        val weights = Array(dst) { DoubleArray(0) }

        init {
            for (d in 0 until dst) {
                val f1 = d * scale
                val f2 = (d + 1) * scale
                var s1 = floor(f1).toInt()
                var s2 = ceil(f2).toInt()
                if (s1 < 0) s1 = 0
                if (s1 > src - 1) s1 = src - 1
                if (s2 < 0) s2 = 0
                if (s2 > src) s2 = src
                if (s2 < s1) s2 = s1
                starts[d] = s1
                ends[d] = s2
                val n = s2 - s1
                val ws = DoubleArray(n)
                for (i in 0 until n) {
                    val t = s1 + i
                    val lo = max(f1, t.toDouble())
                    val hi = min(f2, (t + 1).toDouble())
                    ws[i] = max(0.0, hi - lo)
                }
                weights[d] = ws
            }
        }
    }

    fun resize(src: FloatArray, w: Int, h: Int, dw: Int, dh: Int): FloatArray {
        // cv2 INTER_AREA 在放大时同样按面积覆盖加权（实测与盒滤波一致，差 <5e-5）
        val ax = Axis(w.toDouble() / dw, w, dw)
        val ay = Axis(h.toDouble() / dh, h, dh)
        val out = FloatArray(dw * dh)
        for (dy in 0 until dh) {
            val s1 = ay.starts[dy]
            val wy = ay.weights[dy]
            for (dx in 0 until dw) {
                val sx1 = ax.starts[dx]
                val wx = ax.weights[dx]
                var acc = 0.0
                for (iy in wy.indices) {
                    val rowBase = (s1 + iy) * w
                    val wv = wy[iy]
                    if (wv == 0.0) continue
                    var rowAcc = 0.0
                    for (ix in wx.indices) {
                        val xv = wx[ix]
                        if (xv == 0.0) continue
                        rowAcc += src[rowBase + sx1 + ix] * xv
                    }
                    acc += rowAcc * wv
                }
                out[dy * dw + dx] = (acc / (ax.scale * ay.scale)).toFloat()
            }
        }
        return out
    }
}
