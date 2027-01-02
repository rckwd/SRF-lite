package com.rckwd.srflite.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import com.rckwd.srflite.data.ScanRecord
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class LiteSettings(
    val soundEnabled: Boolean = true,
    val vibrateEnabled: Boolean = true,
    val autoContinue: Boolean = true
)

class LitePrefs(context: Context) {
    private val sp = context.getSharedPreferences("srf_lite_prefs", Context.MODE_PRIVATE)

    fun load(): LiteSettings = LiteSettings(
        soundEnabled = sp.getBoolean("sound", true),
        vibrateEnabled = sp.getBoolean("vibrate", true),
        autoContinue = sp.getBoolean("auto_continue", true)
    )

    fun save(s: LiteSettings) {
        sp.edit()
            .putBoolean("sound", s.soundEnabled)
            .putBoolean("vibrate", s.vibrateEnabled)
            .putBoolean("auto_continue", s.autoContinue)
            .apply()
    }

    fun reset() {
        sp.edit().clear().apply()
    }
}

class BeepHelper(private val context: Context) {
    private val toneGen: ToneGenerator? = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 90)
    } catch (_: Throwable) {
        null
    }

    fun playOk(settings: LiteSettings) {
        if (settings.soundEnabled) {
            try { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 95) } catch (_: Throwable) {}
        }
        if (settings.vibrateEnabled) vibrate(55L)
    }

    fun playDuplicate(settings: LiteSettings) {
        if (settings.soundEnabled) {
            try { toneGen?.startTone(ToneGenerator.TONE_SUP_ERROR, 260) } catch (_: Throwable) {}
        }
        if (settings.vibrateEnabled) vibrate(180L)
    }

    private fun vibrate(ms: Long) {
        try {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(ms)
            }
        } catch (_: Throwable) {}
    }

    fun release() {
        try { toneGen?.release() } catch (_: Throwable) {}
    }
}

fun formatDateShort(ts: Long): String =
    SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date(ts))

fun formatTimeShort(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date(ts))

fun startOfDayOffset(daysAgo: Int): Long {
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    cal.add(Calendar.DAY_OF_YEAR, -daysAgo)
    return cal.timeInMillis
}

fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label disalin", Toast.LENGTH_SHORT).show()
}

fun exportRecords(context: Context, records: List<ScanRecord>, format: String, shareAfter: Boolean = true) {
    if (records.isEmpty()) {
        Toast.makeText(context, "Belum ada data untuk di-export.", Toast.LENGTH_SHORT).show()
        return
    }
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    val isCsv = format.equals("CSV", ignoreCase = true)
    val ext = if (isCsv) "csv" else "txt"
    val mime = if (isCsv) "text/csv" else "text/plain"
    val fileName = "SRF_Lite_$stamp.$ext"

    val content = if (isCsv) {
        val sb = StringBuilder()
        // UTF-8 BOM agar Excel langsung membaca kolom & karakter dengan benar
        sb.append('\uFEFF')
        sb.append("Resi,Mode,Tanggal,Jam\r\n")
        val df = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val tf = SimpleDateFormat("HH:mm:ss", Locale.US)
        records.forEach { r ->
            val d = Date(r.timestamp)
            val safeResi = r.resi.replace("\"", "\"\"")
            sb.append("\"$safeResi\",${r.mode},${df.format(d)},${tf.format(d)}\r\n")
        }
        sb.toString()
    } else {
        records.joinToString("\n") { it.resi }
    }

    val bytes = content.toByteArray(Charsets.UTF_8)

    // 1. Save to Downloads (Android 10+ via MediaStore, Android 7-9 cache share fallback)
    var savedMsg = "File siap dibagikan: $fileName"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        try {
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                savedMsg = "Tersimpan di Download/$fileName"
            }
        } catch (_: Throwable) {}
    }
    Toast.makeText(context, savedMsg, Toast.LENGTH_SHORT).show()

    // 2. Also offer share sheet via FileProvider
    if (shareAfter) {
        try {
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(dir, fileName)
            outFile.writeBytes(bytes)
            val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Bagikan $fileName"))
        } catch (_: Throwable) {}
    }
}
