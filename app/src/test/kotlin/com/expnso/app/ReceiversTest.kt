package com.expnso.app

import android.app.Notification
import android.content.Intent
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import com.expnso.app.capture.CategoryActionReceiver
import com.expnso.app.capture.PaymentNotificationListener
import com.expnso.app.capture.SmsReceiver
import android.net.Uri
import android.provider.Telephony
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Android entry points, called with what the system passes them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReceiversTest {
    private val app: ExpnsoApp = ApplicationProvider.getApplicationContext()

    private fun payments() = runBlocking { app.repository.payments.first() }
    private fun waitForPayments(count: Int) = runBlocking { withTimeout(5_000) { while (payments().size != count) delay(20) } }

    /** Builds a real SMS PDU: sender "VMHDFCBK" (alphanumeric), 8-bit text. */
    private fun pdu(text: String): ByteArray {
        val sender = "VMHDFCBK"
        var bits = 0; var acc = 0
        val packed = ArrayList<Byte>()
        sender.forEach { c -> acc = acc or (c.code shl bits); bits += 7; while (bits >= 8) { packed += acc.toByte(); acc = acc shr 8; bits -= 8 } }
        if (bits > 0) packed += acc.toByte()
        val body = text.toByteArray(Charsets.UTF_16BE)
        val header = byteArrayOf(0x00, 0x04, (packed.size * 2).toByte(), 0xD0.toByte()) + packed.toByteArray()
        return header + byteArrayOf(0x00, 0x08) + byteArrayOf(0x62, 0x21, 0x42, 0x01, 0x01, 0x01, 0x22) + body.size.toByte() + body
    }

    @Test fun `an incoming SMS is stored`() {
        val intent = Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)
            .putExtra("pdus", arrayOf(pdu("Sent Rs.75.00 From HDFC Bank A/C *1234 To METRO"))).putExtra("format", "3gpp")
        SmsReceiver().onReceive(app, intent)
        waitForPayments(1)
        assertEquals("Metro", payments().single().merchant)
    }

    private fun post(pkg: String, title: String, text: String) {
        val n = Notification.Builder(app, "x").setSmallIcon(R.drawable.ic_stat_rupee).setContentTitle(title).setContentText(text).build()
        Robolectric.setupService(PaymentNotificationListener::class.java)
            .onNotificationPosted(StatusBarNotification(pkg, pkg, 1, null, 0, 0, 0, n, Process.myUserHandle(), System.currentTimeMillis()))
    }

    @Test fun `only listed apps are read`() {
        post("com.whatsapp", "Mom", "You paid ₹50 to Sharma Tea")
        post("com.phonepe.app", "Payment successful", "You paid ₹60 to Sharma Tea")
        waitForPayments(1)
        assertEquals(6000L, payments().single().amountPaise)
    }

    @Test fun `tapping a category button files the payment`() {
        post("com.phonepe.app", "Payment successful", "You paid ₹60 to Sharma Tea")
        waitForPayments(1)
        val food = runBlocking { app.repository.categories.first().first { it.key == "food" } }
        CategoryActionReceiver().onReceive(app, Intent(app, CategoryActionReceiver::class.java).setData(Uri.parse("expnso://payment/${payments().single().id}/category/${food.id}")))
        runBlocking { withTimeout(5_000) { while (payments().single().categoryId != food.id) delay(20) } }
    }
}
