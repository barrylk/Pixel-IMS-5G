package dev.bluehouse.enablevolte

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RadioLogCaptureResult(
    val uri: Uri,
    val fileName: String,
    val fileCount: Int,
    val bytes: Long,
    val rilFiles: Int,
    val rilDirectory: String,
    val skipped: Int,
    val endcEvents: List<String>,
    val uecap: List<String>,
    val bootTime: String,
    val modemFiles: Int,
    val modemBytes: Long,
)

/** Shannon modem diagnostic logging as the root service reports it. */
data class ModemLoggingStatus(
    val state: RadioLogDigest.ModemLoggingState,
    val directory: String,
    val files: Int,
    val bytes: Long,
    val message: String,
    /** Newest finished recording (epoch ms, bytes); 0 when there is none. */
    val latestModified: Long = 0L,
    val latestBytes: Long = 0L,
) {
    companion object {
        fun parse(raw: String): ModemLoggingStatus {
            val json = JSONObject(raw)
            return ModemLoggingStatus(
                state = runCatching { RadioLogDigest.ModemLoggingState.valueOf(json.optString("state")) }
                    .getOrDefault(RadioLogDigest.ModemLoggingState.UNSUPPORTED),
                directory = json.optString("directory"),
                files = json.optInt("files"),
                bytes = json.optLong("bytes"),
                message = json.optString("message"),
                latestModified = json.optLong("latestModified"),
                latestBytes = json.optLong("latestBytes"),
            )
        }
    }
}

/**
 * Saves a root radio-log ZIP to Downloads/Pixel IMS 5G, next to Field Test reports.
 *
 * The app owns the MediaStore entry and hands the root service a writable descriptor for
 * it, so the root process never creates files the app cannot read or share.
 */
object RadioLogExport {
    suspend fun modemLoggingStatus(): ModemLoggingStatus = withContext(Dispatchers.IO) {
        ModemLoggingStatus.parse(PrivilegeManager.getModemLoggingStatus())
    }

    suspend fun setModemLogging(enable: Boolean): ModemLoggingStatus = withContext(Dispatchers.IO) {
        ModemLoggingStatus.parse(PrivilegeManager.setModemLogging(enable))
    }

    /**
     * Writes the root radio-log ZIP into [target] (an app-private file) and returns the
     * service's JSON result. Used by the Pixel 10 field run, which repacks it into one bundle.
     */
    suspend fun captureToFile(target: java.io.File, redact: Boolean, includeModem: Boolean, modemSinceMs: Long): JSONObject =
        withContext(Dispatchers.IO) {
            val descriptor = android.os.ParcelFileDescriptor.open(
                target,
                android.os.ParcelFileDescriptor.MODE_CREATE or
                    android.os.ParcelFileDescriptor.MODE_TRUNCATE or
                    android.os.ParcelFileDescriptor.MODE_WRITE_ONLY,
            )
            val json = JSONObject(descriptor.use { PrivilegeManager.captureRadioLogs(it, redact, includeModem, modemSinceMs) })
            check(json.optBoolean("ok")) { json.optString("message").ifBlank { "Radio log capture failed." } }
            json
        }

    suspend fun capture(context: Context, redact: Boolean, includeModem: Boolean): RadioLogCaptureResult = withContext(Dispatchers.IO) {
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val fileName = "PixelIMS5G-radio-logs-$timestamp.zip"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Pixel IMS 5G")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)) {
            "Android could not create the log archive in Downloads"
        }
        try {
            val descriptor = requireNotNull(resolver.openFileDescriptor(uri, "w")) {
                "Android could not open the log archive"
            }
            // Binder hands the root service its own copy of the descriptor, which it closes
            // after writing; this process closes its copy here.
            val json = JSONObject(descriptor.use { PrivilegeManager.captureRadioLogs(it, redact, includeModem) })
            check(json.optBoolean("ok")) { json.optString("message").ifBlank { "Radio log capture failed." } }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            fun strings(key: String) = json.optJSONArray(key)?.let { a -> List(a.length()) { a.getString(it) } }.orEmpty()
            RadioLogCaptureResult(
                uri = uri,
                fileName = fileName,
                fileCount = json.optJSONArray("files")?.length() ?: 0,
                bytes = json.optLong("bytes"),
                rilFiles = json.optInt("rilFiles"),
                rilDirectory = json.optString("rilDirectory"),
                skipped = json.optJSONArray("skipped")?.length() ?: 0,
                endcEvents = strings("endcEvents"),
                uecap = strings("uecap"),
                bootTime = json.optString("bootTime"),
                modemFiles = json.optInt("modemFiles"),
                modemBytes = json.optLong("modemBytes"),
            )
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    }
}
