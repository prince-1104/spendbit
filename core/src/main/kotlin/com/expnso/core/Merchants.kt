package com.expnso.core

/** Built-in categories. [key] is stored with the category so merchant guesses survive a rename. */
enum class DefaultCategory(val key: String, val label: String, val emoji: String, val counted: Boolean = true) {
    FOOD("food", "Food", "🍔"),
    GROCERIES("groceries", "Groceries", "🛒"),
    TRANSPORT("transport", "Transport", "🚕"),
    SHOPPING("shopping", "Shopping", "🛍️"),
    BILLS("bills", "Bills & recharge", "💡"),
    RENT("rent", "Rent & home", "🏠"),
    HEALTH("health", "Health", "💊"),
    FUN("fun", "Entertainment", "🎬"),
    TRAVEL("travel", "Travel", "✈️"),
    OTHER("other", "Other", "📦"),
    /** Card bill payments and moves between own accounts would otherwise count the same money twice. */
    TRANSFER("transfer", "Self transfer", "🔁", counted = false),
}

object Merchants {
    /** "SWIGGY*Order 123" and "Swiggy order" share a key, so one choice is remembered for both. */
    fun key(name: String?): String? = name?.lowercase()?.substringBefore('@')
        ?.replace(Regex("[^\\p{L}\\p{M} ]"), " ")?.trim()?.replace(Regex(" +"), " ")?.takeIf { it.length >= 2 }

    private val hints = listOf(
        DefaultCategory.GROCERIES to listOf("blinkit", "blink comm", "zepto", "instamart", "bigbasket", "dmart", "avenue supermarts", "jiomart", "kirana", "supermarket", "reliance fresh", "grofers", "milk", "dairy"),
        DefaultCategory.FOOD to listOf("swiggy", "zomato", "domino", "pizza", "mcdonald", "kfc", "burger", "restaurant", "cafe", "coffee", "starbucks", "chai", "bakery", "eatclub", "biryani", "dhaba", "sweets", "food", "hotel"),
        DefaultCategory.TRAVEL to listOf("irctc", "makemytrip", "goibibo", "indigo", "air india", "redbus", "cleartrip", "oyo", "ixigo", "airbnb"),
        DefaultCategory.TRANSPORT to listOf("uber", "ola", "rapido", "metro", "petrol", "fuel", "hpcl", "bpcl", "iocl", "indian oil", "filling station", "fastag", "parking", "namma yatri"),
        DefaultCategory.SHOPPING to listOf("amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "decathlon", "croma", "lifestyle", "zudio", "tata cliq"),
        DefaultCategory.BILLS to listOf("airtel", "jio", "vodafone", "bsnl", "electricity", "recharge", "broadband", "act fibernet", "tata play", "insurance", "gas", "bescom", "adani"),
        DefaultCategory.HEALTH to listOf("pharmacy", "apollo", "medical", "medplus", "pharmeasy", "netmeds", "hospital", "clinic", "diagnostic", "practo", "cult"),
        DefaultCategory.FUN to listOf("netflix", "spotify", "hotstar", "bookmyshow", "pvr", "inox", "youtube", "prime video", "steam", "playstation"),
        DefaultCategory.RENT to listOf("rent", "nobroker", "society", "maintenance", "mygate"),
        DefaultCategory.TRANSFER to listOf("cred", "credit card", "card bill"),
    )

    /** Category key guessed from a well-known merchant name, matching whole words ("ola" is not in "cola"). */
    fun guess(name: String?): String? {
        val key = key(name) ?: return null
        return hints.firstOrNull { (_, words) -> words.any { Regex("\\b${Regex.escape(it)}").containsMatchIn(key) } }?.first?.key
    }
}
