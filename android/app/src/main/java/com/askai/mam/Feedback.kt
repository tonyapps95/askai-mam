package com.askai.mam

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

/** Feedback & AI-content reports. Email if a support address is set, otherwise the Play Store page (testers can send private feedback there). */
object Feedback {
    private fun info(ctx: Context): String {
        val v = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull()
        return "AskAI Măm $v · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL} · ${L.lang}"
    }

    fun sendFeedback(ctx: Context) = send(ctx, tr("Góp ý cho AskAI Măm"), tr("Góp ý của mình:") + "\n\n\n---\n" + info(ctx))

    fun report(ctx: Context, reason: String, question: String, answer: String) {
        Prefs(ctx).sp.edit().putInt("reports", Prefs(ctx).sp.getInt("reports", 0) + 1).apply()
        send(ctx, tr("Báo cáo câu trả lời AI") + ": " + reason,
            tr("Lý do") + ": " + reason + "\n\n" + tr("Câu hỏi") + ":\n" + question + "\n\n" +
                tr("Câu trả lời AI") + ":\n" + answer.take(3000) + "\n\n---\n" + info(ctx))
    }

    private fun send(ctx: Context, subject: String, body: String) {
        val email = BuildConfig.FEEDBACK_EMAIL
        val i = if (email.isNotBlank()) Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
            putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
        } else Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${ctx.packageName}"))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (e: ActivityNotFoundException) {
            runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
