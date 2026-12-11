package com.huawei.routerinspector.hilink

/**
 * Manages CSRF tokens (`__RequestVerificationToken` and `TokInfo` from `/api/webserver/SesTokInfo`).
 *
 * Implements DEX-confirmed mechanics (HiLink 9.0.1.323: `lib.d.a` & `d.a`):
 * - Tokens are queued in issue order (FIFO) when split on `#` or supplied across headers.
 * - Receiving a `Set-Cookie` header clears the existing token list (`lib.d.a.c(Headers)`).
 * - Response token headers supersede every earlier token so stale values are never replayed.
 * - `TokInfo` from `/api/webserver/SesTokInfo` seeds the token queue prior to POST requests.
 */
class HuaweiTokenManager {

    private val tokens = ArrayDeque<String>()

    @Synchronized
    fun onSetCookieReceived() {
        tokens.clear()
    }

    @Synchronized
    fun pushTokenHeader(rawHeaderValue: String?) {
        val parsed = parseTokenHeaderValue(rawHeaderValue)
        if (parsed.isEmpty()) return
        parsed.forEach { token ->
            if (tokens.lastOrNull() != token) {
                tokens.addLast(token)
            }
        }
        while (tokens.size > MAX_TOKEN_QUEUE) {
            tokens.removeFirst()
        }
    }

    /**
     * Response token headers supersede every token issued before them (router rotation),
     * preserving the order of the newly issued tokens.
     */
    @Synchronized
    fun acceptResponseTokens(rawHeaderValues: List<String>) {
        val parsed = rawHeaderValues.flatMap { parseTokenHeaderValue(it) }
        if (parsed.isEmpty()) return
        tokens.clear()
        parsed.forEach { token ->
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
        return if (tokens.size > 1) tokens.removeFirst() else tokens.firstOrNull()
    }

    @Synchronized
    fun hasToken(): Boolean = tokens.isNotEmpty()

    @Synchronized
    fun queueSize(): Int = tokens.size

    @Synchronized
    fun clear() {
        tokens.clear()
    }

    private fun parseTokenHeaderValue(rawHeaderValue: String?): List<String> {
        val raw = rawHeaderValue?.trim().orEmpty()
        if (raw.isEmpty()) return emptyList()
        return if (raw.contains('#')) {
            raw.split('#').map { it.trim() }.filter { it.isNotEmpty() }
        } else {
            listOf(raw)
        }
    }

    private companion object {
        const val MAX_TOKEN_QUEUE = 16
    }
}
