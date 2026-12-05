package com.college.lostandfound

import java.util.Locale
import kotlin.math.abs

data class MatchCandidate(
    val item: FoundItem,
    val score: Int,
    val percent: Int,
    val flags: Int
)

data class LostMatchGroup(
    val lost: LostReport,
    val candidates: List<MatchCandidate>
)

/**
 * Exact Kotlin port of c_matcher/matcher.c:
 *  - Lexical synonym canonicalization
 *  - 2D Euclidean spatial distance decay (d^2 <= 2025 / 16900)
 *  - Multi-factor similarity threshold (>= 75%, i.e. 9/12 points)
 */
object CampusMatcher {
    private const val MAX_SCORE = 12
    private const val MIN_SCORE = 9
    private const val TOP_K = 3
    private const val WEEK_MINUTES = 10080L
    private const val MAX_TOKENS = 32
    private const val EXACT_RADIUS_SQ = 2025
    private const val NEARBY_RADIUS_SQ = 16900

    private val SYNONYMS = mapOf(
        "mobile" to "phone", "cellphone" to "phone", "smartphone" to "phone",
        "handset" to "phone", "iphone" to "phone", "android" to "phone",
        "specs" to "glasses", "spectacles" to "glasses", "shades" to "glasses",
        "eyeglasses" to "glasses", "goggles" to "glasses",
        "earbuds" to "earphones", "airpods" to "earphones", "headphones" to "earphones",
        "headset" to "earphones", "earpiece" to "earphones", "pods" to "earphones",
        "backpack" to "bag", "rucksack" to "bag", "knapsack" to "bag",
        "satchel" to "bag", "pouch" to "bag",
        "pendrive" to "drive", "flashdrive" to "drive", "thumbdrive" to "drive", "usbdrive" to "drive",
        "badge" to "idcard", "hallticket" to "idcard", "identitycard" to "idcard", "idbadge" to "idcard",
        "purse" to "wallet", "billfold" to "wallet", "moneybag" to "wallet", "clutch" to "wallet",
        "flask" to "bottle", "sipper" to "bottle", "waterbottle" to "bottle", "thermos" to "bottle",
        "calci" to "calculator", "casio" to "calculator", "scientificcalculator" to "calculator",
        "smartwatch" to "watch", "timepiece" to "watch", "wristwatch" to "watch",
        "fastrack" to "watch", "fitbit" to "watch",
        "adapter" to "charger", "powerbank" to "charger", "cable" to "charger", "cord" to "charger",
        "parasol" to "umbrella", "brolly" to "umbrella", "rainshade" to "umbrella",
        "keychain" to "keys", "bikekey" to "keys", "scootykey" to "keys", "keyring" to "keys",
        "notebook" to "laptop", "macbook" to "laptop", "computer" to "laptop", "thinkpad" to "laptop"
    )

    fun zoneAt(x: Int, y: Int): String {
        return AppConstants.ZONES.firstOrNull { z ->
            x >= z.x && x <= z.x + z.w && y >= z.y && y <= z.y + z.h
        }?.name ?: "Campus grounds"
    }

    private fun extractWords(text: String): List<String> {
        val out = ArrayList<String>()
        val matches = Regex("[a-z]{3,}").findAll(text.lowercase(Locale.ROOT))
        for (m in matches) {
            val raw = m.value.take(31)
            val canon = SYNONYMS[raw] ?: raw
            if (canon !in out && out.size < MAX_TOKENS) {
                out.add(canon)
            }
        }
        return out
    }

    private fun spatialScore(x1: Int, y1: Int, x2: Int, y2: Int, sameZone: Boolean): Int {
        if (x1 > 0 && x2 > 0) {
            val dx = x1 - x2
            val dy = y1 - y2
            val d2 = dx * dx + dy * dy
            return when {
                d2 <= EXACT_RADIUS_SQ -> 2
                d2 <= NEARBY_RADIUS_SQ -> 1
                sameZone -> 1
                else -> 0
            }
        }
        return if (sameZone) 2 else 0
    }

    fun findMatches(openReports: List<LostReport>, availableItems: List<FoundItem>): List<LostMatchGroup> {
        val itemTokens = availableItems.map { extractWords("${it.desc} ${it.privateNote}") }
        val groups = ArrayList<LostMatchGroup>()

        for (lost in openReports) {
            val lw = extractWords(lost.desc)
            val lostMin = (if (lost.whenTs > 0) lost.whenTs else AppConstants.parseDateMillis(lost.whenStr, lost.ts)) / 60_000L

            val cands = availableItems.mapIndexedNotNull { idx, it ->
                val sameCat = if (lost.cat == it.cat) 1 else 0
                val sameLoc = lost.zone == it.loc && lost.zone != "Not specified"
                val foundMin = (if (it.foundAt > 0) it.foundAt else AppConstants.parseDateMillis(it.date)) / 60_000L
                val withinWeek = if (abs(lostMin - foundMin) <= WEEK_MINUTES) 1 else 0
                val iw = itemTokens[idx]
                val shared = minOf(3, lw.count { w -> w in iw })
                val locScore = spatialScore(lost.x ?: 0, lost.y ?: 0, it.x ?: 0, it.y ?: 0, sameLoc)
                val s = sameCat * 3 + locScore + withinWeek + shared * 2
                if (s < MIN_SCORE) return@mapIndexedNotNull null

                var w = 0
                if (sameCat == 1) w = w or 1
                if (locScore == 2) w = w or 2 else if (locScore == 1) w = w or 16
                if (withinWeek == 1) w = w or 4
                if (shared > 0) w = w or 8
                w = w or (shared shl 5)

                val pct = ((s * 100 + MAX_SCORE / 2) / MAX_SCORE).coerceIn(0, 100)
                MatchCandidate(item = it, score = s, percent = pct, flags = w)
            }.sortedByDescending { it.score }.take(TOP_K)

            if (cands.isNotEmpty()) {
                groups.add(LostMatchGroup(lost = lost, candidates = cands))
            }
        }
        return groups
    }

    fun whyText(w: Int): String {
        val parts = ArrayList<String>()
        if ((w and 1) != 0) parts.add("Same category")
        if ((w and 2) != 0) parts.add("Same spot/zone") else if ((w and 16) != 0) parts.add("Nearby zone (+1)")
        if ((w and 4) != 0) parts.add("Found within 7 days")
        if ((w and 8) != 0) {
            val cnt = w shr 5
            parts.add("$cnt matching keyword/synonym${if (cnt > 1) "s" else ""}")
        }
        return parts.joinToString(" · ")
    }
}
