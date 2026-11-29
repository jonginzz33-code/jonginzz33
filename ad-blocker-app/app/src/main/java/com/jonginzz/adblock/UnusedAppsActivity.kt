package com.jonginzz.adblock

import android.app.Activity
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.concurrent.TimeUnit

/**
 * 안 쓰는 앱 정리: 정한 기간(기본 3개월) 이상 열지 않은 앱을 보여주고 삭제 확인창을 띄운다.
 * - 마지막 사용 시각은 '사용 기록 접근' 권한이 있어야 알 수 있다(사용자가 설정에서 직접 허용).
 * - 시스템 앱, 이 앱, 설치한 지 기간이 안 된 앱은 제외.
 * - 실제 삭제는 안드로이드 기본 삭제 확인창에서 사용자가 누를 때만 일어난다.
 */
class UnusedAppsActivity : Activity() {

    private class Item(val pkg: String, val label: String, val icon: Drawable?, val lastUsed: Long, val size: Long)

    private lateinit var ui: Ui
    private lateinit var body: LinearLayout
    private var months = 3
    private val chips = mutableMapOf<Int, TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        window.statusBarColor = Color.TRANSPARENT
        if (!ui.dark) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(28))
        }
        root.addView(text("🧹 안 쓰는 앱 정리", 25f, ui.text, true))
        root.addView(text("오랫동안 열지 않은 앱을 찾아서 지울 수 있어요.\n삭제는 안드로이드 확인창에서 '확인'을 눌러야만 돼요.", 14f, ui.sub).apply {
            setPadding(0, ui.dp(6), 0, ui.dp(14)); setLineSpacing(0f, 1.25f)
        })

        // 기간 선택
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            listOf(1, 3, 6).forEach { m ->
                val chip = text("${m}개월 이상", 15f, ui.text, true).apply {
                    gravity = Gravity.CENTER
                    setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10))
                    setOnClickListener { months = m; load() }
                }
                chips[m] = chip
                addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = ui.dp(8) })
            }
        })

        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(body, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ui.dp(14) })

        val scroll = ScrollView(this).apply { background = ui.gradient(ui.bgTop, ui.bg); addView(root) }
        ui.fitSystemBars(scroll)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        load()   // 삭제하고 돌아오면 목록 다시 계산
    }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(APP_OPS_SERVICE) as AppOpsManager
        @Suppress("DEPRECATION")
        val mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun load() {
        chips.forEach { (m, v) ->
            val on = m == months
            v.setTextColor(if (on) Color.WHITE else ui.text)
            v.background = ui.round(if (on) ui.accent else ui.card, 20)
        }
        body.removeAllViews()

        if (!hasUsageAccess()) {
            body.addView(LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                ui.card(this, ui.tipBg)
                setPadding(ui.dp(20), ui.dp(18), ui.dp(20), ui.dp(18))
                addView(text("🔐 사용 기록 접근을 한 번만 허용해 주세요", 17f, ui.text, true))
                addView(text("앱을 마지막으로 언제 썼는지 알려면 이 권한이 필요해요.\n" +
                    "다음 화면 목록에서 '광고알림 차단'을 찾아 켜고 돌아오세요.\n" +
                    "이 정보는 폰 안에서만 쓰고 밖으로 보내지 않아요.", 14f, ui.sub).apply {
                    setPadding(0, ui.dp(8), 0, ui.dp(12)); setLineSpacing(0f, 1.25f)
                })
                addView(text("허용하러 가기", 17f, Color.WHITE, true).apply {
                    gravity = Gravity.CENTER; setPadding(0, ui.dp(14), 0, ui.dp(14))
                    ui.pressable(this, ui.accent, 16)
                    setOnClickListener {
                        runCatching { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:$packageName"))) }
                            .onFailure { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    }
                })
            })
            return
        }

        val items = findUnused(months)
        val total = items.sumOf { it.size }
        body.addView(text(
            if (items.isEmpty()) "${months}개월 이상 안 쓴 앱이 없어요 👍"
            else "${months}개월 이상 안 쓴 앱 ${items.size}개" + (if (total > 0) " · 합계 ${Formatter.formatShortFileSize(this, total)}" else ""),
            17f, ui.text, true).apply { setPadding(ui.dp(4), 0, 0, ui.dp(10)) })
        if (items.isEmpty()) return

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            ui.card(this); setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(4))
        }
        items.forEachIndexed { i, it ->
            if (i > 0) card.addView(View(this).apply { setBackgroundColor(ui.line) }, LinearLayout.LayoutParams(MATCH_PARENT, 1))
            card.addView(row(it))
        }
        body.addView(card)
        body.addView(text("※ 마지막 사용 기록은 폰이 보관하는 기간까지만 알 수 있어요. '기록 없음'은 그 기간 동안 한 번도 안 열었다는 뜻이에요.",
            12.5f, ui.sub).apply { setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0); setLineSpacing(0f, 1.2f) })
    }

    private fun findUnused(months: Int): List<Item> {
        val now = System.currentTimeMillis()
        val cutoff = now - TimeUnit.DAYS.toMillis(30L * months)
        val usm = getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager
        // 최근 2년 사용 기록에서 앱별 마지막 사용 시각
        val last = runCatching {
            usm.queryAndAggregateUsageStats(now - TimeUnit.DAYS.toMillis(730), now)
                .mapValues { maxOf(it.value.lastTimeUsed, if (android.os.Build.VERSION.SDK_INT >= 29) it.value.lastTimeVisible else 0L) }
        }.getOrDefault(emptyMap())

        val pm = packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val ssm = getSystemService(StorageStatsManager::class.java)
        return pm.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { ai ->
                ai.packageName != packageName &&
                    (ai.flags and ApplicationInfo.FLAG_SYSTEM) == 0 &&
                    runCatching { pm.getPackageInfo(ai.packageName, 0).firstInstallTime }.getOrDefault(now) < cutoff &&
                    (last[ai.packageName] ?: 0L) < cutoff
            }
            .map { ai ->
                val size = runCatching {
                    val st = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, ai.packageName, Process.myUserHandle())
                    st.appBytes + st.dataBytes + st.cacheBytes
                }.getOrDefault(0L)
                Item(ai.packageName, ai.loadLabel(pm).toString(), runCatching { ai.loadIcon(pm) }.getOrNull(),
                    last[ai.packageName] ?: 0L, size)
            }
            .sortedBy { it.lastUsed }   // 오래 안 쓴 순
    }

    private fun ago(t: Long): String {
        if (t <= 0L) return "사용 기록 없음"
        val days = TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - t)
        return when {
            days >= 365 -> "${days / 365}년 전 사용"
            days >= 30 -> "${days / 30}개월 전 사용"
            else -> "${days}일 전 사용"
        }
    }

    private fun row(it: Item) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPadding(0, ui.dp(12), 0, ui.dp(12))
        addView(ImageView(this@UnusedAppsActivity).apply { setImageDrawable(it.icon) }, LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)))
        addView(LinearLayout(this@UnusedAppsActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(12), 0, ui.dp(8), 0)
            addView(text(it.label, 16f, ui.text, true).apply { maxLines = 1 })
            val sz = if (it.size > 0) " · ${Formatter.formatShortFileSize(this@UnusedAppsActivity, it.size)}" else ""
            addView(text(ago(it.lastUsed) + sz, 13f, ui.sub))
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(text("삭제", 15f, ui.red, true).apply {
            gravity = Gravity.CENTER
            setPadding(ui.dp(16), ui.dp(9), ui.dp(16), ui.dp(9))
            ui.pressable(this, ui.redBg, 14)
            setOnClickListener { _ ->
                runCatching { startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${it.pkg}"))) }
                    .onFailure { Toast.makeText(this@UnusedAppsActivity, "이 앱은 여기서 지울 수 없어요", Toast.LENGTH_SHORT).show() }
            }
        })
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }
}
