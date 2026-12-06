package com.huawei.routerinspector.hilink

/**
 * Manages CSRF tokens (`__RequestVerificationToken` and `TokInfo` from `/api/webserver/SesTokInfo`).
 *
 * Implements DEX-confirmed mechanics (HiLink 9.0.1.323: `lib.d.a` & `d.a`):
 * - Tokens can be queued in a list.
 * - Receiving a `Set-Cookie` header clears the existing token list (`lib.d.a.c(Headers)`).
 * - Header values containing `#` (seen in `lib.d.a.c(String)`) are split into individual tokens
 *   safely without breaking single-token headers.
 * - `TokInfo` from `/api/webserver/SesTokInfo` seeds the token queue prior to POST requests.
 * - The router rotates tokens FIFO: the OLDEST queued token is used for the next request,
 *   matching `__RequestVerificationTokenone` / `__RequestVerificationTokenTwo` arrival order.
 */
class HuaweiTokenManager {

    private val tokens = ArrayDeque<String>()

    @Synchronized
    fun onSetCookieReceived() {
        tokens.clear()
    }

    @Synchronized
    fun pushTokenHeader(rawHeaderValue: String?) {
        val raw = rawHeaderValue?.trim().orEmpty()
        if (raw.isEmpty()) return
        val parts = if (raw.contains('#')) {
            raw.split('#').map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            listOf(raw)
        }
        parts.forEach { token ->
            if (tokens.lastOrNull() != token) {
                tokens.addLast(token)
            }
        }
        while (tokens.size > MAX_TOKEN_QUEUE) {
            tokens.removeFirst()
        }
    }

    @Synchronized
    fun replaceWithTokInfo(tokInfo: String?) {
        val clean = tokInfo?.trim().orEmpty()
        if (clean.isEmpty()) return
        tokens.clear()
        pushTokenHeader(clean)
    }

    @Synchronized
    fun peekToken(): String? = tokens.firstOrNull()

    @Synchronized
    fun consumeOrPeekToken(): String? {
        // FIFO: consume the oldest token, but keep the last one for reuse when the queue drains.
        return if (tokens.size > 1) tokens.removeFirst() else tokens.firstOrNull()
    }

    @Synchronized
    fun hasToken(): Boolean = tokens.isNotEmpty()

    @Synchronized
    fun clear() {
        tokens.clear()
    }

    private companion object {
        const val MAX_TOKEN_QUEUE = 16
    }
}
