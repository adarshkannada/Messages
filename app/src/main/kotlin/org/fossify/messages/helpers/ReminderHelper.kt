package org.fossify.messages.helpers

import android.content.Context
import org.fossify.messages.extensions.getMessagesDB
import org.fossify.messages.models.Reminder
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

object ReminderHelper {
    private const val DEFAULT_REMINDER_HOUR = 9
    private const val DEFAULT_REMINDER_MINUTE = 0
    private const val PAST_ROLLOVER_THRESHOLD_MS = 1000L * 60 * 60 * 24 * 30 // 30 days
    private const val MAX_TITLE_LENGTH = 80

    private val ksrtcPattern = Pattern.compile(
        "KSRTC m-Ticket from:\\s*(.*?)\\s*to:\\s*(.*?)\\s*PsngrName:.*PNR No:\\s*([A-Z0-9]+)\\s*JnyDate:\\s*(\\d{1,2}\\s+[A-Za-z]+)\\s*DepTime:\\s*(\\d{2}:\\d{2})",
        Pattern.CASE_INSENSITIVE
    )
    private val ksrtcDirectPattern = Pattern.compile(
        "KSRTC Bus PNR:\\s*([A-Z0-9]+),\\s*DOJ:\\s*(\\d{2}-[A-Za-z]{3}-\\d{4})\\s+at\\s+(\\d{2}:\\d{2})",
        Pattern.CASE_INSENSITIVE
    )
    private val irctcPattern = Pattern.compile(
        "PNR:\\s*(\\d{10}),\\s*TRN:\\s*(\\d{5}),\\s*DOJ:\\s*(\\d{2}-\\d{2}-\\d{2}),.*DP:\\s*(\\d{2}:\\d{2})",
        Pattern.CASE_INSENSITIVE
    )
    private val moviePattern = Pattern.compile(
        "ticket.*showtime\\s*:?\\s*(\\d{2}:\\d{2}).*on\\s+(\\d{1,2}\\s+[A-Za-z]+(?:\\s+\\d{4})?)",
        Pattern.CASE_INSENSITIVE
    )

