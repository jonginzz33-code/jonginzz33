package com.jonginzz.adblock

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.UpdateAvailability
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var ui: Ui
    private lateinit var statusCard: LinearLayout
    private lateinit var statusIcon: ImageView
    private lateinit var statusTitle: TextView
    private lateinit var statusCount: TextView
    private lateinit var statusSub: TextView
    private lateinit var permBtn: TextView
    private lateinit var toggleRow: LinearLayout
    private lateinit var toggle: Switch
    private lateinit var batteryCard: LinearLayout
    private lateinit var recentBox: LinearLayout
    private val tileValues = mutableMapOf<String, TextView>()
    private var askedBattery = false

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        runOnUiThread { refresh() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this)
        window.statusBarColor = Color.TRANSPARENT
        if (!ui.dark) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(28))
        }

        // ── 머리: [⟳] 광고알림 차단 ............ [마스코트] ──
        root.addView(FrameLayout(this).apply {
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = "⟳"; textSize = 22f; setTypeface(null, Typeface.BOLD)
                    setTextColor(ui.accent); gravity = Gravity.CENTER
                    contentDescription = "새로고침 및 업데이트 확인"
                    ui.pressable(this, ui.card, 26); elevation = ui.dp(2).toFloat()
                    setOnClickListener { refreshAndUpdate() }
                }, LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)))
                addView(TextView(this@MainActivity).apply {
                    val t = "광고알림 차단"
                    text = SpannableString(t).apply {
                        setSpan(ForegroundColorSpan(ui.accent), 5, t.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    textSize = 26f; setTypeface(null, Typeface.BOLD); setTextColor(ui.text)
                    setPadding(ui.dp(14), 0, 0, 0)
                })
            }, FrameLayout.LayoutParams(WRAP_CONTENT, ui.dp(52), Gravity.START or Gravity.CENTER_VERTICAL))
            addView(ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.mascot)
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                background = ui.round(ui.accent, 26)
                elevation = ui.dp(4).toFloat()
            }, FrameLayout.LayoutParams(ui.dp(92), ui.dp(92), Gravity.END or Gravity.CENTER_VERTICAL))
        }, LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(104)))

        // ── 상태 카드 ──
        statusCard = vbox().apply { setPadding(ui.dp(22), ui.dp(20), ui.dp(22), ui.dp(16)) }
        statusIcon = ImageView(this).apply { setImageResource(R.drawable.ic_shield_check) }
        statusTitle = text("", 26f, ui.text, bold = true).apply { setPadding(ui.dp(14), 0, 0, 0) }
        statusCount = text("", 19f, ui.text, bold = true).apply { setPadding(0, ui.dp(14), 0, 0) }
        statusSub = text("", 14f, ui.sub).apply { setPadding(0, ui.dp(4), 0, 0) }
        permBtn = bigButton("알림 접근 권한 허용하기", ui.red, ui.red) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }.apply { (layoutParams as LinearLayout.LayoutParams).topMargin = ui.dp(14) }
        toggle = Switch(this).apply {
            isChecked = Prefs.isEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, on -> Prefs.setEnabled(this@MainActivity, on); refresh() }
        }
        toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ui.dp(14), 0, 0)
            addView(text("광고 자동 삭제", 17f, ui.text, bold = true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(toggle)
        }
        statusCard.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(statusIcon, LinearLayout.LayoutParams(ui.dp(46), ui.dp(46)))
            addView(statusTitle)
        })
        listOf(statusCount, statusSub, permBtn, toggleRow).forEach(statusCard::addView)
        root.addView(statusCard, block())

        // ── 배터리 안내 (필요할 때만) ──
        batteryCard = vbox().apply {
            ui.card(this, ui.tipBg)
            setPadding(ui.dp(20), ui.dp(18), ui.dp(20), ui.dp(18))
            addView(text("🔋 꺼지지 않게 한 번만 설정해 주세요", 17f, ui.text, bold = true))
            addView(text("삼성폰은 배터리 절약 때문에 이 앱을 가끔 잠재워요.\n" +
                "아래 버튼 → '배터리' → '제한 없음'을 고르고 돌아오세요.", 14f, ui.sub).apply {
                setPadding(0, ui.dp(8), 0, ui.dp(12)); setLineSpacing(0f, 1.25f)
            })
            addView(bigButton("배터리 설정 열기", Color.WHITE, ui.accent) { openBatterySettings() })
        }
        root.addView(batteryCard, block(top = 12))

        // ── 지금 지우기 버튼 (그라데이션 + ›) ──
        root.addView(FrameLayout(this).apply {
            background = ui.gradient(ui.accent, ui.accentDark, 30, vertical = false)
            elevation = ui.dp(4).toFloat()
            isClickable = true
            foreground = android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(Color.argb(50, 255, 255, 255)), null, ui.round(Color.WHITE, 30))
            setOnClickListener { sweepNow() }
            addView(text("🧹  알림창 광고 지금 지우기", 19f, Color.WHITE, bold = true).apply { gravity = Gravity.CENTER },
                FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(text("›", 30f, Color.WHITE, bold = true).apply { setPadding(0, 0, ui.dp(22), ui.dp(4)) },
                FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
        }, LinearLayout.LayoutParams(MATCH_PARENT, ui.dp(66)).apply { topMargin = ui.dp(14) })

        // ── 최근 지운 알림 ──
        recentBox = vbox().apply { ui.card(this); setPadding(ui.dp(18), ui.dp(14), ui.dp(18), ui.dp(8)) }
        root.addView(recentBox, block(top = 16))

        // ── 설정 (2열 타일) ──
        val settings = vbox().apply { ui.card(this); setPadding(ui.dp(14), ui.dp(16), ui.dp(14), ui.dp(14)) }
        settings.addView(text("⚙️  설정", 19f, ui.text, bold = true).apply { setPadding(ui.dp(6), 0, 0, ui.dp(10)) })
        val tiles = listOf(
            Tile("log", "📊", "#E6F0FF", "차단 기록", "지운 내역 보기") { showAllLog(Prefs.log(this)) },
            Tile("kw", "🔤", "#E9F7EE", "차단 키워드", "지울 단어 설정") { editKeywords() },
            Tile("allow", "✅", "#E9F7EE", "예외 앱 관리", "절대 안 지울 앱") {
                startActivity(Intent(this, AppsActivity::class.java).putExtra(AppsActivity.EXTRA_MODE, AppsActivity.MODE_ALLOW))
            },
            Tile("block", "🚫", "#FDECEC", "앱 통째로 차단", "알림 전부 지울 앱") {
                startActivity(Intent(this, AppsActivity::class.java))
            },
            Tile("badge", "🔴", "#FDECEC", "아이콘 숫자", "지운 개수 표시") { toggleBadge() },
            Tile("unused", "🧹", "#FFF3D6", "안 쓰는 앱 정리", "3개월 넘게 안 쓴 앱") {
                startActivity(Intent(this, UnusedAppsActivity::class.java))
            },
            Tile("info", "ℹ️", "#F0EBFF", "앱 정보", "버전 및 안내") { showInfo() },
        )
        tiles.chunked(2).forEach { pair ->
            settings.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                pair.forEachIndexed { i, t ->
                    addView(tileView(t), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                        if (i == 0) rightMargin = ui.dp(5) else leftMargin = ui.dp(5)
                        bottomMargin = ui.dp(10)
                    })
                }
            })
        }
        root.addView(settings, block(top = 16))

        // ── 팁 배너 ──
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            ui.pressable(this, ui.tipBg, 22); elevation = ui.dp(2).toFloat()
            setPadding(ui.dp(18), ui.dp(16), ui.dp(16), ui.dp(16))
            setOnClickListener { showTips() }
            addView(text("💡", 26f, ui.text).apply { setPadding(0, 0, ui.dp(12), 0) })
            addView(vbox().apply {
                addView(text("광고가 아예 안 오게 하려면?", 16f, ui.text, bold = true))
                addView(text("앱별 마케팅 수신 끄는 방법 보기", 13f, ui.sub))
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(text("›", 26f, ui.sub, bold = true))
        }, block(top = 16))

        val scroll = ScrollView(this).apply {
            background = ui.gradient(ui.bgTop, ui.bg)
            clipToPadding = true
            addView(root)
        }
        ui.fitSystemBars(scroll)
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        getSharedPreferences("adblock", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefListener)
        Badge.clear(this)
        refresh()
    }

    override fun onPause() {
        super.onPause()
        getSharedPreferences("adblock", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefListener)
    }

    // ───────── 화면 갱신 ─────────

    private fun refresh() {
        val ok = hasPermission()
        val on = Prefs.isEnabled(this)
        val log = Prefs.log(this)
        val today = SimpleDateFormat("MM/dd", Locale.KOREA).format(Date())
        val todayCount = log.count { it.startsWith(today) }
        val total = Prefs.count(this)

        when {
            !ok -> {
                ui.card(statusCard, ui.redBg)
                statusIcon.setImageResource(R.drawable.ic_shield_check); statusIcon.alpha = 0.35f
                statusTitle.text = "권한이 필요해요"; statusTitle.setTextColor(ui.red)
                statusCount.text = "아래 버튼 → '광고알림 차단' 켜기"
                statusSub.text = "알림을 읽을 수 있어야 광고를 지울 수 있어요"
            }
            !on -> {
                ui.card(statusCard, ui.greyBg)
                statusIcon.alpha = 0.35f
                statusTitle.text = "꺼져 있어요"; statusTitle.setTextColor(ui.grey)
                statusCount.text = "지금은 광고를 지우지 않아요"
                statusSub.text = "오른쪽 스위치를 켜면 다시 지워요"
            }
            else -> {
                ui.card(statusCard, ui.greenBg)
                statusIcon.alpha = 1f
                statusTitle.text = "광고 차단 중"; statusTitle.setTextColor(ui.green)
                statusCount.text = "오늘 ${todayCount}개 · 전체 ${total}개 지웠어요"
                statusSub.text = "광고 알림이 오면 바로 차단해요"
            }
        }
        permBtn.visibility = if (ok) View.GONE else View.VISIBLE
        toggleRow.visibility = if (ok) View.VISIBLE else View.GONE
        if (toggle.isChecked != on) toggle.isChecked = on

        val needBattery = ok && !isBatteryUnrestricted()
        batteryCard.visibility = if (needBattery) View.VISIBLE else View.GONE
        if (needBattery && !askedBattery) {
            askedBattery = true
            AlertDialog.Builder(this)
                .setTitle("🔋 한 가지만 더 설정해 주세요")
                .setMessage("삼성폰은 배터리 절약 때문에 이 앱을 가끔 잠재워서 광고가 안 지워질 수 있어요.\n\n" +
                    "다음 화면에서 '배터리' → '제한 없음'을 고르고 뒤로 돌아오면 끝이에요.")
                .setPositiveButton("설정하러 가기") { _, _ -> openBatterySettings() }
                .setNegativeButton("나중에", null)
                .show()
        }

        // 최근 지운 알림
        recentBox.removeAllViews()
        recentBox.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, ui.dp(6))
            addView(text("🕘  최근 지운 알림", 19f, ui.text, bold = true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (log.isNotEmpty()) addView(text("전체보기 ›", 14f, ui.sub).apply {
                setPadding(ui.dp(10), ui.dp(6), 0, ui.dp(6)); setOnClickListener { showAllLog(log) }
            })
        })
        if (log.isEmpty()) {
            recentBox.addView(text("아직 지운 광고가 없어요.\n광고가 오면 여기에 쌓여요.", 15f, ui.sub).apply {
                gravity = Gravity.CENTER; setPadding(0, ui.dp(18), 0, ui.dp(22)); setLineSpacing(0f, 1.25f)
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        } else {
            log.take(MAX_RECENT).forEach { line ->
                recentBox.addView(View(this).apply { setBackgroundColor(ui.line) }, LinearLayout.LayoutParams(MATCH_PARENT, 1))
                recentBox.addView(recentRow(line))
            }
        }

        tileValues["kw"]?.text = "${Prefs.keywords(this).size}개"
        tileValues["allow"]?.text = "${Prefs.allowedApps(this).size}개"
        tileValues["block"]?.text = "${Prefs.blockedApps(this).size}개"
        tileValues["badge"]?.text = if (Prefs.badgeEnabled(this)) "켜짐" else "꺼짐"
        tileValues["log"]?.text = "${log.size}개"
    }

    private fun hasPermission(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(this, AdBlockService::class.java)
        return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
    }

    private fun isBatteryUnrestricted(): Boolean =
        (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)

    // ───────── 동작 ─────────

    private fun sweepNow() {
        val s = AdBlockService.instance
        if (s == null) toast("먼저 알림 접근 권한을 허용해 주세요")
        else {
            val before = Prefs.count(this)
            s.sweep()
            val n = Prefs.count(this) - before
            toast(if (n > 0) "광고 ${n}개를 지웠어요" else "지울 광고가 없어요")
        }
    }

    private fun refreshAndUpdate() {
        refresh()
        AdBlockService.instance?.sweep()
        val current = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: ""
        val mgr = AppUpdateManagerFactory.create(this)
        toast("새 버전 확인 중…")
        mgr.appUpdateInfo
            .addOnSuccessListener { info ->
                val avail = info.updateAvailability()
                if ((avail == UpdateAvailability.UPDATE_AVAILABLE ||
                        avail == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) &&
                    info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)) {
                    @Suppress("DEPRECATION")
                    mgr.startUpdateFlowForResult(info, AppUpdateType.IMMEDIATE, this, REQ_UPDATE)
                } else toast("최신 버전이에요 ($current)")
            }
            .addOnFailureListener { toast("업데이트 확인 실패 — Play 스토어에서 직접 확인해 주세요") }
    }

    private fun openBatterySettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        toast("'배터리' → '제한 없음'을 골라 주세요")
    }

    private fun toggleBadge() {
        val on = !Prefs.badgeEnabled(this)
        Prefs.setBadgeEnabled(this, on)
        if (!on) Badge.clear(this)
        else if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        toast(if (on) "아이콘 숫자 표시를 켰어요 (알림창에 조용한 알림이 생겨요)" else "아이콘 숫자 표시를 껐어요")
        refresh()
    }

    private fun editKeywords() {
        val box = EditText(this).apply {
            setText(Prefs.keywords(this@MainActivity).joinToString("\n"))
            minLines = 5; textSize = 17f; gravity = Gravity.TOP
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ui.dp(22), ui.dp(6), ui.dp(22), 0)
            addView(TextView(this@MainActivity).apply { text = "한 줄에 하나씩 적어요. 띄어쓰기는 무시해요.\n카톡 대화방 이름(예: 해루FAM)을 넣으면 그 방 알림도 지워요."; textSize = 14f })
            addView(box)
        }
        AlertDialog.Builder(this)
            .setTitle("차단 키워드").setView(wrap)
            .setPositiveButton("저장") { _, _ ->
                Prefs.setKeywords(this, box.text.lines().map { it.trim() }.filter { it.isNotEmpty() })
                toast("저장했어요"); refresh()
            }
            .setNeutralButton("기본값") { _, _ ->
                Prefs.setKeywords(this, Prefs.DEFAULT_KEYWORDS); toast("기본값으로 되돌렸어요"); refresh()
            }
            .setNegativeButton("취소", null).show()
    }

    private fun showAllLog(log: List<String>) {
        if (log.isEmpty()) { toast("아직 지운 광고가 없어요"); return }
        AlertDialog.Builder(this)
            .setTitle("지운 알림 ${log.size}개")
            .setItems(log.map { it.replace(Regex("""\[(.*?)\|[^\]]*]"""), "[$1]") }.toTypedArray(), null)
            .setPositiveButton("닫기", null)
            .setNeutralButton("기록 지우기") { _, _ -> Prefs.clearLog(this); refresh() }
            .show()
    }

    /** 광고 하나를 눌렀을 때: 그 앱의 광고 알림을 끄는 방법들 */
    private fun showAdActions(app: String, pkg: String, channel: String, body: String) {
        var dlg: AlertDialog? = null
        val box = vbox().apply { setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(8)) }
        box.addView(text(body, 13.5f, ui.sub).apply {
            maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END
            background = ui.round(ui.greyBg, 12); setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
        })
        fun action(icon: String, title: String, desc: String, color: Int, run: () -> Unit) {
            box.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                ui.pressable(this, if (ui.dark) ui.greyBg else Color.parseColor("#F6F8FC"), 16)
                setPadding(ui.dp(14), ui.dp(13), ui.dp(12), ui.dp(13))
                setOnClickListener { dlg?.dismiss(); run() }
                addView(text(icon, 22f, ui.text).apply { setPadding(0, 0, ui.dp(12), 0) })
                addView(vbox().apply {
                    addView(text(title, 16f, color, bold = true))
                    addView(text(desc, 12.5f, ui.sub))
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(text("›", 22f, ui.sub, bold = true))
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ui.dp(10) })
        }

        // 1) 추천: 앱 안에서 마케팅 수신거부 — 광고만 끊기고 일반 알림은 그대로
        val hint = AdMatcher.optOutHint(body)
        action("📲", "${app} 앱에서 수신거부  ·  추천", (hint ?: "앱 설정 → 마케팅/광고 수신 동의 끄기") + "\n광고만 끊기고 송금·결제 같은 일반 알림은 그대로예요", ui.accent) {
            packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) } ?: toast("이 앱은 열 수 없어요")
            toast(hint ?: "설정에서 '마케팅·광고 수신 동의'를 꺼 주세요")
        }
        // 2) 알림 종류(채널) 끄기 — 그 채널로 광고만 왔을 때만 권함
        val mixed = channel.isNotEmpty() && "$pkg|$channel" in Prefs.mixedChannels(this)
        when {
            channel.isEmpty() -> action("🔕", "광고 알림 종류만 끄기",
                "알림 설정에서 '광고·혜택·이벤트' 항목만 꺼 주세요\n※ 일반 알림 항목은 끄지 마세요", ui.text) {
                openChannelSettings(pkg, ""); toast("'광고·혜택·이벤트' 항목만 꺼 주세요")
            }
            mixed -> action("⛔", "이 종류 알림 끄기 (권하지 않음)",
                "이 종류로 일반 알림도 왔어요. 끄면 일반 알림까지 꺼져요", ui.grey) {
                toast("이 종류엔 일반 알림도 섞여 있어요. 앱에서 수신거부를 써 주세요")
            }
            else -> action("🔕", "광고 알림 종류만 끄기",
                "지금까지 이 종류로는 광고만 왔어요. 스위치 하나만 끄면 돼요", ui.text) {
                openChannelSettings(pkg, channel); toast("켜져 있는 스위치를 꺼 주세요")
            }
        }
        // 3) 이 앱 알림 전부 지우기 / 4) 이 앱은 지우지 않기
        action("🚫", "이 앱 알림 전부 지우기", "광고가 아니어도 ${app} 알림은 모두 지워요", ui.red) {
            Prefs.setBlockedApps(this, Prefs.blockedApps(this) + pkg)
            Prefs.setAllowedApps(this, Prefs.allowedApps(this) - pkg)
            toast("${app} 알림을 모두 지울게요"); refresh()
        }
        action("✅", "이 앱은 지우지 않기", "${app} 알림은 광고 문구가 있어도 남겨요", ui.green) {
            Prefs.setAllowedApps(this, Prefs.allowedApps(this) + pkg)
            Prefs.setBlockedApps(this, Prefs.blockedApps(this) - pkg)
            toast("${app}은(는) 예외 앱이 됐어요"); refresh()
        }
        box.addView(text("※ 일반 알림은 끄지 않아요. '알림 종류 끄기'는 그 종류로 광고만 온 게 확인됐을 때만 권해요.",
            12f, ui.sub).apply { setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0); setLineSpacing(0f, 1.2f) })

        val icon = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
        dlg = AlertDialog.Builder(this)
            .setTitle("$app 광고 알림 끄기")
            .apply { if (icon != null) setIcon(icon) }
            .setView(ScrollView(this).apply { addView(box) })
            .setNegativeButton("닫기", null)
            .show()
    }

    /** 그 앱의 특정 알림 채널 설정 화면 (채널을 모르면 앱 알림 설정 화면) */
    private fun openChannelSettings(pkg: String, channel: String) {
        val i = if (channel.isNotEmpty())
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, pkg).putExtra(Settings.EXTRA_CHANNEL_ID, channel)
        else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
        runCatching { startActivity(i) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)) }
        }
    }

    private fun showTips() {
        AlertDialog.Builder(this)
            .setTitle("💡 광고가 아예 안 오게 하려면")
            .setMessage("• 광고 알림 맨 아래 '※ 수신거부: …' 안내를 따라 그 앱의 마케팅(광고) 수신 동의를 끄세요.\n\n" +
                "• 삼성: 광고 알림을 길게 누르기 → 알림 설정 → '혜택·이벤트' 같은 항목만 끄기\n\n" +
                "• 그래도 오는 광고는 이 앱이 도착 즉시 지워요.")
            .setPositiveButton("확인", null).show()
    }

    private fun showInfo() {
        val v = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: ""
        AlertDialog.Builder(this)
            .setTitle("광고알림 차단 $v")
            .setMessage("• '(광고)', '수신거부' 같은 문구가 있는 알림을 도착 즉시 지워요.\n" +
                "• 인터넷 권한이 없어 어떤 정보도 밖으로 나가지 않아요.\n" +
                "• 왼쪽 위 ⟳ 버튼: 새로고침 + 새 버전 업데이트")
            .setPositiveButton("확인", null)
            .setNeutralButton("배터리 설정") { _, _ -> openBatterySettings() }
            .show()
    }

    // ───────── 화면 부품 ─────────

    private class Tile(val key: String, val icon: String, val tint: String, val title: String, val desc: String, val onClick: () -> Unit)

    /** 타일: 위에 아이콘(+오른쪽 숫자), 아래에 제목·설명 — 글자가 잘리지 않게 세로 배치 */
    private fun tileView(t: Tile) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        ui.pressable(this, if (ui.dark) ui.greyBg else Color.parseColor("#F6F8FC"), 18)
        setPadding(ui.dp(14), ui.dp(14), ui.dp(12), ui.dp(14))
        setOnClickListener { t.onClick() }
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            addView(text(t.icon, 20f, ui.text).apply {
                gravity = Gravity.CENTER
                background = ui.round(if (ui.dark) ui.card else Color.parseColor(t.tint), 12)
            }, LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)))
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
            tileValues[t.key] = text("", 13f, ui.accent, bold = true).also { addView(it) }
            addView(text(" ›", 20f, ui.sub, bold = true))
        })
        addView(text(t.title, 16f, ui.text, bold = true).apply { maxLines = 1; setPadding(0, ui.dp(10), 0, 0) })
        addView(text(t.desc, 12.5f, ui.sub).apply { maxLines = 1 })
    }

    private fun recentRow(line: String): View {
        // 형식: "MM/dd HH:mm  [앱이름|패키지] 내용" (옛 기록은 패키지 없음)
        val m = Regex("""^(\S+ \S+)\s+\[(.*?)]\s?(.*)$""").find(line)
        val time = m?.groupValues?.get(1) ?: ""
        val tag = m?.groupValues?.get(2) ?: ""
        val parts = tag.split('|')
        val app = parts[0]
        val pkg = parts.getOrElse(1) { "" }
        val channel = parts.getOrElse(2) { "" }
        val body = m?.groupValues?.get(3) ?: line
        val icon = if (pkg.isNotEmpty()) runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull() else null
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, ui.dp(12), 0, ui.dp(12))
            if (pkg.isNotEmpty()) {
                isClickable = true
                setOnClickListener { showAdActions(app, pkg, channel, m?.groupValues?.get(3) ?: "") }
            }
            addView(if (icon != null) ImageView(this@MainActivity).apply { setImageDrawable(icon) }
                    else text("🔔", 22f, ui.text).apply { gravity = Gravity.CENTER; background = ui.round(ui.greyBg, 12) },
                LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)))
            addView(vbox().apply {
                setPadding(ui.dp(12), 0, ui.dp(8), 0)
                addView(text(app, 16f, ui.text, bold = true).apply { maxLines = 1 })
                addView(text(body, 13f, ui.sub).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(text(time.substringAfter(' '), 13f, ui.sub))
            if (pkg.isNotEmpty()) addView(text(" ›", 20f, ui.sub, bold = true))
        }
    }

    private fun bigButton(label: String, fg: Int, bg: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 17f; setTypeface(null, Typeface.BOLD)
        setTextColor(if (fg == bg) Color.WHITE else fg)
        gravity = Gravity.CENTER
        setPadding(ui.dp(16), ui.dp(15), ui.dp(16), ui.dp(15))
        ui.pressable(this, bg, 16)
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }

    private fun vbox() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun block(top: Int = 0) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ui.dp(top) }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    companion object {
        private const val MAX_RECENT = 4
        private const val REQ_UPDATE = 7001
    }
}
