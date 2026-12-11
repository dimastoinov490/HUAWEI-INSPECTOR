import {
  AuthSessionState,
  createDefaultAuthProfile,
  createDefaultSessionInfo,
  type SessionInfo,
  type WebUiAuthProfile,
} from '../models/diagnosticModels';
import { type HuaweiRsaPublicKey } from './HuaweiEnpCipher';

export interface SavedCredentials {
  host: string;
  username: string;
  password: string;
}

const VAULT_STORAGE_KEY = 'huawei_inspector_vault_v1';

export class HuaweiSessionManager {
  private csrfTokens: string[] = [];
  private cookies: Map<string, string> = new Map();
  private verifiedRsaKey: HuaweiRsaPublicKey | null = null;
  private activePassword: string | null = null;
  private state: SessionInfo = createDefaultSessionInfo();
  private listeners: Array<(info: SessionInfo) => void> = [];

  constructor() {
    const saved = this.loadVaultCredentials();
    if (saved) {
      this.state = {
        ...this.state,
        username: saved.username,
        rememberCredentialsEnabled: true,
      };
    }
  }

  get sessionInfo(): SessionInfo {
    return this.state;
  }

  subscribe(listener: (info: SessionInfo) => void): () => void {
    this.listeners.push(listener);
    return () => {
      this.listeners = this.listeners.filter((l) => l !== listener);
    };
  }

  private emit() {
    for (const listener of this.listeners) {
      listener(this.state);
    }
  }

  private addLog(line: string) {
    const now = new Date();
    const ts = now.toTimeString().slice(0, 8);
    const next = [...this.state.authTraceLogs, `[${ts}] ${line}`].slice(-60);
    this.state = { ...this.state, authTraceLogs: next };
  }

  pushCsrfToken(token: string | null | undefined) {
    const clean = token?.trim();
    if (!clean) return;
    if (!this.csrfTokens.includes(clean)) {
      this.csrfTokens.push(clean);
    }
    this.state = { ...this.state, hasCsrfToken: this.csrfTokens.length > 0 };
    this.emit();
  }

  pushCsrfTokens(tokens: string[]) {
    for (const t of tokens) {
      const clean = t?.trim();
      if (clean) this.csrfTokens.push(clean);
    }
    this.state = { ...this.state, hasCsrfToken: this.csrfTokens.length > 0 };
    this.emit();
  }

  popOrPeekCsrfToken(): string | null {
    if (this.csrfTokens.length > 1) {
      const popped = this.csrfTokens.shift() || null;
      this.state = { ...this.state, hasCsrfToken: this.csrfTokens.length > 0 };
      this.emit();
      return popped;
    }
    return this.csrfTokens[0] || null;
  }

  peekCsrfToken(): string | null {
    return this.csrfTokens[0] || null;
  }

  hasCsrfToken(): boolean {
    return this.csrfTokens.length > 0;
  }

  clearTokens() {
    this.csrfTokens = [];
    this.state = { ...this.state, hasCsrfToken: false };
    this.emit();
  }

  updateCookiesFromHeaders(headers: Array<{ name: string; value: string }>) {
    let changed = false;
    for (const h of headers) {
      if (h.name.toLowerCase() === 'set-cookie') {
        const pair = h.value.split(';')[0];
        const eqIdx = pair.indexOf('=');
        if (eqIdx > 0) {
          const name = pair.slice(0, eqIdx).trim();
          const val = pair.slice(eqIdx + 1).trim();
          if (name) {
            this.cookies.set(name, val);
            changed = true;
          }
        }
      }
    }
    if (changed) {
      this.state = { ...this.state, hasSessionCookie: this.cookies.size > 0 };
      this.emit();
    }
  }

  getCookieHeader(): string | null {
    if (this.cookies.size === 0) return null;
    return Array.from(this.cookies.entries())
      .map(([k, v]) => `${k}=${v}`)
      .join('; ');
  }

  hasActiveSessionMaterial(): boolean {
    return this.cookies.size > 0 || this.csrfTokens.length > 0;
  }

  setVerifiedRsaPublicKey(key: HuaweiRsaPublicKey | null) {
    this.verifiedRsaKey = key;
    this.state = { ...this.state, rsaKeyVerified: Boolean(key) };
    this.emit();
  }

  getVerifiedRsaPublicKey(): HuaweiRsaPublicKey | null {
    return this.verifiedRsaKey;
  }

  setAuthProfile(profile: WebUiAuthProfile, baseUrl: string) {
    this.state = {
      ...this.state,
      authProfile: profile,
      activeBaseUrl: baseUrl,
    };
    this.emit();
  }

  isCurrentlyLockedOut(): number {
    const until = this.state.lockoutUntilMillis;
    if (!until) return 0;
    const rem = Math.ceil((until - Date.now()) / 1000);
    return rem > 0 ? rem : 0;
  }

