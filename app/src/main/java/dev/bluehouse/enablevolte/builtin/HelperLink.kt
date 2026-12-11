package dev.bluehouse.enablevolte.builtin

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** How the app starts [BuiltInServer] and gets its attention. Both sides use it; plain JVM code. */
internal object HelperLink {
    const val HELLO = "hello"
    const val QUIT = "quit"

    /** Kept by name in proguard-rules.pro: app_process looks it up as text. */
    private const val SERVER_CLASS = "dev.bluehouse.enablevolte.builtin.BuiltInServer"

    /** Detached from the ADB session that starts it, which ends right afterwards. */
    fun startCommand(apk: String, packageName: String, uid: Int, port: Int, token: String): String =
        "CLASSPATH=$apk setsid app_process -Djava.class.path=$apk /system/bin --nice-name=$packageName:helper " +
            "$SERVER_CLASS $packageName $uid $port $token </dev/null >/dev/null 2>&1 &"

    private fun say(port: Int, token: String, word: String): Boolean = runCatching {
        Socket().use {
            it.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 1_000)
            it.getOutputStream().write("$token $word\n".toByteArray())
            it.getOutputStream().flush()
        }
    }.isSuccess

    /** Asks a running helper for its binder. False when none is listening. Blocking. */
    fun knock(port: Int, token: String): Boolean = say(port, token, HELLO)

    /** Stops a running helper. Blocking. */
    fun stop(port: Int, token: String): Boolean = say(port, token, QUIT)
}
