package dev.bluehouse.enablevolte

import android.content.Context
import android.os.ServiceManager
import android.telephony.TelephonyManager
import com.android.internal.telephony.ITelephony

/** The calling registration of one or more SIMs, which is what the status-bar icons show. */
data class ImsRegistration(val volte: Boolean, val voWifi: Boolean, val vonr: Boolean = false) {
    val label: String get() = when {
        voWifi && (volte || vonr) -> "VoLTE and VoWiFi"
        voWifi -> "VoWiFi"
        vonr -> "VoNR"
        volte -> "VoLTE"
        else -> "Not registered"
    }

    companion object {
        val NONE = ImsRegistration(volte = false, voWifi = false)

        /** From (registered, technology) per SIM; the numbers are ImsRegistrationImplBase's REGISTRATION_TECH_*. */
        fun of(sims: List<Pair<Boolean, Int>>): ImsRegistration {
            val active = sims.filter { it.first }.map { it.second }
            return ImsRegistration(volte = TECH_LTE in active || TECH_NR in active, voWifi = TECH_IWLAN in active, vonr = TECH_NR in active)
        }

        const val TECH_LTE = 0
        const val TECH_IWLAN = 1
        const val TECH_NR = 3
    }
}

object ImsRegistrationReader {
    /**
     * Android asks for no permission here, so this works in the background and while the helper is
     * away. Null when the phone process did not answer, which is not the same as "not registered".
     */
    fun read(subscriptionIds: IntArray): ImsRegistration? = runCatching {
        val phone = ITelephony.Stub.asInterface(ServiceManager.getService(Context.TELEPHONY_SERVICE) ?: return null)
        ImsRegistration.of(
            subscriptionIds.map { id ->
                val registered = phone.isImsRegistered(id)
                registered to if (registered) technology(phone, id) else -1
            },
        )
    }.getOrNull()

    private fun technology(phone: ITelephony, id: Int): Int = try {
        phone.getImsRegTechnologyForMmTel(id)
    } catch (e: NoSuchMethodError) {
        HiddenApi.call(phone, "getImsRegTechnologyForMmTel", HiddenApi.Args(ints = listOf(id))) as? Int ?: -1
    }
}

/** What Home shows about the SIM right now. */
data class LiveStatus(
    val network: String,
    val technology: String,
    val calling: ImsRegistration?,
    val dbm: Int?,
    /** 0 to 4 bars. */
    val level: Int?,
    val at: Long,
) {
    companion object {
        /** Blocking and cheap: no cell scan, so it can run every couple of seconds. */
        fun read(context: Context, subscriptionId: Int): LiveStatus? {
            val moder = SubscriptionModer(context, subscriptionId)
            val quick = runCatching { moder.getQuickStatus() }.getOrNull() ?: return null
            val signal = runCatching {
                context.getSystemService(TelephonyManager::class.java)?.createForSubscriptionId(subscriptionId)?.signalStrength
            }.getOrNull()
            return LiveStatus(
                network = quick.first,
                technology = quick.second,
                calling = ImsRegistrationReader.read(intArrayOf(subscriptionId)),
                dbm = signal?.cellSignalStrengths?.firstOrNull()?.dbm?.takeIf { it in -160..-20 },
                level = signal?.level,
                at = System.currentTimeMillis(),
            )
        }
    }
}
