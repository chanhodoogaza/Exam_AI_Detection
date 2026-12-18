package kr.examguard.radio

import java.security.MessageDigest

/** The radio a signal was heard on. */
enum class Radio(val label: String) { BLE("BLE"), WIFI("Wi-Fi"), BT("BT 클래식") }

/** What a signal most likely is. [phoneClass] marks signals a phone makes: with every phone collected, they should not be here. */
enum class Kind(val label: String, val phoneClass: Boolean = false) {
    PHONE("휴대폰", true),
    TETHER_SOURCE("휴대폰(핫스팟 제공)", true),
    HOTSPOT("핫스팟", true),
    HOTSPOT_MAYBE("핫스팟 가능성"),
    GLASSES("스마트 안경 계열"),
    MIC_VIDEO("무선 마이크·영상 장비"),
    AUDIO("이어폰·오디오"),
    CAMERA_AP("카메라 AP 의심"),
    DIRECT("Wi-Fi Direct"),
    HIDDEN("숨김 네트워크"),
    COMPUTER("컴퓨터·태블릿"),
    WEARABLE("웨어러블"),
    TRACKER("나의 찾기·추적 신호"),
    BEACON("비콘"),
    SMART_HOME("가전·IoT"),
    AP("공유기·AP"),
    OTHER("기타"),
}

enum class Level { NONE, CAUTION, ALERT }

/** One transmitter heard nearby. Mutated only on the main thread. */
class Emitter(val key: String, val radio: Radio, val address: String, val firstSeen: Long) {
    var name: String? = null
    var vendor: String? = null
    var kind: Kind = Kind.OTHER
    var detail: String = ""
    var fingerprint: String = ""
    var channel: String = ""

    var rssi: Int = -100
    var rssiAvg: Float = -100f
    var maxRssi: Int = -127
    var lastSeen: Long = firstSeen
    var seen: Int = 0
    var strongSince: Long = 0

    var isNew: Boolean = false
    var score: Int = 0
    var level: Level = Level.NONE
    var reasons: List<String> = emptyList()
    var loggedLevel: Level = Level.NONE

    /** Recent readings, newest last, for the trend on the find screen. */
    val history = ArrayDeque<Int>()

    fun update(r: Int, now: Long) {
        rssi = r
        rssiAvg = if (seen == 0) r.toFloat() else rssiAvg * 0.65f + r * 0.35f
        if (r > maxRssi) maxRssi = r
        lastSeen = now
        seen++
        history.addLast(r)
        if (history.size > 60) history.removeFirst()
    }

    val label: String
        get() = name?.takeIf { it.isNotBlank() } ?: vendor ?: kind.label

    val addressHash: String get() = sha(address)
}

data class Event(
    val time: Long,
    val level: Level,
    val title: String,
    val kind: Kind?,
    val radio: Radio?,
    val reasons: List<String>,
    val rssi: Int?,
    val addressHash: String?,
)

class Baseline(val takenAt: Long, val keyMax: Map<String, Int>, val fpMax: Map<String, Int>) {
    val size: Int get() = keyMax.size
}

fun sha(s: String): String =
    MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
        .take(5).joinToString("") { "%02x".format(it) }
