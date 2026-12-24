package org.fossify.messages.helpers

import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan

private const val MIN_OTP_SCORE = 5
private const val CONTEXT_WINDOW = 32

private const val STRONG_KEYWORD_PATTERN =
    """(?:otp|one[\s-]?time[\s-]?(?:password|passcode|code|pin)|verification\s*code|security\s*code|auth(?:entication)?\s*code|login\s*code|sign[\s-]?in\s*code|access\s*code|reset\s*code|secret\s*code|2fa\s*code|mfa\s*code|passcode|mpin|tpin|2fa|mfa|verification\s*pin|security\s*pin)"""

private val STRONG_KEYWORD_REGEX = Regex(
    pattern = """\b$STRONG_KEYWORD_PATTERN\b""",
    option = RegexOption.IGNORE_CASE
)

private val BARE_CODE_INTENT_REGEX = Regex(
    pattern = """\bcode\b""",
    option = RegexOption.IGNORE_CASE
)

private val VERIFICATION_CONTEXT_REGEX = Regex(
    pattern = """\b(?:verif(?:y|ication)|log\s*in|login|sign[\s-]?in|auth(?:enticat\w*)?|security|one[\s-]?time|do\s+not\s+share|don't\s+share|valid\s+for|valid\s+till|expires?)\b""",
    option = RegexOption.IGNORE_CASE
)

private val OTP_PIN_INTENT_REGEX = Regex(
    pattern = """\bpin\b(?!\s*code\b)""",
    option = RegexOption.IGNORE_CASE
)

private val CONTIGUOUS_CANDIDATE_REGEX = Regex("""(?<![\dA-Za-z])(\d{4,8})(?![\dA-Za-z])""")
private val SPACED_CANDIDATE_REGEX = Regex("""(?<![\dA-Za-z])(\d{3}[\s-]\d{3}|\d{4}[\s-]\d{4})(?![\dA-Za-z])""")

private val CURRENCY_BEFORE_REGEX = Regex("""(?:rs\.?|inr|₹|\$|usd|eur|£|€)\s*$""", RegexOption.IGNORE_CASE)
private val DECIMAL_BEFORE_REGEX = Regex("""\d\.$""")
private val DECIMAL_AFTER_REGEX = Regex("""^\.\d""")
private val URL_BEFORE_REGEX = Regex("""(?:https?://\S*|/\S*)$""", RegexOption.IGNORE_CASE)
private val DATE_BEFORE_REGEX = Regex("""(?:\d{1,2}[/-]|(?:jan|feb|mar|apr|may|jun|jul|aug|sep|sept|oct|nov|dec)[a-z]*[\s,.-]+)$""", RegexOption.IGNORE_CASE)
private val UNIT_AFTER_REGEX = Regex("""^\s*(?:rs\.?|inr|₹|usd|mins?|minutes?|secs?|seconds?|hrs?|hours?|days?)\b""", RegexOption.IGNORE_CASE)

private val NEGATIVE_BEFORE_REGEX = Regex(
    pattern = """\b(?:card|a/c|acct|account|ending(?:\s+(?:in|with))?|last\s+4|order|ref|reference|txn|transaction|invoice|bill|utr|pnr|promo(?:\s*code)?|coupon(?:\s*code)?|referral(?:\s*code)?|postal(?:\s*code)?|zip(?:\s*code)?|pin\s*code|ticket|booking|flight|train|mobile|phone|call|helpline|toll[\s-]?free|ext)\b[\s#:no.\-]{0,12}$""",
    option = RegexOption.IGNORE_CASE
)

private val ENTER_TO_VERIFY_REGEX = Regex(
    pattern = """\b(?:enter|use|type)\s+(?:the\s+)?(?:\d{4,8}|\d{3}[\s-]\d{3}|\d{4}[\s-]\d{4})\s+to\s+verify\b""",
    option = RegexOption.IGNORE_CASE
)

private val VERIFY_WORD_REGEX = Regex("""\bverify\b""", RegexOption.IGNORE_CASE)

