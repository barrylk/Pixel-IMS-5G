package dev.bluehouse.enablevolte

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.telephony.CarrierConfigManager
import android.util.Log
import java.lang.IllegalStateException
import kotlin.concurrent.thread

class SIM1VoLTEConfigToggleQSTileService : VoLTEConfigToggleQSTileService(0)

class SIM2VoLTEConfigToggleQSTileService : VoLTEConfigToggleQSTileService(1)

open class VoLTEConfigToggleQSTileService(
    private val simSlotIndex: Int,
) : TileService() {
    @Suppress("ktlint:standard:property-naming")
    private val TAG = "SIM${simSlotIndex}VoLTEConfigToggleQSTileService"

    init {
        HiddenApiAccess.ensure()
    }

    private val moder: SubscriptionModer? get() {
        val carrierModer = CarrierModer(this.applicationContext)

        try {
            if (checkShizukuPermission(0) == ShizukuStatus.GRANTED && carrierModer.deviceSupportsIMS) {
                carrierModer.subscriptions
                val sub =
                    carrierModer.getActiveSubscriptionInfoForSimSlotIndex(this.simSlotIndex)
                        ?: return null
                return SubscriptionModer(this.applicationContext, sub.subscriptionId)
            }
        } catch (_: IllegalStateException) {
        }
        return null
    }

    private val volteEnabled: Boolean? get() {
        /*
         * true: VoLTE enabled
         * false: VoLTE disabled
         * null: cannot determine status (Shizuku not running or permission not granted, SIM slot not active, ...)
         */
        val moder = this.moder ?: return null
        try {
            return moder.isVoLteConfigEnabled
        } catch (_: IllegalStateException) {
        }
        return null
    }

    override fun onTileAdded() {
        super.onTileAdded()
        if (this.volteEnabled == null) {
            qsTile.state = Tile.STATE_UNAVAILABLE
        }
    }

    override fun onStartListening() {
        super.onStartListening()
        qsTile.state =
            when (this.volteEnabled) {
                true -> Tile.STATE_ACTIVE
                false -> Tile.STATE_INACTIVE
                null -> Tile.STATE_UNAVAILABLE
            }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            qsTile.subtitle =
                getString(
                    when (this.volteEnabled) {
                        true -> R.string.enabled
                        false -> R.string.disabled
                        null -> R.string.unknown
                    },
                )
        }
        qsTile.updateTile()
    }

    private fun toggleVoLTEStatus() {
        val moder = this.moder ?: return
        val volteEnabled = this.volteEnabled ?: return
        // The Shizuku broker runs on the main thread, so a write made from here could not be waited
        // for: IMS was restarted before VoLTE had changed, and the tile showed a state nobody checked.
        thread(name = "volte-tile") {
            runCatching {
                moder.updateCarrierConfig(CarrierConfigManager.KEY_CARRIER_VOLTE_AVAILABLE_BOOL, !volteEnabled)
                moder.restartIMSRegistration()
            }.onFailure { Log.w(TAG, "Unable to switch VoLTE from the tile", it) }
            Handler(Looper.getMainLooper()).post { if (qsTile != null) onStartListening() }
        }
    }

    // Called when the user taps on your tile in an active or inactive state.
    override fun onClick() {
        super.onClick()
        if (isLocked) {
            unlockAndRun { toggleVoLTEStatus() }
        } else {
            toggleVoLTEStatus()
        }
    }
}
