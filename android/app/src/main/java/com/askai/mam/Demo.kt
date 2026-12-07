package com.askai.mam

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.ViewGroup

/**
 * Xem thử cách gom ngay trong app (không cần quyền gì): nhân vật gom vùng [area] (toạ độ màn hình)
 * bay vào bụng, Hắc Tinh thì hút cả màn hình. Dùng ở màn cài đặt và Xưởng nhân vật.
 */
object Demo {
    private var running = false

    fun gather(activity: Activity, preview: MamView, h: Hero, area: Rect) {
        if (running) return
        val decor = activity.window.decorView as ViewGroup
        if (decor.width == 0 || preview.width == 0) return
        running = true
        val shot = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(shot))
        val loc = IntArray(2); preview.getLocationOnScreen(loc)
        val toX = loc[0] + preview.width * 0.5f; val toY = loc[1] + preview.height * 0.5f
        val from = if (h.style == Hero.Style.GRAVITY) Rect(0, 0, decor.width, decor.height)
                   else Rect(area).apply { if (!intersect(0, 0, decor.width, decor.height)) set(0, 0, decor.width, decor.height / 4) }
        val crop = Bitmap.createBitmap(shot, from.left, from.top, from.width().coerceAtLeast(1), from.height().coerceAtLeast(1))
        val hv = HighlightView(activity)
        decor.addView(hv, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val before = preview.mood.let { if (it == MamView.Mood.DRAG) it else MamView.Mood.HAPPY }
        preview.mood = MamView.Mood.HUNGRY
        Sfx.play(activity, when (h.style) {
            Hero.Style.CHOMP -> Sfx.Kind.CHOMP; Hero.Style.SWAT -> Sfx.Kind.SWAT; Hero.Style.NET -> Sfx.Kind.NET_CATCH
            Hero.Style.HUG -> Sfx.Kind.HUG; Hero.Style.GRAVITY -> Sfx.Kind.GRAVITY
        })
        hv.post {
            hv.fly(from, crop, toX, toY, h.style) {
                preview.mood = MamView.Mood.CHOMP
                hv.burst(toX, toY, h.shout)
                hv.postDelayed({ decor.removeView(hv); preview.mood = before; running = false }, 1200)
            }
        }
    }
}
