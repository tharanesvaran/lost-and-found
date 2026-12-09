package com.college.lostandfound

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class UserRole { STUDENT, ADMIN, MANAGER }

data class AuthUser(
    val uid: String,
    val name: String,
    val email: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long
)

data class UserProfile(
    val uid: String = "",
    val name: String = "",
    val roll: String = "",
    val dept: String = "",
    val year: String = "",
    val phone: String = "",
    val email: String = "",
    val photo: String = "",
    val role: String = "",
    val notifsEnabled: Boolean = true,
    val at: Long = System.currentTimeMillis()
)

data class FoundItem(
    val id: String = "",
    val cat: String = "",
    val desc: String = "",
    val loc: String = "",
    val date: String = "",
    val foundAt: Long = 0L,
    val holdDays: Int = 45,
    val expiresAt: Long = 0L,
    val status: String = "unclaimed",
    val x: Int? = null,
    val y: Int? = null,
    val privateNote: String = "",
    val finder: String = "",
    val finderUid: String = "",
    val storage: String = "",
    val locked: Boolean = false,
    val sensitive: Boolean = false,
    val q1: String = "",
    val a1: String = "",
    val q2: String = "",
    val a2: String = "",
    val disposition: String = "",
    val loggedBy: String = "",
    val returnLogged: Boolean = false
)

data class LostReport(
    val id: String = "",
    val kind: String = "lost",
    val studentId: String = "",
    val name: String = "",
    val roll: String = "",
    val phone: String = "",
    val email: String = "",
    val cat: String = "",
    val desc: String = "",
    val zone: String = "Not specified",
    val x: Int? = null,
    val y: Int? = null,
    val whenStr: String = "",
    val whenTs: Long = 0L,
    val ts: Long = 0L,
    val status: String = "open",
    val resolvedAt: Long = 0L
)

data class ClaimItem(
    val id: String = "",
    val itemId: String = "",
    val itemDesc: String = "",
    val cat: String = "",
    val studentId: String = "",
    val status: String = "requested",
    val ts: Long = 0L,
    val handoverCode: String? = null,
    val failedAttempts: Int = 0,
    val lockedUntil: Long = 0L,
    val codeCreatedAt: Long = 0L,
    val rejectReason: String = ""
)

data class ClaimAnswer(
    val a1: String = "",
    val a2: String = ""
)

data class HandoverRecord(
    val id: String = "",
    val claimId: String = "",
    val itemId: String = "",
    val itemDesc: String = "",
    val roll: String = "",
    val studentName: String = "",
    val by: String = "",
    val idChecked: Boolean = true,
    val codeVerified: Boolean = true,
    val at: Long = 0L
)

data class AdminAllowEntry(
    val email: String,
    val username: String,
    val role: String,
    val at: Long = 0L,
    val isPrimary: Boolean = false
)

data class ReturnEntry(
    val desc: String,
    val at: Long
)

data class BroadcastNotice(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val by: String = "",
    val at: Long = 0L
)

data class NotifHistoryEntry(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val isAlert: Boolean = false,
    val targetTab: String? = null,
    val ts: Long = System.currentTimeMillis(),
    val read: Boolean = false
)

data class MapPick(
    val x: Int,
    val y: Int,
    val zone: String
)

data class CampusZoneDef(
    val name: String,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    val lines: List<String>,
    val isBuilding: Boolean = true,
    val rotateDeg: Float = 0f,
    val isQuad: Boolean = false
)

data class InAppBannerData(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val body: String,
    val isAlert: Boolean = false,
    val targetTab: String? = null
)

object AppConstants {
    const val PRIMARY_MANAGER_EMAIL = "tharanesvaran07@gmail.com"
    const val DAY_MS = 86_400_000L
    const val MAX_ACTIVE_CLAIMS = 3

    val CATEGORIES = listOf(
        "Phone", "Wallet", "Laptop", "Keys", "Bag", "Water bottle",
        "Books / notes", "Earphones", "Watch / jewellery", "Clothing",
        "ID card", "ATM card", "Certificate", "Other"
    )
    val VALUABLES = setOf("Phone", "Wallet", "Laptop", "Watch / jewellery")
    val SENSITIVE = setOf("ID card", "ATM card", "Certificate")
    val YEARS = listOf("1st year", "2nd year", "3rd year", "4th year", "PG / other")
    val DISPOSITIONS = listOf("Donated", "Disposed", "Welfare fund")

    val ZONES = listOf(
        CampusZoneDef("Nachimuthu Polytechnic", 114, 60, 152, 50, listOf("Nachimuthu", "Polytechnic")),
        CampusZoneDef("Block A", 314, 58, 72, 128, listOf("BLOCK A"), rotateDeg = 90f),
        CampusZoneDef("Block B", 318, 206, 68, 28, listOf("Block B")),
        CampusZoneDef("Block C", 124, 204, 146, 128, listOf("BLOCK C"), isQuad = true),
        CampusZoneDef("CS Hall", 12, 166, 72, 74, listOf("CS HALL")),
        CampusZoneDef("Book Depot", 12, 246, 72, 40, listOf("BOOK", "DEPOT")),
        CampusZoneDef("CC Hall", 306, 360, 76, 60, listOf("CC HALL"))
    )

    fun isPrimaryManager(email: String?): Boolean =
        email?.trim()?.lowercase(Locale.ROOT) == PRIMARY_MANAGER_EMAIL

    fun nowIsoLocal(ms: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
        return sdf.format(Date(ms))
    }

    fun parseDateMillis(valStr: String?, fallbackMs: Long = 0L): Long {
        if (!valStr.isNullOrBlank()) {
            val s = valStr.trim()
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm",
                "yyyy-MM-dd HH:mm",
                "yyyy-MM-dd"
            )
            for (p in patterns) {
                try {
                    val sdf = SimpleDateFormat(p, Locale.US)
                    val d = sdf.parse(s.take(p.replace("'", "").length))
                    if (d != null) return d.time
                } catch (_: Exception) {
                }
            }
        }
        return if (fallbackMs > 0L) fallbackMs else System.currentTimeMillis()
    }

    fun formatDateTimeDisplay(valStr: String?, fallbackMs: Long = 0L): String {
        val raw = valStr?.trim().orEmpty()
        val ms = parseDateMillis(raw, fallbackMs)
        if (ms <= 0L) return raw
        val d = Date(ms)
        val dateOnly = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(raw)
        val dateFmt = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(d)
        if (dateOnly && fallbackMs <= 0L) return dateFmt
        val timeFmt = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(d).uppercase(Locale.ENGLISH)
        return "$dateFmt, $timeFmt"
    }

    fun formatCsvDateTime(valStr: String?, fallbackMs: Long = 0L): Pair<String, String> {
        val raw = valStr?.trim().orEmpty()
        val ms = if (raw.isNotBlank()) parseDateMillis(raw, fallbackMs) else fallbackMs
        if (ms <= 0L) return Pair(raw.ifBlank { "-" }, "-")
        val d = Date(ms)
        val dateStr = SimpleDateFormat("dd-MMM-yyyy", Locale.ENGLISH).format(d)
        val dateOnly = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(raw)
        val timeStr = if (dateOnly) "-" else SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(d).uppercase(Locale.ENGLISH)
        return Pair(dateStr, timeStr)
    }
}
