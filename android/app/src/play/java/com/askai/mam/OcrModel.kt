package com.askai.mam

import android.content.Context
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.text.TextRecognizer

/** Bản CH Play: bộ đọc chữ nằm trong Google Play Services, xin tải về ngay (không đợi lần dùng đầu). */
object OcrModel {
    fun ensure(ctx: Context, recognizer: TextRecognizer) {
        val client = ModuleInstall.getClient(ctx)
        client.areModulesAvailable(recognizer).addOnSuccessListener { r ->
            if (!r.areModulesAvailable()) client.installModules(ModuleInstallRequest.newBuilder().addApi(recognizer).build())
        }
    }
}
