package dev.bluehouse.enablevolte.builtin

import android.app.IActivityManager
import android.content.AttributionSource
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import android.os.ServiceManager
import android.system.Os
import android.util.Log
import dev.bluehouse.enablevolte.HiddenApi
import moe.shizuku.server.IRemoteProcess
import moe.shizuku.server.IShizukuApplication
import moe.shizuku.server.IShizukuService
import moe.shizuku.server.IShizukuServiceConnection
import rikka.shizuku.ShizukuApiConstants
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * The built-in helper: a small process with the rights of the ADB shell (uid 2000), started through
 * this phone's own Wireless debugging, so nobody needs the separate Shizuku app.
 *
 * It speaks the part of Shizuku's protocol this app uses, which is only "forward this binder call
 * as shell", so the rest of the app works the same with either. It serves this app's uid and
 * nobody else, and offers no way to run commands.
 *
 * Runs under app_process, outside the app: no Context, no Application, no app preferences.
 */
internal class BuiltInServer private constructor(
    private val packageName: String,
    private val appUid: Int,
    private val port: Int,
    private val token: String,
) : IShizukuService.Stub() {
    private val apk = System.getProperty("java.class.path").orEmpty()

    private fun checkCaller() {
        val uid = Binder.getCallingUid()
        if (uid != appUid && uid != Process.myUid()) throw SecurityException("uid $uid is not $packageName")
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        checkCaller()
        if (code == ShizukuApiConstants.BINDER_TRANSACTION_transact) {
            data.enforceInterface(ShizukuApiConstants.BINDER_DESCRIPTOR)
            forward(data, reply)
            return true
        }
        return super.onTransact(code, data, reply, flags)
    }

    /** The whole point of the helper: repeats the app's binder call with the shell's identity. */
    private fun forward(data: Parcel, reply: Parcel?) {
        val target = data.readStrongBinder()
        val code = data.readInt()
        val flags = data.readInt()
        val call = Parcel.obtain()
        try {
            call.appendFrom(data, data.dataPosition(), data.dataAvail())
            val identity = Binder.clearCallingIdentity()
            try {
                target.transact(code, call, reply, flags)
            } finally {
                Binder.restoreCallingIdentity(identity)
            }
        } finally {
            call.recycle()
        }
    }

    override fun attachApplication(application: IShizukuApplication, args: Bundle?) {
        application.bindApplication(
            Bundle().apply {
                putInt(ShizukuApiConstants.BIND_APPLICATION_SERVER_UID, Process.myUid())
                putInt(ShizukuApiConstants.BIND_APPLICATION_SERVER_VERSION, ShizukuApiConstants.SERVER_VERSION)
                putInt(ShizukuApiConstants.BIND_APPLICATION_SERVER_PATCH_VERSION, ShizukuApiConstants.SERVER_PATCH_VERSION)
                putString(ShizukuApiConstants.BIND_APPLICATION_SERVER_SECONTEXT, seLinuxContext)
                // The user allowed this app by typing the pairing code into it.
                putBoolean(ShizukuApiConstants.BIND_APPLICATION_PERMISSION_GRANTED, true)
                putBoolean(ShizukuApiConstants.BIND_APPLICATION_SHOULD_SHOW_REQUEST_PERMISSION_RATIONALE, false)
            },
        )
    }

    override fun getVersion(): Int = ShizukuApiConstants.SERVER_VERSION

    override fun getUid(): Int = Process.myUid()

    override fun getSELinuxContext(): String =
        runCatching { File("/proc/self/attr/current").readText().trim('\u0000', '\n') }.getOrDefault("")

    override fun checkSelfPermission(): Boolean = true

    override fun shouldShowRequestPermissionRationale(): Boolean = false

    override fun exit() = exitProcess(0)

    // Not used by this app, so not offered: the smaller the helper, the less it can be misused for.
    private fun notOffered(): Nothing = throw UnsupportedOperationException("The built-in helper only forwards binder calls")

    override fun checkPermission(permission: String?): Int = notOffered()

    override fun newProcess(cmd: Array<out String>?, env: Array<out String>?, dir: String?): IRemoteProcess = notOffered()

    override fun getSystemProperty(name: String?, defaultValue: String?): String = notOffered()

    override fun setSystemProperty(name: String?, value: String?) = notOffered()

    override fun addUserService(conn: IShizukuServiceConnection?, args: Bundle?): Int = notOffered()

    override fun removeUserService(conn: IShizukuServiceConnection?, args: Bundle?): Int = notOffered()

    override fun requestPermission(requestCode: Int) = notOffered()

    override fun attachUserService(binder: IBinder?, options: Bundle?) = notOffered()

    override fun dispatchPackageChanged(intent: Intent?) = notOffered()

    override fun isHidden(uid: Int): Boolean = notOffered()

    override fun dispatchPermissionConfirmationResult(requestUid: Int, requestPid: Int, requestCode: Int, data: Bundle?) = notOffered()

    override fun getFlagsForUid(uid: Int, mask: Int): Int = notOffered()

    override fun updateFlagsForUid(uid: Int, mask: Int, value: Int) = notOffered()

    /** Hands our binder to the app's [BuiltInBinderProvider], the way the platform's `content` tool calls a provider. */
    private fun deliver() {
        val authority = packageName + BuiltInAccess.PROVIDER_SUFFIX
        val am = IActivityManager.Stub.asInterface(ServiceManager.getService("activity"))
        val holder = HiddenApi.call(
            am,
            "getContentProviderExternal",
            HiddenApi.Args(strings = listOf(authority, TAG), ints = listOf(appUid / PER_USER_RANGE), objects = listOf(Binder())),
        ) ?: error("The app's provider could not be opened")
        val provider = holder.javaClass.getField("provider").get(holder) ?: error("The app did not publish its provider")
        val shell = AttributionSource.Builder(Process.myUid()).setPackageName("com.android.shell").build()
        val extras = Bundle().apply { putBinder(BuiltInAccess.EXTRA_BINDER, this@BuiltInServer) }
        HiddenApi.call(
            provider,
            "call",
            HiddenApi.Args(strings = listOf(authority, BuiltInAccess.METHOD_ATTACH, null), objects = listOf(shell, extras)),
        )
        Log.i(TAG, "Connected to $packageName")
    }

    /**
     * The app cannot look a shell process up, so it knocks here when it starts and gets the binder
     * back through its provider. Nothing else is served, and the token keeps other apps from
     * stopping the helper.
     */
    private fun serve(socket: ServerSocket) {
        while (true) {
            runCatching {
                socket.accept().use { client ->
                    client.soTimeout = 2_000
                    when (client.getInputStream().bufferedReader().readLine()) {
                        "$token ${HelperLink.HELLO}" -> runCatching { deliver() }.onFailure { Log.w(TAG, "Unable to reach the app", it) }
                        "$token ${HelperLink.QUIT}" -> {
                            Log.i(TAG, "Stopping on request")
                            exitProcess(0)
                        }
                        else -> Unit
                    }
                }
            }.onFailure { Log.w(TAG, "Request failed", it) }
        }
    }

    /** An update moves the APK we were loaded from; start again from the new one, or leave with the app. */
    private fun followUpdates() {
        while (true) {
            Thread.sleep(WATCH_INTERVAL_MS)
            if (File(apk).exists()) continue
            val current = runCatching {
                Runtime.getRuntime().exec(arrayOf("pm", "path", packageName)).inputStream.bufferedReader().readLine()
            }.getOrNull()?.removePrefix("package:")?.trim()
            if (!current.isNullOrEmpty()) {
                Log.i(TAG, "The app was updated; restarting the helper from the new version")
                Runtime.getRuntime().exec(arrayOf("sh", "-c", HelperLink.startCommand(current, packageName, appUid, port, token)))
                Thread.sleep(1_000)
            }
            exitProcess(0)
        }
    }

    companion object {
        private const val TAG = "PixelIms5gHelper"
        private const val PER_USER_RANGE = 100_000
        private const val WATCH_INTERVAL_MS = 15_000L

        @JvmStatic
        fun main(args: Array<String>) {
            if (Process.myUid() != Process.SHELL_UID && Process.myUid() != 0) {
                System.err.println("Must run as shell")
                exitProcess(1)
            }
            // On some rooted phones the ADB shell is root. This mode promises shell rights, so keep to them.
            if (Process.myUid() == 0) {
                Os.setgid(Process.SHELL_UID)
                Os.setuid(Process.SHELL_UID)
            }
            Looper.prepareMainLooper()
            val port = args[2].toInt()
            val token = args[3]
            // Replace a helper left over from before; the port doubles as the "only one" lock.
            if (HelperLink.stop(port, token)) Thread.sleep(500)
            val socket = runCatching { ServerSocket(port, 4, InetAddress.getLoopbackAddress()) }.getOrElse {
                Log.e(TAG, "Port $port is taken", it)
                exitProcess(2)
            }
            val server = BuiltInServer(args[0], args[1].toInt(), port, token)
            thread(name = "knock") { server.serve(socket) }
            thread(name = "updates") { server.followUpdates() }
            runCatching { server.deliver() }.onFailure { Log.w(TAG, "The app is not reachable yet", it) }
            Looper.loop()
        }
    }
}
