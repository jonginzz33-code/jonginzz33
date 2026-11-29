package com.jonginzz.adblock

/** 알림 텍스트가 광고 키워드를 포함하는지 판단 (공백·대소문자 무시) */
object AdMatcher {
    private val SPACE = Regex("\\s+")
    private fun String.noSpace() = replace(SPACE, "")

    fun isAd(texts: List<CharSequence?>, keywords: List<String>): Boolean {
        val all = texts.joinToString(" ") { it?.toString().orEmpty() }.noSpace()
        return keywords.map { it.noSpace() }.filter { it.isNotEmpty() }
            .any { all.contains(it, ignoreCase = true) }
    }

    /**
     * 광고 문구에서 앱 안 수신거부 경로를 찾는다.
     * 예) "[수신거부:마이쿠팡]" → "마이쿠팡", "※ 수신거부: 전체메뉴 > 설정" → "전체메뉴 > 설정",
     *     "알림 끄기는 토스 앱 설정에서" → "토스 앱 설정"
     */
    fun optOutHint(text: String): String? {
        Regex("""수신\s*거부\s*[:：]?\s*([^\]\)\n·]{2,40})""").find(text)?.let {
            val v = it.groupValues[1].trim().trimEnd('.', ',', ' ')
            if (v.isNotEmpty() && v != "설정에서 변경 가능") return "수신거부: $v"
            if (v.isNotEmpty()) return "수신거부: $v"
        }
        Regex("""알림\s*끄기는\s*(.{2,30}?)에서""").find(text)?.let { return "알림 끄기: ${it.groupValues[1].trim()}" }
        return null
    }
}
