package com.huawei.routerinspector.hilink

import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

data class HuaweiApiError(
    val code: String,
    val rawMessage: String? = null,
    val userMessage: String,
    val isSessionExpired: Boolean = false,
    val isSessionIdError: Boolean = false,
    val isWrongCredentials: Boolean = false,
    val isLockedOut: Boolean = false,
    val isUnsupportedApi: Boolean = false,
    val isAuthRequired: Boolean = false,
    val isCsrfError: Boolean = false,
    val remainingAttempts: Int? = null,
    val waitTimeSeconds: Int? = null
)

/**
 * Maps Huawei HiLink error codes (confirmed in DEX: LoginActivity.a, RestfulService/d.a),
 * HTTP statuses, and transport/parsing exceptions into clear user-facing diagnostics.
 */
object HuaweiErrorMapper {

    fun fromCode(
        code: String,
        rawMessage: String? = null,
        remainingAttempts: Int? = null,
        waitTimeSeconds: Int? = null
    ): HuaweiApiError {
        val cleanCode = code.trim()
        val isCsrf = cleanCode in setOf("125001", "125003")
        val isSessionId = cleanCode in setOf("125002", "125004")
        val isSessionExpired = isSessionId
        val isWrongCreds = cleanCode in setOf("108001", "108002", "108006")
        // Only 108007 is a real lockout. HiLink returns `waitTime` (often 1s) as a throttle hint
        // together with 108006; treating that as a lockout hid the actual authentication error.
        val isLockedOut = cleanCode == "108007"
        val isAuthRequired = cleanCode in setOf("100003", "108003")
        val isUnsupported = cleanCode in setOf("100002", "100006")

        val baseMessage = mapErrorCodeToRussian(cleanCode)
        val enrichedMessage = buildString {
            append(baseMessage)
            if (remainingAttempts != null && remainingAttempts >= 0) {
                append(" (осталось попыток: $remainingAttempts)")
            }
            // waitTime is also a short throttle hint on some non-lockout errors (for example 108006).
            if (waitTimeSeconds != null && waitTimeSeconds > 0) {
                append(" (подождите $waitTimeSeconds сек.)")
            }
        }

        return HuaweiApiError(
            code = cleanCode,
            rawMessage = rawMessage,
            userMessage = enrichedMessage,
            isSessionExpired = isSessionExpired,
            isSessionIdError = isSessionId,
            isWrongCredentials = isWrongCreds,
            isLockedOut = isLockedOut,
            isUnsupportedApi = isUnsupported,
            isAuthRequired = isAuthRequired,
            isCsrfError = isCsrf,
            remainingAttempts = remainingAttempts,
            waitTimeSeconds = waitTimeSeconds
        )
    }

    fun fromXmlOrJsonResponse(
        xmlError: HuaweiXmlErrorBlock?,
        fields: Map<String, String> = emptyMap()
    ): HuaweiApiError? {
        if (xmlError != null) {
            return fromCode(
                code = xmlError.code,
                rawMessage = xmlError.message,
                remainingAttempts = xmlError.count,
                waitTimeSeconds = xmlError.waitTime
            )
        }
        // Match JavaScript's first-truthy-field precedence: an explicit "0" errorCode
        // is success and is not replaced by a lower-priority errcode/code field.
        val errCode = fields["errorCode"]?.takeIf { it.isNotEmpty() }
            ?: fields["errcode"]?.takeIf { it.isNotEmpty() }
            ?: fields["code"]?.takeIf { it.isNotEmpty() }
            ?: return null
        if (errCode.trim().isEmpty() || errCode.trim() == "0") return null
        val count = fields["count"]?.trim()?.toIntOrNull()
        val waitTime = fields["waitTime"]?.trim()?.toIntOrNull()
            ?: fields["waittime"]?.trim()?.toIntOrNull()
        return fromCode(
            code = errCode,
            rawMessage = fields["message"],
            remainingAttempts = count,
            waitTimeSeconds = waitTime
        )
    }

    fun mapErrorCodeToRussian(code: String): String = when (code.trim()) {
        "108001" -> "Неверное имя пользователя"
        "108002" -> "Неверный пароль администратора"
        "108003" -> "Пользователь уже вошёл в систему или сессия занята"
        "108006" -> "Роутер отклонил учётные данные: имя пользователя, пароль или SCRAM-доказательство (108006)"
        "108007" -> "Вход временно заблокирован после нескольких неудачных попыток"
        "108009" -> "Ошибка входа: учётные данные или состояние сессии отклонены (108009)"
        "108010" -> "Учётная запись уже авторизована в другой активной сессии"
        "110024" -> "Операция отклонена: неверная подпись или состояние батареи/сети"
        "112001" -> "Ошибка параметров Wi-Fi (проверьте SSID, канал или шифрование)"
        "113018" -> "Включён режим фильтрации MAC или ограничение Wi-Fi"
        "114001", "114002", "114003" -> "SIM-карта отсутствует или заблокирована PIN/PUK"
        "115001" -> "Служба SMS занята или переполнена память сообщений"
        "117001" -> "Ошибка подключения репитера к внешней точке доступа"
        "100002" -> "Неподдерживаемый API (100002)"
        "100003" -> "Доступ запрещён: требуется авторизация (100003)"
        "100004" -> "Роутер занят, повторите запрос чуть позже"
        "100005" -> "Неверный формат запроса или параметров"
        "100006" -> "Операция не поддерживается устройством"
        "100009" -> "Ошибка доступа к системным параметрам"
        "110001" -> "Системная ошибка сервиса роутера (110001)"
        "125001" -> "Ошибка CSRF / недействительный токен сессии (125001)"
        "125002" -> "Сессия истекла, требуется повторный вход (125002)"
        "125003" -> "Ошибка CSRF: устаревший или отсутствующий токен (125003)"
        "125004" -> "Ошибка проверки активной сессии (125004)"
        else -> "Ошибка Huawei API (код $code)"
    }

    fun classifyException(e: Throwable): Pair<String, String> = when (e) {
        is SocketTimeoutException -> "SocketTimeoutException" to "Тайм-аут: роутер не ответил вовремя"
        is ConnectException -> "ConnectException" to "Роутер недоступен: соединение отклонено"
        is UnknownHostException -> "UnknownHostException" to "Роутер недоступен: не удалось определить адрес"
        is SSLHandshakeException -> "SSLHandshakeException" to "Ошибка SSL/TLS-соединения (попробуйте HTTP)"
        is SSLException -> "SSLException" to (e.localizedMessage ?: "Ошибка защищённого соединения")
        else -> e.javaClass.simpleName to "Ошибка соединения: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
}
