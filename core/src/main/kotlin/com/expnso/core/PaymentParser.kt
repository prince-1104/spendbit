package com.expnso.core

/** Where a message came from. Each has its own strictness, see [PaymentParser]. */
enum class SourceKind { SMS, PAYMENT_APP, EMAIL }

data class ParsedPayment(
    val amountPaise: Long,
    val merchant: String?,
    /** 12-digit UPI reference. The same payment carries the same number in every alert about it. */
    val refNo: String?,
    val accountTail: String?,
)

/**
 * Finds money going OUT in bank SMS, payment app notifications and bank email alerts.
 * Returns null for everything else: income, OTPs, reminders, failed payments, offers.
 *
 * To support a new message format, add the text to PaymentParserTest first, then adjust the patterns here.
 */
object PaymentParser {
    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    private val notAPayment = listOf(
        rx("""\b(otp|one[- ]time password)\b.{0,15}\b(is|for|to)\b|\bis\b.{0,25}\b(otp|one[- ]time password)\b"""),
        rx("""\b(will|would|shall|to) be (auto[- ]?)?(debited|deducted|charged)\b"""),
        rx("""\b(declined|failed|unsuccessful|reversed|reversal|refund(ed)?|not (been )?(processed|completed|debited))\b"""),
        rx("""\b(has requested|have requested|is requesting|payment request|collect request|requested money)\b"""),
        rx("""\b(is due|due on|due date|due by|overdue|(total|min(imum)?) (amt |amount )?due|bill (is )?generated)\b"""),
        rx("""\b(paid|sent|transferred) you\b"""),
        rx("""\b(pre-?approved|apply now|limited period|click to claim)\b"""),
    )
    private val promo = rx("""\b(cashback|offers?|win|won|reward|coupon|voucher|reminder|scratch card|get flat)\b""")

    private const val DEBIT =
        """debited|deducted|sent|spent|paid|withdrawn|transferred|purchase of|charged|Dr\.? from|used for (?:a )?(?:transaction|txn|purchase)"""
    private val debit = rx("""\b($DEBIT)\b""")
    private val appDebit = rx("""\b($DEBIT)\b|\bpayment of .{1,60}\b(successful|completed|done)\b""")
    private val emailDebit =
        rx("""\b(debited|spent|withdrawn|used for (?:a )?(?:transaction|txn|purchase)|(?:transaction|txn) of)\b""")
    private val credit = rx("""\b(credited|received|deposited|added to)\b""")

    private val accountWords = rx("""a/c|\b(acct|account|card|upi|wallet|bank|atm|imps|neft)\b""")
    private val bankWords = rx("""\bbank\b|\b(hdfc|icici|sbi|axis|kotak|canara|pnb|idfc|indusind|federal|union|yes)\b""")

    private val amount = rx("""(?:\brs\.?|\binr|₹)\s*:?\s*([\d,]*\d(?:\.\d{1,2})?)""")
    /** SBI writes "debited by 50.0" with no currency at all. */
    private val bareAmount = rx("""\bdebited (?:by|for|with)\s+([\d,]*\d(?:\.\d{1,2})?)\b""")
    private val balanceBefore = rx("""(bal(ance)?|avl|available|limit|lmt|avbl)\b[^\d]{0,14}$|avlbal[^\d]{0,6}$""")

    private val ref = rx("""(?:\bupi/p2[am]/|(?:upi|ref|rrn|txn|imps|transaction)[^\d]{0,35})(\d{12})(?!\d)""")
    private val account =
        rx("""(?:a/c|acct|account|card)(?:\s*(?:no\.?|number|ending|with|in))*\s*[:\-]?\s*[x*.]*(\d{3,6})\b""")

    private const val STOP =
        """(?=\s+(?:on|via|thru|through|using|from|ref\w*|upi|txn|dt|not|avl|if|for|with|is|has|was|successful\w*|completed)\b|\s*[;,(|]|\.\s|\.$|\.(?:avl|bal|upi|ref|not)|\s-\s|$)"""

