package dev.bluehouse.enablevolte

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class HiddenApiTest {
    /** Stand-ins for a Binder stub whose method gained parameters across releases. */
    @Suppress("unused")
    class Android16 {
        fun setAllowedNetworkTypesForReason(sub: Int, reason: Int, mask: Long): Boolean = sub == 3 && reason == 0 && mask == 524288L
    }

    @Suppress("unused")
    class Android18 {
        var seen: List<Any?> = emptyList()
        fun setAllowedNetworkTypesForReason(sub: Int, reason: Int, mask: Long, pkg: String?, featureId: String?, flags: Int): Boolean {
            seen = listOf(sub, reason, mask, pkg, featureId, flags)
            return true
        }
    }

    private val args = HiddenApi.Args(ints = listOf(3, 0), longs = listOf(524288L), strings = listOf("com.android.shell"))

    @Test
    fun fillsByTypeInOrderAndCountsTheGap() {
        val types = arrayOf<Class<*>>(Int::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!, Long::class.javaPrimitiveType!!, String::class.java)
        val (values, distance) = HiddenApi.fill(types, args)
        assertArrayEquals(arrayOf<Any?>(3, 0, 524288L, "com.android.shell"), values)
        assertEquals(0, distance)
    }

    @Test
    fun aShorterFormDropsTheExtraValue() {
        val types = arrayOf<Class<*>>(Int::class.javaPrimitiveType!!, Int::class.javaPrimitiveType!!, Long::class.javaPrimitiveType!!)
        assertEquals(1, HiddenApi.fill(types, args).second)
    }

    @Test
    fun aLongerFormGetsNeutralDefaults() {
        val target = Android18()
        val m = target.javaClass.methods.first { it.name == "setAllowedNetworkTypesForReason" }
        val (values, distance) = HiddenApi.fill(m.parameterTypes, args)
        m.invoke(target, *values)
        assertEquals(listOf(3, 0, 524288L, "com.android.shell", null, 0), target.seen)
        assertEquals(2, distance)
    }

    @Test
    fun theOlderFormStillMatches() {
        val m = HiddenApi.candidates(Android16(), "setAllowedNetworkTypesForReason", args).single()
        assertEquals(true, m.invoke(Android16(), *HiddenApi.fill(m.parameterTypes, args).first))
    }

    @Test(expected = NoSuchMethodException::class)
    fun aRemovedMethodIsReportedNotGuessed() {
        HiddenApi.call(Android16(), "methodThatIsGone", args)
    }
}