private val RETRIEVER_BEFORE_REGEX = Regex("""<#>\s*(?:[A-Za-z]-)?$""")
private val GOOGLE_PREFIX_REGEX = Regex("""\bG-$""")
private val IS_WAS_BEFORE_REGEX = Regex("""\b(?:is|was)\b[\s:=–—#-]*$""", RegexOption.IGNORE_CASE)
private val KEYWORD_BEFORE_REGEX = Regex("""\b$STRONG_KEYWORD_PATTERN\b[\s:=–—#-]*$""", RegexOption.IGNORE_CASE)
private val USE_ENTER_BEFORE_REGEX = Regex("""\b(?:use|enter|type)\s+(?:(?:otp|code)\s+)?$""", RegexOption.IGNORE_CASE)
private val SEPARATOR_BEFORE_REGEX = Regex("""[:\-–—]\s*$""")
private val IS_YOUR_AFTER_REGEX = Regex("""^\s+is\s+(?:your|the)\b""", RegexOption.IGNORE_CASE)
private val AS_YOUR_AFTER_REGEX = Regex("""^\s+as\s+(?:your|the)\b""", RegexOption.IGNORE_CASE)
private val YEAR_REGEX = Regex("""^(?:19|20)\d{2}$""")

data class OtpMatch(
    val code: String,
    val start: Int,
    val end: Int
)

private data class ScoredCandidate(
    val match: OtpMatch,
    val score: Int,
    val minKeywordDistance: Int
)

fun findOtpMatch(body: String): OtpMatch? {
    if (body.isBlank()) return null

    val hasRetrieverPrefix = body.contains("<#>")
    val strongKeywords = STRONG_KEYWORD_REGEX.findAll(body).map { it.range }.toList()
    val hasBareCodeIntent = BARE_CODE_INTENT_REGEX.containsMatchIn(body) &&
        VERIFICATION_CONTEXT_REGEX.containsMatchIn(body)
    val hasPinIntent = OTP_PIN_INTENT_REGEX.containsMatchIn(body) &&
        VERIFICATION_CONTEXT_REGEX.containsMatchIn(body)
    val hasEnterVerifyIntent = ENTER_TO_VERIFY_REGEX.containsMatchIn(body)

    if (!hasRetrieverPrefix && strongKeywords.isEmpty() && !hasBareCodeIntent && !hasPinIntent && !hasEnterVerifyIntent) {
        return null
    }

    val keywordRanges = buildList {
        addAll(strongKeywords)
        if (hasBareCodeIntent) {
            BARE_CODE_INTENT_REGEX.findAll(body).forEach { add(it.range) }
        }
        if (hasPinIntent) {
            OTP_PIN_INTENT_REGEX.findAll(body).forEach { add(it.range) }
        }
        if (hasEnterVerifyIntent) {
            VERIFY_WORD_REGEX.findAll(body).forEach { add(it.range) }
        }
    }

    val candidates = extractCandidates(body)
    if (candidates.isEmpty()) return null

    var best: ScoredCandidate? = null
    for (candidate in candidates) {
        val score = scoreCandidate(body, candidate, keywordRanges)
        if (score < MIN_OTP_SCORE) continue

        val distance = nearestKeywordDistance(candidate, keywordRanges)
        val current = ScoredCandidate(candidate, score, distance)
        if (best == null || isBetterCandidate(current, best)) {
            best = current
        }
    }
    return best?.match
}

private fun extractCandidates(body: String): List<OtpMatch> {
    val result = mutableListOf<OtpMatch>()
    for (m in SPACED_CANDIDATE_REGEX.findAll(body)) {
        val group = m.groups[1] ?: continue
        val digitsOnly = group.value.filter { it.isDigit() }
        result.add(OtpMatch(code = digitsOnly, start = group.range.first, end = group.range.last + 1))
    }
    for (m in CONTIGUOUS_CANDIDATE_REGEX.findAll(body)) {
        val group = m.groups[1] ?: continue
        val start = group.range.first
        val end = group.range.last + 1
        if (result.any { start < it.end && end > it.start }) continue
        result.add(OtpMatch(code = group.value, start = start, end = end))
    }
    return result.sortedBy { it.start }
}

