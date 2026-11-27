package com.example.catatan

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** type: 0 = angka, 1 = operator, 2 = aksi, 3 = kontrol widget */
private class KeyDef(val id: Int, val code: String, val type: Int)

private val KEYS = listOf(
    KeyDef(R.id.k_7, "7", 0), KeyDef(R.id.k_8, "8", 0), KeyDef(R.id.k_9, "9", 0),
    KeyDef(R.id.k_div, "/", 1), KeyDef(R.id.k_pct, "%", 1), KeyDef(R.id.k_bs, "BS", 2),
    KeyDef(R.id.k_4, "4", 0), KeyDef(R.id.k_5, "5", 0), KeyDef(R.id.k_6, "6", 0),
    KeyDef(R.id.k_mul, "*", 1), KeyDef(R.id.k_left, "L", 2), KeyDef(R.id.k_right, "R", 2),
    KeyDef(R.id.k_1, "1", 0), KeyDef(R.id.k_2, "2", 0), KeyDef(R.id.k_3, "3", 0),
    KeyDef(R.id.k_sub, "-", 1), KeyDef(R.id.k_clear, "C", 2),
    KeyDef(R.id.k_0, "0", 0), KeyDef(R.id.k_00, "00", 0), KeyDef(R.id.k_dot, ".", 0),
    KeyDef(R.id.k_add, "+", 1), KeyDef(R.id.k_enter, "ENTER", 2)
)

private val CTLS = listOf(
    KeyDef(R.id.c_font_dec, "FONT_DEC", 3),
    KeyDef(R.id.c_font_inc, "FONT_INC", 3),
    KeyDef(R.id.c_h_dec, "H_DEC", 3),
    KeyDef(R.id.c_h_inc, "H_INC", 3),
    KeyDef(R.id.c_toggle, "TOGGLE_PAD", 3)
)

class CatatanWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildWidget(context, appWidgetManager, id))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        appWidgetManager.updateAppWidget(appWidgetId, buildWidget(context, appWidgetManager, appWidgetId))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_KEY) {
            val key = intent.getStringExtra(EXTRA_KEY) ?: return
            handleKey(context, key)
            updateAll(context)
        }
    }

    companion object {
        const val ACTION_KEY = "com.example.catatan.KEY"
        const val EXTRA_KEY = "key"

        /** Perbarui semua widget (dipanggil setelah setiap perubahan). */
        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, CatatanWidget::class.java))
            for (id in ids) {
                mgr.updateAppWidget(id, buildWidget(ctx, mgr, id))
            }
        }
    }
}

private fun handleKey(ctx: Context, key: String) {
    when (key) {
        "FONT_DEC" -> Store.setFontSize(ctx, Store.fontSize(ctx) - 1)
        "FONT_INC" -> Store.setFontSize(ctx, Store.fontSize(ctx) + 1)
        "H_DEC" -> Store.setPadLevel(ctx, Store.padLevel(ctx) - 1)
        "H_INC" -> Store.setPadLevel(ctx, Store.padLevel(ctx) + 1)
        "TOGGLE_PAD" -> Store.setPadVisible(ctx, !Store.padVisible(ctx))
        else -> Editor.apply(ctx, key)
    }
}

