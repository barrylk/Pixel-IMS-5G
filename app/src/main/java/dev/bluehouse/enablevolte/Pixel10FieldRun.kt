package dev.bluehouse.enablevolte

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.telephony.SubscriptionInfo
import android.telephony.TelephonyManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.random.Random

/**
 * One-button, roughly six-minute 5G field run for Tensor G5 Pixels (Pixel 10 family).
 *
 * In order: fresh modem (DM) recording, Wi-Fi off, the aggressive test's temporary
 * Android-side gates, an airplane-mode cycle so the modem re-attaches and resends its
 * capability report, then five minutes of signal sampling with keep-alive traffic and three
 * speed tests. The modem recording is then stopped (which is when dmd writes the file),
 * radio logs are captured, and everything goes into one ZIP in Downloads/Pixel IMS 5G.
 * Every change is undone in `finally`, also when the user presses Stop.
 */
object Pixel10FieldRun {
    /** Tensor G5 codenames: Pixel 10, 10 Pro, 10 Pro XL, 10 Pro Fold. */
    private val PIXEL_10_DEVICES = setOf("frankel", "blazer", "mustang", "rango")

    const val SAMPLE_COUNT = 60 // 5 minutes at the reporter's 5 s interval
    private const val SAMPLING_SECONDS = SAMPLE_COUNT * 5

    /** Speed tests start this many seconds into sampling. */
    private val SPEED_TEST_AT = listOf(45, 150, 255)

    /** Rough end-to-end length, for the progress bar: setup + re-attach + sampling + capture. */
    const val ESTIMATED_TOTAL_SECONDS = 30 + 45 + SAMPLING_SECONDS + 45

    private const val AIRPLANE_OFF_SECONDS = 8
    private const val DOWNLOAD_MS = 12_000L
    private const val UPLOAD_MS = 8_000L
    private const val DOWNLOAD_STREAMS = 4
    private const val UPLOAD_STREAMS = 3
    private const val DOWNLOAD_CAP_BYTES = 150L * 1024 * 1024 // per test, all streams
    private const val UPLOAD_CAP_BYTES = 40L * 1024 * 1024
    private const val SPEED_HOST = "https://speed.cloudflare.com"

    fun isSupportedDevice(): Boolean = Build.DEVICE.lowercase(Locale.US) in PIXEL_10_DEVICES

    data class Progress(val phase: String, val elapsedSeconds: Int)

    data class SpeedResult(
        val label: String,
        val startedAt: String,
        val secondsIntoSampling: Int,
        val latencyMs: Long?,
        val downMbps: Double?,
        val downBytes: Long,
        val upMbps: Double?,
        val upBytes: Long,
        val radioBefore: String,
        val radioAfter: String,
        val error: String?,
    )

    data class RunResult(
        val uri: Uri,
        val fileName: String,
        val summary: String,
        val speeds: List<SpeedResult>,
        val modemBytes: Long,
        val warnings: List<String>,
    )

    suspend fun run(context: Context, subscription: SubscriptionInfo, onProgress: (Progress) -> Unit): RunResult {
        val wallStart = System.currentTimeMillis()
        val clockStart = SystemClock.elapsedRealtime()
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US)
        val timeline = CopyOnWriteArrayList<String>()
        val warnings = CopyOnWriteArrayList<String>()
        fun elapsed() = ((SystemClock.elapsedRealtime() - clockStart) / 1000).toInt()
        fun phase(text: String) {
            timeline += "${stamp.format(Date())} (+${elapsed()}s) $text"
            onProgress(Progress(text, elapsed()))
        }

        val moder = SubscriptionModer(context, subscription.subscriptionId)
        val rootReady = PrivilegeManager.activeMode == PrivilegeMode.ROOT && PrivilegeManager.isRootReady()
        check(rootReady) { "The Pixel 10 field run needs root (modem logging and radio logs are root-only)." }

