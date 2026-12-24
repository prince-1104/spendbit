package com.expnso.app.capture

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.expnso.app.app
import com.expnso.app.data.Message
import com.expnso.core.SourceKind
import kotlinx.coroutines.launch

/**
 * Reads notifications from the apps in [APPS] only; everything else is dropped unread.
 *
 * This matters because banks are ending SMS for small payments (HDFC, ICICI: up to ₹500 from January 2027).
 * Their emails continue for every amount, so Gmail notifications are read too, for bank alerts only.
 */
class PaymentNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val kind = APPS[sbn.packageName] ?: return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val body = extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        val message = Message("$title $body".trim(), kind, sbn.packageName, sbn.postTime)
        app.scope.launch { app.tracker.onMessage(message) }
    }

    companion object {
        /** To support another app, add its package name here. */
        val APPS: Map<String, SourceKind> = listOf(
            "com.google.android.apps.nbu.paisa.user", // Google Pay
            "com.phonepe.app",
            "net.one97.paytm",
            "com.dreamplug.androidapp", // CRED
            "in.org.npci.upiapp", // BHIM
            "in.amazon.mShop.android.shopping",
            "com.mobikwik_new",
            "com.naviapp",
            "money.super.payments",
            "com.snapwork.hdfc",
            "com.csam.icici.bank.imobile",
            "com.sbi.lotusintouch",
            "com.axis.mobile",
            "com.msf.kbank.mobile",
        ).associateWith { SourceKind.PAYMENT_APP } + ("com.google.android.gm" to SourceKind.EMAIL)
    }
}
