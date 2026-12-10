/**
 * Wi-Fi security values confirmed for the Huawei E5576-322 WebUI
 * (`/api/wlan/multi-basic-settings`, `/api/wlan/multi-security-settings-ex`).
 * `WPA-PSK`, `WPA3`, and `OPEN` are intentionally omitted unless returned verbatim by the router.
 */
const AUTH_ALIASES: Record<string, string> = {
  WEP: 'WEP',
  'WPA2-PSK': 'WPA2-PSK',
  WPA2PSK: 'WPA2-PSK',
  'WPA/WPA2-PSK': 'WPA/WPA2-PSK',
  'WPA/WPA2PSK': 'WPA/WPA2-PSK',
  'WPA-WPA2-PSK': 'WPA/WPA2-PSK',
};

const ENCRYPTION_ALIASES: Record<string, string> = {
  AES: 'AES',
  TKIP: 'TKIP',
  MIX: 'MIX',
  MIXED: 'MIX',
  'TKIP/AES': 'MIX',
  'TKIP+AES': 'MIX',
  TKIPANDAES: 'MIX',
};

const WEP_HEX_PATTERN = /^([0-9A-Fa-f]{10}|[0-9A-Fa-f]{26})$/;

export const WifiSecurity = {
  WEP: 'WEP',
  WPA2_PSK: 'WPA2-PSK',
  WPA_WPA2_PSK: 'WPA/WPA2-PSK',

  AES: 'AES',
  TKIP: 'TKIP',
  MIX: 'MIX',

  authModes: ['WEP', 'WPA2-PSK', 'WPA/WPA2-PSK'] as const,
  encryptionModes: ['AES', 'TKIP', 'MIX'] as const,
  wifiModes: ['802.11b/g/n', '802.11b/g', '802.11n'] as const,
  confirmedChannels: Array.from({ length: 13 }, (_, i) => String(i + 1)),

  canonicalAuth(raw: string | null | undefined): string | null {
    if (!raw) return null;
    return AUTH_ALIASES[raw.trim().toUpperCase()] ?? null;
  },

  canonicalEncryption(raw: string | null | undefined): string | null {
    if (!raw) return null;
    return ENCRYPTION_ALIASES[raw.trim().toUpperCase()] ?? null;
  },

  isKnownAuth(raw: string | null | undefined): boolean {
    return this.canonicalAuth(raw) !== null;
  },

  isKnownEncryption(raw: string | null | undefined): boolean {
    return this.canonicalEncryption(raw) !== null;
  },

  normalizeAuthForWrite(raw: string | null | undefined): string | null {
    const canon = this.canonicalAuth(raw);
    if (canon) return canon;
    const trimmed = raw?.trim();
    return trimmed ? trimmed : null;
  },

  normalizeEncryptionForWrite(raw: string | null | undefined): string | null {
    const canon = this.canonicalEncryption(raw);
    if (canon) return canon;
    const trimmed = raw?.trim();
    return trimmed ? trimmed : null;
  },

  supportsCipher(authMode: string | null | undefined): boolean {
    if (!authMode || !authMode.trim()) return true;
    return this.canonicalAuth(authMode) !== 'WEP';
  },

  passwordError(authMode: string | null | undefined, password: string | null | undefined): string | null {
    if (!password) return null;
    if (this.canonicalAuth(authMode) === 'WEP') {
      if (password.length === 5 || password.length === 13 || WEP_HEX_PATTERN.test(password)) {
        return null;
      }
      return 'Ключ WEP: 5 или 13 символов либо 10 или 26 hex-символов';
    }
    if (password.length < 8) return 'Минимум 8 символов';
    if (password.length > 63) return 'Максимум 63 символа';
    return null;
  },

  channelChoices(current: string | null | undefined): Array<{ value: string; label: string }> {
    const base: Array<{ value: string; label: string }> = [
      { value: '0', label: 'Авто' },
      ...this.confirmedChannels.map((ch) => ({ value: ch, label: ch })),
    ];
    const trimmed = current?.trim();
    if (trimmed && !base.some((c) => c.value === trimmed)) {
      base.push({ value: trimmed, label: `${trimmed} (текущий)` });
    }
    return base;
  },

  wifiModeChoices(current: string | null | undefined): string[] {
    const list: string[] = [...this.wifiModes];
    const trimmed = current?.trim();
    if (trimmed && !list.includes(trimmed)) {
      list.push(trimmed);
    }
    return list;
  },

  authChoices(current: string | null | undefined): string[] {
    const list: string[] = [...this.authModes];
    const trimmed = current?.trim();
    if (trimmed && !this.isKnownAuth(trimmed)) {
      list.push(trimmed);
    }
    return list;
  },

  encryptionChoices(current: string | null | undefined): string[] {
    const list: string[] = [...this.encryptionModes];
    const trimmed = current?.trim();
    if (trimmed && !this.isKnownEncryption(trimmed)) {
      list.push(trimmed);
    }
    return list;
  },
};
