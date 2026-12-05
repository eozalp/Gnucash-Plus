package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.model.VoiceMemoStatus
import com.example.ui.i18n.AppLanguage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Android Home Screen Widget for 1-tap ergonomic voice expense/income capture
 * and quick Local LLM Wake & Process trigger.
 */
class GnuCashVoiceWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.getInstance(context.applicationContext).gnuCashDao()
                val pendingMemos = dao.getVoiceMemosByStatus(VoiceMemoStatus.PENDING).size
                val prefs = context.getSharedPreferences("gnucash_prefs", Context.MODE_PRIVATE)
                val lang = AppLanguage.fromCode(prefs.getString("app_language", AppLanguage.TURKISH.code))

                val views = buildRemoteViews(context, lang, pendingMemos)
                for (widgetId in appWidgetIds) {
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "com.example.widget.EXTRA_WIDGET_ACTION"
        const val ACTION_VOICE_CAPTURE = "voice_capture"
        const val ACTION_WAKE_AI = "wake_ai"

        fun requestUpdate(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, GnuCashVoiceWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            CoroutineScope(Dispatchers.IO).launch {
                val dao = AppDatabase.getInstance(appContext).gnuCashDao()
                val pendingMemos = dao.getVoiceMemosByStatus(VoiceMemoStatus.PENDING).size
                val prefs = appContext.getSharedPreferences("gnucash_prefs", Context.MODE_PRIVATE)
                val lang = AppLanguage.fromCode(prefs.getString("app_language", AppLanguage.TURKISH.code))
                val views = buildRemoteViews(appContext, lang, pendingMemos)
                for (id in ids) {
                    manager.updateAppWidget(id, views)
                }
            }
        }

        private fun buildRemoteViews(
            context: Context,
            lang: AppLanguage,
            pendingMemos: Int
        ): RemoteViews {
            val isTurkish = lang == AppLanguage.TURKISH
            val views = RemoteViews(context.packageName, R.layout.widget_voice_entry)

            val badgeText = if (isTurkish) {
                if (pendingMemos > 0) "$pendingMemos giriş bekliyor" else "0ms TR/EN Akıllı Giriş"
            } else {
                if (pendingMemos > 0) "$pendingMemos entries pending" else "0ms TR/EN Smart Entry"
            }
            val micLabel = if (isTurkish) "Dokun & Konuş" else "Tap & Speak"
            val entryLabel = if (pendingMemos > 0) {
                "⚡ ($pendingMemos)"
            } else if (isTurkish) {
                "Giriş"
            } else {
                "Entry"
            }

            views.setTextViewText(R.id.widget_status_badge, badgeText)
            views.setTextViewText(R.id.widget_mic_label, micLabel)
            views.setTextViewText(R.id.widget_wake_ai_label, entryLabel)

            // 1. Tap Mic Pill -> open directly into Voice AI & start listening immediately
            val voiceIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_WIDGET_ACTION, ACTION_VOICE_CAPTURE)
            }
            val voicePendingIntent = PendingIntent.getActivity(
                context,
                1001,
                voiceIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_mic_button, voicePendingIntent)

            // 2. Tap Wake AI Pill -> open directly into Voice AI & wake Local LLM
            val wakeIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_WIDGET_ACTION, ACTION_WAKE_AI)
            }
            val wakePendingIntent = PendingIntent.getActivity(
                context,
                1002,
                wakeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_wake_ai_button, wakePendingIntent)

            // 3. Tap Widget Header/Root -> open Voice AI inbox
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                1003,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPendingIntent)

            return views
        }
    }
}
