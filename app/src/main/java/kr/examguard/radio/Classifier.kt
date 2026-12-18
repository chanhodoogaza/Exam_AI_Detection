package kr.examguard.radio

import android.bluetooth.BluetoothClass
import android.bluetooth.le.ScanRecord
import android.content.Context

/**
 * Offline lookup tables (public Bluetooth SIG and IEEE registries, bundled as assets;
 * the TSV files come from RFSentinel's generated vendor database, GPL-3.0).
 */
object Vendors {
    private val company = HashMap<Int, String>(4096)
    private val uuid16 = HashMap<Int, String>(1024)
    private val oui = HashMap<String, String>(60000)
    @Volatile private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        read(ctx, "bt_company.tsv") { k, v -> k.toIntOrNull(16)?.let { company[it] = v } }
        read(ctx, "bt_uuid16.tsv") { k, v -> k.toIntOrNull(16)?.let { uuid16[it] = v } }
        read(ctx, "oui.tsv") { k, v -> oui[k.uppercase()] = v }
        loaded = true
    }

    private fun read(ctx: Context, name: String, put: (String, String) -> Unit) {
        runCatching {
            ctx.assets.open(name).bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    if (line.startsWith("#") || line.isBlank()) return@forEach
                    val tab = line.indexOf('\t')
                    if (tab > 0) put(line.substring(0, tab).trim(), line.substring(tab + 1).trim())
                }
            }
        }
    }

    fun company(id: Int): String? = company[id]
    fun uuid16(id: Int): String? = uuid16[id]

    /** Registrant of a MAC prefix; null for randomized (locally administered) addresses. */
    fun oui(mac: String): String? {
        val hex = mac.replace(":", "").replace("-", "").uppercase()
        if (hex.length < 6 || isRandomMac(mac)) return null
        return oui[hex.take(9)] ?: oui[hex.take(7)] ?: oui[hex.take(6)]
    }
}

/** The locally-administered bit: set on randomized addresses, which phones use for their hotspots. */
fun isRandomMac(mac: String): Boolean {
    val second = mac.getOrNull(1)?.uppercaseChar() ?: return false
    return second in setOf('2', '6', 'A', 'E')
}

object Classifier {

    // Apple Continuity message types (furiousMAC/continuity documentation).
    private val appleTypes = mapOf(
        0x0E to (Kind.TETHER_SOURCE to "애플 인스턴트 핫스팟 제공 신호 (셀룰러 아이폰·아이패드)"),
        0x10 to (Kind.PHONE to "애플 Nearby Info (아이폰·아이패드·맥 활동)"),
        0x0C to (Kind.PHONE to "애플 Handoff (아이폰·맥 사용 중)"),
        0x0F to (Kind.PHONE to "애플 Nearby Action"),
        0x0D to (Kind.PHONE to "애플 Tethering Target"),
        0x05 to (Kind.PHONE to "애플 AirDrop"),
        0x08 to (Kind.PHONE to "애플 Hey Siri"),
        0x07 to (Kind.AUDIO to "AirPods·Beats"),
        0x12 to (Kind.TRACKER to "나의 찾기 (에어태그·꺼진 애플 기기)"),
        0x09 to (Kind.COMPUTER to "AirPlay 대상"),
        0x0A to (Kind.COMPUTER to "AirPlay 소스"),
        0x06 to (Kind.SMART_HOME to "HomeKit"),
        0x02 to (Kind.BEACON to "iBeacon"),
    )
    private val applePriority = listOf(0x0E, 0x10, 0x0C, 0x0F, 0x0D, 0x05, 0x08, 0x07, 0x12, 0x09, 0x0A, 0x06, 0x02)

    // Meta, Meta Technologies, Luxottica, Snap, Vuzix, Even Realities (Bluetooth SIG company IDs).
    private val glassesCompanies = setOf(0x01AB, 0x058E, 0x0D53, 0x03C2, 0x060C, 0x10F9)
    // 16-bit service UUIDs registered to Meta, which its glasses advertise for pairing and its companion app.
    private val glassesServices = setOf(0xFD5F, 0xFEB7, 0xFEB8)

