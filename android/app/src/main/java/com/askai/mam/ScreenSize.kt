package com.askai.mam

import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.view.WindowManager

/** Kích thước toàn màn hình (px). Android 11+ dùng WindowMetrics, Android 9–10 dùng Display.getRealSize. */
fun WindowManager.screenBounds(): Rect =
    if (Build.VERSION.SDK_INT >= 30) maximumWindowMetrics.bounds
    else Point().let { p -> @Suppress("DEPRECATION") defaultDisplay.getRealSize(p); Rect(0, 0, p.x, p.y) }
