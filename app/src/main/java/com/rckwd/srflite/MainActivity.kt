package com.rckwd.srflite

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rckwd.srflite.data.AppDatabase
import com.rckwd.srflite.data.ScanRecord
import com.rckwd.srflite.ui.ActivityBarChart
import com.rckwd.srflite.ui.BevelCard
import com.rckwd.srflite.ui.CameraScannerView
import com.rckwd.srflite.ui.CubeModeIcon
import com.rckwd.srflite.ui.LaserScanOverlay
import com.rckwd.srflite.ui.LitePalette
import com.rckwd.srflite.ui.RobotMascotBadge
import com.rckwd.srflite.util.BeepHelper
import com.rckwd.srflite.util.LitePrefs
import com.rckwd.srflite.util.LiteSettings
import com.rckwd.srflite.util.copyText
import com.rckwd.srflite.util.exportRecords
import com.rckwd.srflite.util.formatDateShort
import com.rckwd.srflite.util.formatTimeShort
import com.rckwd.srflite.util.startOfDayOffset
import kotlinx.coroutines.launch
import java.util.Calendar

enum class LiteScreen { HOME, SCANNER, RIWAYAT, REKAP, PENGATURAN }

data class ScanFeedback(
    val resi: String,
    val mode: String,
    val isDuplicate: Boolean,
    val timeMs: Long
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.get(this)
        val prefs = LitePrefs(this)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = LitePalette.Cyan,
                    secondary = LitePalette.Green,
                    background = LitePalette.Bg,
                    surface = LitePalette.Surface,
                    onBackground = LitePalette.TextMain,
                    onSurface = LitePalette.TextMain
                )
            ) {
                SrfLiteApp(db = db, prefs = prefs)
            }
        }
    }
}