        var modemWasOn = false
        var modemTouched = false
        var restoreRootForce = false
        var isolation: MobileRadioIsolationSession? = null
        try {
            // 1. Fresh modem recording. A restart makes dmd file away anything recorded before.
            phase("Starting the modem log")
            val before = runCatching { RadioLogExport.modemLoggingStatus() }.getOrNull()
            modemWasOn = before?.state == RadioLogDigest.ModemLoggingState.RUNNING ||
                before?.state == RadioLogDigest.ModemLoggingState.STARTING
            var modemStarted = false
            if (before == null || before.state == RadioLogDigest.ModemLoggingState.UNSUPPORTED) {
                warnings += "This build does not expose modem logging; the run continues without a modem log."
            } else {
                modemTouched = true
                if (modemWasOn) RadioLogExport.setModemLogging(false)
                val started = RadioLogExport.setModemLogging(true)
                modemStarted = started.state == RadioLogDigest.ModemLoggingState.RUNNING
                if (!modemStarted) warnings += "Modem log did not report running: ${started.message}"
            }
            // Only files the logger finishes from here on belong to this run.
            val modemSince = System.currentTimeMillis() - 2_000

            // 2. Mobile radio only.
            phase("Turning Wi-Fi off for the test")
            val iso = withContext(Dispatchers.IO) { MobileRadioIsolation.begin() }
            isolation = iso.session
            check(iso.active) { iso.message }

            // 3. The aggressive test's temporary Android-side 5G gates.
            phase("Opening the temporary 5G settings")
            withContext(Dispatchers.IO) {
                if (!moder.getRootForceReport().active) {
                    moder.applyRootForce()
                    restoreRootForce = true
                }
            }

            // 4. Re-attach, so the modem log holds the capability report sent to the network.
            phase("Airplane mode on for ${AIRPLANE_OFF_SECONDS}s so the phone re-attaches")
            val cycle = withContext(Dispatchers.IO) {
                org.json.JSONObject(PrivilegeManager.cycleAirplaneMode(AIRPLANE_OFF_SECONDS))
            }
            if (!cycle.optBoolean("ok")) warnings += "Airplane cycle: ${cycle.optString("message")}"
            phase("Waiting for mobile data to come back")
            val dataBack = waitForMobileData(context, subscription.subscriptionId, timeoutMs = 60_000)
            if (!dataBack) warnings += "Mobile data was not back within 60 s of the airplane cycle."
            phase(if (dataBack) "Mobile data is back" else "Continuing without confirmed mobile data")

            // 5. Five minutes of sampling, with traffic and speed tests alongside.
            val speeds = CopyOnWriteArrayList<SpeedResult>()
            val samplingStart = SystemClock.elapsedRealtime()
            phase("Sampling signal for 5 minutes with traffic and 3 speed tests")
            val report = coroutineScope {
                val traffic = launch(Dispatchers.IO) {
                    var next = 0
                    while (isActive) {
                        val into = ((SystemClock.elapsedRealtime() - samplingStart) / 1000).toInt()
                        if (next < SPEED_TEST_AT.size && into >= SPEED_TEST_AT[next]) {
                            val label = "Speed test ${next + 1}/${SPEED_TEST_AT.size}"
                            phase("$label running")
                            val result = speedTest(context, moder, label, into, stamp)
                            speeds += result
                            phase(
                                "$label: " + (
                                    result.error ?: (
                                        "down ${mbps(result.downMbps)}, up ${mbps(result.upMbps)}, " +
                                            "latency ${result.latencyMs ?: "?"} ms"
                                        )
                                    ),
                            )
                            next++
                        } else {
                            runCatching { keepAlive(context) }
                            delay(3_000)
                        }
                    }
                }
                try {
                    FieldTestReporter.capture(
                        context = context,
                        subscription = subscription,
                        modeLabel = "Pixel 10 5G field run; aggressive gates, airplane re-attach, traffic and speed tests",
                        wifiIsolation = iso.message,
                        sampleCount = SAMPLE_COUNT,
                    ) { done, total ->
                        onProgress(Progress("Sampling signal: $done/$total samples", elapsed()))
                    }
                } finally {
                    traffic.cancelAndJoin()
                }
            }
            phase("Sampling finished: ${report.summary}")

            // 6. Stopping the logger is what makes dmd write the file.
            if (modemStarted) {
                phase("Stopping the modem log so it writes the file")
                RadioLogExport.setModemLogging(false)
                val finished = waitForFinishedModemLog(modemSince, timeoutMs = 45_000)
                if (finished == null) {
                    warnings += "The modem log file did not appear within 45 s; the bundle may lack it."
                } else {
                    phase("Modem log written: ${finished.latestBytes / 1024} KiB")
                }
            }

            // 7. Radio logs (text redacted) plus this run's modem files.
            phase("Collecting radio logs")
            val tempZip = File(context.cacheDir, "p10-run-radio.zip")
            val radio = runCatching {
                RadioLogExport.captureToFile(tempZip, redact = true, includeModem = modemStarted, modemSinceMs = modemSince)
            }.onFailure { warnings += "Radio log capture failed: ${it.message}" }.getOrNull()
            val modemBytes = radio?.optLong("modemBytes") ?: 0L
            if (modemStarted && radio != null && modemBytes == 0L) {
                warnings += "No modem log bytes were collected for this run."
            }

            // 8. One bundle in Downloads.
            phase("Saving the bundle")
            val summary = buildSummary(report.summary, speeds, modemBytes)
            val runText = buildRunText(context, subscription, wallStart, timeline, speeds, warnings, summary, radio)
            val bundle = withContext(Dispatchers.IO) {
                writeBundle(context, runText, report, tempZip.takeIf { radio != null && it.isFile })
            }
            tempZip.delete()
            phase("Done: ${bundle.second}")
            return RunResult(bundle.first, bundle.second, summary, speeds.toList(), modemBytes, warnings.toList())
        } finally {
            withContext(NonCancellable) {
                onProgress(Progress("Restoring settings", elapsed()))
                if (restoreRootForce) {
                    val ok = withContext(Dispatchers.IO) { runCatching { moder.restoreRootForce() }.getOrDefault(false) }
                    if (!ok) warnings += "The temporary 5G settings were not fully restored."
                }
                if (isolation?.restore() == false) warnings += "Wi-Fi could not be restored; turn it back on by hand."
                // Modem logging back to how it was before the run.
                if (modemTouched) {
                    runCatching {
                        val now = RadioLogExport.modemLoggingStatus().state
                        val running = now == RadioLogDigest.ModemLoggingState.RUNNING ||
                            now == RadioLogDigest.ModemLoggingState.STARTING
                        if (modemWasOn && !running) RadioLogExport.setModemLogging(true)
                        if (!modemWasOn && running) RadioLogExport.setModemLogging(false)
                    }
                }
            }
        }
    }

    private fun mbps(value: Double?): String = value?.let { "%.1f Mbps".format(Locale.US, it) } ?: "n/a"

    private fun cellularNetwork(context: Context): Network? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        return cm.allNetworks.firstOrNull { network ->
            cm.getNetworkCapabilities(network)?.let {
                it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            } == true
        }
    }

    /** Opens [url] on the cellular network when one is up, so a stray Wi-Fi cannot carry the test. */
    private fun open(context: Context, url: String): HttpURLConnection {
        val target = URL(url)
        val connection = (cellularNetwork(context)?.openConnection(target) ?: target.openConnection()) as HttpURLConnection
        connection.connectTimeout = 6_000
        connection.readTimeout = 6_000
        connection.useCaches = false
        return connection
    }

    private suspend fun waitForMobileData(context: Context, subId: Int, timeoutMs: Long): Boolean {
        val tm = context.getSystemService(TelephonyManager::class.java).createForSubscriptionId(subId)
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        delay(3_000)
        while (SystemClock.elapsedRealtime() < deadline) {
            val connected = runCatching { tm.dataState == TelephonyManager.DATA_CONNECTED }.getOrDefault(false)
            if (connected && cellularNetwork(context) != null) return true
            delay(1_000)
        }
        return false
    }

    private suspend fun waitForFinishedModemLog(since: Long, timeoutMs: Long): ModemLoggingStatus? {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            val status = runCatching { RadioLogExport.modemLoggingStatus() }.getOrNull()
            if (status != null && status.latestModified >= since && status.latestBytes > 0) {
                // Give dmd a moment in case it is still closing the file.
                delay(2_000)
                return runCatching { RadioLogExport.modemLoggingStatus() }.getOrNull() ?: status
            }
            delay(1_500)
        }
        return null
    }

    private fun keepAlive(context: Context) {
        val connection = open(context, "https://connectivitycheck.gstatic.com/generate_204")
        try {
            connection.inputStream.use { it.read() }
        } finally {
            connection.disconnect()
        }
    }

    private fun radioLine(moder: SubscriptionModer): String = runCatching {
        val r = moder.getRadioDiagnostics()
        buildString {
            append(r.displayTechnology)
            if (r.usingCarrierAggregation) append(", LTE CA")
            if (r.endcAvailable == true) append(", EN-DC offered")
            if (r.nrBands.isNotEmpty()) append(", NR bands ${r.nrBands.joinToString()}")
            if (r.lteBands.isNotEmpty()) append(", LTE bands ${r.lteBands.joinToString()}")
        }
    }.getOrElse { "unreadable (${it.javaClass.simpleName})" }

    private suspend fun speedTest(
        context: Context,
        moder: SubscriptionModer,
        label: String,
        secondsIntoSampling: Int,
        stamp: SimpleDateFormat,
    ): SpeedResult {
        val startedAt = stamp.format(Date())
        val radioBefore = radioLine(moder)
        return try {
            val latency = measureLatency(context)
            val (downBytes, downMs) = download(context)
            val (upBytes, upMs) = upload(context)
            SpeedResult(
                label = label,
                startedAt = startedAt,
                secondsIntoSampling = secondsIntoSampling,
                latencyMs = latency,
                downMbps = rate(downBytes, downMs),
                downBytes = downBytes,
                upMbps = rate(upBytes, upMs),
                upBytes = upBytes,
                radioBefore = radioBefore,
                radioAfter = radioLine(moder),
                error = null,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            SpeedResult(
                label = label,
                startedAt = startedAt,
                secondsIntoSampling = secondsIntoSampling,
                latencyMs = null,
                downMbps = null,
                downBytes = 0,
                upMbps = null,
                upBytes = 0,
                radioBefore = radioBefore,
                radioAfter = radioLine(moder),
                error = "failed: ${failure.message ?: failure.javaClass.simpleName}",
            )
        }
    }

    private fun rate(bytes: Long, ms: Long): Double? = if (bytes <= 0 || ms <= 0) null else bytes * 8.0 / ms / 1000.0

    /** Median of five tiny requests, in ms. */
    private fun measureLatency(context: Context): Long? {
        val times = (1..5).mapNotNull {
            runCatching {
                val connection = open(context, "$SPEED_HOST/__down?bytes=0")
                val t0 = SystemClock.elapsedRealtime()
                try {
                    connection.inputStream.use { it.readBytes() }
                } finally {
                    connection.disconnect()
                }
                SystemClock.elapsedRealtime() - t0
            }.getOrNull()
        }.sorted()
        return times.getOrNull(times.size / 2)
    }

    /** Parallel downloads for a fixed time or byte cap. Returns (bytes, ms). */
    private suspend fun download(context: Context): Pair<Long, Long> = coroutineScope {
        val total = AtomicLong()
        val t0 = SystemClock.elapsedRealtime()
        val stopAt = t0 + DOWNLOAD_MS
        (1..DOWNLOAD_STREAMS).map {
            async(Dispatchers.IO) {
                val buffer = ByteArray(64 * 1024)
                while (SystemClock.elapsedRealtime() < stopAt && total.get() < DOWNLOAD_CAP_BYTES && isActive) {
                    val connection = open(context, "$SPEED_HOST/__down?bytes=25000000")
                    try {
                        connection.inputStream.use { input ->
                            while (SystemClock.elapsedRealtime() < stopAt && total.get() < DOWNLOAD_CAP_BYTES && isActive) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total.addAndGet(n.toLong())
                            }
                        }
                    } finally {
                        connection.disconnect()
                    }
                }
            }
        }.awaitAll()
        total.get() to (SystemClock.elapsedRealtime() - t0)
    }

    /** Parallel chunked uploads for a fixed time or byte cap. Returns (bytes, ms). */
    private suspend fun upload(context: Context): Pair<Long, Long> = coroutineScope {
        val total = AtomicLong()
        val t0 = SystemClock.elapsedRealtime()
        val stopAt = t0 + UPLOAD_MS
        val chunk = Random.nextBytes(64 * 1024)
        (1..UPLOAD_STREAMS).map {
            async(Dispatchers.IO) {
                val connection = open(context, "$SPEED_HOST/__up")
                try {
                    connection.requestMethod = "POST"
                    connection.doOutput = true
                    connection.setChunkedStreamingMode(64 * 1024)
                    connection.setRequestProperty("Content-Type", "application/octet-stream")
                    connection.outputStream.use { out ->
                        while (SystemClock.elapsedRealtime() < stopAt && total.get() < UPLOAD_CAP_BYTES && isActive) {
                            out.write(chunk)
                            total.addAndGet(chunk.size.toLong())
                        }
                    }
                    runCatching { connection.inputStream.use { it.readBytes() } }
                } finally {
                    connection.disconnect()
                }
            }
        }.awaitAll()
        total.get() to (SystemClock.elapsedRealtime() - t0)
    }

    private fun buildSummary(reportSummary: String, speeds: List<SpeedResult>, modemBytes: Long): String {
        val ok = speeds.filter { it.error == null }
        val down = ok.mapNotNull { it.downMbps }
        val up = ok.mapNotNull { it.upMbps }
        val speedText = if (down.isEmpty()) {
            "no speed test completed"
        } else {
            "best down ${mbps(down.max())}, best up ${mbps(up.maxOrNull())}"
        }
        val nrDuringTests = speeds.any { "NR bands" in it.radioBefore || "NR bands" in it.radioAfter }
        return listOf(
            reportSummary,
            speedText,
            if (nrDuringTests) "NR band seen during a speed test" else "no NR band seen during speed tests",
            "modem log ${modemBytes / 1024} KiB",
        ).joinToString("; ")
    }

    private fun buildRunText(
        context: Context,
        subscription: SubscriptionInfo,
        wallStart: Long,
        timeline: List<String>,
        speeds: List<SpeedResult>,
        warnings: List<String>,
        summary: String,
        radio: org.json.JSONObject?,
    ): String = buildString {
        val full = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US)
        appendLine("Pixel IMS 5G - Pixel 10 5G field run")
        appendLine("Started: ${full.format(Date(wallStart))}")
        appendLine("Finished: ${full.format(Date())}")
        appendLine("App: ${runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE}, build ${Build.ID}")
        appendLine(
            "SIM: ${subscription.uniqueName}, MCC-MNC ${subscription.mccString}-${subscription.mncString}, " +
                "carrier ID ${subscription.carrierId}",
        )
        appendLine()
        appendLine("SUMMARY")
        appendLine(summary)
        appendLine()
        appendLine("SPEED TESTS (Cloudflare, mobile network only)")
        if (speeds.isEmpty()) appendLine("  none ran")
        speeds.forEach {
            appendLine("  ${it.label} at ${it.startedAt} (+${it.secondsIntoSampling}s into sampling)")
            if (it.error != null) {
                appendLine("    ${it.error}")
            } else {
                appendLine(
                    "    latency ${it.latencyMs ?: "?"} ms; download ${mbps(it.downMbps)} (${it.downBytes / 1024} KiB); " +
                        "upload ${mbps(it.upMbps)} (${it.upBytes / 1024} KiB)",
                )
            }
            appendLine("    radio before: ${it.radioBefore}")
            appendLine("    radio after:  ${it.radioAfter}")
        }
        appendLine()
        appendLine("WARNINGS")
        if (warnings.isEmpty()) appendLine("  none") else warnings.forEach { appendLine("  $it") }
        appendLine()
        appendLine("RADIO LOGS")
        if (radio == null) {
            appendLine("  not captured")
        } else {
            appendLine(
                "  modem files ${radio.optInt("modemFiles")}, ${radio.optLong("modemBytes") / 1024} KiB; " +
                    "modem logging ${radio.optString("modemState")}",
            )
            appendLine("  RIL files ${radio.optInt("rilFiles")} from ${radio.optString("rilDirectory")}")
            radio.optJSONArray("endcEvents")?.let { a ->
                appendLine("  5G / EN-DC events (redacted):")
                for (i in 0 until a.length()) appendLine("    ${a.getString(i)}")
            }
        }
        appendLine()
        appendLine("TIMELINE")
        timeline.forEach { appendLine("  $it") }
        appendLine()
        appendLine("PRIVACY")
        appendLine("  Text logs are redacted. Files under radio/modem-dm/ are raw modem logs and are NOT redacted:")
        appendLine("  they contain subscriber identifiers (IMSI/IMEI). Share them only with someone you trust.")
    }

    /** Writes the ZIP to Downloads/Pixel IMS 5G and returns (uri, file name). */
    private fun writeBundle(context: Context, runText: String, report: FieldTestResult, radioZip: File?): Pair<Uri, String> {
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val fileName = "PixelIMS5G-P10-field-run-$timestamp.zip"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Pixel IMS 5G")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = requireNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)) {
            "Android could not create the field-run bundle in Downloads"
        }
        try {
            val out = requireNotNull(resolver.openOutputStream(uri, "w")) { "Android could not open the bundle" }
            ZipOutputStream(out.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("run-summary.txt"))
                zip.write(runText.toByteArray())
                zip.closeEntry()
                resolver.openInputStream(report.uri)?.use { input ->
                    zip.putNextEntry(ZipEntry("field-report.txt"))
                    input.copyTo(zip)
                    zip.closeEntry()
                }
                radioZip?.let { file ->
                    ZipInputStream(file.inputStream().buffered()).use { radio ->
                        while (true) {
                            val entry = radio.nextEntry ?: break
                            // Entry names come from our own root service; still refuse path tricks.
                            if (entry.isDirectory || entry.name.contains("..")) continue
                            zip.putNextEntry(ZipEntry("radio/${entry.name}"))
                            radio.copyTo(zip)
                            zip.closeEntry()
                        }
                    }
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri to fileName
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    }
}
