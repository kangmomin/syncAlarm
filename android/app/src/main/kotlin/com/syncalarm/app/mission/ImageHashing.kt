package com.syncalarm.app.mission

import android.graphics.Bitmap
import com.syncalarm.core.missions.PerceptualHash

/** Android Bitmap → 8x8 그레이스케일 → :core PerceptualHash. 플랫폼 의존을 여기에 격리한다. */
object ImageHashing {

    fun grayscale8x8(bitmap: Bitmap): IntArray {
        val scaled = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
        try {
            val out = IntArray(64)
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val p = scaled.getPixel(x, y)
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    // Rec.601 luma
                    out[y * 8 + x] = (r * 299 + g * 587 + b * 114) / 1000
                }
            }
            return out
        } finally {
            if (scaled != bitmap) scaled.recycle() // createScaledBitmap이 새 Bitmap을 만든 경우만 해제
        }
    }

    fun hash(bitmap: Bitmap): Long = PerceptualHash.aHash(grayscale8x8(bitmap))
}
