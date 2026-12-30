/**
 * Glossy Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.jay.glossy.ui.theme

import android.graphics.Bitmap

/**
 * Returns a bitmap that [androidx.palette.graphics.Palette] can sample.
 *
 * Coil can return `Config.HARDWARE` bitmaps, and `Bitmap.getPixels()` throws
 * `IllegalStateException` on them. Copy those to a software config first so
 * palette extraction never crashes.
 */
internal fun Bitmap.forPalette(): Bitmap {
    if (isRecycled) return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    if (config == Bitmap.Config.HARDWARE) {
        return copy(Bitmap.Config.ARGB_8888, false)
            ?: Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }
    return this
}
