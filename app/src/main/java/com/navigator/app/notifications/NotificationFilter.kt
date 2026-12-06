package com.navigator.app.notifications

/**
 * Decides what a mirrored phone notification looks like on the dash banner.
 *
 * The dash is a public screen: it sits at handlebar height where a pillion,
 * the rider at the next signal, or a passer-by can read it. Two problems with
 * sending the raw notification text there:
 *
 * - **Codes.** An OTP or bank verification code shown on the dash is a code
 *   anyone nearby can read. Those messages are shown as "Code received"
 *   instead; the in-app feed keeps the original text for the rider.
 * - **Reposts.** Messaging apps routinely post the same notification twice in
 *   quick succession (summary refresh, inline-reply update). Each repost
 *   re-triggered the dash banner.
 *
 * Pure string and clock logic, no Android types, so it is unit-tested on the JVM.
 */
object NotificationFilter {

    /** What to show on the dash banner for one notification. */
    data class DashText(val text: String, val redacted: Boolean)

    /** What shows in place of a code message's body. */
    const val REDACTED_BODY = "Code received"

    private val CODE_WORDS = Regex(
        """\b(otp|one[- ]?time|verification|verify|passcode|security code|login code|auth(?:entication)? code|cvv|pin)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val CODE_DIGITS = Regex("""\b\d{4,8}\b""")

    /** True when the text looks like it carries a one-time or security code. */
    fun looksSensitive(title: String?, text: String?): Boolean {
        val joined = listOfNotNull(title, text).joinToString(" ")
        return CODE_WORDS.containsMatchIn(joined) && CODE_DIGITS.containsMatchIn(joined)
    }

    /**
     * The banner text for the dash: "Title: body", or "Title: Code received"
     * when the message looks like it carries a code. A blank title leaves just
     * the body.
     */
    fun forDash(title: String, text: String): DashText {
        val sensitive = looksSensitive(title, text)
        val body = if (sensitive) REDACTED_BODY else text
        val line = if (title.isNotBlank()) "$title: $body" else body
        return DashText(line, sensitive)
    }

    /**
     * Remembers recent notifications and reports repeats inside [windowMs].
     * Bounded to [maxEntries] keys so a long ride cannot grow it without limit.
     * Thread-safe: the listener callback and tests may both touch it.
     */
    class Deduper(
        private val windowMs: Long = 5_000L,
        private val maxEntries: Int = 64,
    ) {
        private val seen = LinkedHashMap<String, Long>()

        @Synchronized
        fun isDuplicate(key: String, nowMs: Long): Boolean {
            // Drop expired keys first; insertion order is time order, so stop at the first live one.
            val it = seen.entries.iterator()
            while (it.hasNext()) {
                if (nowMs - it.next().value > windowMs) it.remove() else break
            }
            val last = seen[key]
            // Re-inserting moves the key to the back, keeping the map ordered by last-seen time.
            seen.remove(key)
            seen[key] = nowMs
            while (seen.size > maxEntries) {
                val oldest = seen.entries.iterator()
                oldest.next()
                oldest.remove()
            }
            return last != null && nowMs - last <= windowMs
        }
    }
}