    /** Most specific first; the first acceptable name wins. */
    private val merchantPatterns = listOf(
        rx(""";\s*([^;]{2,50}?)\s+credited"""),
        rx("""\bto VPA\s+\S+@\S+\s+(?!on\b)([^;]{2,50}?)(?=\s+on\b|\.|$)"""),
        rx("""\bInfo:\s*([^;]{2,50}?)(?=\.\s|\.$|$)"""),
        rx("""\bUPI/P2[AM]/\d+/([^/]{2,40}?)(?=\s+not you|\s+sms|/|$)"""),
        rx("""\bUPI[/-]\d{6,}[-/]([^/;.]{2,40}?)$STOP"""),
        rx("""\bon \d{1,2}[-/ ]\w{2,3}[-/ ]\d{2,4}\s+(?:on|at)\s+(.{2,40}?)$STOP"""),
        rx("""\b(?:to|at|towards)\s+(?:VPA\s+)?(.{2,50}?)$STOP"""),
    )
    private val notAMerchant = rx(
        """^(a/c|ac\b|acct|account|your|you\b|block|report|dispute|know|avoid|view|check|the\b|this|my\b|beneficiary|vpa$|https?:).*|^[\d\s+\-:]+$""",
    )

    fun parse(message: String, kind: SourceKind): ParsedPayment? {
        val text = message.replace(Regex("""[\s\u00A0]+"""), " ").trim()
        if (text.length !in 8..2000 || notAPayment.any { it.containsMatchIn(text) }) return null

        val verb = when (kind) {
            SourceKind.SMS -> debit.takeIf { accountWords.containsMatchIn(text) }
            SourceKind.PAYMENT_APP -> appDebit.takeUnless { promo.containsMatchIn(text) }
            SourceKind.EMAIL -> emailDebit.takeIf { accountWords.containsMatchIn(text) && bankWords.containsMatchIn(text) }
        }?.find(text) ?: return null

        // "credited ... by X" is income. "debited ...; X credited" is a payment. Whichever comes first decides.
        credit.find(text)?.let { if (it.range.first < verb.range.first) return null }

        val paise = findAmount(text) ?: return null
        return ParsedPayment(
            amountPaise = paise,
            merchant = findMerchant(text),
            refNo = ref.find(text)?.groupValues?.get(1),
            accountTail = account.find(text)?.groupValues?.get(1)?.takeLast(4),
        )
    }

    private fun findAmount(text: String): Long? =
        amount.findAll(text)
            .filterNot { balanceBefore.containsMatchIn(text.substring(0, it.range.first).takeLast(30)) }
            .firstNotNullOfOrNull { Money.parse(it.groupValues[1]) }
            ?: bareAmount.find(text)?.let { Money.parse(it.groupValues[1]) }

    private fun findMerchant(text: String): String? {
        if (rx("""\b(withdrawn|atm)\b""").containsMatchIn(text) && !text.contains("UPI", true)) return "ATM withdrawal"
        return merchantPatterns.asSequence()
            .flatMap { it.findAll(text) }
            .map { it.groupValues[1].trim(' ', '.', ',', '-', '*', '_', ':') }
            .firstOrNull { it.length >= 2 && !notAMerchant.matches(it) }
            ?.let(::tidyName)
    }

    /** "DOMINOS PIZZA" -> "Dominos Pizza". Mixed case and UPI ids are left as they are. */
    private fun tidyName(name: String): String {
        if ('@' in name || name.any { it.isLowerCase() }) return name
        return name.lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    }
}

object SmsSenders {
    /**
     * Banks send from headers such as "VM-HDFCBK-S". Phone numbers are people (or scams pretending to be banks),
     * and the "-P" suffix marks promotions under TRAI rules.
     */
    fun isBusiness(sender: String?): Boolean =
        sender != null && sender.any { it.isLetter() } && '@' !in sender && !sender.endsWith("-P", ignoreCase = true)
}
