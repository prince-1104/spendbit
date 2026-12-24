package com.expnso.app.popup

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Opens the payment card over whatever app is on screen.
 *
 * Android blocks background apps from opening screens unless they may "display over other apps".
 * Some phone makers block it even then, without an error, so [show] waits for the card to report itself.
 */
class PopupLauncher(private val context: Context) {
    private val onScreen = MutableStateFlow<Long?>(null)

    /** Called by the card once it is showing [paymentId]. */
    fun reportShown(paymentId: Long) { onScreen.value = paymentId }

    /** False when the card could not be shown; the caller then needs another way to ask. */
    suspend fun show(paymentId: Long): Boolean {
        if (!Settings.canDrawOverlays(context)) return false
        // Payment details stay off the lock screen.
        val awake = context.getSystemService(PowerManager::class.java).isInteractive
        if (!awake || context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) return false
        context.startActivity(intent(context, paymentId))
        return withTimeoutOrNull(WAIT_MILLIS) { onScreen.first { it == paymentId } } != null
    }

    companion object {
        private const val WAIT_MILLIS = 2_000L
        /** Shows made-up details and stores nothing. */
        const val SAMPLE = 0L

        fun intent(context: Context, paymentId: Long): Intent = Intent(context, PopupActivity::class.java)
            .setData(Uri.parse("expnso://popup/$paymentId"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
