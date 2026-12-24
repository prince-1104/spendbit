package com.expnso.core

import com.expnso.core.SourceKind.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentParserTest {
    private fun check(text: String, rupees: String, merchant: String?, ref: String? = null, kind: SourceKind = SMS) {
        val p = PaymentParser.parse(text, kind) ?: throw AssertionError("not recognised: $text")
        assertEquals(text, Money.parse(rupees), p.amountPaise)
        assertEquals(text, merchant, p.merchant)
        assertEquals(text, ref, p.refNo)
    }

    private fun ignored(text: String, kind: SourceKind = SMS) = assertNull(text, PaymentParser.parse(text, kind))

    @Test fun `UPI debits from Indian banks`() {
        check("Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY\nOn 24/12/26\nRef 635812345678\nNot You?\nCall 18002586161/SMS BLOCK UPI to 7308080808", "250", "Swiggy", "635812345678")
        check("Dear UPI user A/C X1234 debited by 50.0 on date 24Dec26 trf to RAMESH KUMAR Refno 635812345679. If not u? call 1800111109. -SBI", "50", "Ramesh Kumar", "635812345679")
        check("ICICI Bank Acct XX280 debited for Rs 598.10 on 02-Jun-26; Dominos Pizza credited. UPI:207554339160. Call 18002662 for dispute.", "598.10", "Dominos Pizza", "207554339160")
        check("INR 500.00 debited\nA/c no. XX1234\n24-12-26, 10:00:00\nUPI/P2M/635812345670/ZEPTO MARKETPLACE\nNot you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank", "500", "Zepto Marketplace", "635812345670")
        check("Sent Rs.120.00 from Kotak Bank AC X1234 to chaiwala@ybl on 24-12-26.UPI Ref 635812345671. Not you, https://kotak.com/KBANKT/Fraud", "120", "chaiwala@ybl", "635812345671")
        check("A/c X0298 debited INR 141.50 Dt 28-05-26 00:51:33 to RAMESH KUMAR thru UPI:002507445616.Bal INR 263.50 Not u?Fwd this SMS-PNB", "141.50", "Ramesh Kumar", "002507445616")
        check("Rs.75.00 Dr. from A/C XXXXXX1234 and Cr. to metro@upi. Ref:635812345672. AvlBal:Rs9000.10(2026:12:24 10:10:10). -BOB", "75", "metro@upi", "635812345672")
        check("An amount of INR 1,500.00 has been DEBITED to your account XXX123 on 24/12/2026. Total Avail.bal INR 20,000.00 - Canara Bank", "1500", null)
        check("Rs.450.00 debited from A/c XX1234 on 15-APR for UPI/412839-BIGBASKET", "450", "Bigbasket")
    }

    @Test fun `cards and cash`() {
        check("INR 1,299.00 spent using ICICI Bank Card XX1234 on 24-Dec-26 on AMAZON PAY IN. Avl Limit: INR 1,00,000.00. If not you, call 1800 2662", "1299", "Amazon Pay In")
        check("Rs.500.00 spent on your SBI Credit Card ending 1234 at MYNTRA on 24/12/26. Trxn. not done by you? Report at https://sbicard.com/Dispute", "500", "Myntra")
        check("Spent Rs.899 On HDFC Bank Card 1234 At NETFLIX On 2026-12-24:10:10:10. Not You? To Block+Reissue Call 18002586161", "899", "Netflix")
        check("Rs.2000 withdrawn from HDFC Bank Card x1234 at +MG ROAD ATM on 2026-12-24. Avl bal Rs.10000", "2000", "ATM withdrawal")
    }

    @Test fun `payment app notifications`() {
        check("Payment successful You paid ₹50 to Sharma Tea Stall", "50", "Sharma Tea Stall", kind = PAYMENT_APP)
        check("Paid ₹1,250.50 to Reliance Fresh", "1250.50", "Reliance Fresh", kind = PAYMENT_APP)
        check("Payment of ₹99 to Airtel successful", "99", "Airtel", kind = PAYMENT_APP)
        ignored("Ramesh paid you ₹500", PAYMENT_APP)
        ignored("You received ₹500 from Ramesh", PAYMENT_APP)
        ignored("You won ₹20 cashback! Paid with GPay", PAYMENT_APP)
        ignored("Ramesh has requested ₹500", PAYMENT_APP)
        ignored("Your electricity bill of ₹900 is due on 28 Dec", PAYMENT_APP)
    }

    @Test fun `bank email alerts, which still cover payments under 500 rupees`() {
        check("HDFC Bank InstaAlerts You have done a UPI txn. Check details! Dear Customer, Rs.40.00 has been debited from account 1234 to VPA paytmqr1@paytm RAJU TEA on 24-12-26. Your UPI transaction reference number is 635812345673.", "40", "Raju Tea", "635812345673", EMAIL)
        check("ICICI Bank Transaction alert Your ICICI Bank Credit Card XX1234 has been used for a transaction of INR 310.00 on Dec 24, 2026 at 10:10:10. Info: BLINKIT.", "310", "Blinkit", null, EMAIL)
        ignored("Swiggy Your order is confirmed. You paid ₹310 for your order", EMAIL)
        ignored("Mom I sent Rs 500 to your account yesterday", EMAIL)
    }

    @Test fun `everything that is not spending is ignored`() {
        ignored("Dear Customer, Acct XX280 is credited with Rs 21000.00 on 04-May-26 from SURESH KUMAR. UPI:122599212796-ICICI Bank.")
        ignored("A/c X0298 credited for INR 593.00 on 30-05-26 19:01:10 by RAMESH KUMAR thru UPI.AvlBal INR 856.50 -PNB")
        ignored("123456 is OTP for txn of INR 500.00 at AMAZON on ICICI Bank Card XX1234. Do not share. Amount paid is non refundable")
        ignored("Rs 199 will be debited from your HDFC Bank A/c 1234 on 28-12-26 for NETFLIX mandate")
        ignored("Your UPI txn of Rs 500 from A/c XX1234 has failed. Amount debited will be reversed in 3 days")
        ignored("Payment of Rs 5000 has been received towards your SBI Credit card ending 1234")
        ignored("Rs 300 refunded to your A/c XX1234 by AMAZON")
        ignored("Your order is out for delivery. Rs 300 to be paid in cash")
        ignored("Available balance in A/c XX1234 is INR 5,000.00")
        ignored("USD 5.00 spent on ICICI Bank Card XX1234 at OPENAI. Avl Limit: INR 90,000.00")
    }

    @Test fun `account tail is found`() {
        assertEquals("1234", PaymentParser.parse("INR 5.00 debited A/c no. XX1234 UPI/P2M/635812345670/A B", SMS)?.accountTail)
    }

    @Test fun `only business senders are trusted`() {
        assertTrue(SmsSenders.isBusiness("VM-HDFCBK-S"))
        assertTrue(SmsSenders.isBusiness("AXISBK"))
        assertFalse(SmsSenders.isBusiness("+919812345678"))
        assertFalse(SmsSenders.isBusiness("AD-LOANSX-P"))
        assertFalse(SmsSenders.isBusiness(null))
    }
}
