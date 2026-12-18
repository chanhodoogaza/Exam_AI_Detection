package kr.examguard.radio

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class Tab(val label: String, val glyph: String) {
    MONITOR("감시", "◉"), SIGNALS("신호", "≋"), LOG("기록", "☰"), SETUP("준비", "✓")
}

private sealed interface Overlay {
    data class Locate(val key: String) : Overlay
    data object Lens : Overlay
}

private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.KOREA)

@Composable
fun AppRoot(app: AppController, requestPerms: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.MONITOR) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    val activity = LocalContext.current as? Activity

    LaunchedEffect(app.dim) {
        activity?.window?.let { w ->
            w.attributes = w.attributes.apply {
                screenBrightness = if (app.dim) 0.03f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
        }
    }
    BackHandler(enabled = overlay != null) {
        if (overlay is Overlay.Locate) app.locate(null)
        overlay = null
    }
    val openLocate: (String) -> Unit = { app.locate(it); overlay = Overlay.Locate(it) }

    Scaffold(
        containerColor = Color.White,
        bottomBar = {
            if (overlay == null && !app.essentialMissing) {
                NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Text(t.glyph, fontSize = 20.sp) },
                            label = { Text(t.label, fontWeight = FontWeight.Bold) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = C.OrangeDark, selectedTextColor = C.OrangeDark,
                                indicatorColor = C.OrangeLight, unselectedIconColor = C.Muted, unselectedTextColor = C.Muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                app.essentialMissing -> PermissionGate(requestPerms)
                overlay is Overlay.Locate -> LocateScreen(app, (overlay as Overlay.Locate).key) { app.locate(null); overlay = null }
                overlay == Overlay.Lens -> LensScreen { overlay = null }
                else -> when (tab) {
                    Tab.MONITOR -> MonitorScreen(app, openLocate, onLens = { overlay = Overlay.Lens }, goSetup = { tab = Tab.SETUP })
                    Tab.SIGNALS -> SignalsScreen(app, openLocate)
                    Tab.LOG -> LogScreen(app)
                    Tab.SETUP -> SetupScreen(app, requestPerms)
                }
            }
        }
    }
}

// ---- shared bits -----------------------------------------------------------------------------------------

@Composable
private fun Header(title: String, sub: String? = null, onBack: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        if (onBack != null) {
            Text("← 뒤로", color = C.OrangeDark, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                modifier = Modifier.clickable(onClick = onBack).padding(vertical = 6.dp))
        }
        Text(title, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
        if (sub != null) Text(sub, fontSize = 13.sp, color = C.Muted)
    }
}

@Composable
private fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.height(56.dp), shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = C.Orange, contentColor = Color.White)) {
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    }
}

@Composable
private fun GhostButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.height(56.dp), shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, C.Line)) {
        Text(text, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = C.Ink)
    }
}

