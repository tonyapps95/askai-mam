package com.askai.mam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream

/**
 * Hình riêng của Măm (vd ảnh con mèo cưng), vuông 512px. Có hai loại:
 * - ảnh thường: cắt tròn, Măm "nguyên hình" hoặc "há miệng đớp" (khoét hình nêm);
 * - đầu đã tách nền (sticker) + vị trí miệng: Măm há miệng thật như con vật đang ăn.
 * Măm, màn hình cài đặt và bong bóng chạy chung một tiến trình nên dùng chung bộ nhớ đệm này:
 * đổi hình ở cài đặt là Măm trên màn hình đổi theo ngay.
 *
 * Có hai ngăn riêng: [Avatar] là "Hình của Măm" (dùng cho Măm và các nhân vật có sẵn),
 * [StudioPhoto] là ảnh của nhân vật tự tạo trong Xưởng, đổi ảnh bên này không ảnh hưởng bên kia.
 */
object Avatar : PhotoSlot("avatar.png", "avatar_rig.txt") {
    const val SIZE = 512
}

/** Ảnh riêng của nhân vật tự tạo (Xưởng). */
object StudioPhoto : PhotoSlot("studio_photo.png", "studio_photo_rig.txt") {
    /** Bản cũ (≤ 1.5.1) Xưởng dùng chung ảnh với "Hình của Măm": chép sang ngăn riêng một lần. */
    fun migrateFrom(context: Context, src: PhotoSlot) {
        if (exists(context)) return
        val a = File(context.filesDir, src.fileName); if (!a.exists()) return
        runCatching {
            a.copyTo(File(context.filesDir, fileName), overwrite = true)
            File(context.filesDir, src.rigName).takeIf { it.exists() }?.copyTo(File(context.filesDir, rigName), overwrite = true)
        }
        reset()
    }
}

open class PhotoSlot(val fileName: String, val rigName: String) {
    private val FILE get() = fileName
    private val RIG get() = rigName

    @Volatile private var loaded = false
    @Volatile private var cached: Bitmap? = null
    @Volatile private var rig: PetRig? = null

    private fun file(context: Context, name: String) = File(context.filesDir, name)

    private fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val f = file(context, FILE)
            cached = if (f.exists()) runCatching { BitmapFactory.decodeFile(f.path) }.getOrNull() else null
            rig = cached?.let { bmp ->
                runCatching {
                    val v = file(context, RIG).readText().trim().split(" ").map { it.toFloat() }
                    PetRig(bmp, v[0], v[1], v[2])
                }.getOrNull()
            }
            loaded = true
        }
    }

    /** Hình đang dùng, hoặc null nếu dùng Măm gốc. */
    fun get(context: Context): Bitmap? { load(context); return cached }

    /** Đầu đã tách nền kèm miệng, hoặc null. */
    fun rig(context: Context): PetRig? { load(context); return rig }

    private fun write(context: Context, bmp: Bitmap) {
        val tmp = file(context, "$FILE.tmp")
        FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        tmp.renameTo(file(context, FILE))
    }

    /** Ảnh thường, cắt tròn. */
    fun save(context: Context, bmp: Bitmap) {
        write(context, bmp)
        file(context, RIG).delete()
        synchronized(this) { cached = bmp; rig = null; loaded = true }
    }

    /** Đầu đã tách nền + vị trí miệng (toạ độ 0..1). */
    fun saveRig(context: Context, sticker: Bitmap, mx: Float, my: Float, mw: Float) {
        write(context, sticker)
        file(context, RIG).writeText("$mx $my $mw")
        val r = PetRig(sticker, mx, my, mw)
        synchronized(this) { cached = sticker; rig = r; loaded = true }
    }

    fun exists(context: Context) = file(context, FILE).exists()

    protected fun reset() = synchronized(this) { loaded = false }

    fun clear(context: Context) {
        file(context, FILE).delete(); file(context, RIG).delete()
        synchronized(this) { cached = null; rig = null; loaded = true }
    }
}