    private val ordinalPattern = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)\\b", Pattern.CASE_INSENSITIVE)

    private const val yearTokenRegex = "(?:\\d{4}|\\d{2})(?![A-Za-z0-9:]|\\s*(?:rs\\.?|inr|₹|/-))"

    private const val dateTokenRegex =
        "(?:\\d{4}-\\d{1,2}-\\d{1,2}|\\d{1,2}[-/.]\\d{1,2}[-/.]\\d{2,4}|\\d{1,2}(?:st|nd|rd|th)?[\\s-]+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*(?:[\\s,-]+$yearTokenRegex)?|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*\\s+\\d{1,2}(?:st|nd|rd|th)?(?:,?\\s+$yearTokenRegex)?)"

    private const val relativeDateTokenRegex = "\\b(?:today|tonight|tomorrow)\\b"

    private const val dateOrRelativeTokenRegex = "$dateTokenRegex|$relativeDateTokenRegex"

    private val cueDatePattern = Pattern.compile(
        "(?:next\\s+due\\s+(?:date\\s+)?(?:is\\s+)?(?:on|by)?|due\\s+date\\s*(?:is|:|-)?|due\\s+(?:on|by)?|last\\s+date\\s+(?:to\\s+pay|for\\s+payment)?\\s*(?:is|:|-)?|expires?\\s+(?:on|by)?|expiring\\s+(?:on|by)?|expiry\\s+date\\s*(?:is|:|-)?|valid\\s+(?:till|until|upto|up\\s+to)|auto[\\s-]?debit(?:ed)?\\s+(?:on|scheduled\\s+(?:for|on))|on\\s+or\\s+before|renew(?:al)?\\s+(?:due\\s+)?(?:on|by)|\\b(?:pay|payable|clear|settle|recharge|renew)\\b[^.;\\n]{0,40}?\\b(?:on\\s+or\\s+)?(?:by|before|on|till|until)|\\bremind(?:er)?\\b[^.;\\n]{0,40}?\\b(?:by|before|on|for))\\s*[:\\-]?\\s*($dateOrRelativeTokenRegex)",
        Pattern.CASE_INSENSITIVE
    )

    private val fallbackDatePattern = Pattern.compile("\\b($dateTokenRegex)\\b|($relativeDateTokenRegex)", Pattern.CASE_INSENSITIVE)

    private val futureCuePattern = Pattern.compile(
        "\\b(?:next\\s+(?:due|bill|payment)|due\\s+(?:on|by|date|today|tonight|tomorrow)|last\\s+date\\s+(?:to\\s+pay|for\\s+payment)|expires?\\s+(?:on|by|today|tonight|tomorrow)|expiring\\s+(?:on|by|today|tonight|tomorrow)|expiry\\s+date|valid\\s+(?:till|until|upto)|auto[\\s-]?debit\\s+(?:on|scheduled)|(?:pay|payable|clear|settle)\\b[^.;\\n]{0,40}?\\b(?:on\\s+or\\s+)?(?:by|before|till|until))\\b",
        Pattern.CASE_INSENSITIVE
    )

    private val paidConfirmationPattern = Pattern.compile(
        "\\b(?:thank\\s+you\\s+for\\s+(?:your\\s+)?payment|payment\\s+(?:of\\s+.*?)?(?:received|successful|confirmed|processed)|bill\\s+(?:has\\s+been\\s+)?paid|successfully\\s+paid|has\\s+been\\s+debited|was\\s+debited|credited\\s+to\\s+your|recharge\\s+(?:of\\s+.*?)?successful)\\b",
        Pattern.CASE_INSENSITIVE
    )

    private val otpExclusionPattern = Pattern.compile(
        "\\b(?:otp|one[\\s-]?time\\s+password|verification\\s+code|security\\s+code)\\b",
        Pattern.CASE_INSENSITIVE
    )

    private val billIntentPattern = Pattern.compile(
        "\\b(?:bills?|due|payable|payment|last\\s+date|statement|minimum\\s+due|min\\s+due|total\\s+due|auto[\\s-]?debit|auto[\\s-]?pay|emi|loan|installment|instalment|premium|policy|recharge|expires?|expiry|expiring|renew(?:al)?|overdue|valid\\s+till|validity|credit\\s+card|reminder|remind|pending|invoice|rent|subscription|membership|fees?)\\b",
        Pattern.CASE_INSENSITIVE
    )

    private val fallbackActionPattern = Pattern.compile(
        "\\b(?:due|payable|last\\s+date|expires?|expiry|expiring|overdue|valid\\s+till|validity|renew(?:al)?|auto[\\s-]?debit|auto[\\s-]?pay|recharge|reminder|remind|pending|to\\s+be\\s+paid|avoid\\s+late)\\b",
        Pattern.CASE_INSENSITIVE
    )

    private val cardSuffixPattern = Pattern.compile(
        "(?:credit\\s+card|card|a/c|account|acct)?\\s*(?:no\\.?|number)?\\s*(?:xx+|x{2,}|\\*{2,}|ending(?:\\s+(?:with|in))?)\\s*(\\d{4})\\b",
        Pattern.CASE_INSENSITIVE
    )

    private const val prioritizedAmountLabelRegex =
        "(?:total\\s+(?:amt\\.?\\s*|amount\\s*)?due|bill\\s+(?:amt\\.?\\s*|amount\\s*)?(?:of|is|:)?|recharge\\s+(?:with|of)?|payable\\s+(?:amt\\.?\\s*|amount\\s*)?(?:of|is|:)?|emi\\s+(?:of|is)?|premium\\s+(?:of|is)?)"

    private val prioritizedAmountPattern = Pattern.compile(
        "$prioritizedAmountLabelRegex\\s*(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)",
        Pattern.CASE_INSENSITIVE
    )

    private val prioritizedSuffixAmountPattern = Pattern.compile(
        "$prioritizedAmountLabelRegex\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)\\s*(?:rs\\.?|inr|₹|/-)(?![A-Za-z0-9])",
        Pattern.CASE_INSENSITIVE
    )

    private val generalAmountPattern = Pattern.compile(
        "(?<![A-Za-z0-9])(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.\\d{1,2})?)",
        Pattern.CASE_INSENSITIVE
    )

    private val suffixAmountPattern = Pattern.compile(
        "(?<![A-Za-z0-9])([0-9][0-9,]*(?:\\.\\d{1,2})?)\\s*(?:rs\\.?|inr|₹|/-)(?![A-Za-z0-9])",
        Pattern.CASE_INSENSITIVE
    )

    private val keywordPatternCache = ConcurrentHashMap<String, Pattern>()

    private val dltWrapperPattern = Pattern.compile("^[A-Za-z]{2}-([A-Za-z0-9]+)(?:-[A-Za-z])?$")

    private val providerAliases = listOf(
        "hdfcbk" to "HDFC", "hdfc" to "HDFC",
        "icicib" to "ICICI", "icici" to "ICICI",
        "sbicrd" to "SBI", "sbinb" to "SBI", "sbi" to "SBI",
        "axisbk" to "Axis Bank", "axis bank" to "Axis Bank",
        "kotakb" to "Kotak", "kotak" to "Kotak",
        "idfc" to "IDFC FIRST", "indus" to "IndusInd",
        "yesbnk" to "Yes Bank", "yes bank" to "Yes Bank",
        "fedbnk" to "Federal Bank", "federal" to "Federal Bank",
        "rbl" to "RBL Bank", "amex" to "Amex", "citi" to "Citibank", "hsbc" to "HSBC",
        "bob" to "Bank of Baroda", "pnb" to "PNB", "canbnk" to "Canara Bank",
        "airtel" to "Airtel", "xstream" to "Airtel Xstream",
        "jiofiber" to "JioFiber", "jiofib" to "JioFiber", "jio" to "Jio",
        "actfib" to "ACT Fibernet", "act fibernet" to "ACT Fibernet",
        "hathway" to "Hathway", "excitel" to "Excitel", "spectra" to "Spectra",
        "viind" to "Vi", "vodafone" to "Vi", "idea" to "Vi",
        "bsnl" to "BSNL",
        "bescom" to "BESCOM", "kseb" to "KSEB", "msedcl" to "MSEDCL",
        "tangedco" to "TANGEDCO", "tata power" to "Tata Power", "adani" to "Adani Electricity",
        "bses" to "BSES", "cesc" to "CESC",
        "tataplay" to "Tata Play", "tata play" to "Tata Play", "tatasky" to "Tata Play",
        "dishtv" to "Dish TV", "dish tv" to "Dish TV", "sundirect" to "Sun Direct", "d2h" to "d2h",
        "indane" to "Indane Gas", "hpgas" to "HP Gas", "bharatgas" to "Bharat Gas",
        "bwssb" to "BWSSB", "igl" to "IGL", "mgl" to "MGL",
        "lic" to "LIC", "bajaj" to "Bajaj Finserv", "onecrd" to "OneCard", "onecard" to "OneCard",
        "slice" to "Slice", "cred" to "CRED"
    )

    private val dateFormatsWithYear = listOf(
        "dd-MM-yyyy", "dd/MM/yyyy", "dd.MM.yyyy",
        "dd-MM-yy", "dd/MM/yy", "dd.MM.yy",
        "yyyy-MM-dd",
        "dd MMM yyyy", "dd-MMM-yyyy", "dd MMMM yyyy",
        "dd MMM yy", "dd-MMM-yy", "dd MMMM yy",
        "MMM dd, yyyy", "MMM dd yyyy", "MMMM dd, yyyy", "MMMM dd yyyy",
        "MMM dd, yy", "MMM dd yy"
    )

    private val dateFormatsWithoutYear = listOf(
        "dd MMM", "dd-MMM", "dd MMMM",
        "MMM dd", "MMMM dd"
    )

    enum class BillCategory(val defaultLabel: String) {
        CREDIT_CARD("Credit Card Bill"),
        INTERNET("Broadband Bill"),
        MOBILE("Mobile Bill"),
        ELECTRICITY("Electricity Bill"),
        GAS("Gas Bill"),
        WATER("Water Bill"),
        DTH("DTH Bill"),
        INSURANCE("Insurance Premium"),
        LOAN("EMI Payment"),
        BILL("Bill Payment")
    }

    fun parseAndSaveReminder(
        context: Context,
        body: String,
        smsId: Long,
        threadId: Long,
        senderAddress: String = "",
        senderName: String = ""
    ): Boolean {
        if (body.isBlank()) return false

        val dao = context.getMessagesDB().RemindersDao()
        if ((smsId > 0L) && (dao.getReminderBySmsId(smsId) != null)) {
            return true
        }

        val reminder = parseReminder(
            body = body,
            smsId = smsId,
            threadId = threadId,
            senderAddress = senderAddress,
            senderName = senderName
        ) ?: return false

        dao.insert(reminder)
        return true
    }

    internal fun parseReminder(
        body: String,
        smsId: Long,
        threadId: Long,
        senderAddress: String = "",
        senderName: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Reminder? {
        val normalizedBody = body.replace("\r", " ").replace("\n", " ").replace(Regex("\\s+"), " ").trim()
        if (normalizedBody.isEmpty()) return null

        // 1. Travel & Movie parsers (preserve explicit times)
        parseKsrtc(normalizedBody, smsId, threadId, nowMillis)?.let { return it }
        parseKsrtcDirect(normalizedBody, smsId, threadId, nowMillis)?.let { return it }
        parseIrctc(normalizedBody, smsId, threadId, nowMillis)?.let { return it }
        parseMovie(normalizedBody, smsId, threadId, nowMillis)?.let { return it }

        // 2. Credit card, broadband, mobile, utility, insurance, EMI bill parser (default 9:00 AM)
        return parseBillReminder(normalizedBody, smsId, threadId, senderAddress, senderName, nowMillis)
    }

    private fun parseKsrtc(body: String, smsId: Long, threadId: Long, nowMillis: Long): Reminder? {
        val matcher = ksrtcPattern.matcher(body)
        if (!matcher.find()) return null
        val from = matcher.group(1)?.trim().orEmpty()
        val to = matcher.group(2)?.trim().orEmpty()
        val pnr = matcher.group(3)?.trim().orEmpty()
        val jnyDateStr = matcher.group(4)?.trim().orEmpty()
        val depTimeStr = matcher.group(5)?.trim().orEmpty()

        val dueDate = parseDateTimeStrict(jnyDateStr, depTimeStr, listOf("dd MMMM HH:mm", "dd MMM HH:mm"), nowMillis) ?: return null
        return Reminder(
            title = "KSRTC Bus: $from to $to (PNR: $pnr)".take(MAX_TITLE_LENGTH),
            dueDate = dueDate,
            smsId = smsId,
            smsThreadId = threadId,
            isAutoGenerated = true
        )
    }

    private fun parseKsrtcDirect(body: String, smsId: Long, threadId: Long, nowMillis: Long): Reminder? {
        val matcher = ksrtcDirectPattern.matcher(body)
        if (!matcher.find()) return null
        val pnr = matcher.group(1)?.trim().orEmpty()
        val dojStr = matcher.group(2)?.trim().orEmpty()
        val timeStr = matcher.group(3)?.trim().orEmpty()

        val dueDate = parseDateTimeStrict(dojStr, timeStr, listOf("dd-MMM-yyyy HH:mm"), nowMillis) ?: return null
        return Reminder(
            title = "KSRTC Bus (PNR: $pnr)",
            dueDate = dueDate,
            smsId = smsId,
            smsThreadId = threadId,
            isAutoGenerated = true
        )
    }

    private fun parseIrctc(body: String, smsId: Long, threadId: Long, nowMillis: Long): Reminder? {
        val matcher = irctcPattern.matcher(body)
        if (!matcher.find()) return null
        val pnr = matcher.group(1)?.trim().orEmpty()
        val dojStr = matcher.group(3)?.trim().orEmpty()
        val dpTimeStr = matcher.group(4)?.trim().orEmpty()

        val dueDate = parseDateTimeStrict(dojStr, dpTimeStr, listOf("dd-MM-yy HH:mm"), nowMillis) ?: return null
        return Reminder(
            title = "Train Journey (PNR: $pnr)",
            dueDate = dueDate,
            smsId = smsId,
            smsThreadId = threadId,
            isAutoGenerated = true
        )
    }

    private fun parseMovie(body: String, smsId: Long, threadId: Long, nowMillis: Long): Reminder? {
        val matcher = moviePattern.matcher(body)
        if (!matcher.find()) return null
        val timeStr = matcher.group(1)?.trim().orEmpty()
        val dateStr = matcher.group(2)?.trim().orEmpty()

        val formats = listOf("dd MMMM yyyy HH:mm", "dd MMM yyyy HH:mm", "dd MMMM HH:mm", "dd MMM HH:mm")
        val dueDate = parseDateTimeStrict(dateStr, timeStr, formats, nowMillis) ?: return null
        return Reminder(
            title = "Movie Show",
            dueDate = dueDate,
            smsId = smsId,
            smsThreadId = threadId,
            isAutoGenerated = true
        )
    }

    private fun parseBillReminder(
        body: String,
        smsId: Long,
        threadId: Long,
        senderAddress: String,
        senderName: String,
        nowMillis: Long
    ): Reminder? {
        val lower = body.lowercase(Locale.ENGLISH)

        // Intent gate: must contain at least one bill/payment/due/expiry/reminder keyword (word-boundary safe)
        if (!billIntentPattern.matcher(body).find()) {
            return null
        }

        // Skip OTP/verification SMS — never create bill reminders from one-time codes
        if (otpExclusionPattern.matcher(body).find()) {
            return null
        }

        val hasFutureCue = futureCuePattern.matcher(body).find()

        // Skip payment-received / already-paid SMS unless a future due date is explicitly stated
        if (paidConfirmationPattern.matcher(body).find() && !hasFutureCue) {
            return null
        }

        val dueDate = extractBillDueDate(body, nowMillis) ?: return null
        val category = detectBillCategory(lower)
        val provider = extractProviderName(body, senderAddress, senderName)
        val cardSuffix = extractCardSuffix(body)
        val amount = extractAmount(body)

        val title = buildBillTitle(category, provider, cardSuffix, amount)
        return Reminder(
            title = title,
            dueDate = dueDate,
            smsId = smsId,
            smsThreadId = threadId,
            isAutoGenerated = true
        )
    }

    private fun extractBillDueDate(body: String, nowMillis: Long): Long? {
        val cueMatcher = cueDatePattern.matcher(body)
        while (cueMatcher.find()) {
            val rawDate = cueMatcher.group(1)?.trim().orEmpty()
            parseFlexibleDateAtNineAm(rawDate, nowMillis)?.let { return it }
        }

        // Fallback to any valid date in the bill SMS only if an explicit action/due keyword is present
        // (avoids creating bogus reminders from statement-period-generated SMS without a due date).
        if (!fallbackActionPattern.matcher(body).find()) {
            return null
        }
        val fallbackMatcher = fallbackDatePattern.matcher(body)
        while (fallbackMatcher.find()) {
            val rawDate = (fallbackMatcher.group(1) ?: fallbackMatcher.group(2))?.trim().orEmpty()
            parseFlexibleDateAtNineAm(rawDate, nowMillis)?.let { return it }
        }
        return null
    }

    private fun detectBillCategory(lowerBody: String): BillCategory {
        return when {
            containsAny(lowerBody, "credit card", "min due", "minimum due", "total due", "total amount due", "card ending", "card xx") ->
                BillCategory.CREDIT_CARD
            containsAny(lowerBody, "broadband", "jiofiber", "xstream", "act fibernet", "hathway", "excitel", "spectra", "fiber", "fibre", "wifi", "wi-fi", "internet", "ftth") ->
                BillCategory.INTERNET
            containsAny(lowerBody, "electricity", "bescom", "kseb", "msedcl", "tangedco", "tata power", "adani", "bses", "cesc", "eb bill", "power bill") ->
                BillCategory.ELECTRICITY
            containsAny(lowerBody, "gas bill", "lpg", "png", "indane", "hp gas", "bharat gas", "igl", "mgl") ->
                BillCategory.GAS
            containsAny(lowerBody, "water bill", "bwssb", "jal board", "djb") ->
                BillCategory.WATER
            containsAny(lowerBody, "dth", "tata play", "tatasky", "dish tv", "airtel digital", "sun direct", "d2h") ->
                BillCategory.DTH
            containsAny(lowerBody, "insurance", "policy", "lic ", "premium") ->
                BillCategory.INSURANCE
            containsAny(lowerBody, "emi", "loan", "installment", "instalment") ->
                BillCategory.LOAN
            containsAny(lowerBody, "postpaid", "prepaid", "mobile", "recharge", "plan expires", "plan expiring", "validity", "data pack") ->
                BillCategory.MOBILE
            else -> BillCategory.BILL
        }
    }

    private fun extractProviderName(body: String, senderAddress: String, senderName: String): String {
        val bodyLower = body.lowercase(Locale.ENGLISH)
        val cleanSender = cleanSenderId(senderAddress)
        val senderLower = "${cleanSender.lowercase(Locale.ENGLISH)} ${senderName.lowercase(Locale.ENGLISH)}".trim()

        for ((alias, displayName) in providerAliases) {
            if (matchesProviderAlias(bodyLower, alias) || matchesProviderAlias(senderLower, alias)) {
                return displayName
            }
        }

        val candidate = when {
            senderName.isNotBlank() && senderName != senderAddress -> cleanSenderId(senderName)
            cleanSender.isNotBlank() -> cleanSender
            else -> ""
        }
        return if (candidate.isNotBlank() && candidate.any { it.isLetter() }) candidate else ""
    }

    private fun matchesProviderAlias(text: String, alias: String): Boolean {
        if (text.isEmpty()) return false
        val pattern = if (alias.length <= 4 && !alias.contains(" ")) {
            "\\b${Pattern.quote(alias)}\\b"
        } else {
            Pattern.quote(alias)
        }
        return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(text).find()
    }

    private fun cleanSenderId(sender: String): String {
        val trimmed = sender.trim()
        val matcher = dltWrapperPattern.matcher(trimmed)
        return if (matcher.matches()) matcher.group(1)?.trim().orEmpty() else trimmed
    }

    private fun extractCardSuffix(body: String): String? {
        val matcher = cardSuffixPattern.matcher(body)
        return if (matcher.find()) matcher.group(1) else null
    }

    private fun extractAmount(body: String): String? {
        val priorityMatcher = prioritizedAmountPattern.matcher(body)
        val raw = if (priorityMatcher.find()) {
            priorityMatcher.group(1)
        } else {
            val prioritySuffixMatcher = prioritizedSuffixAmountPattern.matcher(body)
            if (prioritySuffixMatcher.find()) {
                prioritySuffixMatcher.group(1)
            } else {
                val generalMatcher = generalAmountPattern.matcher(body)
                if (generalMatcher.find()) {
                    generalMatcher.group(1)
                } else {
                    val suffixMatcher = suffixAmountPattern.matcher(body)
                    if (suffixMatcher.find()) suffixMatcher.group(1) else null
                }
            }
        } ?: return null

        val cleaned = raw.removeSuffix(".00")
        return "Rs. $cleaned"
    }

    private fun buildBillTitle(
        category: BillCategory,
        provider: String,
        cardSuffix: String?,
        amount: String?
    ): String {
        val label = when {
            provider.isNotEmpty() && category == BillCategory.CREDIT_CARD -> "$provider Credit Card"
            provider.isNotEmpty() && category == BillCategory.INTERNET -> "$provider Broadband"
            provider.isNotEmpty() && category == BillCategory.MOBILE -> "$provider Mobile"
            provider.isNotEmpty() && category == BillCategory.BILL -> "$provider Bill"
            provider.isNotEmpty() -> "$provider ${category.defaultLabel}"
            else -> category.defaultLabel
        }

        val suffixPart = if (!cardSuffix.isNullOrEmpty() && (category == BillCategory.CREDIT_CARD || category == BillCategory.BILL || category == BillCategory.LOAN)) {
            " (XX$cardSuffix)"
        } else {
            ""
        }

        val amountPart = if (!amount.isNullOrEmpty()) " - $amount" else ""
        return "$label$suffixPart$amountPart".take(MAX_TITLE_LENGTH)
    }

    private fun parseFlexibleDateAtNineAm(rawDate: String, nowMillis: Long): Long? {
        val normalized = normalizeDateText(rawDate)
        if (normalized.isEmpty()) return null

        when (normalized.lowercase(Locale.ENGLISH)) {
            "today", "tonight" -> {
                return Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    set(Calendar.HOUR_OF_DAY, DEFAULT_REMINDER_HOUR)
                    set(Calendar.MINUTE, DEFAULT_REMINDER_MINUTE)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }

            "tomorrow" -> {
                return Calendar.getInstance().apply {
                    timeInMillis = nowMillis
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, DEFAULT_REMINDER_HOUR)
                    set(Calendar.MINUTE, DEFAULT_REMINDER_MINUTE)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
        }

        for (format in dateFormatsWithYear) {
            parseStrictExact(normalized, format)?.let { millis ->
                val cal = Calendar.getInstance().apply {
                    timeInMillis = millis
                    set(Calendar.HOUR_OF_DAY, DEFAULT_REMINDER_HOUR)
                    set(Calendar.MINUTE, DEFAULT_REMINDER_MINUTE)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                return cal.timeInMillis
            }
        }

        val currentYear = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.YEAR)
        for (format in dateFormatsWithoutYear) {
            val formatWithYear = "$format yyyy"
            for (yearOffset in listOf(0, 1)) {
                val targetYear = currentYear + yearOffset
                parseStrictExact("$normalized $targetYear", formatWithYear)?.let { millis ->
                    val cal = Calendar.getInstance().apply {
                        timeInMillis = millis
                        set(Calendar.HOUR_OF_DAY, DEFAULT_REMINDER_HOUR)
                        set(Calendar.MINUTE, DEFAULT_REMINDER_MINUTE)
                        set(Calendar.SECOND, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    if (yearOffset == 1 || cal.timeInMillis >= nowMillis - PAST_ROLLOVER_THRESHOLD_MS) {
                        return cal.timeInMillis
                    }
                }
            }
        }

        return null
    }

    private fun parseDateTimeStrict(dateStr: String, timeStr: String, formats: List<String>, nowMillis: Long): Long? {
        val normalizedDate = normalizeDateText(dateStr)
        val combined = "$normalizedDate ${timeStr.trim()}"
        val currentYear = Calendar.getInstance().apply { timeInMillis = nowMillis }.get(Calendar.YEAR)
        for (format in formats) {
            if (!format.contains("y")) {
                val formatWithYear = "$format yyyy"
                for (yearOffset in listOf(0, 1)) {
                    val targetYear = currentYear + yearOffset
                    parseStrictExact("$normalizedDate ${timeStr.trim()} $targetYear", formatWithYear)?.let { millis ->
                        if (yearOffset == 1 || millis >= nowMillis - PAST_ROLLOVER_THRESHOLD_MS) {
                            return millis
                        }
                    }
                }
            } else {
                parseStrictExact(combined, format)?.let { return it }
            }
        }
        return null
    }

    private fun normalizeDateText(raw: String): String {
        val noOrdinals = ordinalPattern.matcher(raw).replaceAll("$1")
        return noOrdinals
            .replace(Regex("\\bSept\\b", RegexOption.IGNORE_CASE), "Sep")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trimEnd('.', ',', ';', ':')
    }

    private fun parseStrictExact(value: String, pattern: String): Long? {
        return try {
            val sdf = SimpleDateFormat(pattern, Locale.ENGLISH).apply {
                isLenient = false
            }
            val pos = ParsePosition(0)
            val date = sdf.parse(value, pos) ?: return null
            if (pos.index != value.length) return null
            date.time
        } catch (_: Exception) {
            null
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean {
        return keywords.any { keyword ->
            val trimmed = keyword.trim()
            val compiled = keywordPatternCache.getOrPut(trimmed) {
                val pattern = if (trimmed.length <= 4 && !trimmed.contains(" ")) {
                    "\\b${Pattern.quote(trimmed)}\\b"
                } else {
                    Pattern.quote(trimmed)
                }
                Pattern.compile(pattern, Pattern.CASE_INSENSITIVE)
            }
            compiled.matcher(text).find()
        }
    }
}
