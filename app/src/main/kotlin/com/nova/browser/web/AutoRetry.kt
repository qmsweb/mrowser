package com.nova.browser.web

/**
 * A main-frame load that dies with a connection reset, a truncated response or an empty body is
 * usually the network — the same request a second later goes through. So is a 5xx with no body:
 * an origin or WAF hiccup that answers 200 on the retry (spacepowerfan.com does this on nearly
 * every first visit). Retrying either silently beats showing "the page did not work" and asking
 * the user to press Try again, which is what happens now. Everything else (DNS, certificate,
 * timeouts, real 4xx) keeps the error screen: a retry would only repeat the wait or the failure.
 *
 * Pure, so the policy is unit-tested and the Android side only counts attempts.
 */
object AutoRetry {

    /** Retries after the first failure, per URL: two is enough for a flaky link, not a loop. */
    const val MAX_ATTEMPTS = 2

    private const val FIRST_DELAY_MS = 800L
    private const val SECOND_DELAY_MS = 2_200L
    private const val HTTP_FIRST_DELAY_MS = 500L
    private const val HTTP_SECOND_DELAY_MS = 1_500L

    /** [attempts] already made for this URL. */
    fun shouldRetry(kind: PageErrorKind, attempts: Int): Boolean =
        attempts < MAX_ATTEMPTS && kind == PageErrorKind.CONNECTION

    /**
     * A 5xx is the server saying "not now", not "not here": a page that 503s under a cold PHP-FPM
     * or a WAF edge is normally 200 a moment later. 4xx is the page's own answer and is never
     * retried.
     */
    fun shouldRetryHttp(status: Int, attempts: Int): Boolean =
        attempts < MAX_ATTEMPTS && status in 500..599

    /** How long to wait before the retry that follows [attempts] made so far. */
    fun delayMs(attempts: Int): Long = if (attempts <= 0) FIRST_DELAY_MS else SECOND_DELAY_MS

    /** A 5xx retry waits less than a connection one: the server is already answering. */
    fun httpDelayMs(attempts: Int): Long =
        if (attempts <= 0) HTTP_FIRST_DELAY_MS else HTTP_SECOND_DELAY_MS
}
