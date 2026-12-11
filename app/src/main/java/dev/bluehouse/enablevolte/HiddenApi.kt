package dev.bluehouse.enablevolte

import android.util.Log
import java.lang.reflect.Method

/**
 * Last-resort caller for hidden Binder methods whose signatures change between Android releases.
 *
 * Android 15, 16 and 17 each added or reordered parameters on calls this app depends on
 * (subscription lookups, network-type masks, carrier config). The known signatures are always
 * tried first by the caller; this is used only after they fail, so a future release (Android 18)
 * degrades to "best match by name and parameter types" instead of crashing the app.
 *
 * Arguments are filled by type, in order: each Int parameter takes the next value from [Args.ints],
 * each Long from [Args.longs], each String from [Args.strings], each Boolean from [Args.booleans].
 * A parameter with no value left gets a neutral default (0, 0L, null, false; other objects null).
 * Overloads that need fewer invented or dropped values are preferred.
 */
object HiddenApi {
    private const val TAG = "HiddenApi"

    data class Args(
        val ints: List<Int> = emptyList(),
        val longs: List<Long> = emptyList(),
        val strings: List<String?> = emptyList(),
        val booleans: List<Boolean> = emptyList(),
        /** Values for every other parameter type (a Bundle, a listener), in order; null is passed as given. */
        val objects: List<Any?> = emptyList(),
    )

    /** Builds the argument array for [types]; returns the values and how far the match is from exact. */
    fun fill(types: Array<Class<*>>, args: Args): Pair<Array<Any?>, Int> {
        var i = 0
        var l = 0
        var s = 0
        var b = 0
        var o = 0
        var invented = 0
        val out = types.map { t ->
            when (t) {
                Int::class.javaPrimitiveType, Int::class.javaObjectType ->
                    if (i < args.ints.size) args.ints[i++] else 0.also { invented++ }
                Long::class.javaPrimitiveType, Long::class.javaObjectType ->
                    if (l < args.longs.size) args.longs[l++] else 0L.also { invented++ }
                String::class.java ->
                    if (s < args.strings.size) args.strings[s++] else null.also { invented++ }
                Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType ->
                    if (b < args.booleans.size) args.booleans[b++] else false.also { invented++ }
                else -> if (o < args.objects.size) args.objects[o++] else null.also { invented++ }
            }
        }.toTypedArray()
        // Values the caller supplied but the method has no slot for also count against the match.
        val dropped = (args.ints.size - i) + (args.longs.size - l) + (args.strings.size - s) + (args.booleans.size - b) + (args.objects.size - o)
        return out to invented + dropped
    }

    /** The public overloads of [name] on [target], best match first. */
    fun candidates(target: Any, name: String, args: Args): List<Method> =
        target.javaClass.methods.filter { it.name == name }.sortedBy { fill(it.parameterTypes, args).second }

    /** Calls the best-matching overload of [name]; throws if the method no longer exists at all. */
    fun call(target: Any, name: String, args: Args): Any? {
        val methods = candidates(target, name, args)
        if (methods.isEmpty()) throw NoSuchMethodException("${target.javaClass.name}.$name is not on this Android build")
        var last: Throwable? = null
        for (m in methods) {
            try {
                val (values, distance) = fill(m.parameterTypes, args)
                if (distance > 0) Log.w(TAG, "$name: using the ${m.parameterTypes.size}-argument form (match distance $distance)")
                // AIDL proxies are private classes, so even their public methods need this.
                m.isAccessible = true
                return m.invoke(target, *values)
            } catch (e: IllegalArgumentException) {
                last = e
            } catch (e: java.lang.reflect.InvocationTargetException) {
                // Surface what the system service threw (a SecurityException, say) as if called directly.
                throw e.targetException
            }
        }
        throw last ?: NoSuchMethodException(name)
    }
}
