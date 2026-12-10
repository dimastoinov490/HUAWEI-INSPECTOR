export interface HuaweiApiError {
  code: string;
  rawMessage?: string | null;
  userMessage: string;
  isWrongCredentials: boolean;
  isLockedOut: boolean;
  isCsrfError: boolean;
  isSessionIdError: boolean;
  isSessionExpired: boolean;
  isAuthRequired: boolean;
  isUnsupportedApi: boolean;
  remainingAttempts?: number | null;
  waitTimeSeconds?: number | null;
}

export const HuaweiErrorMapper = {
  mapErrorCodeToRussian(code: string): string {
    switch (code.trim()) {
      case '100002':
        return 'Эндпоинт не поддерживается прошивкой роутера';
      case '100003':
        return 'Нет прав / требуется авторизация или метод не поддерживается прошивкой';
      case '100004':
        return 'Система занята (повторите запрос позже)';
      case '100005':
        return 'Некорректный формат XML/JSON-запроса';
      case '100006':
        return 'Неподдерживаемый параметр в запросе';
      case '100009':
        return 'Ошибка записи на устройстве';
      case '108001':
        return 'Неверное имя пользователя';
      case '108002':
        return 'Неверный пароль администратора';
      case '108003':
        return 'Пользователь уже авторизован в другой сессии';
      case '108006':
        return 'Неверное имя пользователя или пароль (лимит попыток WebUI)';
      case '108007':
        return 'Вход временно заблокирован роутером из-за числа неудачных попыток';
      case '125001':
      case '125003':
        return 'Недействительный или устаревший CSRF-токен (__RequestVerificationToken)';
      case '125002':
      case '125004':
        return 'Сессия истекла или отсутствует Cookie SessionID';
      case '110024':
        return 'Операция отклонена: неверная подпись или состояние батареи/сети';
      case '112001':
        return 'Ошибка параметров Wi-Fi (проверьте SSID, канал или шифрование)';
      case '113018':
        return 'Включён режим фильтрации MAC или ограничение Wi-Fi';
      case '114001':
      case '114002':
      case '114003':
        return 'SIM-карта отсутствует или заблокирована PIN/PUK';
      case '115001':
        return 'Служба SMS занята или переполнена память сообщений';
      case '117001':
        return 'Ошибка подключения репитера к внешней точке доступа';
      default:
        return `Код ошибки роутера: ${code}`;
    }
  },

  fromCode(
    code: string,
    rawMessage?: string | null,
    count?: number | null,
    waitTime?: number | null
  ): HuaweiApiError {
    const cleanCode = code.trim();
    const isCsrf = cleanCode === '125001' || cleanCode === '125003';
    const isSessionId = cleanCode === '125002' || cleanCode === '125004';
    const isWrongCreds = cleanCode === '108001' || cleanCode === '108002' || cleanCode === '108006';
    // Only 108007 is an actual lockout; 108006 can carry waitTime throttle hint without full lockout
    const isLocked = cleanCode === '108007';
    const isUnsupported = cleanCode === '100002' || cleanCode === '100006';
    const isAuthRequired = cleanCode === '100003' || cleanCode === '108003';

    let userMessage = this.mapErrorCodeToRussian(cleanCode);
    if (count != null && count >= 0) {
      userMessage += ` (осталось попыток: ${count})`;
    }
    if (waitTime != null && waitTime > 0) {
      userMessage += ` (подождите ${waitTime} сек.)`;
    }

    return {
      code: cleanCode,
      rawMessage: rawMessage ?? null,
      userMessage,
      isWrongCredentials: isWrongCreds,
      isLockedOut: isLocked,
      isCsrfError: isCsrf,
      isSessionIdError: isSessionId,
      isSessionExpired: isSessionId,
      isAuthRequired,
      isUnsupportedApi: isUnsupported,
      remainingAttempts: count ?? null,
      waitTimeSeconds: waitTime ?? null,
    };
  },

  fromXmlOrJsonResponse(
    errorBlock?: { code: string; message?: string | null; count?: number | null; waitTime?: number | null } | null,
    flatFields: Record<string, string> = {}
  ): HuaweiApiError | null {
    if (errorBlock && errorBlock.code) {
      return this.fromCode(
        errorBlock.code,
        errorBlock.message ?? null,
        errorBlock.count ?? null,
        errorBlock.waitTime ?? null
      );
    }
    const errCode = flatFields['errorCode'] || flatFields['errcode'] || flatFields['code'];
    if (errCode && errCode.trim() !== '' && errCode.trim() !== '0') {
      const count = flatFields['count'] ? parseInt(flatFields['count'], 10) : null;
      const waitTimeRaw = flatFields['waitTime'] || flatFields['waittime'];
      const waitTime = waitTimeRaw ? parseInt(waitTimeRaw, 10) : null;
      return this.fromCode(
        errCode,
        flatFields['message'] ?? null,
        Number.isFinite(count) ? count : null,
        Number.isFinite(waitTime) ? waitTime : null
      );
    }
    return null;
  },
};