  markAuthenticating(baseUrl: string, username: string) {
    this.addLog(`Попытка входа: ${username} @ ${baseUrl}`);
    this.state = {
      ...this.state,
      state: AuthSessionState.AUTHENTICATING,
      activeBaseUrl: baseUrl,
      username,
      lastError: null,
      errorCode: null,
    };
    this.emit();
  }

  markAuthenticated(params: {
    baseUrl: string;
    username: string;
    password: string;
    rememberCredentials: boolean;
    hostForVault: string;
    profile: WebUiAuthProfile;
  }) {
    this.activePassword = params.password;
    if (params.rememberCredentials) {
      this.saveVaultCredentials({
        host: params.hostForVault,
        username: params.username,
        password: params.password,
      });
    }
    this.addLog(`Успешная авторизация (${params.profile.protocolKind})`);
    this.state = {
      ...this.state,
      state: AuthSessionState.AUTHENTICATED,
      activeBaseUrl: params.baseUrl,
      username: params.username,
      authProfile: params.profile,
      lastError: null,
      errorCode: null,
      errorDetail: null,
      remainingAttempts: null,
      waitTimeSeconds: null,
      lockoutUntilMillis: null,
      lastAuthenticatedAtMillis: Date.now(),
      rememberCredentialsEnabled: params.rememberCredentials,
    };
    this.emit();
  }

  markAuthError(params: {
    message: string;
    errorCode?: string | null;
    detail?: string | null;
    remainingAttempts?: number | null;
    waitTimeSeconds?: number | null;
  }) {
    const isRealLockout = params.errorCode === '108007';
    const lockoutUntil =
      isRealLockout && params.waitTimeSeconds && params.waitTimeSeconds > 0
        ? Date.now() + params.waitTimeSeconds * 1000
        : this.state.lockoutUntilMillis;
    this.addLog(`Ошибка входа${params.errorCode ? ` (${params.errorCode})` : ''}: ${params.message}`);
    this.state = {
      ...this.state,
      state: AuthSessionState.ERROR,
      lastError: params.message,
      errorCode: params.errorCode ?? null,
      errorDetail: params.detail ?? params.message,
      remainingAttempts: params.remainingAttempts ?? null,
      waitTimeSeconds: params.waitTimeSeconds ?? null,
      lockoutUntilMillis: lockoutUntil ?? null,
    };
    this.emit();
  }

  markSessionExpired(reason: string) {
    this.addLog(`Сессия истекла: ${reason}`);
    this.state = {
      ...this.state,
      state: AuthSessionState.SESSION_EXPIRED,
      lastError: reason,
    };
    this.emit();
  }

  markSessionVerified() {
    if (this.state.state !== AuthSessionState.AUTHENTICATED) {
      this.state = { ...this.state, state: AuthSessionState.AUTHENTICATED, lastError: null };
      this.emit();
    }
  }

  markLoggedOut(clearSavedVault = false) {
    this.csrfTokens = [];
    this.cookies.clear();
    this.verifiedRsaKey = null;
    this.activePassword = null;
    if (clearSavedVault) {
      this.clearVaultCredentials();
    }
    this.addLog('Выход из сессии');
    this.state = {
      ...createDefaultSessionInfo(),
      username: this.state.username,
      rememberCredentialsEnabled: clearSavedVault ? false : this.state.rememberCredentialsEnabled,
      authProfile: createDefaultAuthProfile(),
      authTraceLogs: this.state.authTraceLogs,
    };
    this.emit();
  }

  getActiveCredentialsForRelogin(): { username: string; password: string } | null {
    if (this.activePassword) {
      return { username: this.state.username, password: this.activePassword };
    }
    const vault = this.loadVaultCredentials();
    if (vault && vault.password) {
      return { username: vault.username, password: vault.password };
    }
    return null;
  }

  saveVaultCredentials(creds: SavedCredentials) {
    try {
      const encoded = btoa(unescape(encodeURIComponent(JSON.stringify(creds))));
      localStorage.setItem(VAULT_STORAGE_KEY, encoded);
    } catch {
      // ignore storage quota errors
    }
  }

  loadVaultCredentials(): SavedCredentials | null {
    try {
      const raw = localStorage.getItem(VAULT_STORAGE_KEY);
      if (!raw) return null;
      const decoded = decodeURIComponent(escape(atob(raw)));
      const parsed = JSON.parse(decoded) as SavedCredentials;
      if (parsed && typeof parsed.username === 'string' && typeof parsed.password === 'string') {
        return parsed;
      }
      return null;
    } catch {
      return null;
    }
  }

  isRememberCredentialsEnabled(): boolean {
    return this.loadVaultCredentials() !== null;
  }

  clearVaultCredentials() {
    try {
      localStorage.removeItem(VAULT_STORAGE_KEY);
    } catch {
      // ignore
    }
    this.state = { ...this.state, rememberCredentialsEnabled: false };
    this.emit();
  }
}
