package cococr

/**
 * 裁剪几何：verify_full.py / crop_shots.py 的逐行移植。
 * 全部阈值与边界条件与 Python 版一致，行为差异只能以向量对照发现。
 */
object Geometry {
    const val X_LEFT = 360
    const val X_RIGHT = 1965
    const val Y_MARGIN = 6

    /** Python round() 的银行家舍入（half-to-even），Kotlin round() 是 half-away。 */
    fun pround(v: Double): Int = Math.rint(v).toInt()

    /** statistics.median：偶数个取中间两数均值。 */
    fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val s = values.sorted()
        val n = s.size
        return if (n % 2 == 1) s[n / 2] else (s[n / 2 - 1] + s[n / 2]) / 2.0
    }

    /** panel_box(im)：浅色面板检测，返回 (x0, y0, x1, y1) 或 null。 */
    fun panelBox(im: RgbImage): IntArray? {
        val w = im.width
        val h = im.height
        val mx = IntArray(w * h)
        val mn = IntArray(w * h)
        val rowLight = FloatArray(h)
        for (y in 0 until h) {
            var sum = 0f
            for (x in 0 until w) {
                val p = im.pixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val cmax = maxOf(r, g, b)
                val cmin = minOf(r, g, b)
                val i = y * w + x
                mx[i] = cmax
                mn[i] = cmin
                if (cmax > 175 && cmax - cmin < 32) sum += 1f
            }
            rowLight[y] = sum / w
        }
        var y0 = -1
        var y1 = -1
        for (y in 0 until h) {
            if (rowLight[y] > 0.28f) {
                if (y0 < 0) y0 = y
                y1 = y
            }
        }
        if (y0 < 0 || y1 - y0 + 1 < 20) return null
        var x0 = -1
        var x1 = -1
        val bandH = y1 - y0 + 1
        for (x in 0 until w) {
            var sum = 0
            for (y in y0..y1) {
                val i = y * w + x
                if (mx[i] > 175 && mx[i] - mn[i] < 32) sum++
            }
            val f = sum.toFloat() / bandH
            if (f > 0.55f) {
                if (x0 < 0) x0 = x
                x1 = x
            }
        }
        if (x0 < 0 || x1 - x0 + 1 < 20) return null
        return intArrayOf(x0, y0, x1, y1)
    }

    /**
     * badge_rows(im, box)：金色星徽章行检测。
     * 返回 (bx0, rows) 其中 rows 为 [start,end) 半开区间行（同 Python [st, i)）。
     */
    fun badgeRows(im: RgbImage, box: IntArray): Pair<Int, List<IntArray>>? {
        val x0 = box[0]
        val y0 = box[1]
        val x1 = box[2]
        val y1 = box[3]
        val wp = x1 - x0 + 1
        val w = im.width
        val lo = (0.88 * wp).toInt()
        val colStart = x0 + lo
        val colEnd = x0 + wp - 1
        val cs = ArrayList<Int>()
        for (x in colStart..colEnd) {
            var sum = 0
            for (y in y0..y1) {
                val p = im.pixel(x, y)
                if (((p shr 16) and 0xFF) > 175 && ((p shr 8) and 0xFF) > 140 && (p and 0xFF) < 150) sum++
            }
            if (sum.toFloat() / (y1 - y0 + 1) > 0.05f) cs.add(x - colStart)
        }
        if (cs.size < 3) return null
        val bx0 = colStart + cs.first()
        val bx1 = colStart + cs.last()
        // 行方向 run（band 列范围 bx0..bx1 闭区间）
        val on = BooleanArray(y1 - y0 + 1)
        for (y in y0..y1) {
            var sum = 0
            for (x in bx0..bx1) {
                val p = im.pixel(x, y)
                if (((p shr 16) and 0xFF) > 175 && ((p shr 8) and 0xFF) > 140 && (p and 0xFF) < 150) sum++
            }
            on[y - y0] = sum.toFloat() / (bx1 - bx0 + 1) > 0.18f
        }
        val runs = ArrayList<IntArray>()
        var st = -1
        for (i in on.indices) {
            if (on[i]) {
                if (st < 0) st = i
            } else if (st >= 0) {
                runs.add(intArrayOf(st + y0, i + y0))
                st = -1
            }
        }
        if (st >= 0) runs.add(intArrayOf(st + y0, y0 + on.size))
        if (runs.isEmpty()) return null
        val mg = (0.012 * wp).toInt()
        val merged = ArrayList<IntArray>()
        merged.add(runs[0])
        for (k in 1 until runs.size) {
            val r = runs[k]
            if (r[0] - merged.last()[1] <= mg) {
                merged.last()[1] = r[1]
            } else {
                merged.add(r)
            }
        }
        val minH = (0.022 * wp).toInt()
        val rows = merged.filter { it[1] - it[0] >= minH }
        return if (rows.isEmpty()) null else Pair(bx0, rows)
    }

    /** badge_count(im)：裁剪图内星徽章行数（panel_box + badge_rows），无则 null。 */
    fun badgeCount(im: RgbImage): Int? {
        val box = panelBox(im) ?: return null
        val bd = badgeRows(im, box) ?: return null
        return bd.second.size
    }

    /** badge_span(im)：星徽章整行格 top/bot 与行数，或 null。 */
    fun badgeSpan(im: RgbImage, info: CropInfo? = null): IntArray? {
        val box = panelBox(im) ?: return null
        val bd = badgeRows(im, box) ?: return null
        val rows = bd.second
        val centers = rows.map { (it[0] + it[1]) / 2.0 }
        if (centers.isEmpty()) return null
        val pitch = if (centers.size > 1) {
            median(centers.zipWithNext { a, b -> b - a })
        } else 130.0
        if (info != null) info.badgeRows = centers.size
        val top = maxOf(0, pround(centers.first() - pitch / 2) - Y_MARGIN)
        val bot = minOf(im.height, pround(centers.last() + pitch / 2) + Y_MARGIN)
        return intArrayOf(top, bot, centers.size)
    }

    /** numpy pairwise summation（float32），与 np.add.reduce 的分块求和逐位一致。 */
    fun npPairwiseF32(a: FloatArray, off: Int, n: Int): Float {
        if (n < 8) {
            var res = 0f
            for (i in 0 until n) res += a[off + i]
            return res
        }
        if (n <= 128) {
            val r = FloatArray(8) { a[off + it] }
            val m = n - (n % 8)
            var i = 8
            while (i < m) {
                for (k in 0..7) r[k] += a[off + i + k]
                i += 8
            }
            var res = ((r[0] + r[1]) + (r[2] + r[3])) + ((r[4] + r[5]) + (r[6] + r[7]))
            while (i < n) {
                res += a[off + i]
                i++
            }
            return res
        }
        var n2 = n / 2
        n2 -= n2 % 8
        return npPairwiseF32(a, off, n2) + npPairwiseF32(a, off + n2, n - n2)
    }

    /** row_bands(im)：文本行带，返回 [start,end) 半开区间。逐位对齐 crop_shots.row_bands 的 float32 运算。 */
    fun rowBands(im: RgbImage, x0: Int = 560, x1: Int = 1900, thrRatio: Float = 0.45f, minH: Int = 40): List<IntArray> {
        val w = im.width
        val h = im.height
        val c0 = x0
        val c1 = minOf(x1, w)
        val nCols = c1 - c0
        if (nCols < 2) return emptyList()
        val nd = nCols - 1
        // gy[y] = mean(|diff|) over [c0,c1)：float32 pairwise sum / nd（np.mean 语义）
        val gy = FloatArray(h)
        val d = FloatArray(nd)
        for (y in 0 until h) {
            for (x in 0 until nd) d[x] = kotlin.math.abs(im.gray(c0 + x + 1, y) - im.gray(c0 + x, y)).toFloat()
            gy[y] = npPairwiseF32(d, 0, nd) / nd
        }
        // np.convolve(gy, ones(11,float32)/11, mode="same")：float32 顺序点积，零填充
        val kf = 1f / 11f
        val s = FloatArray(h)
        for (y in 0 until h) {
            var acc = 0f
            for (j in 0 until 11) {
                val yy = y + j - 5
                if (yy in 0 until h) acc += gy[yy] * kf
            }
            s[y] = acc
        }
        val mean = npPairwiseF32(s, 0, h) / h
        val mask = BooleanArray(h) { s[it] > mean * thrRatio }
        val bands = ArrayList<IntArray>()
        var start = -1
        for (i in 0 until h) {
            if (mask[i]) {
                if (start < 0) start = i
            } else if (start >= 0) {
                if (i - start >= minH) bands.add(intArrayOf(start, i))
                start = -1
            }
        }
        if (start >= 0 && h - start >= minH) bands.add(intArrayOf(start, h))
        return bands
    }

    /** 诊断：返回 (x,y) 的灰度值列表（逗号分隔）。 */
    fun debugGrays(im: RgbImage, coords: List<IntArray>): List<Int> = coords.map { im.gray(it[0], it[1]).toInt() }

    /** 诊断：返回 [from,until) 的 "y=s[mask]" 列表。 */
    fun debugRowBandRows(im: RgbImage, from: Int, until: Int): List<String> {
        val w = im.width
        val h = im.height
        val c0 = 560
        val c1 = minOf(1900, w)
        val nd = c1 - c0 - 1
        val gy = FloatArray(h)
        val d = FloatArray(nd)
        for (y in 0 until h) {
            for (x in 0 until nd) d[x] = kotlin.math.abs(im.gray(c0 + x + 1, y) - im.gray(c0 + x, y)).toFloat()
            gy[y] = npPairwiseF32(d, 0, nd) / nd
        }
        val kf = 1f / 11f
        val s = FloatArray(h)
        for (y in 0 until h) {
            var acc = 0f
            for (j in 0 until 11) {
                val yy = y + j - 5
                if (yy in 0 until h) acc += gy[yy] * kf
            }
            s[y] = acc
        }
        val mean = npPairwiseF32(s, 0, h) / h
        val out = ArrayList<String>()
        for (y in from until minOf(until, h)) out.add(y.toString() + " gy=" + gy[y] + " s=" + s[y] + "(" + (s[y] > mean * 0.45f) + ")")
        return out
    }

    /** panel_bounds(im, top, bot)：列表面板左右边界（行区间 [top,bot)）。 */
    fun panelBounds(im: RgbImage, top: Int, bot: Int): IntArray {
        val w = im.width
        val rows = bot - top
        val ok = BooleanArray(w)
        for (x in 0 until w) {
            var sum = 0
            for (y in top until bot) {
                val p = im.pixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val mean = (r + g + b) / 3f
                if (mean > 150f && (maxOf(r, g, b) - minOf(r, g, b)) < 45) sum++
            }
            ok[x] = sum.toFloat() / rows > 0.6f
        }
        var left = -1
        for (x in 0 until w) {
            if (ok[x]) {
                var acc = 0
                for (k in x until minOf(w, x + 60)) if (ok[k]) acc++
                if (acc.toFloat() / 60 > 0.9f) {
                    left = x
                    break
                }
            }
        }
        var right = -1
        for (x in w - 1 downTo 0) {
            if (ok[x]) {
                var acc = 0
                for (k in maxOf(0, x - 59)..x) if (ok[k]) acc++
                if (acc.toFloat() / 60 > 0.9f) {
                    right = x
                    break
                }
            }
        }
        if (left < 0 || right < 0 || right - left < 400) {
            // 退回固定 X_LEFT/X_RIGHT 时，裁剪图的左边界会比其他帧多出 70 多像素：
            // 同一行在两帧里横向错位，跨帧重叠去重就认不出来，于是第 1 名被重复计入
            // （真机实测 1795182378667：51 行、名次 1 出现两次）。
            // 浅色面板的左右边界是同一份几何，优先用它。
            val panel = panelBox(im)
            if (panel != null) {
                // 与正常路径同样留 4px 余量：两帧的裁剪 x 起点必须一致，否则条带签名
                // 逐列错位，跨帧重叠去重认不出同一行（实测 4px 就能让差异度从 0.02 涨到 0.11）。
                return intArrayOf(maxOf(0, panel[0] - 4), minOf(w, maxOf(panel[2] + 4, X_RIGHT)))
            }
            return intArrayOf(X_LEFT, minOf(X_RIGHT, w))
        }
        return intArrayOf(maxOf(0, left - 4), minOf(w, maxOf(right + 4, X_RIGHT)))
    }

    /** crop_region(im)：返回 (x0, top, x1, bot) 或 null；info 累积诊断。 */
    fun cropRegion(im: RgbImage): Pair<IntArray, CropInfo>? {
        val h = im.height
        val bands = rowBands(im)
        val hs = bands.map { it[1] - it[0] }
        val info = CropInfo(bands = bands.size, bandHeights = hs.toIntArray())
        val sp = badgeSpan(im, info)
        if (sp != null) {
            info.badgeSpanTop = sp[0]
            info.badgeSpanBot = sp[1]
        }
        var top: Int
        var bot: Int
        var n: Int
        var edge: String
        if (sp != null) {
            top = sp[0]
            bot = sp[1]
            n = sp[2]
            for (b in bands) {
                if (b[0] < top && top < b[1]) top = maxOf(0, b[0] - Y_MARGIN)
                if (b[0] < bot && bot < b[1]) bot = minOf(h, b[1] + Y_MARGIN)
            }
            edge = "badge"
        } else {
            val med = median(hs.map { it.toDouble() })
            var first = 0
            var last = bands.size - 1
            while (first <= last && hs[first] < 0.85 * med) first++
            while (last >= first && hs[last] < 0.85 * med) last--
            if (first > last) {
                info.edgeSource = "none"
                info.rowCount = 0
                return null
            }
            top = maxOf(0, bands[first][0] - Y_MARGIN)
            bot = minOf(h, bands[last][1] + Y_MARGIN)
            n = last - first + 1
            edge = "bands"
        }
        // 表格底边常被面板裁住：文本带只覆盖到最后一行的文字，行卡片本身还要往下延伸
        // 十几像素。真机实测（1795182248764 第 1 帧）文本带止于 963，面板到 1033，
        // 裁到 969 时最后一行 867..981 只剩 100px（0.78 倍行距）被高度判据整行剔除，
        // 于是第 1 名「SoFi」在整批里消失。这里把下边界补到面板底：
        // 多出来的余量要么是这一行的下半截，要么是半行——半行本来就会被高度/贴边判据剔除。
        val fullPanel = panelBox(im)
        if (fullPanel != null && fullPanel[3] > bot) bot = minOf(h, fullPanel[3])
        info.droppedEdges = bands.count { it[1] <= top || it[0] >= bot }
        for (b in bands) {
            if ((b[0] < top && top < b[1]) || (b[0] < bot && bot < b[1])) info.bandCut.add(b)
        }
        val bx = panelBounds(im, top, bot)
        info.edgeSource = edge
        info.rowCount = n
        info.boundsTop = top
        info.boundsBot = bot
        return Pair(intArrayOf(bx[0], top, bx[1], bot), info)
    }

    /** check_crop(crop, info)：整图徽章行数 == 裁剪图徽章行数，且 band_cut 为空。 */
    fun checkCrop(crop: RgbImage, fullBadgeRows: Int?, info: CropInfo): Boolean {
        val errs = ArrayList<String>()
        val n = badgeCount(crop)
        info.badgeRowsCrop = n
        if (fullBadgeRows != null) {
            if (n == null) {
                errs.add("整图完整行 $fullBadgeRows 行，裁剪后检测不到徽章")
            } else if (n != fullBadgeRows) {
                errs.add("整图完整行 $fullBadgeRows 行，裁剪后 $n 行")
            }
        }
        if (info.bandCut.isNotEmpty()) {
            errs.add("文本带被裁剪边切断 " + info.bandCut.size + " 处")
        }
        info.cropOk = errs.isEmpty()
        info.cropErr = errs
        return errs.isEmpty()
    }
}
