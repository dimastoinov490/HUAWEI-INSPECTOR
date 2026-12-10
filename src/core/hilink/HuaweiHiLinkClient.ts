import {
  AuthFamily,
  AuthProtocolKind,
  type HttpHeaderEntry,
  ProvenanceTag,
  type WebUiAuthProfile,
} from '../models/diagnosticModels';
import { HuaweiErrorMapper, type HuaweiApiError } from './HuaweiErrorMapper';
import { HuaweiPayloadParser, HuaweiJsonCodec, PayloadFormat } from './HuaweiPayloadParser';
import { HuaweiXmlCodec } from './HuaweiXmlCodec';
import { HuaweiScramSha256, HuaweiCryptoUtils } from './HuaweiScramSha256';
import { HuaweiEnpCipher, HuaweiRsaVerifier } from './HuaweiEnpCipher';
import { HuaweiSessionManager } from './HuaweiSessionManager';

export interface HiLinkHttpResponse {
  url: string;
  reachable: boolean;
  statusCode?: number | null;
  body?: string | null;
  headers: HttpHeaderEntry[];
  finalUrl?: string | null;
  redirectLocation?: string | null;
  redirectDiagnosis?: string | null;
  latencyMs: number;
  errorType?: string | null;
  errorMessage?: string | null;
  apiError?: HuaweiApiError | null;
  contentLength?: number | null;
  truncated: boolean;
  bytesRead: number;
  readError?: string | null;
  timedOut: boolean;
  endpointUnsupported: boolean;
}

export function isSuccessfulPayload(resp: HiLinkHttpResponse | undefined | null): boolean {
  if (!resp) return false;
  return (
    resp.reachable &&
    resp.statusCode != null &&
    resp.statusCode >= 200 &&
    resp.statusCode < 300 &&
    !resp.apiError &&
    Boolean(resp.body && resp.body.trim().length > 0)
  );
}

export interface LoginStateInfo {
  reachable: boolean;
  statusCode?: number | null;
  stateCode?: number | null;
  username?: string | null;
  passwordType?: number | null;
  externPasswordType?: number | null;
  firstLogin?: number | null;
  rsaPaddingType?: number | null;
  redirectLocation?: string | null;
  redirectDiagnosis?: string | null;
  apiError?: HuaweiApiError | null;
  rawBody?: string | null;
  networkError?: string | null;
}

export type HiLinkAuthOutcome =
  | {
      ok: true;
      baseUrl: string;
      profile: WebUiAuthProfile;
      stateVerified: boolean;
    }
  | {
      ok: false;
      reason: string;
      errorCode?: string | null;
      isWrongCredentials?: boolean;
      isLockedOut?: boolean;
      remainingAttempts?: number | null;
      waitTimeSeconds?: number | null;
      isUnsupportedProtocol?: boolean;
      isMissingApi?: boolean;
      isNetworkError?: boolean;
      isCsrfError?: boolean;
      isSessionIdError?: boolean;
      isHttp307?: boolean;
      redirectLocation?: string | null;
      isChallengeResponseError?: boolean;
      isXmlParseError?: boolean;
    };

export enum AuthMode {
  SCRAM_MBB = 'SCRAM_MBB',
  LEGACY_MBB_T4 = 'LEGACY_MBB_T4',
  LEGACY_MBB_T3 = 'LEGACY_MBB_T3',
  ALREADY_LOGGED_IN_MBB = 'ALREADY_LOGGED_IN_MBB',
  SCRAM_HOME = 'SCRAM_HOME',
  LEGACY_HOME = 'LEGACY_HOME',
  UNKNOWN = 'UNKNOWN',
}

interface RouterAuthDetectionResult {
  authMode: AuthMode;
  family: AuthFamily;
  loginState: LoginStateInfo | null;
  profile: WebUiAuthProfile;
  provenanceNotes: string[];
}

export class HuaweiHiLinkClient {
  private readonly sessionManager: HuaweiSessionManager;

  constructor(sessionManager: HuaweiSessionManager) {
    this.sessionManager = sessionManager;
  }

  normalizeBaseUrl(raw: string): string {
    return raw.trim().replace(/\/+$/, '');
  }

  resolvePathUrl(baseUrl: string, path: string): string {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const cleanPath = path.startsWith('/') ? path : `/${path}`;
    return `${cleanBase}${cleanPath}`;
  }

  private resolveRedirectOnSameHost(
    baseUrl: string,
    _requestUrl: string,
    location: string | null | undefined
  ): string | null {
    if (!location || !location.trim()) return null;
    const loc = location.trim();
    if (loc.startsWith('http://') || loc.startsWith('https://')) {
      try {
        const baseHost = new URL(baseUrl).host;
        const target = new URL(loc);
        if (target.host === baseHost) return target.toString();
        return null;
      } catch {
        return null;
      }
    }
    return this.resolvePathUrl(baseUrl, loc);
  }