    fun ble(e: Emitter, rec: ScanRecord?) {
        val mfg = rec?.manufacturerSpecificData
        var companyId = -1
        var payload: ByteArray? = null
        if (mfg != null && mfg.size() > 0) {
            companyId = mfg.keyAt(0)
            payload = mfg.valueAt(0)
        }
        val svc = buildList {
            rec?.serviceUuids?.forEach { u -> short16(u.uuid.toString())?.let(::add) }
            rec?.serviceData?.keys?.forEach { u -> short16(u.uuid.toString())?.let(::add) }
        }.distinct().sorted()
        rec?.deviceName?.takeIf { it.isNotBlank() }?.let { e.name = it }

        e.vendor = when {
            companyId >= 0 -> Vendors.company(companyId) ?: "제조사 ID 0x%04X".format(companyId)
            svc.isNotEmpty() -> Vendors.uuid16(svc.first())?.let { "서비스: $it" }
            else -> e.vendor
        }

        var kind = Kind.OTHER
        var detail = ""
        var appleType = -1
        when (companyId) {
            0x004C -> {
                val types = tlvTypes(payload)
                appleType = applePriority.firstOrNull { it in types } ?: types.firstOrNull() ?: -1
                val hit = appleTypes[appleType]
                if (hit != null) { kind = hit.first; detail = hit.second } else { detail = "애플 기기" }
            }
            0x0075 -> { kind = Kind.PHONE; detail = "삼성 기기 광고 (폰·버즈·워치 등)" }
            0x0006 -> { kind = Kind.COMPUTER; detail = "마이크로소프트 기기 (윈도우 PC 등)" }
            0x08AA -> { kind = Kind.MIC_VIDEO; detail = "DJI 기기 (무선 마이크·짐벌·카메라 등)" }
            in glassesCompanies -> { kind = Kind.GLASSES; detail = "스마트 안경 제조사 ID" }
            0x00E0, 0x018E -> { detail = "구글 기기" }
        }
        if (kind == Kind.OTHER) {
            when {
                0xFE2C in svc -> { kind = Kind.AUDIO; detail = "구글 빠른 페어링 액세서리 (이어폰 등)" }
                0xFEF3 in svc -> { kind = Kind.PHONE; detail = "구글 Nearby (안드로이드 기기)" }
                0xFD5A in svc || 0xFD59 in svc -> { kind = Kind.TRACKER; detail = "삼성 스마트태그" }
                0xFEAA in svc -> { kind = Kind.BEACON; detail = "Eddystone 비콘" }
                svc.any { it in glassesServices } -> { kind = Kind.GLASSES; detail = "스마트 안경 제조사 서비스 UUID" }
            }
        }
        if (kind == Kind.OTHER) {
            byName(e.name)?.let { (k, d) -> kind = k; if (detail.isEmpty()) detail = d }
        }
        e.kind = kind
        e.detail = detail
        e.fingerprint = "ble|$companyId|$appleType|${payload?.size ?: -1}|${svc.joinToString(",")}|${e.name ?: ""}"
    }

    /**
     * What the rest of one Wi-Fi scan says about the infrastructure around: SSIDs that a router with a registered
     * (globally administered) address also broadcasts, and the middle bytes of those registered addresses.
     * Routers give their guest, mesh and hidden backhaul networks extra addresses derived from their own by setting the
     * locally-administered bit, so a random-looking address that shares those bytes belongs to a router, not a phone.
     */
    class WifiScene(val infraSsids: Set<String>, val infraCores: Set<String>) {
        companion object {
            fun of(results: List<Pair<String?, String>>): WifiScene {
                val ssids = HashSet<String>()
                val cores = HashSet<String>()
                for ((ssid, bssid) in results) {
                    if (isRandomMac(bssid)) continue
                    clean(ssid).takeIf { it.isNotEmpty() }?.let(ssids::add)
                    core(bssid)?.let(cores::add)
                }
                return WifiScene(ssids, cores)
            }
        }
    }