private fun keyIntent(ctx: Context, requestCode: Int, code: String): PendingIntent {
    val i = Intent(ctx, CatatanWidget::class.java)
        .setAction(CatatanWidget.ACTION_KEY)
        .putExtra(CatatanWidget.EXTRA_KEY, code)
    return PendingIntent.getBroadcast(
        ctx, requestCode, i,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
}

private fun buildWidget(ctx: Context, mgr: AppWidgetManager, widgetId: Int): RemoteViews {
    val rv = RemoteViews(ctx.packageName, R.layout.widget_main)
    val res = ctx.resources
    val density = res.displayMetrics.density
    val fontScale = res.configuration.fontScale
    val opaque = 0xFF000000.toInt()

    // ---- warna dan latar ----
    val rgbText = Store.textColor(ctx)
    val textColor = opaque or rgbText
    val opColor = opaque or Store.opColor(ctx)
    val dimColor = (0x99 shl 24) or rgbText
    val alpha = (100 - Store.bgTransp(ctx)) * 255 / 100
    rv.setInt(R.id.root, "setBackgroundColor", (alpha shl 24) or Store.bgColor(ctx))

    val noteSize = Store.fontSize(ctx)
    val level = Store.padLevel(ctx)
    val padVisible = Store.padVisible(ctx)
    val padDp = 2 + (level - 1) * 4
    val padPx = (padDp * density).toInt()

    // ---- tombol ----
    KEYS.forEachIndexed { i, k ->
        val color: Int
        val bgc: Int
        when (k.type) {
            0 -> { color = textColor; bgc = 0x1AFFFFFF }
            1 -> { color = opColor; bgc = 0x10FFFFFF }
            else -> { color = textColor; bgc = 0x00FFFFFF }
        }
        rv.setTextColor(k.id, color)
        rv.setInt(k.id, "setBackgroundColor", bgc)
        rv.setViewPadding(k.id, 0, padPx, 0, padPx)
        rv.setOnClickPendingIntent(k.id, keyIntent(ctx, i, k.code))
    }
    rv.setViewVisibility(R.id.pad_container, if (padVisible) View.VISIBLE else View.GONE)

    // ---- baris kontrol ----
    CTLS.forEachIndexed { i, k ->
        rv.setTextColor(k.id, textColor)
        rv.setOnClickPendingIntent(k.id, keyIntent(ctx, 100 + i, k.code))
    }
    rv.setTextColor(R.id.c_settings, textColor)
    val settingsIntent = Intent(ctx, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    rv.setOnClickPendingIntent(
        R.id.c_settings,
        PendingIntent.getActivity(
            ctx, 900, settingsIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    )

    // ---- berapa baris yang muat ----
    val opts = mgr.getAppWidgetOptions(widgetId)
    val landscape = res.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hOpt = if (landscape) opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
    else opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
    val heightDp = if (hOpt > 0) hOpt.toFloat() else 260f
    val keyRowDp = 17f * fontScale * 1.25f + 2 * padDp + 2
    val padTotalDp = if (padVisible) 4 * keyRowDp else 0f
    val totalDp = noteSize * fontScale * 1.25f + 6
    val lineDp = noteSize * fontScale * 1.25f + 1
    val availDp = heightDp - 12 - 30 - totalDp - padTotalDp - 2
    val cap = max(1, floor(availDp / lineDp).toInt())

    // ---- isi catatan ----
    val text = Store.getText(ctx)
    val cursor = Store.getCursor(ctx)
    val lines = text.split("\n")
    val n = lines.size

    // baris dan posisi kursor
    var cl = lines.lastIndex
    var cc = lines[cl].length
    var off = 0
    for (i in lines.indices) {
        if (cursor <= off + lines[i].length) {
            cl = i
            cc = cursor - off
            break
        }
        off += lines[i].length + 1
    }

    // hasil tiap baris dan total
    var total = 0.0
    val results = ArrayList<String>(n)
    for (l in lines) {
        val nl = Calc.normalize(l)
        if (nl.isEmpty()) {
            results.add("")
        } else {
            val v = Calc.eval(l)
            if (v != null) {
                total += v
                results.add(Calc.format(v))
            } else if (Calc.lastIsOperator(nl)) {
                results.add("")
            } else {
                results.add("Error")
            }
        }
    }

    // jendela baris yang tampil: baris terakhir, tapi kursor harus tetap terlihat
    var start = max(0, n - cap)
    if (cl < start) start = cl
    val end = min(n, start + cap)

    rv.removeAllViews(R.id.notes_container)
    val showNum = Store.showNumbers(ctx)
    for (i in start until end) {
        val row = RemoteViews(ctx.packageName, R.layout.note_row)
        val expr = if (i == cl) lines[i].substring(0, cc) + "|" + lines[i].substring(cc) else lines[i]

        row.setTextViewText(R.id.r_num, (i + 1).toString())
        row.setTextViewText(R.id.r_expr, expr)
        row.setTextViewText(R.id.r_res, results[i])

        row.setTextViewTextSize(R.id.r_num, TypedValue.COMPLEX_UNIT_SP, noteSize * 0.8f)
        row.setTextViewTextSize(R.id.r_expr, TypedValue.COMPLEX_UNIT_SP, noteSize.toFloat())
        row.setTextViewTextSize(R.id.r_res, TypedValue.COMPLEX_UNIT_SP, noteSize.toFloat())

        row.setTextColor(R.id.r_num, dimColor)
        row.setTextColor(R.id.r_expr, textColor)
        row.setTextColor(R.id.r_res, textColor)
        row.setViewVisibility(R.id.r_num, if (showNum) View.VISIBLE else View.GONE)

        rv.addView(R.id.notes_container, row)
    }

    // ---- total ----
    rv.setTextViewText(R.id.total_value, Calc.format(total))
    rv.setTextViewTextSize(R.id.total_label, TypedValue.COMPLEX_UNIT_SP, noteSize.toFloat())
    rv.setTextViewTextSize(R.id.total_value, TypedValue.COMPLEX_UNIT_SP, noteSize.toFloat())
    rv.setTextColor(R.id.total_label, dimColor)
    rv.setTextColor(R.id.total_value, textColor)
    rv.setViewVisibility(R.id.total_label, View.VISIBLE)

    return rv
}
