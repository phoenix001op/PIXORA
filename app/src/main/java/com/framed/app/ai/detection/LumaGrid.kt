package com.framed.app.ai.detection

/** Coarse brightness map of one frame, in preview-frame coordinates: [size] x [size] cells, row by row. */
class LumaGrid(val size: Int, private val cells: FloatArray) {
    init {
        require(cells.size == size * size)
    }

    /** Average luma (0..255) of the cells whose centre lies inside [box], or null when none does. */
    fun mean(box: NormBox): Float? {
        var sum = 0f
        var count = 0
        for (row in 0 until size) for (col in 0 until size) {
            val value = cells[row * size + col]
            if (value >= 0f && box.contains((col + 0.5f) / size, (row + 0.5f) / size)) {
                sum += value
                count++
            }
        }
        return if (count == 0) null else sum / count
    }

    companion object {
        /**
         * Samples the cropped part of a frame. [luma] reads one pixel in unrotated buffer coordinates;
         * [geometry] places each sample where it appears on the preview.
         */
        fun sample(
            geometry: FrameGeometry,
            crop: PixelRect,
            mirror: Boolean,
            size: Int = 16,
            luma: (x: Int, y: Int) -> Int,
        ): LumaGrid {
            val sums = FloatArray(size * size)
            val counts = IntArray(size * size)
            val samples = size * 2
            for (j in 0 until samples) for (i in 0 until samples) {
                val x = crop.left + (i + 0.5f) * crop.width / samples
                val y = crop.top + (j + 0.5f) * crop.height / samples
                val (fx, fy) = geometry.pointToFrame(x, y, mirror)
                val col = (fx * size).toInt().coerceIn(0, size - 1)
                val row = (fy * size).toInt().coerceIn(0, size - 1)
                sums[row * size + col] += luma(x.toInt(), y.toInt()).toFloat()
                counts[row * size + col]++
            }
            return LumaGrid(size, FloatArray(size * size) { if (counts[it] == 0) -1f else sums[it] / counts[it] })
        }
    }
}
