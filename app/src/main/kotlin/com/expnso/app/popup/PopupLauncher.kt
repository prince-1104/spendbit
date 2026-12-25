package com.expnso.app.popup

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shows the payment card over whatever app is on screen.
 *
 * The card is drawn straight onto the screen, which needs only "display over other apps". Opening an activity from
 * the background is not reliable: many phone makers block it without an error, and the app underneath can cover it.
 */
class PopupLauncher(private val context: Context) {
    private var overlay: PopupOverlay? = null // main thread only

    /**
     * False when the user cannot see the card now, so the caller needs another way to ask. While the phone is locked
     * the card waits underneath the lock screen, where Android keeps this kind of window.
     */
    suspend fun show(paymentId: Long): Boolean = withContext(Dispatchers.Main.immediate) {
        if (!Settings.canDrawOverlays(context)) return@withContext false
        overlay?.takeUnless { it.closed }?.let { it.add(paymentId); return@withContext isUnlocked() }
        val card = PopupOverlay(context)
        try {
            card.open(paymentId)
            overlay = card
            isUnlocked()
        } catch (e: RuntimeException) { // the access was just withdrawn, or the phone refuses such windows
            Log.w("SpendBit", "Pop-up card refused", e)
            false
        }
    }

    /** Takes a payment off the card after it was answered elsewhere. */
    suspend fun answered(paymentId: Long) = withContext(Dispatchers.Main.immediate) { overlay?.remove(paymentId) }

    /** The same payment is about to be asked about in [PopupActivity]. Call on the main thread. */
    fun hide() { overlay?.close(); overlay = null }

    private fun isUnlocked() = context.getSystemService(PowerManager::class.java).isInteractive &&
        !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    companion object {
        /** Shows made-up details and stores nothing. */
        const val SAMPLE = 0L

        /** Opens the card as a screen of its own. Works without any access when the user taps something to get there. */
        fun intent(context: Context, paymentId: Long): Intent = Intent(context, PopupActivity::class.java)
            .setData(Uri.parse("expnso://popup/$paymentId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
