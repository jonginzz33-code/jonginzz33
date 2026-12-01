package com.jonginzz.adblock

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** 차단 기록: 날짜별로 묶고, 카드 한 장에 알림 하나. 같은 알림이 연달아 오면 하나로 합친다. */
class LogActivity : Activity() {

    /** 기록 한 줄을 나눈 것 */
    private data class Entry(
        val date: String, val time: String, val app: String, val pkg: String, val channel: String,
        val title: String, val text: String, val raw: String, var count: Int = 1,
    )

    private lateinit var ui: Ui
    private lateinit var listBox: LinearLayout
    private lateinit var chipRow: LinearLayout
    private lateinit var header: TextView
    private var filter: String? = null   // 패키지(또는 앱이름)로 거르기, null = 전체

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        window.statusBarColor = Color.TRANSPARENT
        if (!ui.dark) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(28))
        }
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            header = text("", 25f, ui.text, true)
            addView(header, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(text("기록 지우기", 14f, ui.red, true).apply {
                setPadding(ui.dp(14), ui.dp(9), ui.dp(14), ui.dp(9))
                ui.pressable(this, ui.redBg, 14)
                setOnClickListener {
                    AlertDialog.Builder(this@LogActivity).setMessage("지운 알림 기록을 모두 지울까요?")
                        .setPositiveButton("지우기") { _, _ -> Prefs.clearLog(this@LogActivity); render() }
                        .setNegativeButton("취소", null).show()
                }
            })
        })
        root.addView(text("카드를 누르면 그 앱의 광고 알림을 끄는 방법이 나와요", 13.5f, ui.sub).apply {
            setPadding(ui.dp(2), ui.dp(4), 0, ui.dp(12))
        })
        chipRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; addView(chipRow)
        })
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ui.dp(6) })

        val scroll = ScrollView(this).apply { background = ui.gradient(ui.bgTop, ui.bg); addView(root) }
        ui.fitSystemBars(scroll)
        setContentView(scroll)
    }

    override fun onResume() { super.onResume(); render() }

    private fun parse(line: String): Entry? {
        val m = Regex("""^(\S+) (\S+)\s+\[(.*?)]\s?(.*)$""").find(line) ?: return null
        val (date, time, tag, body) = m.destructured
        val p = tag.split('|')
        // 본문은 "제목 · 내용" 으로 저장돼 있음
        val i = body.indexOf(" · ")
        val title = if (i > 0) body.substring(0, i) else body
        val text = if (i > 0) body.substring(i + 3) else ""
        return Entry(date, time, p[0], p.getOrElse(1) { "" }, p.getOrElse(2) { "" }, title.trim(), text.trim(), body)
    }

    private fun render() {
        val all = Prefs.log(this).mapNotNull(::parse)
        // 같은 앱·같은 내용이 연달아 오면 하나로 합침 (예: 같은 메일 알림 2번)
        val merged = mutableListOf<Entry>()
        for (e in all) {
            val last = merged.lastOrNull()
            if (last != null && last.pkg == e.pkg && last.app == e.app && last.raw == e.raw && last.date == e.date) last.count++
            else merged += e.copy()
        }
        header.text = "지운 알림 ${all.size}개"

        // 앱 필터 칩
        chipRow.removeAllViews()
        val byApp = merged.groupBy { it.app }.mapValues { it.value.sumOf { e -> e.count } }
            .entries.sortedByDescending { it.value }
        chip("전체 ${all.size}", filter == null) { filter = null; render() }
        byApp.forEach { (app, n) -> chip("$app $n", filter == app) { filter = app; render() } }

        listBox.removeAllViews()
        val shown = merged.filter { filter == null || it.app == filter }
        if (shown.isEmpty()) {
            listBox.addView(text("아직 지운 광고가 없어요.", 15f, ui.sub).apply {
                gravity = Gravity.CENTER; setPadding(0, ui.dp(40), 0, 0)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            return
        }
        var lastDate = ""
        for (e in shown) {
            if (e.date != lastDate) {
                lastDate = e.date
                listBox.addView(text(dateLabel(e.date), 15f, ui.sub, true).apply {
                    setPadding(ui.dp(4), ui.dp(18), 0, ui.dp(8))
                })
            }
            listBox.addView(card(e), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = ui.dp(10) })
        }
    }

    /** "11/30" → "오늘 · 11월 30일" / "어제 · …" / "11월 28일 (토)" */
    private fun dateLabel(md: String): String {
        val now = Calendar.getInstance()
        val f = SimpleDateFormat("MM/dd", Locale.KOREA)
        val today = f.format(now.time)
        now.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = f.format(now.time)
        val parts = md.split('/')
        val pretty = if (parts.size == 2) "${parts[0].toInt()}월 ${parts[1].toInt()}일" else md
        return when (md) { today -> "오늘 · $pretty"; yesterday -> "어제 · $pretty"; else -> pretty }
    }

    private fun card(e: Entry) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        ui.card(this, ui.card, 20)
        setPadding(ui.dp(14), ui.dp(14), ui.dp(12), ui.dp(14))
        isClickable = true
        if (e.pkg.isNotEmpty()) setOnClickListener {
            AdActions.show(this@LogActivity, ui, e.app, e.pkg, e.channel, e.raw) { render() }
        }
        val icon = if (e.pkg.isNotEmpty()) runCatching { packageManager.getApplicationIcon(e.pkg) }.getOrNull() else null
        addView(if (icon != null) ImageView(this@LogActivity).apply { setImageDrawable(icon) }
                else text("🔔", 20f, ui.text).apply { gravity = Gravity.CENTER; background = ui.round(ui.greyBg, 12) },
            LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)))

        addView(LinearLayout(this@LogActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(12), 0, ui.dp(4), 0)
            // 1줄: 앱 이름 · 시간 (· N번)
            addView(LinearLayout(this@LogActivity).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(text(e.app, 14.5f, ui.accent, true))
                addView(text("  ${e.time}", 13f, ui.sub))
                if (e.count > 1) addView(text("  ${e.count}번", 12f, ui.red, true))
            })
            // 2줄: 제목 (광고 표시 떼고 굵게)
            val (title, body) = splitAd(e.title, e.text)
            addView(text(title, 16f, ui.text, true).apply {
                maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, ui.dp(4), 0, 0)
            })
            // 3줄: 내용 (수신거부 문구 떼고)
            val hint = AdMatcher.optOutHint(e.raw)
            val clean = body.replace(Regex("""\[?\s*※?\*?\s*수신\s*거부\s*[:：]?[^\]]*]?"""), "")
                .replace(Regex("""\*?\s*알림\s*끄기는.*$"""), "").trim().trim('·', ' ')
            if (clean.isNotEmpty()) addView(text(clean, 14f, ui.sub).apply {
                maxLines = 2; ellipsize = TextUtils.TruncateAt.END; setPadding(0, ui.dp(2), 0, 0); setLineSpacing(0f, 1.15f)
            })
            // 수신거부 경로 태그
            if (hint != null) addView(text("🔕 $hint", 12.5f, ui.accent, true).apply {
                setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5))
                background = ui.round(if (ui.dark) ui.greyBg else Color.parseColor("#E8F0FF"), 10)
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = ui.dp(8) })
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        if (e.pkg.isNotEmpty()) addView(text("›", 22f, ui.sub, true))
    }

    /**
     * 제목/내용 정리: "(광고)" 표시는 떼어 내고 보여준다.
     * 제목이 "(광고) …" 로 시작하거나 내용이 "(광고) …" 로 시작하면 그 표시만 지움.
     */
    private fun splitAd(title: String, text: String): Pair<String, String> {
        val ad = Regex("""^\s*[(\[<]\s*광고\s*[)\]>]\s*""")
        return title.replace(ad, "").ifBlank { title } to text.replace(ad, "")
    }

    private fun chip(label: String, on: Boolean, onClick: () -> Unit) {
        chipRow.addView(text(label, 14f, if (on) Color.WHITE else ui.text, true).apply {
            setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8))
            background = ui.round(if (on) ui.accent else ui.card, 18)
            setOnClickListener { onClick() }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = ui.dp(8) })
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }
}
