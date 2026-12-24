package com.expnso.app.capture

import android.content.Context
import android.provider.Telephony
import com.expnso.app.data.Message
import com.expnso.core.SmsSenders
import com.expnso.core.SourceKind

/** Reads messages that arrived before the app was installed. Needs READ_SMS. */
object SmsInbox {
    const val SOURCE = "sms"

    fun since(context: Context, fromMillis: Long): List<Message> {
        val columns = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        return context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, columns, "${Telephony.Sms.DATE} >= ?", arrayOf("$fromMillis"), "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    if (SmsSenders.isBusiness(c.getString(0))) add(Message(c.getString(1).orEmpty(), SourceKind.SMS, SOURCE, c.getLong(2)))
                }
            }
        }.orEmpty()
    }
}