private fun openSettings(ctx: Context, action: String, fallback: String? = null) {
    val ok = runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    if (!ok && fallback != null) runCatching { ctx.startActivity(Intent(fallback).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun levelWord(l: Level) = when (l) { Level.ALERT -> "경보"; Level.CAUTION -> "주의"; Level.NONE -> "정상" }

@Composable
private fun SignalBar(rssi: Float, color: Color = C.Orange) {
    val p = ((rssi + 100f) / 70f).coerceIn(0.02f, 1f)
    LinearProgressIndicator(progress = { p }, modifier = Modifier.width(64.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
        color = color, trackColor = C.Sand, drawStopIndicator = {})
}

// ---- permission gate ---------------------------------------------------------------------------------------

@Composable
private fun PermissionGate(requestPerms: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Kicker("시작하기")
        Spacer(Modifier.height(8.dp))
        Text("주변 전파를 들으려면\n권한이 필요합니다", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, lineHeight = 34.sp)
        Spacer(Modifier.height(14.dp))
        Text("근처 기기(블루투스·Wi-Fi) 검색과 위치 권한을 씁니다. 안드로이드는 이 권한이 있어야 주변 신호 목록을 앱에 줍니다.\n\n" +
            "이 앱은 수신만 합니다. 인터넷 권한이 없어 아무것도 폰 밖으로 보내지 않고, 위치를 기록하지도 않습니다.",
            color = C.Ink2, fontSize = 15.sp, lineHeight = 22.sp)
        Spacer(Modifier.height(24.dp))
        BigButton("권한 허용하기", Modifier.fillMaxWidth(), onClick = requestPerms)
        Spacer(Modifier.height(10.dp))
        val ctx = LocalContext.current
        GhostButton("허용 창이 안 뜨면: 앱 설정 열기", Modifier.fillMaxWidth()) {
            runCatching {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

// ---- 감시 -------------------------------------------------------------------------------------------------

private data class Look(val title: String, val sub: String, val color: Color, val light: Color)

@Composable
private fun MonitorScreen(app: AppController, onLocate: (String) -> Unit, onLens: () -> Unit, goSetup: () -> Unit) {
    app.tick
    val now = System.currentTimeMillis()
    val all = app.emitters.values.toList()
    val flagged = all.filter { it.level != Level.NONE }.sortedByDescending { it.score }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Header("시험장 전파 감시", app.baseline?.let { "기준선 ${timeFmt.format(Date(it.takenAt))} · 발신원 ${it.size}개 · 기준 ${app.threshold}dBm" }
                ?: "기준선이 아직 없습니다")
        }
        item { Warnings(app, goSetup) }
        item { StatusLight(app, now, flagged.size, goSetup) }
        item { Counts(all) }
        if (app.baseline != null && !app.recording) {
            item { Kicker("의심 신호 ${flagged.size}개") }
            if (flagged.isEmpty()) item { Text("기준선에 없던 의심 신호가 없습니다.", color = C.Muted, fontSize = 14.sp) }
            items(flagged, key = { it.key }) { e -> FlagCard(app, e, onLocate) }
        }
        item {
            Panel(Modifier.fillMaxWidth().clickable(onClick = onLens)) {
                Text("렌즈 점검", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Text("전파를 내지 않는 카메라는 손전등 반사로 찾습니다 →", color = C.Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Warnings(app: AppController, goSetup: () -> Unit) {
    val issues = buildList {
        if (!app.bluetoothOn) add("블루투스가 꺼져 있습니다")
        if (!app.locationOn) add("위치가 꺼져 있어 스캔 결과가 오지 않습니다")
        if (!app.wifiOn) add("Wi-Fi가 꺼져 있습니다")
        if (app.wifiThrottled) add("Wi-Fi 스캔 제한이 켜진 것 같습니다 (2분에 4회)")
        if (app.bluetoothOn && !app.bleRunning) add("BLE 스캔이 멈췄습니다" + if (app.bleError != 0) " (오류 ${app.bleError})" else "")
    }
    if (issues.isEmpty()) return
    val blind = app.blindReason != null
    Panel(Modifier.fillMaxWidth().clickable(onClick = goSetup), color = if (blind) C.RedLight else C.AmberLight, border = if (blind) C.Red else C.Amber) {
        if (blind) Text("지금은 의심 신호가 있어도 경보가 울리지 않습니다", color = C.Red, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        issues.forEach { Text("• $it", color = C.Ink, fontSize = 14.sp) }
        Text("준비 탭에서 고치기 →", color = C.OrangeDark, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun StatusLight(app: AppController, now: Long, flagged: Int, goSetup: () -> Unit) {
    val look = when {
        app.blindReason != null -> Look("감시 멈춤", if (!app.bluetoothOn) "블루투스를 켜 주세요" else "위치를 켜 주세요", C.Red, C.RedLight)
        app.recording -> Look("기록 중", "${((app.recEnd - now) / 1000).coerceAtLeast(0)}초 남음", C.Orange, C.OrangeLight)
        app.baseline == null -> Look("기준선 필요", "준비 탭에서 시작", C.Gray, C.Sand)
        app.overall == Level.ALERT -> Look("경보", "의심 신호 ${flagged}개", C.Red, C.RedLight)
        app.overall == Level.CAUTION -> Look("주의", "의심 신호 ${flagged}개", C.Amber, C.AmberLight)
        else -> Look("정상", "새 신호 없음", C.Green, C.GreenLight)
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(220.dp).clip(CircleShape).background(look.light)
            .clickable(enabled = app.blindReason != null || (app.baseline == null && !app.recording), onClick = goSetup), contentAlignment = Alignment.Center) {
            if (app.recording) {
                val p = ((now - app.recStart).toFloat() / (app.recEnd - app.recStart).coerceAtLeast(1)).coerceIn(0f, 1f)
                CircularProgressIndicator(progress = { p }, modifier = Modifier.size(214.dp), color = C.Orange, trackColor = C.Sand, strokeWidth = 10.dp)
            }
            Box(Modifier.size(168.dp).clip(CircleShape).background(look.color), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(look.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                    Text(look.sub, color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun Counts(all: List<Emitter>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Radio.entries.forEach { r ->
            val list = all.filter { it.radio == r }
            val fresh = list.count { it.isNew }
            Panel(Modifier.weight(1f)) {
                Text(r.label, color = C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("${list.size}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                Text(if (fresh > 0) "새 신호 $fresh" else "변화 없음", fontSize = 12.sp, color = if (fresh > 0) C.OrangeDark else C.Muted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlagCard(app: AppController, e: Emitter, onLocate: (String) -> Unit) {
    Panel(Modifier.fillMaxWidth(), color = levelLight(e.level), border = levelColor(e.level)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.label, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${e.radio.label} · ${e.kind.label} · ${e.rssiAvg.roundToInt()} dBm", color = C.Ink2, fontSize = 13.sp)
            }
            Chip("${levelWord(e.level)} ${e.score}", bg = levelColor(e.level), fg = Color.White)
        }
        if (e.detail.isNotEmpty()) Text(e.detail, color = C.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            e.reasons.forEach { Chip(it, bg = Color.White, fg = C.Ink2) }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("찾기", Modifier.weight(1f)) { onLocate(e.key) }
            GhostButton("감독관 기기", Modifier.weight(1f)) { app.toggleWhitelist(e.key) }
        }
    }
}

// ---- 신호 목록 ---------------------------------------------------------------------------------------------

private enum class Filter(val label: String) { ALL("전체"), NEW("새 신호"), GLASSES("AI 안경 후보"), BLE("BLE"), WIFI("Wi-Fi"), BT("BT 클래식") }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalsScreen(app: AppController, onLocate: (String) -> Unit) {
    app.tick
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    val hasBaseline = app.baseline != null && !app.recording
    val list = app.emitters.values.filter {
        when (filter) {
            Filter.ALL -> true
            Filter.NEW -> it.isNew
            Filter.GLASSES -> Classifier.glassesLead(it, hasBaseline) != null
            Filter.BLE -> it.radio == Radio.BLE
            Filter.WIFI -> it.radio == Radio.WIFI
            Filter.BT -> it.radio == Radio.BT
        }
    }.sortedWith(compareByDescending<Emitter> { it.level }.thenByDescending { it.rssiAvg })

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Header("주변 신호", "지금 들리는 ${app.emitters.size}개 · 센 순서") }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Filter.entries.forEach { f ->
                    val on = f == filter
                    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) C.Orange else C.Cream)
                        .border(1.dp, if (on) C.Orange else C.Line, RoundedCornerShape(20.dp))
                        .clickable { filter = f }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(f.label, color = if (on) Color.White else C.Ink2, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
        if (filter == Filter.NEW && app.baseline == null) {
            item {
                Panel(Modifier.fillMaxWidth(), color = C.OrangeXL, border = C.OrangeLight) {
                    Text("기준선을 먼저 잡아야 '새 신호'를 구분할 수 있습니다.", fontSize = 14.sp)
                    Text("테스트 방법: 기기를 끈 채 준비 탭에서 기준선 → 기기 켜기 → 여기서 새로 나타난 신호 확인", color = C.Muted, fontSize = 13.sp)
                }
            }
        }
        if (filter == Filter.GLASSES) {
            item {
                Panel(Modifier.fillMaxWidth(), color = C.OrangeXL, border = C.OrangeLight) {
                    Text("AI 안경은 폰과 연결된 동안 거의 신호를 내지 않을 수 있습니다. 여기 없다고 안경이 없다는 뜻은 아닙니다.", fontSize = 13.sp)
                    if (!hasBaseline) Text("기준선을 잡으면 이름 없는 새 블루투스 기기도 후보로 보여 줍니다. 지금은 제조사로 확인된 신호만 보입니다.", color = C.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        if (list.isEmpty()) item { Text("해당하는 신호가 없습니다.", color = C.Muted) }
        items(list, key = { it.key }) { e ->
            SignalRow(e, lead = if (filter == Filter.GLASSES) Classifier.glassesLead(e, hasBaseline) else null) { onLocate(e.key) }
        }
    }
}

@Composable
private fun SignalRow(e: Emitter, lead: String? = null, onClick: () -> Unit) {
    val dot = if (e.level != Level.NONE) levelColor(e.level) else if (e.isNew) C.Orange else C.Gray
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (e.isNew) C.OrangeXL else C.Cream)
        .border(1.dp, if (e.isNew) C.OrangeLight else C.Line, RoundedCornerShape(14.dp))
        .clickable(onClick = onClick).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.label, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (e.isNew) { Spacer(Modifier.width(6.dp)); Chip("NEW") }
            }
            Text("${e.radio.label} · ${e.kind.label}", fontSize = 12.sp, color = C.Ink2, maxLines = 1)
            val extra = listOfNotNull(e.vendor?.takeIf { it != e.label }, e.detail.takeIf { it.isNotEmpty() }).joinToString(" · ")
            if (extra.isNotEmpty()) Text(extra, fontSize = 11.sp, color = C.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (lead != null) Text(lead, fontSize = 12.sp, color = C.OrangeDark, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text("${e.rssiAvg.roundToInt()}", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            Text("dBm", fontSize = 10.sp, color = C.Muted)
            SignalBar(e.rssiAvg, if (e.isNew) C.Orange else C.Gray)
        }
    }
}

// ---- 찾기 -------------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LocateScreen(app: AppController, key: String, onBack: () -> Unit) {
    app.tick
    val e = app.emitters[key]
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("찾기", e?.label, onBack)
        if (e == null) {
            Text("이 신호가 더 이상 들리지 않습니다.", color = C.Muted)
            return@Column
        }
        val silent = (now - e.lastSeen) / 1000
        val h = e.history.toList()
        val recent = h.takeLast(3).average()
        val before = h.dropLast(3).takeLast(6).let { if (it.isEmpty()) recent else it.average() }
        val diff = recent - before
        val (trend, trendColor) = when {
            silent > 5 -> "신호가 ${silent}초째 들리지 않음" to C.Muted
            diff >= 3 -> "▲ 가까워지고 있음" to C.OrangeDark
            diff <= -3 -> "▼ 멀어지고 있음" to C.Ink2
            else -> "● 비슷함" to C.Muted
        }

        Panel(Modifier.fillMaxWidth(), color = C.OrangeXL, border = C.OrangeLight) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${e.rssiAvg.roundToInt()}", fontSize = 64.sp, fontWeight = FontWeight.ExtraBold, color = C.Ink)
                Text("dBm · 최고 ${e.maxRssi} dBm", color = C.Muted, fontSize = 13.sp)
                Spacer(Modifier.height(10.dp))
                val p = ((e.rssiAvg + 100f) / 70f).coerceIn(0.02f, 1f)
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)),
                    color = C.Orange, trackColor = C.Sand, drawStopIndicator = {})
                Spacer(Modifier.height(10.dp))
                Text(trend, color = trendColor, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                if (e.radio == Radio.WIFI) Text("Wi-Fi는 스캔할 때만 갱신됩니다 (수 초~수십 초)", color = C.Muted, fontSize = 12.sp)
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("비프음", fontWeight = FontWeight.Bold)
                Text("가까울수록 빨라집니다. 이어폰 한쪽으로 들으세요.", color = C.Muted, fontSize = 12.sp)
            }
            Switch(checked = app.beep, onCheckedChange = { app.beep = it },
                colors = SwitchDefaults.colors(checkedTrackColor = C.Orange))
        }

        Kicker("좌석표")
        Text("통로를 걸으며 학생 자리 옆에서 좌석을 누르면 지금 세기가 기록됩니다.", color = C.Ink2, fontSize = 13.sp)
        SeatMap(app)
        if (app.seatReadings.isNotEmpty()) {
            val best = app.seatReadings.maxByOrNull { it.value }!!
            Text("가장 강한 자리: ${AppController.seatName(best.key)} (${best.value} dBm)", fontWeight = FontWeight.ExtraBold, color = C.OrangeDark)
            GhostButton("좌석 기록 지우기", Modifier.fillMaxWidth()) { app.seatReadings.clear() }
        }

        Kicker("신호 정보")
        Panel(Modifier.fillMaxWidth()) {
            InfoLine("종류", "${e.radio.label} · ${e.kind.label}")
            e.vendor?.let { InfoLine("제조사", it) }
            if (e.detail.isNotEmpty()) InfoLine("내용", e.detail)
            InfoLine("주소", e.address)
            InfoLine("처음 들림", timeFmt.format(Date(e.firstSeen)))
            InfoLine("수신 횟수", "${e.seen}회")
            if (e.reasons.isNotEmpty()) {
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    e.reasons.forEach { Chip(it, bg = Color.White, fg = C.Ink2) }
                }
            }
        }
        val wl = app.whitelist[key] == true
        GhostButton(if (wl) "감독관 기기 제외 해제" else "감독관·교실 기기로 제외", Modifier.fillMaxWidth()) { app.toggleWhitelist(key) }
    }
}

@Composable
private fun InfoLine(k: String, v: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(k, color = C.Muted, fontSize = 13.sp, modifier = Modifier.width(76.dp))
        Text(v, color = C.Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SeatMap(app: AppController) {
    val readings = app.seatReadings
    val max = readings.values.maxOrNull()
    val min = readings.values.minOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().border(1.dp, C.Line, RoundedCornerShape(6.dp)).padding(4.dp), contentAlignment = Alignment.Center) {
            Text("교탁 · 폰 보관 상자", fontSize = 11.sp, color = C.Muted)
        }
        for (r in 0 until AppController.SEAT_ROWS) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in 0 until AppController.SEAT_COLS) {
                    val i = r * AppController.SEAT_COLS + c
                    val v = readings[i]
                    val t = if (v != null && max != null && min != null && max != min) (v - min).toFloat() / (max - min) else if (v != null) 1f else 0f
                    val bg = if (v == null) C.Cream else lerp(C.OrangeLight, C.Orange, t)
                    val isBest = v != null && v == max
                    Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(8.dp)).background(bg)
                        .border(if (isBest) 2.dp else 1.dp, if (isBest) C.OrangeDark else C.Line, RoundedCornerShape(8.dp))
                        .clickable { app.recordSeat(i) }, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(AppController.seatName(i), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (t > 0.5f) Color.White else C.Ink2)
                            if (v != null) Text("$v", fontSize = 10.sp, color = if (t > 0.5f) Color.White else C.Ink2)
                        }
                    }
                }
            }
        }
    }
}

// ---- 렌즈 점검 -------------------------------------------------------------------------------------------

@Composable
private fun LensScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val cm = remember { ctx.getSystemService(CameraManager::class.java) }
    val torchId = remember {
        runCatching {
            cm?.cameraIdList?.firstOrNull { id -> cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        }.getOrNull()
    }
    var on by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { runCatching { if (torchId != null) cm?.setTorchMode(torchId, false) } } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Header("렌즈 점검", "전파를 내지 않는 카메라 찾기", onBack)
        Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(20.dp)).background(if (on) C.Ink else C.Cream)
            .border(1.dp, C.Line, RoundedCornerShape(20.dp)).clickable(enabled = torchId != null) {
                on = !on
                runCatching { cm?.setTorchMode(torchId!!, on) }.onFailure { on = false }
            }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(if (on) Color.White else C.Orange))
                Spacer(Modifier.height(12.dp))
                Text(if (torchId == null) "이 폰에는 손전등이 없습니다" else if (on) "손전등 켜짐 · 눌러서 끄기" else "눌러서 손전등 켜기",
                    color = if (on) Color.White else C.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("방법", fontWeight = FontWeight.ExtraBold)
            listOf(
                "교실 조명을 조금 어둡게 하면 잘 보입니다.",
                "손전등을 켠 폰을 눈높이에 대고, 학생의 안경 테·단추·소매·필통을 천천히 비춥니다.",
                "카메라 렌즈는 빛을 되돌려 작고 날카로운 점으로 반짝입니다. 각도를 바꿔도 같은 자리에서 반짝이면 렌즈일 가능성이 큽니다.",
                "의심되면 시험을 멈추지 말고 감독관 규정에 따라 현장에서 확인합니다.",
            ).forEachIndexed { i, s -> Text("${i + 1}. $s", color = C.Ink2, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp)) }
        }
        Text("카메라 권한은 쓰지 않습니다. 손전등만 켭니다.", color = C.Muted, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

// ---- 기록 -------------------------------------------------------------------------------------------------

@Composable
private fun LogScreen(app: AppController) {
    app.tick
    val ctx = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Header("시험 기록", "사건 ${app.events.count { it.level != Level.NONE }}건 · 앱을 끄면 사라집니다") }
        item {
            OutlinedTextField(value = app.notes, onValueChange = { app.notes = it }, modifier = Modifier.fillMaxWidth().height(120.dp),
                label = { Text("감독관 메모 (현장 확인 내용)") })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("보고서 공유", Modifier.weight(1f)) {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, app.report())
                        .putExtra(Intent.EXTRA_SUBJECT, "시험장 전파 탐지 기록")
                    ctx.startActivity(Intent.createChooser(send, "보고서 공유").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                GhostButton("기록 지우기", Modifier.weight(1f)) { app.clearEvents() }
            }
        }
        if (app.events.isEmpty()) item { Text("아직 기록이 없습니다.", color = C.Muted) }
        items(app.events.toList()) { ev ->
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.width(70.dp)) {
                    Text(timeFmt.format(Date(ev.time)), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = C.OrangeDark)
                }
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (ev.level != Level.NONE) { Chip(levelWord(ev.level), bg = levelColor(ev.level), fg = Color.White); Spacer(Modifier.width(6.dp)) }
                        Text(ev.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val meta = listOfNotNull(ev.radio?.label, ev.kind?.label, ev.rssi?.let { "$it dBm" }, ev.addressHash?.let { "ID $it" }).joinToString(" · ")
                    if (meta.isNotEmpty()) Text(meta, fontSize = 12.sp, color = C.Muted)
                    if (ev.reasons.isNotEmpty()) Text(ev.reasons.joinToString(", "), fontSize = 12.sp, color = C.Ink2)
                }
            }
        }
    }
}

// ---- 준비 -------------------------------------------------------------------------------------------------

@Composable
private fun SetupScreen(app: AppController, requestPerms: () -> Unit) {
    app.tick
    val ctx = LocalContext.current
    val now = System.currentTimeMillis()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header("시험 전 준비", "체크리스트 → 기준선 순서로 진행합니다")

        Kicker("1 · 체크리스트")
        Panel(Modifier.fillMaxWidth()) {
            Check(app.permsMissing.isEmpty(), "권한", if (app.permsMissing.isEmpty()) "근처 기기·정확한 위치 권한" else "정확한 위치 권한이 없으면 Wi-Fi 목록이 오지 않습니다", "허용", requestPerms)
            Check(app.bluetoothOn, "블루투스 켜짐", "BLE·블루투스 신호 수신", "설정") { openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS) }
            Check(app.wifiOn, "Wi-Fi 켜짐", "연결하지 않아도 됩니다. 켜져 있기만 하면 됩니다", "설정") { openSettings(ctx, Settings.ACTION_WIFI_SETTINGS) }
            Check(app.locationOn, "위치 켜짐", "안드로이드가 스캔 결과를 주는 조건 (앱은 위치를 쓰지 않음)", "설정") { openSettings(ctx, Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
            Check(!app.wifiThrottled, "Wi-Fi 스캔 제한 끄기", "개발자 옵션 → Wi-Fi 스캔 제한 끄기. 개발자 옵션이 없으면 휴대전화 정보 → 소프트웨어 정보 → 빌드 번호 7번 탭", "열기") {
                openSettings(ctx, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, Settings.ACTION_DEVICE_INFO_SETTINGS)
            }
            Check(app.bleRunning, "BLE 스캔 동작 중", if (app.bleError != 0) "오류 코드 ${app.bleError}" else "블루투스 광고를 계속 듣습니다", null, null)
            Text("팁: 비행기 모드를 켠 뒤 블루투스와 Wi-Fi만 다시 켜면 시험 중 전화·알림이 오지 않습니다.", color = C.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
        }

        Kicker("2 · 기준선")
        Panel(Modifier.fillMaxWidth()) {
            val b = app.baseline
            Text(if (b != null) "현재 기준선: ${timeFmt.format(Date(b.takenAt))} · 발신원 ${b.size}개" else "기준선이 없습니다",
                fontWeight = FontWeight.Bold)
            Text("① 빈 교실에서 잡고, ② 학생 폰을 끄고 교탁 상자에 모은 뒤 추가합니다.", color = C.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 180).forEach { s ->
                    val on = app.baselineSeconds == s
                    Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) C.Orange else Color.White)
                        .border(1.dp, if (on) C.Orange else C.Line, RoundedCornerShape(20.dp))
                        .clickable(enabled = !app.recording) { app.baselineSeconds = s }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(if (s < 60) "${s}초" else "${s / 60}분", color = if (on) Color.White else C.Ink2, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (app.recording) {
                val p = ((now - app.recStart).toFloat() / (app.recEnd - app.recStart).coerceAtLeast(1)).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                    color = C.Orange, trackColor = C.Sand, drawStopIndicator = {})
                Text("기록 중 · ${((app.recEnd - now) / 1000).coerceAtLeast(0)}초 남음", modifier = Modifier.padding(top = 6.dp))
                GhostButton("취소", Modifier.fillMaxWidth().padding(top = 8.dp)) { app.cancelBaseline() }
            } else {
                BigButton("① 빈 교실 기준선 잡기", Modifier.fillMaxWidth()) { app.startBaseline(merge = false) }
                Spacer(Modifier.height(8.dp))
                GhostButton("② 입실 기준선 추가", Modifier.fillMaxWidth(), enabled = b != null) { app.startBaseline(merge = true) }
                if (b != null) {
                    Text("기준선 지우기", color = C.OrangeDark, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.padding(top = 10.dp).clickable { app.clearBaseline() })
                }
            }
        }

        Kicker("3 · 민감도")
        Panel(Modifier.fillMaxWidth()) {
            Text("강한 신호 기준: ${app.threshold} dBm", fontWeight = FontWeight.Bold)
            Text("값을 낮추면(-80쪽) 더 먼 신호까지 의심합니다. 교실 안 신호는 보통 -70 dBm보다 셉니다.", color = C.Muted, fontSize = 13.sp)
            Slider(value = app.threshold.toFloat(), onValueChange = { app.threshold = it.roundToInt() }, valueRange = -90f..-50f, steps = 7,
                colors = SliderDefaults.colors(thumbColor = C.Orange, activeTrackColor = C.Orange, inactiveTrackColor = C.Sand))
        }

        Kicker("4 · 옵션")
        Panel(Modifier.fillMaxWidth()) {
            Toggle("블루투스 클래식 검색", "1분마다 검색 가능한 블루투스 기기를 찾습니다", app.classicDiscovery) { app.classicDiscovery = it }
            Toggle("저조도 모드", "화면 밝기를 최소로 낮춥니다", app.dim) { app.dim = it }
        }

        Panel(Modifier.fillMaxWidth(), color = Color.White) {
            Text("전파 감독 0.1.1", fontWeight = FontWeight.ExtraBold)
            Text("수신 전용 · 인터넷 권한 없음 · 기록은 메모리에만 보관 · GPL-3.0\n" +
                "제조사 표: Bluetooth SIG·IEEE 공개 등록부(RFSentinel 생성 자료). 애플 신호 해석: furiousMAC/continuity 문서 참고.",
                color = C.Muted, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun Check(ok: Boolean, title: String, desc: String, action: String?, onAction: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(if (ok) C.Green else C.AmberLight).border(1.dp, if (ok) C.Green else C.Amber, CircleShape),
            contentAlignment = Alignment.Center) {
            Text(if (ok) "✓" else "!", color = if (ok) Color.White else C.Amber, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(desc, color = C.Muted, fontSize = 12.sp)
        }
        if (!ok && action != null && onAction != null) {
            Text(action, color = C.OrangeDark, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clickable(onClick = onAction).padding(8.dp))
        }
    }
}

@Composable
private fun Toggle(title: String, desc: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(desc, color = C.Muted, fontSize = 12.sp)
        }
        Switch(checked = value, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = C.Orange))
    }
}