@Composable
private fun SrfLiteApp(db: AppDatabase, prefs: LitePrefs) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { db.scanDao() }
    val beep = remember { BeepHelper(context) }
    DisposableEffect(Unit) { onDispose { beep.release() } }

    val allRecords by dao.observeAll().collectAsState(initial = emptyList())
    var settings by remember { mutableStateOf(prefs.load()) }
    var screen by remember { mutableStateOf(LiteScreen.HOME) }
    var scanMode by remember { mutableStateOf("IN") }
    var lastFeedback by remember { mutableStateOf<ScanFeedback?>(null) }
    var lastRawCode by remember { mutableStateOf("") }
    var lastRawTime by remember { mutableLongStateOf(0L) }
    var scanPaused by remember { mutableStateOf(false) }

    var hasCamPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamPerm = granted
    }

    val startToday = remember { startOfDayOffset(0) }
    val todayRecords = remember(allRecords, startToday) { allRecords.filter { it.timestamp >= startToday } }
    val todayIn = remember(todayRecords) { todayRecords.count { it.mode == "IN" } }
    val todayOut = remember(todayRecords) { todayRecords.count { it.mode == "OUT" } }

    fun updateSettings(next: LiteSettings) {
        settings = next
        prefs.save(next)
    }

    fun handleScan(raw: String) {
        val clean = raw.trim().uppercase().replace(Regex("[^A-Z0-9\\-_]"), "")
        if (clean.length < 4) return
        val now = System.currentTimeMillis()
        if (clean == lastRawCode && (now - lastRawTime) < 1800L) return
        lastRawCode = clean
        lastRawTime = now

        scope.launch {
            val dup = dao.findByResiAndMode(clean, scanMode)
            if (dup != null) {
                beep.playDuplicate(settings)
                lastFeedback = ScanFeedback(clean, scanMode, isDuplicate = true, timeMs = now)
                if (!settings.autoContinue) scanPaused = true
            } else {
                dao.insert(ScanRecord(resi = clean, mode = scanMode, timestamp = now))
                beep.playOk(settings)
                lastFeedback = ScanFeedback(clean, scanMode, isDuplicate = false, timeMs = now)
                if (!settings.autoContinue) scanPaused = true
            }
        }
    }

    BackHandler(enabled = screen != LiteScreen.HOME) {
        screen = LiteScreen.HOME
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF071426), LitePalette.Bg, LitePalette.BgDeep))
            )
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (screen) {
                LiteScreen.HOME -> HomeScreen(
                    todayIn = todayIn,
                    todayOut = todayOut,
                    onStartScan = { mode ->
                        scanMode = mode
                        lastFeedback = null
                        scanPaused = false
                        if (!hasCamPerm) permLauncher.launch(Manifest.permission.CAMERA)
                        screen = LiteScreen.SCANNER
                    }
                )
                LiteScreen.SCANNER -> ScannerScreen(
                    mode = scanMode,
                    hasPerm = hasCamPerm,
                    scanEnabled = !scanPaused,
                    feedback = lastFeedback,
                    onRequestPerm = { permLauncher.launch(Manifest.permission.CAMERA) },
                    onCodeDetected = { handleScan(it) },
                    onToggleMode = {
                        scanMode = if (scanMode == "IN") "OUT" else "IN"
                        lastFeedback = null
                        scanPaused = false
                    },
                    onScanAgain = {
                        lastFeedback = null
                        lastRawCode = ""
                        scanPaused = false
                    },
                    onBack = { screen = LiteScreen.HOME }
                )
                LiteScreen.RIWAYAT -> RiwayatScreen(
                    records = allRecords,
                    todayTotal = todayRecords.size,
                    onDeleteOne = { id -> scope.launch { dao.deleteById(id) } },
                    onClearAll = { scope.launch { dao.clearAll() } },
                    onExportCsv = { list -> exportRecords(context, list, "CSV") },
                    onExportTxt = { list -> exportRecords(context, list, "TXT") }
                )
                LiteScreen.REKAP -> RekapScreen(
                    allRecords = allRecords,
                    onExportCsv = { list -> exportRecords(context, list, "CSV") },
                    onExportTxt = { list -> exportRecords(context, list, "TXT") }
                )
                LiteScreen.PENGATURAN -> PengaturanScreen(
                    settings = settings,
                    totalRecords = allRecords.size,
                    onSettingsChange = { updateSettings(it) },
                    onExportCsv = { exportRecords(context, allRecords, "CSV") },
                    onExportTxt = { exportRecords(context, allRecords, "TXT") },
                    onClearHistory = { scope.launch { dao.clearAll() } },
                    onResetAll = {
                        scope.launch { dao.clearAll() }
                        prefs.reset()
                        settings = prefs.load()
                    }
                )
            }
        }

        if (screen != LiteScreen.SCANNER) {
            LiteBottomNav(current = screen, onSelect = { screen = it })
        }
    }
}