    /** Bytes 2–5 of a MAC: what a router's derived addresses keep from its own. */
    fun core(mac: String): String? = mac.lowercase().takeIf { it.length >= 14 }?.substring(3, 14)

    private fun clean(ssid: String?): String {
        val s = ssid?.trim()?.removeSurrounding("\"").orEmpty()
        return if (s == "<unknown ssid>") "" else s
    }

    fun wifi(e: Emitter, ssid: String?, bssid: String, freq: Int, caps: String, scene: WifiScene) {
        val s = clean(ssid)
        e.name = s.ifEmpty { null }
        e.vendor = Vendors.oui(bssid) ?: if (isRandomMac(bssid)) "임의 주소(무작위 MAC)" else null
        e.channel = when {
            freq in 2400..2500 -> "2.4GHz"
            freq in 4900..5900 -> "5GHz"
            freq >= 5925 -> "6GHz"
            else -> "${freq}MHz"
        }
        val lower = s.lowercase()
        val random = isRandomMac(bssid)
        val routerSibling = random && core(bssid)?.let { it in scene.infraCores } == true
        val (kind, detail) = when {
            routerSibling && s.isEmpty() -> Kind.AP to "공유기의 숨김 보조 망 (메시 연결 등)"
            s.isEmpty() -> Kind.HIDDEN to "이름을 숨긴 네트워크"
            s.startsWith("DIRECT-") && printerTokens.any { lower.contains(it) } -> Kind.AP to "프린터 Wi-Fi Direct"
            s.startsWith("DIRECT-") -> Kind.DIRECT to "Wi-Fi Direct (카메라·폰 직접 연결)"
            cameraTokens.any { lower.contains(it) } -> Kind.CAMERA_AP to "카메라 기본 네트워크 이름과 비슷함"
            hotspotTokens.any { lower.contains(it) } -> Kind.HOTSPOT to "휴대폰 핫스팟 이름 형태"
            routerSibling -> Kind.AP to "공유기의 보조 망 (게스트·메시 등)"
            random && s in scene.infraSsids -> Kind.AP to "같은 이름을 쓰는 공유기가 있음"
            random && caps.contains("EAP") -> Kind.AP to "기업용 인증 AP"
            random -> Kind.HOTSPOT_MAYBE to "무작위 주소를 쓰는 AP (핫스팟일 수도, 공유기일 수도)"
            else -> Kind.AP to (if (caps.contains("WPA") || caps.contains("RSN")) "암호화된 AP" else "개방형 AP")
        }
        e.kind = kind
        e.detail = "$detail · ${e.channel}"
        e.fingerprint = "wifi|$s"
    }

    fun classic(e: Emitter, name: String?, cls: BluetoothClass?) {
        name?.takeIf { it.isNotBlank() }?.let { e.name = it }
        e.vendor = Vendors.oui(e.address) ?: e.vendor
        val (kind, detail) = when (cls?.majorDeviceClass) {
            BluetoothClass.Device.Major.PHONE -> Kind.PHONE to "블루투스 기기 분류: 전화기"
            BluetoothClass.Device.Major.AUDIO_VIDEO -> Kind.AUDIO to "블루투스 기기 분류: 오디오·영상"
            BluetoothClass.Device.Major.COMPUTER -> Kind.COMPUTER to "블루투스 기기 분류: 컴퓨터"
            BluetoothClass.Device.Major.WEARABLE -> Kind.WEARABLE to "블루투스 기기 분류: 웨어러블"
            BluetoothClass.Device.Major.IMAGING -> Kind.MIC_VIDEO to "블루투스 기기 분류: 영상·카메라"
            else -> (byName(e.name) ?: (Kind.OTHER to "블루투스 클래식 기기"))
        }
        e.kind = kind
        e.detail = detail
        e.fingerprint = "bt|${cls?.deviceClass ?: -1}|${e.name ?: ""}"
    }

