import { type HttpHeaderEntry } from '../models/diagnosticModels';

const SECRET_NAME =
  '(?:password|passwd|pwd|token|csrf(?:token)?|session(?:id|_id)?|cookie|set-cookie|authorization|proxy-authorization|api[_-]?key|secret|private[_-]?key|(?:wifi|wlan)[_-]?(?:password|passwd|pwd|psk|wpapsk)|(?:wifi|wlan)?(?:wpa[_-]?)?psk|imei|imsi|iccid|msisdn|phone(?:number)?|sms(?:body|content)|message(?:body|content)|content)';

const JSON_OR_ASSIGN_RE = new RegExp(
  `(["']?${SECRET_NAME}["']?\\s*[:=]\\s*)("(?:\\\\.|[^"])*"|'(?:\\\\.|[^'])*'|[^,;\\s}\\]]+)`,
  'gi'
);
const XML_SECRET_EL_RE = new RegExp(
  `<((?:[\\w.-]+:)?${SECRET_NAME})\\b([^>]*)>([\\s\\S]*?)</\\1\\s*>`,
  'gi'
);
const SECRET_ATTR_RE = new RegExp(
  `(\\b(?:${SECRET_NAME})\\s*=\\s*)("[^"]*"|'[^']*'|[^\\s>]+)`,
  'gi'
);
const SENSITIVE_INPUT_RE = new RegExp(
  `<input\\b(?=[^>]*(?:name|id)\\s*=\\s*(['"]?)${SECRET_NAME}\\1)[^>]*>`,
  'gi'
);
const INPUT_VALUE_RE = /(\bvalue\s*=\s*)("[^"]*"|'[^']*'|[^\s>]+)/gi;
const BEARER_RE = /(\bBearer\s+)[A-Za-z0-9._~+/-]+=*/gi;
const AUTH_HEADER_RE = /(\b(?:authorization|proxy-authorization)\s*:\s*)(?:Basic|Bearer)?\s*[^\r\n]+/gim;
const COOKIE_HEADER_RE = /(\b(?:cookie|set-cookie)\s*:\s*)[^\r\n]+/gim;
const URL_USER_INFO_RE = /(https?:\/\/)[^/@\s]+:[^/@\s]+@/gi;
const QUERY_SECRET_RE = new RegExp(`([?&](?:${SECRET_NAME})[^=&#]*=)[^&#\\s]*`, 'gi');
const SESSION_COOKIE_RE =
  /(\b(?:sessionid|jsessionid|__requestverificationtoken|csrf[_-]?token)\s*=\s*)[^;\s&]+/gi;
const PHONE_RE = /(?<![A-Za-z0-9])\+?\d[\d ()-]{5,}\d(?![A-Za-z0-9])/g;
const LONG_HEX_RE = /\b[0-9a-fA-F]{24,}\b/g;

function quotedRedaction(value: string): string {
  if (value.length >= 2 && value.startsWith('"') && value.endsWith('"')) return '"[REDACTED]"';
  if (value.length >= 2 && value.startsWith("'") && value.endsWith("'")) return "'[REDACTED]'";
  return '[REDACTED]';
}

export const SecretRedactor = {
  redact(text: string | null | undefined): string {
    if (!text) return '';
    let out = text;
    for (let pass = 0; pass < 3; pass++) {
      const prev = out;
      out = out.replace(SENSITIVE_INPUT_RE, (tag) =>
        tag.replace(INPUT_VALUE_RE, (_m, p1, p2) => p1 + quotedRedaction(p2))
      );
      out = out.replace(
        XML_SECRET_EL_RE,
        (_m, tagName, attrs) => `<${tagName}${attrs}>[REDACTED]</${tagName}>`
      );
      out = out.replace(JSON_OR_ASSIGN_RE, (_m, p1, p2) => p1 + quotedRedaction(p2));
      out = out.replace(SECRET_ATTR_RE, (_m, p1, p2) => p1 + quotedRedaction(p2));
      if (out === prev) break;
    }
    out = out.replace(AUTH_HEADER_RE, (_m, p1) => `${p1}[REDACTED]`);
    out = out.replace(COOKIE_HEADER_RE, (_m, p1) => `${p1}[REDACTED]`);
    out = out.replace(BEARER_RE, (_m, p1) => `${p1}[REDACTED]`);
    out = out.replace(URL_USER_INFO_RE, (_m, p1) => `${p1}[REDACTED]@`);
    out = out.replace(QUERY_SECRET_RE, (_m, p1) => `${p1}[REDACTED]`);
    out = out.replace(SESSION_COOKIE_RE, (_m, p1) => `${p1}[REDACTED]`);
    out = out.replace(PHONE_RE, '[PHONE_REDACTED]');
    out = out.replace(LONG_HEX_RE, '[TOKEN_REDACTED]');
    return out;
  },

  redactUrl(url: string): string {
    return this.redact(url);
  },

  redactHeaders(headers: HttpHeaderEntry[]): Record<string, string> {
    const map: Record<string, string> = {};
    for (const h of headers) {
      const redacted = this.redact(`${h.name}: ${h.value}`);
      const idx = redacted.indexOf(': ');
      map[h.name] = idx >= 0 ? redacted.slice(idx + 2) : redacted;
    }
    return map;
  },
};