// ------------------------------------------------------------------
// 1. HOME SCREEN
// ------------------------------------------------------------------
@Composable
private fun HomeScreen(
    todayIn: Int,
    todayOut: Int,
    onStartScan: (String) -> Unit
) {
    val total = todayIn + todayOut
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header with robot mascot + OFFLINE badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RobotMascotBadge(modifier = Modifier.size(64.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("SRF ", color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp, letterSpacing = 1.sp)
                        Text("LITE", color = LitePalette.Cyan, fontWeight = FontWeight.Black, fontSize = 24.sp, letterSpacing = 1.sp)
                    }
                    Text("OFFLINE SCANNER", color = LitePalette.TextSub, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                }
            }
            Surface(
                color = Color(0xFF064E3B),
                shape = RoundedCornerShape(99.dp),
                border = BorderStroke(1.dp, LitePalette.Green)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(LitePalette.Green))
                    Text("OFFLINE", color = Color(0xFFA7F3D0), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }

        // Total Aktivitas Hari Ini card
        BevelCard(
            modifier = Modifier.fillMaxWidth(),
            borderColor = LitePalette.Cyan,
            cut = 12.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("TOTAL AKTIVITAS HARI INI", color = Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(total.toString(), color = Color.White, fontSize = 44.sp, fontWeight = FontWeight.Black)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.width(6.dp).height(12.dp).background(LitePalette.Blue, RoundedCornerShape(2.dp)))
                        Box(Modifier.width(6.dp).height(20.dp).background(LitePalette.Cyan, RoundedCornerShape(2.dp)))
                        Box(Modifier.width(6.dp).height(28.dp).background(LitePalette.Green, RoundedCornerShape(2.dp)))
                    }
                }
            }
        }

        // Stat cards: SCAN IN & SCAN OUT
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BevelCard(
                modifier = Modifier.weight(1f),
                borderColor = LitePalette.Blue,
                fillColors = listOf(Color(0xFF0A2442), Color(0xFF07172C))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CubeModeIcon(LitePalette.Cyan, Modifier.size(30.dp))
                    Text(todayIn.toString(), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                    Text("SCAN IN", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
            BevelCard(
                modifier = Modifier.weight(1f),
                borderColor = LitePalette.Green,
                fillColors = listOf(Color(0xFF082E22), Color(0xFF051A14))
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CubeModeIcon(LitePalette.Green, Modifier.size(30.dp))
                    Text(todayOut.toString(), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                    Text("SCAN OUT", color = Color(0xFF86EFAC), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            "PILIH MODE SCAN",
            color = Color(0xFFE2E8F0),
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.4.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )

        // Two big mode buttons
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BevelCard(
                modifier = Modifier.weight(1f),
                borderColor = Color(0xFF38BDF8),
                fillColors = listOf(Color(0xFF0284C7), Color(0xFF0369A1)),
                strokeWidth = 1.6.dp,
                onClick = { onStartScan("IN") }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp, horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CubeModeIcon(Color.White, Modifier.size(32.dp))
                    Text("SCAN IN", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text("Paket Masuk\nGudang", color = Color(0xFFE0F2FE), fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
                }
            }
            BevelCard(
                modifier = Modifier.weight(1f),
                borderColor = Color(0xFF4ADE80),
                fillColors = listOf(Color(0xFF16A34A), Color(0xFF047857)),
                strokeWidth = 1.6.dp,
                onClick = { onStartScan("OUT") }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp, horizontal = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CubeModeIcon(Color.White, Modifier.size(32.dp))
                    Text("SCAN OUT", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text("Paket Keluar\nGudang", color = Color(0xFFDCFCE7), fontSize = 11.sp, textAlign = TextAlign.Center, lineHeight = 14.sp)
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            "SRF LITE · SIMPLE · FAST · OFFLINE",
            color = Color(0xFF64748B),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ------------------------------------------------------------------
// 2. SCANNER SCREEN
// ------------------------------------------------------------------
@Composable
private fun ScannerScreen(
    mode: String,
    hasPerm: Boolean,
    scanEnabled: Boolean,
    feedback: ScanFeedback?,
    onRequestPerm: () -> Unit,
    onCodeDetected: (String) -> Unit,
    onToggleMode: () -> Unit,
    onScanAgain: () -> Unit,
    onBack: () -> Unit
) {
    var torchOn by remember { mutableStateOf(false) }
    val accent = if (mode == "IN") LitePalette.Cyan else LitePalette.Green

    Column(modifier = Modifier.fillMaxSize().background(LitePalette.BgDeep)) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF071324))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                Icons.Default.ArrowBack,
                contentDescription = "Kembali",
                tint = LitePalette.Cyan,
                modifier = Modifier.size(26.dp).clickable { onBack() }
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onToggleMode() }) {
                Text("Scanner", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Text("MODE: SCAN $mode (tap ganti)", color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Surface(
                color = if (torchOn) Color(0xFF0EA5E9) else Color(0xFF10243E),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                modifier = Modifier.clickable { torchOn = !torchOn }
            ) {
                Text(
                    if (torchOn) "⚡ ON" else "⚡ OFF",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        // Camera viewfinder
        Box(modifier = Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
            if (hasPerm) {
                CameraScannerView(
                    modifier = Modifier.fillMaxSize(),
                    torchEnabled = torchOn,
                    enabled = scanEnabled,
                    onCodeDetected = onCodeDetected
                )
                LaserScanOverlay(accent = accent)
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Izin kamera diperlukan untuk scan barcode.", color = Color.White, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRequestPerm) { Text("Izinkan Kamera") }
                }
            }
        }

        // Hint pill + Result card + Bottom actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(LitePalette.Bg)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            BevelCard(borderColor = LitePalette.BorderDim, cut = 8.dp) {
                Text(
                    "Arahkan kamera ke barcode resi",
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 7.dp)
                )
            }

            val fb = feedback
            if (fb != null) {
                val fbColor = if (fb.isDuplicate) LitePalette.Amber else LitePalette.Green
                val fbTitle = if (fb.isDuplicate) "DUPLIKAT — SUDAH ADA!" else "SCAN BERHASIL!"
                BevelCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = fbColor,
                    fillColors = if (fb.isDuplicate) listOf(Color(0xFF332308), Color(0xFF1A1204)) else listOf(Color(0xFF062E22), Color(0xFF041A13)),
                    cut = 12.dp,
                    strokeWidth = 1.6.dp
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier.size(32.dp).clip(CircleShape).background(fbColor.copy(alpha = 0.2f)).border(1.5.dp, fbColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (fb.isDuplicate) "!" else "✓", color = fbColor, fontWeight = FontWeight.Black, fontSize = 18.sp)
                            }
                            Text(fbTitle, color = fbColor, fontWeight = FontWeight.Black, fontSize = 16.sp)
                        }
                        Text("Resi  :  ${fb.resi}", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Mode  :  SCAN ${fb.mode}", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                            ModeBadge(fb.mode)
                        }
                    }
                }
            } else {
                BevelCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = accent.copy(alpha = 0.6f),
                    cut = 12.dp
                ) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 22.dp), contentAlignment = Alignment.Center) {
                        Text("Siap scan mode $mode...", color = accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BevelCard(
                    modifier = Modifier.weight(1f),
                    borderColor = LitePalette.BorderDim,
                    onClick = onScanAgain
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Lagi", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                BevelCard(
                    modifier = Modifier.weight(1f),
                    borderColor = Color(0xFF38BDF8),
                    fillColors = listOf(Color(0xFF0EA5E9), Color(0xFF0284C7)),
                    onClick = onBack
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Kembali", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------
// 3. RIWAYAT SCREEN
// ------------------------------------------------------------------
@Composable
private fun RiwayatScreen(
    records: List<ScanRecord>,
    todayTotal: Int,
    onDeleteOne: (Long) -> Unit,
    onClearAll: () -> Unit,
    onExportCsv: (List<ScanRecord>) -> Unit,
    onExportTxt: (List<ScanRecord>) -> Unit
) {
    val context = LocalContext.current
    var modeFilter by remember { mutableStateOf("ALL") }
    var search by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }

    val filtered = remember(records, modeFilter, search) {
        val q = search.trim().lowercase()
        records.filter { r ->
            val okMode = modeFilter == "ALL" || r.mode == modeFilter
            val okQ = q.isEmpty() || r.resi.lowercase().contains(q)
            okMode && okQ
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.List, contentDescription = null, tint = LitePalette.Cyan, modifier = Modifier.size(22.dp))
                Text("Riwayat", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color(0xFF0A2442), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, LitePalette.Blue), modifier = Modifier.clickable { onExportCsv(filtered) }) {
                    Text("CSV", color = Color(0xFF7DD3FC), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Surface(color = Color(0xFF082E22), shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, LitePalette.Green), modifier = Modifier.clickable { onExportTxt(filtered) }) {
                    Text("TXT", color = Color(0xFF86EFAC), fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
                Icon(Icons.Default.Delete, contentDescription = "Hapus semua", tint = LitePalette.Red, modifier = Modifier.size(22.dp).clickable { if (records.isNotEmpty()) confirmClear = true })
            }
        }

        // Filter tabs: Semua | IN | OUT
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("ALL" to "Semua", "IN" to "IN", "OUT" to "OUT").forEach { (key, label) ->
                val active = modeFilter == key
                Surface(
                    color = if (active) Color(0xFF0EA5E9) else Color(0xFF0B1628),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (active) Color(0xFF7DD3FC) else LitePalette.BorderDim),
                    modifier = Modifier.weight(1f).clickable { modeFilter = key }
                ) {
                    Text(
                        label,
                        color = if (active) Color.White else LitePalette.TextSub,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
        }

        // Compact search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF081222), RoundedCornerShape(8.dp))
                .border(1.dp, LitePalette.BorderDim, RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = search,
                onValueChange = { search = it },
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 12.sp),
                cursorBrush = SolidColor(LitePalette.Cyan),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (search.isEmpty()) Text("Cari nomor resi...", color = Color(0xFF64748B), fontSize = 12.sp)
                        inner()
                    }
                }
            )
            if (search.isNotEmpty()) {
                Icon(Icons.Default.Close, contentDescription = "Reset", tint = LitePalette.TextSub, modifier = Modifier.size(16.dp).clickable { search = "" })
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (filtered.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                        Text("Belum ada riwayat scan.", color = LitePalette.TextSub, fontSize = 13.sp)
                    }
                }
            }
            items(filtered, key = { it.id }) { rec ->
                val isIn = rec.mode == "IN"
                val accent = if (isIn) LitePalette.Cyan else LitePalette.Green
                BevelCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = accent.copy(alpha = 0.65f),
                    cut = 8.dp,
                    onClick = { copyText(context, "Resi", rec.resi) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CubeModeIcon(accent, Modifier.size(26.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.resi, color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${formatDateShort(rec.timestamp)} · ${formatTimeShort(rec.timestamp)}", color = LitePalette.TextSub, fontSize = 10.5.sp)
                        }
                        ModeBadge(rec.mode)
                        Icon(Icons.Default.Close, contentDescription = "Hapus", tint = Color(0xFF64748B), modifier = Modifier.size(16.dp).clickable { onDeleteOne(rec.id) })
                    }
                }
            }
        }

        BevelCard(modifier = Modifier.fillMaxWidth(), borderColor = LitePalette.BorderDim, cut = 8.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Total Hari Ini", color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(todayTotal.toString(), color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = LitePalette.Surface,
            title = { Text("Hapus Semua Riwayat?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("Semua ${records.size} data scan lokal akan dihapus permanen.", color = Color(0xFFCBD5E1), fontSize = 13.sp) },
            confirmButton = {
                Button(onClick = { confirmClear = false; onClearAll() }, colors = ButtonDefaults.buttonColors(containerColor = LitePalette.Red)) {
                    Text("HAPUS")
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Batal") } }
        )
    }
}

// ------------------------------------------------------------------
// 4. REKAP SCREEN
// ------------------------------------------------------------------
@Composable
private fun RekapScreen(
    allRecords: List<ScanRecord>,
    onExportCsv: (List<ScanRecord>) -> Unit,
    onExportTxt: (List<ScanRecord>) -> Unit
) {
    var range by remember { mutableStateOf("TODAY") }
    val filtered = remember(allRecords, range) {
        when (range) {
            "TODAY" -> {
                val s = startOfDayOffset(0)
                allRecords.filter { it.timestamp >= s }
            }
            "YESTERDAY" -> {
                val s = startOfDayOffset(1)
                val e = startOfDayOffset(0)
                allRecords.filter { it.timestamp in s until e }
            }
            "7DAYS" -> {
                val s = startOfDayOffset(6)
                allRecords.filter { it.timestamp >= s }
            }
            else -> allRecords
        }
    }
    val inCnt = remember(filtered) { filtered.count { it.mode == "IN" } }
    val outCnt = remember(filtered) { filtered.count { it.mode == "OUT" } }
    val diff = inCnt - outCnt

    // 8 buckets of 3 hours across the day (00..24)
    val inBuckets = remember(filtered) {
        IntArray(8).also { arr ->
            val cal = Calendar.getInstance()
            filtered.filter { it.mode == "IN" }.forEach {
                cal.timeInMillis = it.timestamp
                arr[(cal.get(Calendar.HOUR_OF_DAY) / 3).coerceIn(0, 7)]++
            }
        }
    }
    val outBuckets = remember(filtered) {
        IntArray(8).also { arr ->
            val cal = Calendar.getInstance()
            filtered.filter { it.mode == "OUT" }.forEach {
                cal.timeInMillis = it.timestamp
                arr[(cal.get(Calendar.HOUR_OF_DAY) / 3).coerceIn(0, 7)]++
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Rekap", color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp)

        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("TODAY" to "Hari Ini", "YESTERDAY" to "Kemarin", "7DAYS" to "7 Hari", "ALL" to "Semua").forEach { (k, lbl) ->
                val act = range == k
                Surface(
                    color = if (act) Color(0xFF0EA5E9) else Color(0xFF0B1628),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (act) Color(0xFF7DD3FC) else LitePalette.BorderDim),
                    modifier = Modifier.clickable { range = k }
                ) {
                    Text(lbl, color = if (act) Color.White else LitePalette.TextSub, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BevelCard(modifier = Modifier.weight(1f), borderColor = LitePalette.Blue) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CubeModeIcon(LitePalette.Cyan, Modifier.size(24.dp))
                    Text("Scan IN", color = Color(0xFF7DD3FC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(inCnt.toString(), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                }
            }
            BevelCard(modifier = Modifier.weight(1f), borderColor = LitePalette.Green) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CubeModeIcon(LitePalette.Green, Modifier.size(24.dp))
                    Text("Scan OUT", color = Color(0xFF86EFAC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text(outCnt.toString(), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                }
            }
        }

        BevelCard(modifier = Modifier.fillMaxWidth(), borderColor = if (diff == 0) LitePalette.Green else LitePalette.Cyan) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Selisih (IN - OUT)", color = LitePalette.TextSub, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(if (diff > 0) "+$diff" else "$diff", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
                }
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(LitePalette.Green.copy(alpha = 0.2f)).border(1.5.dp, LitePalette.Green, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = LitePalette.Green, modifier = Modifier.size(22.dp))
                }
            }
        }

        BevelCard(modifier = Modifier.fillMaxWidth(), borderColor = LitePalette.BorderDim) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Grafik Aktivitas", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(LitePalette.Cyan))
                            Text("IN", color = LitePalette.TextSub, fontSize = 10.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(LitePalette.Green))
                            Text("OUT", color = LitePalette.TextSub, fontSize = 10.sp)
                        }
                    }
                }
                ActivityBarChart(inByBucket = inBuckets, outByBucket = outBuckets)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("00", "06", "12", "18", "24").forEach { hr ->
                        Text("$hr.00", color = Color(0xFF64748B), fontSize = 9.5.sp)
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BevelCard(modifier = Modifier.weight(1f), borderColor = LitePalette.Blue, onClick = { onExportCsv(filtered) }) {
                Text("Export CSV (Excel)", color = Color(0xFFBAE6FD), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
            }
            BevelCard(modifier = Modifier.weight(1f), borderColor = LitePalette.Green, onClick = { onExportTxt(filtered) }) {
                Text("Export TXT", color = Color(0xFFA7F3D0), fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
            }
        }
    }
}

// ------------------------------------------------------------------
// 5. PENGATURAN SCREEN
// ------------------------------------------------------------------
@Composable
private fun PengaturanScreen(
    settings: LiteSettings,
    totalRecords: Int,
    onSettingsChange: (LiteSettings) -> Unit,
    onExportCsv: () -> Unit,
    onExportTxt: () -> Unit,
    onClearHistory: () -> Unit,
    onResetAll: () -> Unit
) {
    var confirmAction by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Settings, contentDescription = null, tint = LitePalette.Cyan, modifier = Modifier.size(22.dp))
            Text("Pengaturan", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp)
        }

        SettingNavCard("Tentang Aplikasi", "SRF Lite v1.0.0 · 100% Offline", Icons.Default.Info, LitePalette.Cyan) {}
        SettingNavCard("Backup CSV (Excel)", "Simpan & bagikan $totalRecords data ke .csv", Icons.Default.List, LitePalette.Blue) { onExportCsv() }
        SettingNavCard("Backup TXT (Resi Polos)", "Simpan & bagikan daftar resi ke .txt", Icons.Default.List, LitePalette.Green) { onExportTxt() }
        SettingNavCard("Hapus Data Riwayat", "Kosongkan $totalRecords data scan lokal", Icons.Default.Delete, LitePalette.Red) { confirmAction = "CLEAR" }
        SettingNavCard("Reset Semua Data", "Hapus riwayat & kembalikan pengaturan default", Icons.Default.Refresh, LitePalette.Amber) { confirmAction = "RESET" }

        SettingSwitchCard("Suara Beep", "Bunyi beep saat resi terdeteksi / duplikat", settings.soundEnabled) {
            onSettingsChange(settings.copy(soundEnabled = it))
        }
        SettingSwitchCard("Getar (Vibrate)", "Getar singkat saat scan berhasil", settings.vibrateEnabled) {
            onSettingsChange(settings.copy(vibrateEnabled = it))
        }
        SettingSwitchCard("Auto Lanjut Scan", "Langsung siap scan resi berikutnya tanpa jeda", settings.autoContinue) {
            onSettingsChange(settings.copy(autoContinue = it))
        }
        SettingSwitchCard("Mode Offline", "100% lokal, tanpa internet & data aman di HP", true) {}

        Spacer(Modifier.height(4.dp))
        BevelCard(modifier = Modifier.fillMaxWidth(), borderColor = LitePalette.Cyan) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RobotMascotBadge(modifier = Modifier.size(58.dp))
                Column {
                    Row {
                        Text("SRF ", color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        Text("LITE", color = LitePalette.Cyan, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                    Text("Scan Cepat, Kerja Lebih Mudah!", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    Text("Data tersimpan lokal · Export CSV & TXT", color = LitePalette.TextSub, fontSize = 10.sp)
                }
            }
        }
    }

    if (confirmAction != null) {
        val isReset = confirmAction == "RESET"
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            containerColor = LitePalette.Surface,
            title = { Text(if (isReset) "Reset Semua Data?" else "Hapus Data Riwayat?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (isReset) "Riwayat scan dan pengaturan akan dikembalikan ke awal."
                    else "Semua $totalRecords riwayat scan lokal akan dihapus.",
                    color = Color(0xFFCBD5E1),
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isReset) onResetAll() else onClearHistory()
                        confirmAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = LitePalette.Red)
                ) { Text("LANJUT") }
            },
            dismissButton = { TextButton(onClick = { confirmAction = null }) { Text("Batal") } }
        )
    }
}