    private val cameraTokens = listOf("hdwificam", "v380", "lookcam", "wificam", "ipcam", "spycam", "cam_", "cam-", "camera", "mvcam", "dashcam")
    private val printerTokens = listOf("hp", "epson", "canon", "brother", "printer", "laserjet", "officejet", "deskjet", "xerox", "lexmark", "ricoh", "kyocera", "sindoh", "fuji")
    private val hotspotTokens = listOf("iphone", "galaxy", "androidap", "android", "hotspot", "핫스팟", "phone", "pixel", "redmi", "xiaomi")

    private fun byName(name: String?): Pair<Kind, String>? {
        val n = name?.lowercase() ?: return null
        return when {
            listOf("iphone", "galaxy", "phone", "pixel", "sm-", "redmi").any { n.contains(it) } -> Kind.PHONE to "이름으로 본 휴대폰"
            listOf("glass", "ray-ban", "rayban", "spectacles").any { n.contains(it) } -> Kind.GLASSES to "이름으로 본 스마트 안경"
            listOf("mic", "dji", "rode", "hollyland", "saramonic", "boya", "lark", "wireless go").any { n.contains(it) } -> Kind.MIC_VIDEO to "이름으로 본 무선 마이크"
            listOf("cam", "insta360", "gopro").any { n.contains(it) } -> Kind.MIC_VIDEO to "이름으로 본 카메라"
            listOf("buds", "airpods", "earbud", "headset", "headphone", "beats", "wh-", "wf-", "jbl").any { n.contains(it) } -> Kind.AUDIO to "이름으로 본 이어폰"
            listOf("watch", "band", "fit").any { n.contains(it) } -> Kind.WEARABLE to "이름으로 본 웨어러블"
            listOf("macbook", "ipad", "laptop", "desktop", "-pc").any { n.contains(it) } -> Kind.COMPUTER to "이름으로 본 컴퓨터"
            listOf("tv", "bravia", "soundbar").any { n.contains(it) } -> Kind.SMART_HOME to "이름으로 본 가전"
            else -> null
        }
    }

    private fun short16(uuid: String): Int? =
        if (uuid.endsWith("-0000-1000-8000-00805f9b34fb", ignoreCase = true) && uuid.startsWith("0000"))
            uuid.substring(4, 8).toIntOrNull(16) else null

    /** Apple's manufacturer data is a run of (type, length, value) records. */
    private fun tlvTypes(p: ByteArray?): List<Int> {
        if (p == null) return emptyList()
        val out = mutableListOf<Int>()
        var i = 0
        while (i + 1 < p.size) {
            out += p[i].toInt() and 0xFF
            i += 2 + (p[i + 1].toInt() and 0xFF)
        }
        return out
    }

    /**
     * Why a signal could be AI glasses, or null. Connected glasses often stop advertising under their maker's name,
     * so after a baseline anything new that is not clearly a phone, computer, router or tag is kept as a lower-tier lead.
     */
    fun glassesLead(e: Emitter, hasBaseline: Boolean): String? = when {
        e.kind == Kind.GLASSES -> "확실도 높음 · ${e.detail.ifEmpty { "스마트 안경 신호" }}"
        !hasBaseline || !e.isNew || e.radio == Radio.WIFI -> null
        e.kind == Kind.WEARABLE -> "확실도 중간 · 새로 나타난 웨어러블"
        e.kind == Kind.AUDIO -> "확실도 중간 · 새로 나타난 오디오 기기 (안경도 오디오로 보일 수 있음)"
        e.kind == Kind.OTHER && e.name == null -> "확실도 낮음 · 이름 없는 새 블루투스 기기"
        e.kind == Kind.OTHER -> "확실도 낮음 · 종류를 모르는 새 블루투스 기기"
        else -> null
    }
}
