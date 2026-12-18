package kr.examguard.radio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object Permissions {
    fun required(): Array<String> = buildList {
        if (Build.VERSION.SDK_INT >= 31) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
    }.toTypedArray()

    /** Without these nothing can be heard at all; location precision only affects Wi-Fi. */
    fun essential(): List<String> =
        if (Build.VERSION.SDK_INT >= 31) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        else listOf(Manifest.permission.ACCESS_FINE_LOCATION)

    fun missing(ctx: Context): List<String> =
        required().filter { ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED }
}

/**
 * Everything the app knows, kept in memory only: what is heard, the baseline, the rules and the event log.
 * Lives on the main thread; the UI recomposes on [tick].
 */
class AppController(context: Context) {
    private val ctx = context.applicationContext

    val emitters = LinkedHashMap<String, Emitter>()
    val events = mutableStateListOf<Event>()
    val whitelist = mutableStateMapOf<String, Boolean>()
    val seatReadings = mutableStateMapOf<Int, Int>()

    var tick by mutableIntStateOf(0); private set
    var overall by mutableStateOf(Level.NONE); private set
    var baseline by mutableStateOf<Baseline?>(null); private set
    var recording by mutableStateOf(false); private set
    var recMerge by mutableStateOf(false); private set
    var recStart by mutableStateOf(0L); private set
    var recEnd by mutableStateOf(0L); private set
    var permsMissing by mutableStateOf(Permissions.missing(ctx)); private set
    val essentialMissing: Boolean get() = permsMissing.any { it in Permissions.essential() }

    var threshold by mutableIntStateOf(-70)
    var baselineSeconds by mutableIntStateOf(60)
    var classicDiscovery by mutableStateOf(true)
    var beep by mutableStateOf(true)
    var dim by mutableStateOf(false)
    var notes by mutableStateOf("")
    var locateKey by mutableStateOf<String?>(null); private set

    private val recKeys = HashMap<String, Int>()
    private val recFps = HashMap<String, Int>()
    private val engine = ScanEngine(ctx, ::onBle, ::onWifi, ::onClassic)

    val bluetoothOn get() = engine.bluetoothOn
    val wifiOn get() = engine.wifiOn
    val locationOn get() = engine.locationOn
    val wifiThrottled get() = engine.wifiThrottled
    val bleRunning get() = engine.bleRunning
    val bleError get() = engine.bleError
    val wifiResultsAt get() = engine.wifiResultsAt

    fun refreshPerms() { permsMissing = Permissions.missing(ctx) }

