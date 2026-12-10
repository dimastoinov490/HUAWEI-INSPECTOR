export const NetworkUtils = {
  sanitizeHost(raw: string): string {
    let clean = raw.trim();
    clean = clean.replace(/^https?:\/\//i, '');
    const slashIdx = clean.indexOf('/');
    if (slashIdx >= 0) clean = clean.slice(0, slashIdx);
    return clean.trim() || '192.168.8.1';
  },

  isValidHostInput(raw: string): boolean {
    const clean = this.sanitizeHost(raw);
    if (!clean || clean.length > 255) return false;
    return /^[a-zA-Z0-9.\-:[\]]+$/.test(clean);
  },

  isValidHostOrIp(raw: string): boolean {
    return this.isValidHostInput(raw);
  },

  isPrivateOrLocalHost(raw: string): boolean {
    const host = this.sanitizeHost(raw).toLowerCase().replace(/^\[|\]$/g, '');
    if (!host) return false;
    if (
      host === 'localhost' ||
      host === 'hi.link' ||
      host === 'homerouter.cpe' ||
      host.endsWith('.local') ||
      host.endsWith('.lan')
    ) {
      return true;
    }
    const ipv4 = host.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
    if (ipv4) {
      const nums = ipv4.slice(1).map(Number);
      if (nums.some((n) => n < 0 || n > 255)) return false;
      const [a, b] = nums;
      if (a === 127 || a === 10) return true;
      if (a === 192 && b === 168) return true;
      if (a === 172 && b >= 16 && b <= 31) return true;
      if (a === 100 && b >= 64 && b <= 127) return true;
      if (a === 169 && b === 254 && host !== '169.254.169.254') return true;
      return false;
    }
    return host === '::1' || host.startsWith('fc') || host.startsWith('fd') || host.startsWith('fe80');
  },

  formatBytes(bytes: number | null | undefined): string {
    if (bytes === null || bytes === undefined || !Number.isFinite(bytes)) return '—';
    const b = Math.max(0, bytes);
    if (b < 1024) return `${Math.round(b)} Б`;
    const kb = b / 1024;
    if (kb < 1024) return `${kb.toFixed(1)} КБ`;
    const mb = kb / 1024;
    if (mb < 1024) return `${mb.toFixed(2)} МБ`;
    const gb = mb / 1024;
    return `${gb.toFixed(2)} ГБ`;
  },

  formatSpeed(bytesPerSec: number | null | undefined): string {
    if (bytesPerSec === null || bytesPerSec === undefined || !Number.isFinite(bytesPerSec)) {
      return '—';
    }
    const bps = Math.max(0, bytesPerSec);
    if (bps < 1024) return `${Math.round(bps)} Б/с`;
    const kbps = bps / 1024;
    if (kbps < 1024) return `${kbps.toFixed(1)} КБ/с`;
    const mbps = kbps / 1024;
    return `${mbps.toFixed(2)} МБ/с`;
  },

  formatSpeedMbps(bytesPerSec: number | null | undefined): string {
    if (bytesPerSec === null || bytesPerSec === undefined || !Number.isFinite(bytesPerSec)) {
      return '—';
    }
    const mbits = (Math.max(0, bytesPerSec) * 8) / 1_000_000;
    if (mbits < 1) {
      const kbits = (Math.max(0, bytesPerSec) * 8) / 1_000;
      return `${kbits.toFixed(0)} кбит/с`;
    }
    return `${mbits.toFixed(2)} Мбит/с`;
  },

  formatUptime(seconds: number | null | undefined): string {
    if (seconds === null || seconds === undefined || !Number.isFinite(seconds)) return '—';
    const total = Math.max(0, Math.floor(seconds));
    const d = Math.floor(total / 86400);
    const h = Math.floor((total % 86400) / 3600);
    const m = Math.floor((total % 3600) / 60);
    const s = total % 60;
    if (d > 0) return `${d}д ${h}ч ${m}м`;
    if (h > 0) return `${h}ч ${m}м`;
    if (m > 0) return `${m}м ${s}с`;
    return `${s}с`;
  },

  formatDuration(seconds: number | null | undefined): string {
    return this.formatUptime(seconds);
  },

  formatTimestamp(millis: number | null | undefined): string {
    if (!millis) return '—';
    try {
      const d = new Date(millis);
      const hh = String(d.getHours()).padStart(2, '0');
      const mm = String(d.getMinutes()).padStart(2, '0');
      const ss = String(d.getSeconds()).padStart(2, '0');
      const dd = String(d.getDate()).padStart(2, '0');
      const mo = String(d.getMonth() + 1).padStart(2, '0');
      return `${dd}.${mo} ${hh}:${mm}:${ss}`;
    } catch {
      return '—';
    }
  },
};
