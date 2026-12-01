package com.jonginzz.adblock

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.widget.ScrollView
import android.view.View
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowPowerManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 스토어용 실제 화면 캡처. SCREENSHOT_DIR 환경변수가 있을 때만 파일로 저장. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class StoreScreenshotTest {

    private val out = System.getenv("SCREENSHOT_DIR")?.let { File(it).apply { mkdirs() } }

    private fun seed(ctx: Context) {
        Settings.Secure.putString(ctx.contentResolver, "enabled_notification_listeners",
            "${ctx.packageName}/${AdBlockService::class.java.name}")
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        org.robolectric.Shadows.shadowOf(pm).setIgnoringBatteryOptimizations(ctx.packageName, true)
        Prefs.clearLog(ctx)
        val today = SimpleDateFormat("MM/dd", Locale.KOREA).format(Date())
        val sp = ctx.getSharedPreferences("adblock", Context.MODE_PRIVATE)
        val lines = listOf(
            "$today 19:42  [monimo|com.monimo] (광고) 겨울 산장 콘셉트 카페 3곳",
            "$today 18:05  [쿠팡|com.coupang.mobile] (광고) 오늘만 최대 70% 타임딜",
            "$today 12:31  [신한카드|com.shinhancard] (광고) 12월 혜택 미리보기",
            "$today 09:10  [배달앱|com.delivery] [광고] 첫 주문 5,000원 할인 쿠폰",
            "11/26 21:17  [토스|com.toss] (광고) 이번 주 행운 퀴즈 정답은?",
        )
        sp.edit().putString("log", lines.joinToString("\n")).putInt("count", 127).commit()
    }

    private fun seedApps(ctx: Context) {
        val spm = org.robolectric.Shadows.shadowOf(ctx.packageManager)
        val apps = listOf(
            "com.coupang.mobile" to ("쿠팡" to "#E8432E"),
            "com.monimo" to ("monimo" to "#3D7BF0"),
            "com.shinhancard" to ("신한카드" to "#1F4FB5"),
            "com.delivery" to ("배달앱" to "#2BC1BC"),
            "com.kakao.talk" to ("카카오톡" to "#FAE100"),
            "com.naver" to ("네이버" to "#03C75A"),
            "com.toss" to ("토스" to "#2272EB"),
            "com.youtube" to ("YouTube" to "#FF0000"),
            "com.weather" to ("날씨" to "#58A6F0"),
            "com.bank" to ("은행" to "#F2A900"),
        )
        for ((pkg, v) in apps) {
            val (label, color) = v
            val ai = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label; name = label }
            spm.installPackage(PackageInfo().apply {
                packageName = pkg; applicationInfo = ai
                firstInstallTime = System.currentTimeMillis() - 400L * 86_400_000L
            })
            spm.addResolveInfoForIntent(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                ResolveInfo().apply {
                    activityInfo = ActivityInfo().apply {
                        packageName = pkg; name = "$pkg.Main"; applicationInfo = ai; nonLocalizedLabel = label
                    }
                })
            spm.setApplicationIcon(pkg, GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE; cornerRadius = 28f; setColor(Color.parseColor(color))
            })
        }
        Prefs.setBlockedApps(ctx, setOf("com.coupang.mobile", "com.monimo"))
    }

    private fun snap(a: Activity, name: String, scrollToBottom: Boolean = false) {
        val v: View = a.window.decorView
        v.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2340, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1080, 2340)
        if (scrollToBottom) {
            fun find(x: View): ScrollView? = x as? ScrollView
                ?: (x as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).firstNotNullOfOrNull { find(g.getChildAt(it)) } }
            find(v)?.let { it.scrollTo(0, it.getChildAt(0).height) }
        }
        val bmp = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        out?.let { File(it, "$name.png").outputStream().use { o -> bmp.compress(Bitmap.CompressFormat.PNG, 100, o) } }
    }

    @Test fun mainScreen() {
        val ctx = RuntimeEnvironment.getApplication()
        seed(ctx)
        seedApps(ctx)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        snap(a, "main")
    }

    @Test fun settingsScreen() {
        val ctx = RuntimeEnvironment.getApplication()
        seed(ctx)
        seedApps(ctx)
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        snap(a, "settings", scrollToBottom = true)
    }

    @Test fun appsScreen() {
        val ctx = RuntimeEnvironment.getApplication()
        seed(ctx)
        seedApps(ctx)
        val a = Robolectric.buildActivity(AppsActivity::class.java).setup().get()
        snap(a, "apps")
    }

    @Test fun unusedScreen() {
        val ctx = RuntimeEnvironment.getApplication()
        seed(ctx)
        seedApps(ctx)
        val ops = ctx.getSystemService(android.app.AppOpsManager::class.java)
        org.robolectric.Shadows.shadowOf(ops).setMode(
            android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), ctx.packageName,
            android.app.AppOpsManager.MODE_ALLOWED)
        val usm = ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)
        val now = System.currentTimeMillis(); val day = 86_400_000L
        val used = mapOf("com.kakao.talk" to 0L, "com.naver" to 2L, "com.toss" to 5L, "com.youtube" to 1L,
            "com.coupang.mobile" to 200L, "com.weather" to 130L)
        for ((pkg, d) in used) {
            org.robolectric.Shadows.shadowOf(usm).addEvent(
                org.robolectric.shadows.ShadowUsageStatsManager.EventBuilder
                    .buildEvent().setPackage(pkg).setTimeStamp(now - d * day)
                    .setEventType(android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED).build())
        }
        val a = Robolectric.buildActivity(UnusedAppsActivity::class.java).setup().get()
        snap(a, "unused")
    }

    @Test fun logScreen() {
        val ctx = RuntimeEnvironment.getApplication()
        seed(ctx); seedApps(ctx)
        val f = SimpleDateFormat("MM/dd", Locale.KOREA)
        val today = f.format(Date())
        val y = f.format(Date(System.currentTimeMillis() - 86_400_000L))
        val lines = listOf(
            "$today 20:35  [쿠팡|com.coupang.mobile|promo] 발급 가능한 쿠폰이 생겼어요! · (광고) 고객님 21,000원 쿠폰, 와우 가입하면 바로 사용 가능 [수신거부:마이쿠팡]",
            "$today 18:01  [토스|com.toss|event] 🎂 연말 이벤트 참여하면 케이크 드려요! · (광고) 올해의 이벤트 참여하기 👉 *수신거부 : MY>설정",
            "$today 16:51  [쿠팡|com.coupang.mobile|promo] '탐사 파워워시...' 지금 가격 확인 👀 · (광고) 고객님 지금이 좋은 가격이에요! 다시 한번 살펴보세요 [수신거부:마이쿠팡]",
            "$today 16:00  [네이버|com.naver|mail] LG라이프케어 · (광고)[라이프케어] ★역대급 할인★ 무신사 스탠다드 최대 15% 쿠폰 할인",
            "$today 16:00  [네이버|com.naver|mail] LG라이프케어 · (광고)[라이프케어] ★역대급 할인★ 무신사 스탠다드 최대 15% 쿠폰 할인",
            "$y 15:11  [신한카드|com.shinhancard|ad] (광고) 시민패스 서비스 출시 · 시민증 발급받고 우리지역의 소식을 확인해보세요! *수신거부 : 전체>이용약관 및 정책",
            "$y 14:04  [카카오톡|com.kakao.talk|channel] 카카오톡 선물하기 · (광고)오늘 사라지는 선물하기 쿠폰이 있어요!",
        )
        ctx.getSharedPreferences("adblock", Context.MODE_PRIVATE).edit()
            .putString("log", lines.joinToString("\n")).putInt("count", 17).commit()
        val a = Robolectric.buildActivity(LogActivity::class.java).setup().get()
        snap(a, "log")
    }
}