  private async executeProxy(params: {
    url: string;
    method: 'GET' | 'POST';
    headers?: Record<string, string>;
    body?: string;
    timeoutMs?: number;
    maxBytes?: number;
    includeSession?: boolean;
    updateSession?: boolean;
  }): Promise<HiLinkHttpResponse> {
    const includeSession = params.includeSession ?? true;
    const updateSession = params.updateSession ?? true;
    const headers: Record<string, string> = { ...(params.headers || {}) };

    if (includeSession) {
      const cookie = this.sessionManager.getCookieHeader();
      if (cookie) headers['Cookie'] = cookie;
    }

    try {
      const res = await fetch('/api/hilink/proxy', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          url: params.url,
          method: params.method,
          headers,
          body: params.body,
          timeoutMs: params.timeoutMs ?? 10000,
          maxBytes: params.maxBytes ?? 262144,
        }),
      });
      const data = await res.json();
      const respHeaders: HttpHeaderEntry[] = Array.isArray(data.headers) ? data.headers : [];

      if (updateSession && respHeaders.length > 0) {
        this.sessionManager.updateCookiesFromHeaders(respHeaders);
        for (const h of respHeaders) {
          if (h.name.toLowerCase().startsWith('__requestverificationtoken')) {
            this.sessionManager.pushCsrfToken(h.value);
          }
        }
      }

      const bodyStr = typeof data.body === 'string' ? data.body : null;
      const apiError = HuaweiPayloadParser.extractApiError(bodyStr);
      const statusCode = typeof data.statusCode === 'number' ? data.statusCode : null;
      const redirectLocation = typeof data.redirectLocation === 'string' ? data.redirectLocation : null;
      let redirectDiagnosis: string | null = null;
      if (statusCode && statusCode >= 300 && statusCode < 400) {
        redirectDiagnosis = `HTTP ${statusCode} -> ${redirectLocation || '—'}`;
      }

      return {
        url: params.url,
        reachable: Boolean(data.reachable),
        statusCode,
        body: bodyStr,
        headers: respHeaders,
        redirectLocation,
        redirectDiagnosis,
        latencyMs: Number(data.latencyMs || 0),
        errorType: data.errorType ?? null,
        errorMessage: data.errorMessage ?? null,
        apiError,
        contentLength: data.contentLength ?? null,
        truncated: Boolean(data.truncated),
        bytesRead: Number(data.bytesRead || 0),
        readError: data.readError ?? null,
        timedOut: Boolean(data.timedOut),
        endpointUnsupported: false,
      };
    } catch (err) {
      return {
        url: params.url,
        reachable: false,
        headers: [],
        latencyMs: 0,
        errorType: 'FetchError',
        errorMessage: err instanceof Error ? err.message : 'Сбой прокси-запроса',
        truncated: false,
        bytesRead: 0,
        timedOut: false,
        endpointUnsupported: false,
      };
    }
  }

  private async executeGet(
    url: string,
    opts: { includeSession?: boolean; updateSession?: boolean; timeoutMs?: number; maxBytes?: number } = {}
  ): Promise<HiLinkHttpResponse> {
    return this.executeProxy({
      url,
      method: 'GET',
      includeSession: opts.includeSession ?? true,
      updateSession: opts.updateSession ?? true,
      timeoutMs: opts.timeoutMs,
      maxBytes: opts.maxBytes,
    });
  }

  private async executePostXml(
    url: string,
    xmlBody: string,
    csrfToken?: string | null,
    timeoutMs?: number,
    enp = false
  ): Promise<HiLinkHttpResponse> {
    const headers: Record<string, string> = {
      'Content-Type': enp
        ? 'application/x-www-form-urlencoded; charset=UTF-8;enp'
        : 'application/x-www-form-urlencoded; charset=UTF-8',
      'X-Requested-With': 'XMLHttpRequest',
    };
    if (csrfToken) {
      headers['__RequestVerificationToken'] = csrfToken;
    }
    return this.executeProxy({
      url,
      method: 'POST',
      headers,
      body: xmlBody,
      timeoutMs,
    });
  }

  private async executePostJson(url: string, jsonBody: string, timeoutMs?: number): Promise<HiLinkHttpResponse> {
    return this.executeProxy({
      url,
      method: 'POST',
      headers: {
        'Content-Type': 'application/json; charset=UTF-8',
        'X-Requested-With': 'XMLHttpRequest',
      },
      body: jsonBody,
      timeoutMs,
    });
  }

  private extractMetaCsrfToken(html: string): string | null {
    const match = html.match(/<meta\b[^>]*name=["']csrf_token["'][^>]*content=["']([^"']+)["']/i);
    return match?.[1]?.trim() || null;
  }

  private extractScriptSrcs(html: string): string[] {
    const out: string[] = [];
    const regex = /<script\b[^>]*src=["']([^"']+)["']/gi;
    let m: RegExpExecArray | null;
    while ((m = regex.exec(html)) !== null) {
      out.push(m[1]);
    }
    return out;
  }

  private applyTokenPayload(body: string | null | undefined) {
    if (!body) return;
    const fields = HuaweiPayloadParser.parseFlatFields(body);
    const sesInfo = fields['SesInfo'] || fields['sesInfo'];
    if (sesInfo) {
      if (sesInfo.includes('=')) {
        const idx = sesInfo.indexOf('=');
        const name = sesInfo.slice(0, idx).trim();
        const val = sesInfo.slice(idx + 1).trim();
        this.sessionManager.updateCookiesFromHeaders([{ name: 'Set-Cookie', value: `${name}=${val}` }]);
      } else {
        this.sessionManager.updateCookiesFromHeaders([{ name: 'Set-Cookie', value: `SessionID=${sesInfo}` }]);
      }
    }
    const tokInfo = fields['TokInfo'] || fields['tokInfo'];
    if (tokInfo) {
      const tokens = tokInfo
        .split(/\r?\n/)
        .map((t) => t.trim())
        .filter(Boolean);
      this.sessionManager.pushCsrfTokens(tokens);
    }
  }

  async rawGet(baseUrl: string, path: string): Promise<HiLinkHttpResponse> {
    return this.executeGet(this.resolvePathUrl(baseUrl, path), { includeSession: true });
  }

  async getLoginState(baseUrl: string): Promise<LoginStateInfo> {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const resp = await this.executeGet(`${cleanBase}/api/user/state-login`, { includeSession: true });
    if (!resp.reachable) {
      return { reachable: false, networkError: resp.errorMessage };
    }
    if (resp.statusCode && resp.statusCode >= 300 && resp.statusCode < 400) {
      return {
        reachable: true,
        statusCode: resp.statusCode,
        redirectLocation: resp.redirectLocation,
        redirectDiagnosis: resp.redirectDiagnosis,
      };
    }
    if (resp.statusCode === 404) {
      return {
        reachable: true,
        statusCode: 404,
        apiError: HuaweiErrorMapper.fromCode('100002', 'HTTP 404'),
      };
    }
    if (resp.apiError) {
      return {
        reachable: true,
        statusCode: resp.statusCode,
        apiError: resp.apiError,
        rawBody: resp.body,
      };
    }
    const f = HuaweiPayloadParser.parseFlatFields(resp.body);
    const num = (v?: string) => (v && /^-?\d+$/.test(v.trim()) ? Number(v.trim()) : null);
    return {
      reachable: true,
      statusCode: resp.statusCode,
      stateCode: num(f['State'] || f['state']),
      username: f['Username'] || f['userName'] || f['username'] || null,
      passwordType: num(f['password_type']),
      externPasswordType: num(f['extern_password_type']),
      firstLogin: num(f['firstLogin'] || f['FirstLogin']),
      rsaPaddingType: num(f['rsapadingtype'] || f['rsaPaddingType']),
      rawBody: resp.body,
    };
  }

  async detectRouterAuth(baseUrl: string): Promise<RouterAuthDetectionResult> {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const state = await this.getLoginState(cleanBase);
    const notes: string[] = [];

    if (!state.reachable) {
      notes.push(`Роутер недоступен: ${state.networkError || 'нет ответа'}`);
      return {
        authMode: AuthMode.UNKNOWN,
        family: AuthFamily.UNKNOWN,
        loginState: state,
        profile: {
          family: AuthFamily.UNKNOWN,
          protocolKind: AuthProtocolKind.UNKNOWN,
          provenance: ProvenanceTag.NOT_ESTABLISHED,
          cookieBasedSession: false,
          usernameRequired: false,
          inspectedScripts: [],
          notes,
        },
        provenanceNotes: notes,
      };
    }

    if (!state.apiError && state.rawBody != null) {
      notes.push('[CONFIRMED ON ROUTER] GET /api/user/state-login ответил (семья MBB, XML)');
      if (state.stateCode != null) notes.push(`state = ${state.stateCode}`);
      if (state.externPasswordType != null) notes.push(`extern_password_type = ${state.externPasswordType}`);
      if (state.passwordType != null) notes.push(`password_type = ${state.passwordType}`);

      const mode =
        state.stateCode === 0
          ? AuthMode.ALREADY_LOGGED_IN_MBB
          : state.externPasswordType === 1
            ? AuthMode.SCRAM_MBB
            : state.passwordType === 4
              ? AuthMode.LEGACY_MBB_T4
              : AuthMode.LEGACY_MBB_T3;

      const protocolKind =
        mode === AuthMode.SCRAM_MBB
          ? AuthProtocolKind.HILINK_SCRAM_SHA256
          : mode === AuthMode.LEGACY_MBB_T4
            ? AuthProtocolKind.HILINK_SHA256_B64
            : mode === AuthMode.LEGACY_MBB_T3
              ? AuthProtocolKind.HILINK_LEGACY_B64
              : state.externPasswordType === 1
                ? AuthProtocolKind.HILINK_SCRAM_SHA256
                : state.passwordType === 4
                  ? AuthProtocolKind.HILINK_SHA256_B64
                  : AuthProtocolKind.HILINK_LEGACY_B64;

      return {
        authMode: mode,
        family: AuthFamily.MBB,
        loginState: state,
        profile: {
          family: AuthFamily.MBB,
          protocolKind,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          tokenEndpoint: '/api/webserver/SesTokInfo',
          loginStateEndpoint: '/api/user/state-login',
          loginEndpoint:
            protocolKind === AuthProtocolKind.HILINK_SCRAM_SHA256
              ? '/api/user/challenge_login + /api/user/authentication_login'
              : '/api/user/login',
          logoutEndpoint: '/api/user/logout',
          detectedPasswordType: state.passwordType,
          externPasswordType: state.externPasswordType,
          firstLogin: state.firstLogin,
          rsaPaddingType: state.rsaPaddingType,
          detectedUserName: state.username,
          csrfTokenSource: '/api/webserver/SesTokInfo',
          cookieBasedSession: true,
          usernameRequired: false,
          inspectedScripts: [],
          notes,
        },
        provenanceNotes: notes,
      };
    }

    // Fallback check for HOME JSON routers
    const modResp = await this.rawGet(cleanBase, '/api/global/module-switch');
    const devResp = await this.rawGet(cleanBase, '/api/system/deviceinfo');
    const isHomeJson =
      (isSuccessfulPayload(modResp) && HuaweiPayloadParser.detectFormat(modResp.body) === PayloadFormat.JSON) ||
      (isSuccessfulPayload(devResp) && HuaweiPayloadParser.detectFormat(devResp.body) === PayloadFormat.JSON);

    if (isHomeJson) {
      const merged = {
        ...HuaweiJsonCodec.parseFlatFields(devResp.body),
        ...HuaweiJsonCodec.parseFlatFields(modResp.body),
      };
      const scramFlag = Object.entries(merged).find(([k]) =>
        /supportscarmloginswitch|supportscramloginswitch|scram_login_switch/i.test(k)
      )?.[1];
      const scramSupported = scramFlag === '1' || scramFlag?.toLowerCase() === 'true';
      notes.push('Обнаружена семья HOME (JSON)');
      return {
        authMode: scramSupported ? AuthMode.SCRAM_HOME : AuthMode.LEGACY_HOME,
        family: AuthFamily.HOME,
        loginState: state,
        profile: {
          family: AuthFamily.HOME,
          protocolKind: scramSupported ? AuthProtocolKind.HOME_SCRAM_JSON : AuthProtocolKind.HOME_LEGACY_JSON,
          provenance: ProvenanceTag.HYPOTHESIS,
          loginEndpoint: scramSupported ? '/api/system/user_login_nonce + /api/system/user_login_proof' : '/api/system/user_login',
          logoutEndpoint: '/api/system/user_logout',
          cookieBasedSession: true,
          usernameRequired: false,
          inspectedScripts: [],
          notes,
        },
        provenanceNotes: notes,
      };
    }

    return {
      authMode: AuthMode.UNKNOWN,
      family: AuthFamily.UNKNOWN,
      loginState: state,
      profile: {
        family: AuthFamily.UNKNOWN,
        protocolKind: AuthProtocolKind.UNKNOWN,
        provenance: ProvenanceTag.NOT_ESTABLISHED,
        cookieBasedSession: false,
        usernameRequired: false,
        inspectedScripts: [],
        notes: state.redirectDiagnosis ? [state.redirectDiagnosis] : ['Протокол авторизации не подтверждён'],
      },
      provenanceNotes: notes,
    };
  }

  async inspectWebUiAuthProfile(baseUrl: string): Promise<WebUiAuthProfile> {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const notes: string[] = [];
    const inspectedScripts: string[] = [];

    let htmlRes = await this.executeGet(`${cleanBase}/html/home.html`, { includeSession: true });
    if (htmlRes.statusCode && htmlRes.statusCode >= 300 && htmlRes.statusCode < 400 && htmlRes.redirectLocation) {
      notes.push(`GET /html/home.html -> HTTP ${htmlRes.statusCode} Location: ${htmlRes.redirectLocation}`);
      const target = this.resolveRedirectOnSameHost(cleanBase, htmlRes.url, htmlRes.redirectLocation);
      if (target) {
        htmlRes = await this.executeGet(target, { includeSession: true });
      }
    }
    if (!htmlRes.reachable || !htmlRes.body) {
      const idxRes = await this.executeGet(`${cleanBase}/html/index.html`, { includeSession: true });
      htmlRes = idxRes.reachable && idxRes.body ? idxRes : await this.executeGet(`${cleanBase}/`, { includeSession: true });
    }

    const htmlBody = htmlRes.body || '';
    const metaCsrf = this.extractMetaCsrfToken(htmlBody);
    if (metaCsrf) {
      this.sessionManager.pushCsrfToken(metaCsrf);
      notes.push('В HTML обнаружен <meta name="csrf_token">');
    }

    const scripts = Array.from(
      new Set([
        ...this.extractScriptSrcs(htmlBody).filter((s) =>
          /login|main|public|redirect|index|guide|emui|scram/i.test(s)
        ),
        '/js/login.js',
        '/js/main.js',
        '/js/public.js',
        '/js/redirect.js',
      ])
    ).slice(0, 5);

    for (const s of scripts) {
      const jsRes = await this.executeGet(this.resolvePathUrl(cleanBase, s), {
        includeSession: false,
        updateSession: false,
        maxBytes: 131072,
      });
      if (jsRes.reachable && jsRes.statusCode && jsRes.statusCode >= 200 && jsRes.statusCode < 300 && jsRes.body) {
        inspectedScripts.push(s);
      }
    }

    let sesTokRes = await this.executeGet(`${cleanBase}/api/webserver/SesTokInfo`, { includeSession: true });
    if (sesTokRes.statusCode && sesTokRes.statusCode >= 300 && sesTokRes.statusCode < 400 && sesTokRes.redirectLocation) {
      const redir = this.resolveRedirectOnSameHost(cleanBase, sesTokRes.url, sesTokRes.redirectLocation);
      if (redir) {
        await this.executeGet(redir, { includeSession: true });
        sesTokRes = await this.executeGet(`${cleanBase}/api/webserver/SesTokInfo`, { includeSession: true });
      }
    }
    if (isSuccessfulPayload(sesTokRes)) {
      this.applyTokenPayload(sesTokRes.body);
    }

    const lowerSesTok = await this.executeGet(`${cleanBase}/api/webserver/sestokinfo`, {
      includeSession: false,
      updateSession: false,
    });
    const lowerResult = !lowerSesTok.reachable
      ? `Недоступен (${lowerSesTok.errorType || 'network'})`
      : lowerSesTok.statusCode === 404 || lowerSesTok.apiError?.isUnsupportedApi
        ? `HTTP ${lowerSesTok.statusCode} (регистр SesTokInfo обязателен)`
        : isSuccessfulPayload(lowerSesTok)
          ? `HTTP ${lowerSesTok.statusCode} (допускает оба регистра)`
          : `HTTP ${lowerSesTok.statusCode ?? '—'}`;

    const detection = await this.detectRouterAuth(cleanBase);
    const finalProfile: WebUiAuthProfile = {
      ...detection.profile,
      inspectedScripts,
      notes: Array.from(new Set([...detection.provenanceNotes, ...notes, `Проверка регистра SesTokInfo: ${lowerResult}`])),
      cookieBasedSession:
        this.sessionManager.hasActiveSessionMaterial() ||
        sesTokRes.headers.some((h) => h.name.toLowerCase() === 'set-cookie') ||
        htmlRes.headers.some((h) => h.name.toLowerCase() === 'set-cookie'),
      sesTokInfoStatusCode: sesTokRes.statusCode,
      sesTokInfoRedirectLocation: sesTokRes.redirectLocation,
      lowercaseSesTokInfoResult: lowerResult,
    };
    this.sessionManager.setAuthProfile(finalProfile, cleanBase);
    return finalProfile;
  }

  private async refreshTokensInternal(baseUrl: string): Promise<boolean> {
    let sesTok = await this.executeGet(`${baseUrl}/api/webserver/SesTokInfo`, { includeSession: true });
    if (sesTok.statusCode && sesTok.statusCode >= 300 && sesTok.statusCode < 400) {
      const target = this.resolveRedirectOnSameHost(baseUrl, sesTok.url, sesTok.redirectLocation) || `${baseUrl}/html/index.html`;
      await this.executeGet(target, { includeSession: true });
      sesTok = await this.executeGet(`${baseUrl}/api/webserver/SesTokInfo`, { includeSession: true });
    }
    if (isSuccessfulPayload(sesTok)) {
      this.applyTokenPayload(sesTok.body);
      if (this.sessionManager.peekCsrfToken()) return true;
    }
    const tok = await this.executeGet(`${baseUrl}/api/webserver/token`, { includeSession: true });
    if (isSuccessfulPayload(tok)) {
      this.applyTokenPayload(tok.body);
      if (this.sessionManager.peekCsrfToken()) return true;
    }
    const idxHtml = await this.executeGet(`${baseUrl}/html/index.html`, { includeSession: true });
    const meta = idxHtml.body ? this.extractMetaCsrfToken(idxHtml.body) : null;
    if (meta) {
      this.sessionManager.pushCsrfToken(meta);
      return true;
    }
    return Boolean(this.sessionManager.peekCsrfToken());
  }

  private async ensureMbbTokenBeforePost(baseUrl: string) {
    if (!this.sessionManager.hasCsrfToken() || !this.sessionManager.hasActiveSessionMaterial()) {
      await this.refreshTokensInternal(baseUrl);
    }
  }

  async login(
    baseUrl: string,
    username: string,
    password: string,
    existingProfile?: WebUiAuthProfile | null
  ): Promise<HiLinkAuthOutcome> {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const lockoutSec = this.sessionManager.isCurrentlyLockedOut();
    if (lockoutSec > 0) {
      return {
        ok: false,
        reason: `Вход временно заблокирован роутером. Подождите ${lockoutSec} сек.`,
        errorCode: '108007',
        isLockedOut: true,
        waitTimeSeconds: lockoutSec,
      };
    }

    const detection = await this.detectRouterAuth(cleanBase);
    const state = detection.loginState;
    if (state && !state.reachable) {
      return {
        ok: false,
        reason: state.networkError || `Роутер недоступен по адресу ${cleanBase}`,
        isNetworkError: true,
      };
    }

    const profile: WebUiAuthProfile =
      existingProfile && existingProfile.inspectedScripts.length > 0
        ? { ...detection.profile, inspectedScripts: existingProfile.inspectedScripts }
        : detection.profile;
    this.sessionManager.setAuthProfile(profile, cleanBase);

    const effectiveUser = state?.username?.trim() || username.trim() || 'admin';

    switch (detection.authMode) {
      case AuthMode.ALREADY_LOGGED_IN_MBB:
        return {
          ok: true,
          baseUrl: cleanBase,
          profile: {
            ...profile,
            protocolKind:
              profile.protocolKind === AuthProtocolKind.UNKNOWN
                ? AuthProtocolKind.NO_AUTH_REQUIRED
                : profile.protocolKind,
          },
          stateVerified: true,
        };
      case AuthMode.SCRAM_MBB:
        await this.ensureMbbTokenBeforePost(cleanBase);
        return this.performMbbScramLogin(cleanBase, effectiveUser, password, profile);
      case AuthMode.LEGACY_MBB_T4:
        await this.ensureMbbTokenBeforePost(cleanBase);
        return this.performMbbLegacyLogin(cleanBase, effectiveUser, password, 4, profile);
      case AuthMode.LEGACY_MBB_T3:
        await this.ensureMbbTokenBeforePost(cleanBase);
        return this.performMbbLegacyLogin(cleanBase, effectiveUser, password, 3, profile);
      case AuthMode.SCRAM_HOME:
        return this.performHomeScramLogin(cleanBase, effectiveUser, password, profile);
      case AuthMode.LEGACY_HOME:
        return {
          ok: false,
          reason: 'Режим HOME legacy (/api/system/user_login) отключён во избежание блокировки.',
          isUnsupportedProtocol: true,
        };
      default:
        return {
          ok: false,
          reason: 'Неизвестный режим авторизации роутера (семья MBB/HOME не подтверждена)',
          errorCode: state?.apiError?.code,
          isUnsupportedProtocol: true,
        };
    }
  }

  private apiErrToAuthFailure(err: HuaweiApiError): HiLinkAuthOutcome {
    return {
      ok: false,
      reason: err.userMessage,
      errorCode: err.code,
      isWrongCredentials: err.isWrongCredentials,
      isLockedOut: err.isLockedOut,
      remainingAttempts: err.remainingAttempts,
      waitTimeSeconds: err.waitTimeSeconds,
      isUnsupportedProtocol: err.isUnsupportedApi,
      isCsrfError: err.isCsrfError,
      isSessionIdError: err.isSessionIdError,
    };
  }

  private async performMbbScramLogin(
    baseUrl: string,
    username: string,
    password: string,
    profile: WebUiAuthProfile
  ): Promise<HiLinkAuthOutcome> {
    let csrf1 = this.sessionManager.popOrPeekCsrfToken();
    const firstNonce = HuaweiScramSha256.generateFirstNonce();
    const challengeXml = HuaweiXmlCodec.buildRequestXml({
      username,
      firstnonce: firstNonce,
      mode: '1',
    });

    let challengeResp = await this.executePostXml(`${baseUrl}/api/user/challenge_login`, challengeXml, csrf1);
    if (challengeResp.apiError?.isCsrfError) {
      if (await this.refreshTokensInternal(baseUrl)) {
        csrf1 = this.sessionManager.popOrPeekCsrfToken();
        challengeResp = await this.executePostXml(`${baseUrl}/api/user/challenge_login`, challengeXml, csrf1);
      }
    }
    if (!challengeResp.reachable) {
      return {
        ok: false,
        reason: challengeResp.errorMessage || 'Ошибка соединения при challenge_login',
        isNetworkError: true,
      };
    }
    if (challengeResp.statusCode && challengeResp.statusCode >= 300 && challengeResp.statusCode < 400) {
      return {
        ok: false,
        reason: challengeResp.redirectDiagnosis || `HTTP ${challengeResp.statusCode}`,
        errorCode: String(challengeResp.statusCode),
        isHttp307: true,
        redirectLocation: challengeResp.redirectLocation,
      };
    }
    if (challengeResp.statusCode === 404) {
      return {
        ok: false,
        reason: 'Эндпоинт /api/user/challenge_login не поддерживается (HTTP 404)',
        errorCode: '404',
        isMissingApi: true,
        isUnsupportedProtocol: true,
      };
    }

    const parsedChallenge = HuaweiXmlCodec.parseFlatFieldsStrict(challengeResp.body);
    if (!parsedChallenge.ok) {
      return {
        ok: false,
        reason: `Некорректный XML в challenge_login: ${parsedChallenge.reason}`,
        isXmlParseError: true,
        isChallengeResponseError: true,
      };
    }
    const challengeFields = parsedChallenge.value;
    const challengeErr =
      challengeResp.apiError || HuaweiErrorMapper.fromXmlOrJsonResponse(null, challengeFields);
    if (challengeErr) {
      return this.apiErrToAuthFailure(challengeErr);
    }

    const serverNonce = challengeFields['servernonce'];
    const saltHex = challengeFields['salt'];
    const iterations = challengeFields['iterations'] ? parseInt(challengeFields['iterations'], 10) : undefined;
    const validation = HuaweiScramSha256.validateChallengeParameters(saltHex, iterations, firstNonce, serverNonce);
    if (!validation.valid) {
      return {
        ok: false,
        reason: validation.reason,
        isChallengeResponseError: true,
      };
    }

    const proof = await HuaweiScramSha256.computeProof(
      password,
      saltHex!,
      iterations!,
      firstNonce,
      serverNonce!
    );

    const csrf2 = this.sessionManager.popOrPeekCsrfToken() || csrf1;
    const authXml = HuaweiXmlCodec.buildRequestXml({
      clientproof: proof.clientProofHex,
      finalnonce: serverNonce!,
    });
    const authResp = await this.executePostXml(`${baseUrl}/api/user/authentication_login`, authXml, csrf2);
    if (!authResp.reachable) {
      return {
        ok: false,
        reason: authResp.errorMessage || 'Ошибка соединения при authentication_login',
        isNetworkError: true,
      };
    }
    if (authResp.statusCode && authResp.statusCode >= 300 && authResp.statusCode < 400) {
      return {
        ok: false,
        reason: authResp.redirectDiagnosis || `HTTP ${authResp.statusCode}`,
        errorCode: String(authResp.statusCode),
        isHttp307: true,
        redirectLocation: authResp.redirectLocation,
      };
    }

    const parsedAuth = HuaweiXmlCodec.parseFlatFieldsStrict(authResp.body);
    if (!parsedAuth.ok) {
      return {
        ok: false,
        reason: `Некорректный XML в authentication_login: ${parsedAuth.reason}`,
        isXmlParseError: true,
        isChallengeResponseError: true,
      };
    }
    const authFields = parsedAuth.value;
    const authErr = authResp.apiError || HuaweiErrorMapper.fromXmlOrJsonResponse(null, authFields);
    if (authErr) {
      return this.apiErrToAuthFailure(authErr);
    }

    const errCodeInt = authFields['errorCode'] ? parseInt(authFields['errorCode'], 10) : null;
    const verification = HuaweiRsaVerifier.verifyServerAuthResponse({
      errorCode: Number.isFinite(errCodeInt as number) ? errCodeInt : null,
      serverSignature: authFields['serversignature'],
      expectedServerSignature: proof.expectedServerSignatureHex,
      rsaNHex: authFields['rsan'],
      rsaEHex: authFields['rsae'],
      firstNonce,
      serverNonce: serverNonce!,
    });

    if (!verification.verified) {
      const mapped = verification.errorCode ? HuaweiErrorMapper.fromCode(verification.errorCode) : null;
      return {
        ok: false,
        reason: verification.reason,
        errorCode: verification.errorCode,
        isWrongCredentials: mapped?.isWrongCredentials,
        isLockedOut: mapped?.isLockedOut,
        isCsrfError: mapped?.isCsrfError,
        isSessionIdError: mapped?.isSessionIdError,
        isChallengeResponseError: !mapped,
        remainingAttempts: authFields['count'] ? parseInt(authFields['count'], 10) : null,
        waitTimeSeconds: authFields['waitTime'] ? parseInt(authFields['waitTime'], 10) : null,
      };
    }

    this.sessionManager.setVerifiedRsaPublicKey(verification.rsaPublicKey);
    return {
      ok: true,
      baseUrl,
      profile: {
        ...profile,
        provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
      },
      stateVerified: true,
    };
  }

  private async performMbbLegacyLogin(
    baseUrl: string,
    username: string,
    password: string,
    passwordType: number,
    profile: WebUiAuthProfile
  ): Promise<HiLinkAuthOutcome> {
    const csrfToken = this.sessionManager.popOrPeekCsrfToken() || '';
    const normType = passwordType === 4 ? 4 : 3;
    const encodedPassword =
      normType === 4
        ? await HuaweiCryptoUtils.encodePasswordType4(username, password, csrfToken)
        : HuaweiCryptoUtils.encodePasswordType3(password);
    const requestXml = HuaweiXmlCodec.buildRequestXml({
      Username: username,
      password_type: String(normType),
      Password: encodedPassword,
    });
    const resp = await this.executePostXml(`${baseUrl}/api/user/login`, requestXml, csrfToken || null);
    if (!resp.reachable) {
      return { ok: false, reason: resp.errorMessage || 'Ошибка соединения', isNetworkError: true };
    }
    if (resp.apiError) return this.apiErrToAuthFailure(resp.apiError);
    if (!resp.statusCode || resp.statusCode < 200 || resp.statusCode >= 300) {
      return { ok: false, reason: `Роутер отклонил вход (HTTP ${resp.statusCode})` };
    }
    return {
      ok: true,
      baseUrl,
      profile: { ...profile, provenance: ProvenanceTag.CONFIRMED_ON_ROUTER },
      stateVerified: true,
    };
  }

  private async performHomeScramLogin(
    baseUrl: string,
    username: string,
    password: string,
    profile: WebUiAuthProfile
  ): Promise<HiLinkAuthOutcome> {
    const firstNonce = HuaweiScramSha256.generateFirstNonce();
    const nonceResp = await this.executePostJson(
      `${baseUrl}/api/system/user_login_nonce`,
      JSON.stringify({ username, firstnonce: firstNonce })
    );
    if (!nonceResp.reachable) {
      return { ok: false, reason: nonceResp.errorMessage || 'Ошибка соединения', isNetworkError: true };
    }
    if (nonceResp.apiError) return this.apiErrToAuthFailure(nonceResp.apiError);
    const nonceFields = HuaweiJsonCodec.parseFlatFields(nonceResp.body);
    const serverNonce = nonceFields['servernonce'];
    const saltHex = nonceFields['salt'];
    const iterations = nonceFields['iterations'] ? parseInt(nonceFields['iterations'], 10) : undefined;
    const validation = HuaweiScramSha256.validateChallengeParameters(saltHex, iterations, firstNonce, serverNonce);
    if (!validation.valid) {
      return { ok: false, reason: validation.reason, isUnsupportedProtocol: true };
    }
    const proof = await HuaweiScramSha256.computeProof(
      password,
      saltHex!,
      iterations!,
      firstNonce,
      serverNonce!
    );
    const proofResp = await this.executePostJson(
      `${baseUrl}/api/system/user_login_proof`,
      JSON.stringify({ clientproof: proof.clientProofHex, finalnonce: serverNonce })
    );
    if (!proofResp.reachable) {
      return { ok: false, reason: proofResp.errorMessage || 'Ошибка соединения', isNetworkError: true };
    }
    if (proofResp.apiError) return this.apiErrToAuthFailure(proofResp.apiError);
    const proofFields = HuaweiJsonCodec.parseFlatFields(proofResp.body);
    const verification = HuaweiRsaVerifier.verifyServerAuthResponse({
      serverSignature: proofFields['serversignature'],
      expectedServerSignature: proof.expectedServerSignatureHex,
      rsaNHex: proofFields['rsan'],
      rsaEHex: proofFields['rsae'],
      firstNonce,
      serverNonce: serverNonce!,
    });
    if (!verification.verified) {
      return { ok: false, reason: verification.reason };
    }
    this.sessionManager.setVerifiedRsaPublicKey(verification.rsaPublicKey);
    return {
      ok: true,
      baseUrl,
      profile: { ...profile, provenance: ProvenanceTag.CONFIRMED_ON_ROUTER },
      stateVerified: true,
    };
  }

  async logout(baseUrl: string): Promise<boolean> {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const family = this.sessionManager.sessionInfo.authProfile.family;
    let ok = false;
    if (family === AuthFamily.HOME) {
      const resp = await this.executePostJson(`${cleanBase}/api/system/user_logout`, JSON.stringify({ logout: 1 }));
      ok = resp.reachable && !resp.apiError;
    } else {
      await this.refreshTokensInternal(cleanBase);
      const token = this.sessionManager.popOrPeekCsrfToken();
      const xml = HuaweiXmlCodec.buildRequestXml({ Logout: '1' });
      const resp = await this.executePostXml(`${cleanBase}/api/user/logout`, xml, token);
      ok = resp.reachable && !resp.apiError;
    }
    this.sessionManager.markLoggedOut(false);
    return ok;
  }

  encryptWithVerifiedRsa(plainText: string): string | null {
    const key = this.sessionManager.getVerifiedRsaPublicKey();
    if (!key) return null;
    return HuaweiEnpCipher.encryptBlocksHex(key, plainText);
  }

  async authorizedGet(
    baseUrl: string,
    path: string,
    opts: { reloginProvider?: (() => Promise<boolean>) | null; timeoutMs?: number; maxBytes?: number } = {}
  ): Promise<HiLinkHttpResponse> {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const url = this.resolvePathUrl(cleanBase, path);
    const firstResp = await this.executeGet(url, {
      includeSession: true,
      timeoutMs: opts.timeoutMs,
      maxBytes: opts.maxBytes,
    });

    if (firstResp.apiError?.code === '100003') {
      const state = await this.getLoginState(cleanBase);
      if (state.reachable && state.stateCode === 0) {
        return { ...firstResp, endpointUnsupported: true };
      }
      if (opts.reloginProvider && (await opts.reloginProvider())) {
        const retry = await this.executeGet(url, {
          includeSession: true,
          timeoutMs: opts.timeoutMs,
          maxBytes: opts.maxBytes,
        });
        return retry.apiError?.code === '100003' ? { ...retry, endpointUnsupported: true } : retry;
      }
      return firstResp;
    }

    const needsRelogin =
      firstResp.statusCode === 401 ||
      firstResp.statusCode === 403 ||
      firstResp.apiError?.isSessionExpired ||
      firstResp.apiError?.isAuthRequired;

    if (needsRelogin && opts.reloginProvider) {
      if (firstResp.apiError?.isSessionExpired) {
        this.sessionManager.clearTokens();
      }
      if (await opts.reloginProvider()) {
        return this.executeGet(url, {
          includeSession: true,
          timeoutMs: opts.timeoutMs,
          maxBytes: opts.maxBytes,
        });
      }
    }
    return firstResp;
  }

  async authorizedPostXml(
    baseUrl: string,
    path: string,
    xmlBody: string,
    opts: { reloginProvider?: (() => Promise<boolean>) | null; timeoutMs?: number; enp?: boolean } = {}
  ): Promise<HiLinkHttpResponse> {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const url = this.resolvePathUrl(cleanBase, path);

    await this.ensureMbbTokenBeforePost(cleanBase);
    let resp = await this.executePostXml(
      url,
      xmlBody,
      this.sessionManager.popOrPeekCsrfToken(),
      opts.timeoutMs,
      Boolean(opts.enp)
    );

    if (resp.apiError?.isCsrfError) {
      if (await this.refreshTokensInternal(cleanBase)) {
        resp = await this.executePostXml(
          url,
          xmlBody,
          this.sessionManager.popOrPeekCsrfToken(),
          opts.timeoutMs,
          Boolean(opts.enp)
        );
      }
    }

    const needsRelogin =
      resp.statusCode === 401 ||
      resp.statusCode === 403 ||
      resp.apiError?.isSessionExpired ||
      resp.apiError?.isAuthRequired;

    if (needsRelogin && opts.reloginProvider) {
      if (resp.apiError?.isSessionExpired) {
        this.sessionManager.clearTokens();
      }
      if (await opts.reloginProvider()) {
        await this.ensureMbbTokenBeforePost(cleanBase);
        return this.executePostXml(
          url,
          xmlBody,
          this.sessionManager.popOrPeekCsrfToken(),
          opts.timeoutMs,
          Boolean(opts.enp)
        );
      }
    }
    return resp;
  }

  async authorizedPostEncryptedXml(
    baseUrl: string,
    path: string,
    xmlBody: string,
    reloginProvider?: (() => Promise<boolean>) | null
  ): Promise<HiLinkHttpResponse> {
    const cleanBase = this.normalizeBaseUrl(baseUrl);
    const pubResp = await this.executeGet(`${cleanBase}/api/webserver/publickey`, { includeSession: true });
    let encryptedBody: string | null = null;
    if (isSuccessfulPayload(pubResp)) {
      const f = HuaweiPayloadParser.parseFlatFields(pubResp.body);
      const n = f['encpubkeyn']?.trim();
      const e = f['encpubkeye']?.trim();
      if (n && e) {
        const key = HuaweiEnpCipher.buildRsaPublicKey(n, e);
        if (key) {
          encryptedBody = HuaweiEnpCipher.encryptBlocksHex(key, xmlBody);
        }
      }
    }
    if (!encryptedBody) {
      return this.authorizedPostXml(cleanBase, path, xmlBody, { reloginProvider, enp: false });
    }
    return this.authorizedPostXml(cleanBase, path, encryptedBody, { reloginProvider, enp: true });
  }
}