@Composable
private fun SettingNavCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconColor: Color,
    onClick: () -> Unit
) {
    BevelCard(modifier = Modifier.fillMaxWidth(), borderColor = LitePalette.BorderDim, cut = 8.dp, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(22.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text(subtitle, color = LitePalette.TextSub, fontSize = 10.5.sp)
            }
            Text("›", color = LitePalette.TextSub, fontSize = 20.sp)
        }
    }
}

@Composable
private fun SettingSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    BevelCard(modifier = Modifier.fillMaxWidth(), borderColor = LitePalette.BorderDim, cut = 8.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                Text(subtitle, color = LitePalette.TextSub, fontSize = 10.5.sp)
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = LitePalette.Blue)
            )
        }
    }
}

// ------------------------------------------------------------------
// Shared UI Pieces
// ------------------------------------------------------------------
@Composable
private fun ModeBadge(mode: String) {
    val isIn = mode == "IN"
    Surface(
        color = if (isIn) Color(0xFF0EA5E9) else Color(0xFF16A34A),
        shape = RoundedCornerShape(99.dp)
    ) {
        Text(
            text = mode,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun LiteBottomNav(current: LiteScreen, onSelect: (LiteScreen) -> Unit) {
    val items = listOf(
        Triple(LiteScreen.HOME, "Home", Icons.Default.Home),
        Triple(LiteScreen.RIWAYAT, "Riwayat", Icons.Default.List),
        Triple(LiteScreen.REKAP, "Rekap", Icons.Default.Info),
        Triple(LiteScreen.PENGATURAN, "Pengaturan", Icons.Default.Settings)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF061020))
            .border(0.6.dp, LitePalette.BorderDim)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { (scr, label, icon) ->
            val selected = current == scr
            val col = if (selected) LitePalette.Cyan else Color(0xFF64748B)
            Column(
                modifier = Modifier.clickable { onSelect(scr) }.padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(icon, contentDescription = label, tint = col, modifier = Modifier.size(21.dp))
                Text(label, color = col, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}
