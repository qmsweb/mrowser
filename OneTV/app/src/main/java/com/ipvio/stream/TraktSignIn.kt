package com.ipvio.stream

import android.content.Context

/**
 * The TV side of the phone sign-in (T-031 step 3). Keeps the one pending sign-in in memory only.
 * Starting a new sign-in replaces the old one. Finishing always consumes it, so the same verifier is never used twice.
 */
object TraktSignIn {
    @Volatile private var pending: PendingSignIn? = null

    /**
     * Starts a sign-in and returns the Trakt authorize URL, or null when no client ID is built in.
     * An open attempt is reused: the phone page asks for the URL again on every reload or back navigation, and a new
     * state would make a code signed in with the earlier link invalid ("The sign-in was not accepted").
     */
    fun start(nowMs: Long = System.currentTimeMillis()): String? {
        val clientId = BuildConfig.TRAKT_CLIENT_ID.trim()
        if (!TraktLogic.hasClientId(clientId)) return null
        val open = pending
        if (open != null && !open.expired(nowMs)) {
            return TraktLogic.authorizeUrl(clientId, TraktLogic.REDIRECT_URI, TraktLogic.challenge(open.verifier), open.state)
        }
        val verifier = TraktLogic.newVerifier()
        val state = TraktLogic.newState()
        pending = PendingSignIn(verifier, state, nowMs)
        return TraktLogic.authorizeUrl(clientId, TraktLogic.REDIRECT_URI, TraktLogic.challenge(verifier), state)
    }

    private val finishLock = Any()

    /**
     * Finishes the sign-in with the code and state the phone sent.
     * The open attempt is kept until the sign-in worked or ran out, so a typing mistake, a busy Trakt or a lost connection
     * can be retried from the phone page without starting on the TV again (before, every failure used the attempt up).
     * Two sends at once (double tap) are handled one after the other: the second one finds the finished sign-in and says OK.
     */
    fun finish(context: Context, code: String, returnedState: String, nowMs: Long = System.currentTimeMillis()): TraktAuth.Outcome =
        synchronized(finishLock) {
            val p = pending
            val r = when (TraktLogic.checkAttempt(p, returnedState, nowMs)) {
                TraktLogic.AttemptCheck.NONE ->
                    if (TraktAuth.isConnected(context)) TraktAuth.Outcome.OK else TraktAuth.Outcome.NO_ATTEMPT
                TraktLogic.AttemptCheck.EXPIRED -> { pending = null; TraktAuth.Outcome.EXPIRED }
                TraktLogic.AttemptCheck.WRONG_STATE -> TraktAuth.Outcome.WRONG_STATE
                TraktLogic.AttemptCheck.OK -> TraktAuth.exchange(context, code, p!!.verifier, nowMs).also { o ->
                    if (o == TraktAuth.Outcome.OK) {
                        pending = null
                        // Step 4/5: take history and watchlist into the app right after a successful sign-in
                        TraktSync.syncAsync(context)
                    }
                }
            }
            Diag.note("Trakt sign-in: result $r")
            r
        }

    fun cancel() { pending = null }
}