    suspend fun run() = coroutineScope {
        withContext(Dispatchers.IO) { Vendors.load(ctx) }
        refreshPerms()
        if (!essentialMissing) engine.start()
        val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()
        launch {
            while (isActive) {
                val e = locateKey?.let { emitters[it] }
                val now = System.currentTimeMillis()
                if (beep && e != null && now - e.lastSeen < 4_000) {
                    tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 60)
                    val strength = ((e.rssiAvg + 95f) / 60f).coerceIn(0f, 1f)
                    delay((1300 - strength * 1180).toLong())
                } else delay(400)
            }
        }
        var lastWifi = 0L
        var lastDisc = 0L
        try {
            while (isActive) {
                val now = System.currentTimeMillis()
                if (!essentialMissing) {
                    engine.start()
                    if (now - lastWifi > 10_000) { engine.requestWifiScan(); lastWifi = now }
                    if (classicDiscovery && now - lastDisc > 60_000) { engine.startDiscovery(); lastDisc = now }
                    engine.maintain(now)
                }
                watchRadios(now)
                if (recording && now >= recEnd) finishBaseline(now)
                prune(now)
                evaluate(now)
                tick++
                delay(700)
            }
        } finally {
            engine.stop()
            tone?.release()
        }
    }

    fun onPermissionsResult() {
        refreshPerms()
        if (!essentialMissing) engine.start()
    }

    // ---- intake ----------------------------------------------------------------------------------------

    private fun onBle(r: ScanResult) {
        val now = System.currentTimeMillis()
        val addr = r.device.address ?: return
        val e = emitters.getOrPut("B:$addr") { Emitter("B:$addr", Radio.BLE, addr, now) }
        Classifier.ble(e, r.scanRecord)
        e.update(r.rssi, now)
        record(e)
    }

    @Suppress("DEPRECATION")
    private fun onWifi(list: List<android.net.wifi.ScanResult>) {
        val now = System.currentTimeMillis()
        val bootUs = SystemClock.elapsedRealtime() * 1000
        val fresh = list.filter { it.BSSID != null && bootUs - it.timestamp <= 60_000_000L } // older ones are cached, not heard now
        val scene = Classifier.WifiScene.of(fresh.map { it.SSID to it.BSSID })
        for (r in fresh) {
            val bssid = r.BSSID
            val e = emitters.getOrPut("W:$bssid") { Emitter("W:$bssid", Radio.WIFI, bssid, now) }
            Classifier.wifi(e, r.SSID, bssid, r.frequency, r.capabilities ?: "", scene)
            e.update(r.level, now)
            record(e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun onClassic(d: BluetoothDevice, rssi: Int, cls: BluetoothClass?) {
        val now = System.currentTimeMillis()
        val addr = d.address ?: return
        val e = emitters.getOrPut("C:$addr") { Emitter("C:$addr", Radio.BT, addr, now) }
        val name = runCatching { d.name }.getOrNull()
        Classifier.classic(e, name, cls)
        e.update(rssi, now)
        record(e)
    }

    private fun prune(now: Long) {
        val it = emitters.values.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (e.key == locateKey) continue
            val ttl = when (e.radio) {
                Radio.BLE -> 30_000L
                Radio.BT -> 150_000L
                Radio.WIFI -> if (engine.wifiThrottled) 200_000L else 60_000L
            }
            if (now - e.lastSeen > ttl) it.remove()
        }
    }

    // ---- blind spots ----------------------------------------------------------------------------------

    /** Why the app cannot hear Bluetooth right now, or null. With Bluetooth or location off it stays silent, which looks like "all clear". */
    val blindReason: String?
        get() = when {
            essentialMissing -> null
            !bluetoothOn -> "블루투스가 꺼져 있어 BLE·블루투스 감시가 멈췄습니다"
            !locationOn -> "위치가 꺼져 있어 스캔 결과가 오지 않습니다"
            else -> null
        }

    private var lastBlind: String? = null

    private fun watchRadios(now: Long) {
        val reason = blindReason
        if (reason == lastBlind) return
        if (reason != null) {
            events.add(0, Event(now, Level.ALERT, "감시 멈춤: $reason", null, null, emptyList(), null, null))
            if (baseline != null) vibrate()
        } else if (lastBlind != null) {
            events.add(0, Event(now, Level.NONE, "감시 다시 시작", null, null, emptyList(), null, null))
        }
        lastBlind = reason
    }

    // ---- baseline --------------------------------------------------------------------------------------

    fun startBaseline(merge: Boolean) {
        val now = System.currentTimeMillis()
        recKeys.clear(); recFps.clear()
        recMerge = merge
        recStart = now
        recEnd = now + baselineSeconds * 1000L
        recording = true
        emitters.values.filter { now - it.lastSeen < 15_000 }.forEach { record(it) }
    }

    fun cancelBaseline() { recording = false }

    fun clearBaseline() {
        baseline = null
        emitters.values.forEach { it.loggedLevel = Level.NONE }
    }

    private fun record(e: Emitter) {
        if (!recording) return
        recKeys.merge(e.key, e.rssi, ::maxOf)
        if (e.fingerprint.isNotEmpty()) recFps.merge(e.fingerprint, e.rssi, ::maxOf)
    }

    private fun finishBaseline(now: Long) {
        val prev = if (recMerge) baseline else null
        val keys = HashMap(prev?.keyMax ?: emptyMap())
        val fps = HashMap(prev?.fpMax ?: emptyMap())
        recKeys.forEach { (k, v) -> keys.merge(k, v, ::maxOf) }
        recFps.forEach { (k, v) -> fps.merge(k, v, ::maxOf) }
        baseline = Baseline(now, keys, fps)
        recording = false
        emitters.values.forEach { it.loggedLevel = Level.NONE }
        events.add(0, Event(now, Level.NONE, if (recMerge) "입실 기준선 추가 (${recKeys.size}개)" else "빈 교실 기준선 저장 (${recKeys.size}개)", null, null, emptyList(), null, null))
    }

    // ---- detection -------------------------------------------------------------------------------------

    private fun evaluate(now: Long) {
        val b = baseline
        var top = Level.NONE
        for (e in emitters.values) {
            val reasons = mutableListOf<String>()
            var score = 0
            val strong = e.rssiAvg >= threshold
            if (strong) { if (e.strongSince == 0L) e.strongSince = now } else e.strongSince = 0L
            val strongFor = if (strong) (now - e.strongSince) / 1000 else 0

            if (b != null && !recording) {
                val known = b.keyMax[e.key]
                if (known == null) {
                    val fpMax = b.fpMax[e.fingerprint]
                    if (fpMax != null && e.rssiAvg <= fpMax + 6) {
                        e.isNew = false
                        reasons += "기준선과 같은 유형 (주소만 바뀐 것으로 추정)"
                    } else {
                        e.isNew = true
                        if (e.kind.phoneClass) { score += 60; reasons += "R1 폰 계열 신호" }
                        if (e.radio == Radio.WIFI && e.kind in wifiSuspect) { score += 60; reasons += "R2 새 핫스팟·직접 연결 망" }
                        if (e.kind == Kind.HOTSPOT_MAYBE) { score += 40; reasons += "R2 새 Wi-Fi (핫스팟인지 불확실)" }
                        if (e.radio == Radio.BT) { score += 40; reasons += "R5 새 블루투스 클래식 기기" }
                        if (e.kind == Kind.GLASSES) { score += 40; reasons += "스마트 안경 제조사 신호" }
                        if (e.kind == Kind.MIC_VIDEO || e.kind == Kind.AUDIO) { score += 20; reasons += "무선 오디오·영상 장비" }
                        if (strongFor >= 15) { score += 35; reasons += "R4 새 발신원 (강한 신호 ${strongFor}초)" }
                        else if (!strong) { score /= 2; reasons += "약한 신호 (교실 밖일 수 있음)" }
                        else reasons += "새 발신원"
                    }
                } else {
                    e.isNew = false
                    if (e.kind.phoneClass && e.rssiAvg >= known + 10) {
                        score += 55
                        reasons += "R3 기준선 신호가 ${(e.rssiAvg - known).roundToInt()}dB 강해짐 (위치 이동)"
                    }
                }
            } else e.isNew = false

            if (whitelist[e.key] == true) { score = 0; reasons.clear(); reasons += "감독관 기기로 제외됨" }
            e.score = score.coerceAtMost(100)
            e.reasons = reasons
            e.level = when {
                e.score >= 70 -> Level.ALERT
                e.score >= 40 -> Level.CAUTION
                else -> Level.NONE
            }
            if (e.level > e.loggedLevel) {
                e.loggedLevel = e.level
                events.add(0, Event(now, e.level, e.label, e.kind, e.radio, e.reasons, e.rssiAvg.roundToInt(), e.addressHash))
                if (e.level == Level.ALERT) vibrate()
            }
            if (e.level > top) top = e.level
        }
        overall = top
    }

    private val wifiSuspect = setOf(Kind.HOTSPOT, Kind.DIRECT, Kind.HIDDEN, Kind.CAMERA_AP)

    // ---- actions ---------------------------------------------------------------------------------------

    fun toggleWhitelist(key: String) {
        if (whitelist[key] == true) whitelist.remove(key) else whitelist[key] = true
    }

    fun locate(key: String?) {
        if (key != locateKey) seatReadings.clear()
        locateKey = key
    }

    fun recordSeat(index: Int) {
        val e = locateKey?.let { emitters[it] } ?: return
        seatReadings[index] = e.rssiAvg.roundToInt()
    }

    fun clearEvents() { events.clear() }

    private fun vibrate() {
        runCatching {
            val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31)
                ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 180), -1))
        }
    }

    fun report(): String {
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.KOREA)
        val tf = SimpleDateFormat("HH:mm:ss", Locale.KOREA)
        return buildString {
            appendLine("시험장 전파 탐지 기록 (전파 감독 앱)")
            appendLine("작성: ${df.format(Date())}")
            baseline?.let { appendLine("기준선: ${df.format(Date(it.takenAt))}, 발신원 ${it.size}개") }
            appendLine("민감도 기준: ${threshold} dBm")
            appendLine()
            appendLine("[사건]")
            if (events.isEmpty()) appendLine("없음")
            events.reversed().forEach { ev ->
                val lv = when (ev.level) { Level.ALERT -> "경보"; Level.CAUTION -> "주의"; Level.NONE -> "정보" }
                append("${tf.format(Date(ev.time))} [$lv] ${ev.title}")
                ev.radio?.let { append(" · ${it.label}") }
                ev.kind?.let { append(" · ${it.label}") }
                ev.rssi?.let { append(" · ${it}dBm") }
                ev.addressHash?.let { append(" · ID $it") }
                appendLine()
                if (ev.reasons.isNotEmpty()) appendLine("    ${ev.reasons.joinToString(", ")}")
            }
            if (seatReadings.isNotEmpty()) {
                appendLine()
                appendLine("[좌석 측정]")
                seatReadings.entries.sortedByDescending { it.value }.forEach { appendLine("${seatName(it.key)}: ${it.value}dBm") }
            }
            if (notes.isNotBlank()) {
                appendLine()
                appendLine("[감독관 메모]")
                appendLine(notes)
            }
            appendLine()
            appendLine("기기 주소는 해시(ID)로만 기록했습니다. 이 기록은 정황 자료이며, 확인은 현장 확인 결과로 합니다.")
        }
    }

    companion object {
        const val SEAT_COLS = 5
        const val SEAT_ROWS = 6
        fun seatName(i: Int): String = "${'A' + (i % SEAT_COLS)}${i / SEAT_COLS + 1}"
    }
}
