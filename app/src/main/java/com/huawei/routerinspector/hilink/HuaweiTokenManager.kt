package com.huawei.routerinspector.hilink

/**
 * Manages CSRF tokens (`__RequestVerificationToken` and `TokInfo` from `/api/webserver/SesTokInfo`).
 *
 * Implements DEX-confirmed mechanics (HiLink 9.0.1.323: `lib.d.a` & `d.a`):
 * - Tokens can be queued in a list.
 * - Receiving a `Set-Cookie` header clears the existing token list (`lib.d.a.c(Headers)`).
 * - Header values containing `#` (seen in `lib.d.a.c(String)`) are split into individual tokens.
 * - `TokInfo` from `/api/webserver/SesTokInfo` seeds the token queue prior to POST requests.
 *
 * Selection rules (evidence: `ERROR_WRONG_SESSION_TOKEN` / 125003):
 * - A token that was already sent is never returned again while a newer token is queued.
 *   The previous implementation kept the sent token at the head of the FIFO queue, so after
 *   `challenge_login` the router-issued replacement was queued *behind* the token that had just
 *   been consumed, and `authentication_login` replayed the stale token -> 125003.
 * - Tokens issued together (`TOK_A#TOK_B`, `__RequestVerificationTokenone` + `...Two`) are consumed
 *   in the order the router issued them.
 * - Tokens from a newer response supersede every token issued before that response.
 * - When no fresh token is left the last sent token is reused as a fallback, so a router that does
 *   not rotate on every request still works; a 125003 on that fallback triggers one refresh + retry.
 */
class HuaweiTokenManager {

    private val tokens = ArrayDeque<String>()
    private var lastUsedToken: String? = null
    private var lastIssuedToken: String? = null

    @Synchronized
    fun onSetCookieReceived() {
        reset()
    }

    @Synchronized
    fun pushTokenHeader(rawHeaderValue: String?) {
        parseTokens(rawHeaderValue).forEach { enqueue(it) }
    }

    /**
     * A response that carries `__RequestVerificationToken*` headers replaces all earlier tokens:
     * the router has rotated the token, and the old values are no longer accepted.
     */
    @Synchronized
    fun acceptResponseTokens(rawHeaderValues: List<String>) {
        val fresh = rawHeaderValues.flatMap { parseTokens(it) }
        if (fresh.isEmpty()) return
        reset()
        fresh.forEach { enqueue(it) }
    }

    @Synchronized
    fun replaceWithTokInfo(tokInfo: String?) {
        val fresh = parseTokens(tokInfo)
        if (fresh.isEmpty()) return
        reset()
        fresh.forEach { enqueue(it) }
    }

    @Synchronized
    fun peekToken(): String? = tokens.firstOrNull() ?: lastUsedToken

    @Synchronized
    fun consumeOrPeekToken(): String? {
        val token = if (tokens.isNotEmpty()) tokens.removeFirst() else lastUsedToken
        if (token != null) lastUsedToken = token
        return token
    }

    @Synchronized
    fun hasToken(): Boolean = tokens.isNotEmpty() || lastUsedToken != null

    @Synchronized
    fun clear() {
        reset()
    }

    private fun parseTokens(rawHeaderValue: String?): List<String> {
        val raw = rawHeaderValue?.trim().orEmpty()
        if (raw.isEmpty()) return emptyList()
        return if (raw.contains('#')) {
            raw.split('#').map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            listOf(raw)
        }
    }

    private fun enqueue(token: String) {
        if (lastIssuedToken == token) return
        tokens.addLast(token)
        lastIssuedToken = token
        while (tokens.size > MAX_TOKEN_QUEUE) {
            tokens.removeFirst()
        }
    }

    private fun reset() {
        tokens.clear()
        lastUsedToken = null
        lastIssuedToken = null
    }

    private companion object {
        const val MAX_TOKEN_QUEUE = 16
    }
}
