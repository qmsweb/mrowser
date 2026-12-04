package com.nova.browser.web

/**
 * A main-frame load that dies with a connection reset, a truncated response or an empty body is
 * usually the network — the same request a second later goes through. Retrying it silently beats
 * showing "the page did not work" and asking the user to press Try again, which is what happens
 * now. Everything else (DNS, certificate, timeouts, real 4xx/5xx) keeps the error screen: a retry
 * would only repeat the wait or the failure.
 *
 * Pure, so the policy is unit-tested and the Android side only counts attempts.
 */
object AutoRetry {

    /** Retries after the first failure, per URL: two is enough for a flaky link, not a loop. */
    const val MAX_ATTEMPTS = 2

    private const val FIRST_DELAY_MS = 800L
    private const val SECOND_DELAY_MS = 2_200L

    /** [attempts] already made for this URL. */
    fun shouldRetry(kind: PageErrorKind, attempts: Int): Boolean =
        attempts < MAX_ATTEMPTS && kind == PageErrorKind.CONNECTION

    /** How long to wait before the retry that follows [attempts] made so far. */
    fun delayMs(attempts: Int): Long = if (attempts <= 0) FIRST_DELAY_MS else SECOND_DELAY_MS
}
