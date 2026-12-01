package com.jonginzz.adblock

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** 지운 광고 하나를 눌렀을 때 뜨는 '광고 알림 끄기' 창 (메인·기록 화면 공용) */
object AdActions {
    private fun tv(a: Activity, t: String, size: Float, color: Int, bold: Boolean = false) = TextView(a).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
    }
    private fun t(a: Activity, msg: String) = Toast.makeText(a, msg, Toast.LENGTH_SHORT).show()

    /** 광고 하나를 눌렀을 때: 그 앱의 광고 알림을 끄는 방법들 */
    fun show(a: Activity, ui: Ui, app: String, pkg: String, channel: String, body: String, onChanged: () -> Unit) {
        var dlg: AlertDialog? = null
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }.apply { setPadding(ui.dp(20), ui.dp(4), ui.dp(20), ui.dp(8)) }
        box.addView(tv(a, body, 13.5f, ui.sub).apply {
            maxLines = 3; ellipsize = android.text.TextUtils.TruncateAt.END
            background = ui.round(ui.greyBg, 12); setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10))
        })
        fun action(icon: String, title: String, desc: String, color: Int, run: () -> Unit) {
            box.addView(LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                ui.pressable(this, if (ui.dark) ui.greyBg else Color.parseColor("#F6F8FC"), 16)
                setPadding(ui.dp(14), ui.dp(13), ui.dp(12), ui.dp(13))
                setOnClickListener { dlg?.dismiss(); run() }
                addView(tv(a, icon, 22f, ui.text).apply { setPadding(0, 0, ui.dp(12), 0) })
                addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }.apply {
                    addView(tv(a, title, 16f, color, bold = true))
                    addView(tv(a, desc, 12.5f, ui.sub))
                }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                addView(tv(a, "›", 22f, ui.sub, bold = true))
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ui.dp(10) })
        }

        // 1) 추천: 앱 안에서 마케팅 수신거부 — 광고만 끊기고 일반 알림은 그대로
        val hint = AdMatcher.optOutHint(body)
        action("📲", "${app} 앱에서 수신거부  ·  추천", (hint ?: "앱 설정 → 마케팅/광고 수신 동의 끄기") + "\n광고만 끊기고 송금·결제 같은 일반 알림은 그대로예요", ui.accent) {
            a.packageManager.getLaunchIntentForPackage(pkg)?.let { a.startActivity(it) } ?: t(a, "이 앱은 열 수 없어요")
            t(a, hint ?: "설정에서 '마케팅·광고 수신 동의'를 꺼 주세요")
        }
        // 2) 알림 종류(채널) 끄기 — 그 채널로 광고만 왔을 때만 권함
        val mixed = channel.isNotEmpty() && "$pkg|$channel" in Prefs.mixedChannels(a)
        when {
            channel.isEmpty() -> action("🔕", "광고 알림 종류만 끄기",
                "알림 설정에서 '광고·혜택·이벤트' 항목만 꺼 주세요\n※ 일반 알림 항목은 끄지 마세요", ui.text) {
                openChannelSettings(a, pkg, ""); t(a, "'광고·혜택·이벤트' 항목만 꺼 주세요")
            }
            mixed -> action("⛔", "이 종류 알림 끄기 (권하지 않음)",
                "이 종류로 일반 알림도 왔어요. 끄면 일반 알림까지 꺼져요", ui.grey) {
                t(a, "이 종류엔 일반 알림도 섞여 있어요. 앱에서 수신거부를 써 주세요")
            }
            else -> action("🔕", "광고 알림 종류만 끄기",
                "지금까지 이 종류로는 광고만 왔어요. 스위치 하나만 끄면 돼요", ui.text) {
                openChannelSettings(a, pkg, channel); t(a, "켜져 있는 스위치를 꺼 주세요")
            }
        }
        // 3) 이 앱 알림 전부 지우기 / 4) 이 앱은 지우지 않기
        action("🚫", "이 앱 알림 전부 지우기", "광고가 아니어도 ${app} 알림은 모두 지워요", ui.red) {
            Prefs.setBlockedApps(a, Prefs.blockedApps(a) + pkg)
            Prefs.setAllowedApps(a, Prefs.allowedApps(a) - pkg)
            t(a, "${app} 알림을 모두 지울게요"); onChanged()
        }
        action("✅", "이 앱은 지우지 않기", "${app} 알림은 광고 문구가 있어도 남겨요", ui.green) {
            Prefs.setAllowedApps(a, Prefs.allowedApps(a) + pkg)
            Prefs.setBlockedApps(a, Prefs.blockedApps(a) - pkg)
            t(a, "${app}은(는) 예외 앱이 됐어요"); onChanged()
        }
        box.addView(tv(a, "※ 일반 알림은 끄지 않아요. '알림 종류 끄기'는 그 종류로 광고만 온 게 확인됐을 때만 권해요.",
            12f, ui.sub).apply { setPadding(ui.dp(4), ui.dp(12), ui.dp(4), 0); setLineSpacing(0f, 1.2f) })

        val icon = runCatching { a.packageManager.getApplicationIcon(pkg) }.getOrNull()
        dlg = AlertDialog.Builder(a)
            .setTitle("$app 광고 알림 끄기")
            .apply { if (icon != null) setIcon(icon) }
            .setView(ScrollView(a).apply { addView(box) })
            .setNegativeButton("닫기", null)
            .show()
    }

    /** 그 앱의 특정 알림 채널 설정 화면 (채널을 모르면 앱 알림 설정 화면) */
    fun openChannelSettings(a: Activity, pkg: String, channel: String) {
        val i = if (channel.isNotEmpty())
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, pkg).putExtra(Settings.EXTRA_CHANNEL_ID, channel)
        else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
        runCatching { a.startActivity(i) }.onFailure {
            runCatching { a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg)) }
        }
    }

}