private fun scoreCandidate(body: String, candidate: OtpMatch, keywordRanges: List<IntRange>): Int {
    val beforeStart = (candidate.start - CONTEXT_WINDOW).coerceAtLeast(0)
    val afterEnd = (candidate.end + CONTEXT_WINDOW).coerceAtMost(body.length)
    val before = body.substring(beforeStart, candidate.start)
    val after = body.substring(candidate.end, afterEnd)

    if (isRejectedCandidate(candidate.code, before, after)) {
        return Int.MIN_VALUE
    }

    var score = 0
    if (RETRIEVER_BEFORE_REGEX.containsMatchIn(before)) score += 6
    if (GOOGLE_PREFIX_REGEX.containsMatchIn(before)) score += 1
    if (IS_WAS_BEFORE_REGEX.containsMatchIn(before)) score += 5
    if (KEYWORD_BEFORE_REGEX.containsMatchIn(before)) score += 5
    if (USE_ENTER_BEFORE_REGEX.containsMatchIn(before)) score += 4
    if (SEPARATOR_BEFORE_REGEX.containsMatchIn(before)) score += 4
    if (IS_YOUR_AFTER_REGEX.containsMatchIn(after)) score += 5
    if (AS_YOUR_AFTER_REGEX.containsMatchIn(after)) score += 3

    val distance = nearestKeywordDistance(candidate, keywordRanges)
    score += when {
        distance <= 15 -> 4
        distance <= 35 -> 3
        distance <= 65 -> 2
        distance <= 100 -> 1
        else -> 0
    }

    score += when (candidate.code.length) {
        6 -> 2
        4, 5 -> 1
        else -> 0
    }

    return score
}

private fun isRejectedCandidate(code: String, before: String, after: String): Boolean {
    if (CURRENCY_BEFORE_REGEX.containsMatchIn(before)) return true
    if (DECIMAL_BEFORE_REGEX.containsMatchIn(before)) return true
    if (DECIMAL_AFTER_REGEX.containsMatchIn(after)) return true
    if (URL_BEFORE_REGEX.containsMatchIn(before)) return true
    if (NEGATIVE_BEFORE_REGEX.containsMatchIn(before)) return true
    if (UNIT_AFTER_REGEX.containsMatchIn(after)) return true
    if (YEAR_REGEX.matches(code) && DATE_BEFORE_REGEX.containsMatchIn(before)) return true
    return false
}

private fun nearestKeywordDistance(candidate: OtpMatch, keywordRanges: List<IntRange>): Int {
    if (keywordRanges.isEmpty()) return Int.MAX_VALUE
    return keywordRanges.minOf { range ->
        when {
            candidate.end <= range.first -> range.first - candidate.end
            candidate.start > range.last -> candidate.start - (range.last + 1)
            else -> 0
        }
    }
}

private fun isBetterCandidate(candidate: ScoredCandidate, currentBest: ScoredCandidate): Boolean {
    if (candidate.score != currentBest.score) return candidate.score > currentBest.score
    if (candidate.minKeywordDistance != currentBest.minKeywordDistance) {
        return candidate.minKeywordDistance < currentBest.minKeywordDistance
    }
    return candidate.match.start < currentBest.match.start
}

fun highlightOtpInText(body: String, otpMatch: OtpMatch?, highlightColor: Int): CharSequence {
    if (otpMatch == null || otpMatch.start !in 0 until otpMatch.end || otpMatch.end > body.length) {
        return body
    }
    return SpannableString(body).apply {
        setSpan(
            StyleSpan(Typeface.BOLD),
            otpMatch.start,
            otpMatch.end,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        setSpan(
            ForegroundColorSpan(highlightColor),
            otpMatch.start,
            otpMatch.end,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
}
