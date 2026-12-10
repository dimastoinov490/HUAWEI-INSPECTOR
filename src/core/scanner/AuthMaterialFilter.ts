const AUTH_KEY =
  '(?:(?:admin(?:istrator)?[_-]?)?(?:password|passwd|pwd)|session(?:[-_]?id)?|jsessionid|cookie|set-cookie|(?:x[-_])?csrf(?:[-_]?token)?|(?:x[-_])?xsrf(?:[-_]?token)?|x-[\\w-]*(?:csrf|xsrf|session|token)[\\w-]*|authorization|proxy-authorization|access[_-]?token|auth[_-]?token|bearer|__requestverificationtoken)';

const HEADER_KEY =
  '(?:authorization|proxy-authorization|cookie|set-cookie|(?:x[-_])?csrf(?:[-_]?token)?|(?:x[-_])?xsrf(?:[-_]?token)?|session(?:[-_]?id)?|x-[\\w-]*(?:csrf|xsrf|session|token)[\\w-]*|(?:admin(?:istrator)?[_-]?)?(?:password|passwd|pwd)|access[_-]?token|auth[_-]?token|__requestverificationtoken)';

const KEY_VALUE_RE = new RegExp(
  `(["']?${AUTH_KEY}["']?\\s*[:=]\\s*)("(?:\\\\.|[^"])*"|'(?:\\\\.|[^'])*'|[^&;,\\s}\\]"'<]+)`,
  'gi'
);
const XML_AUTH_EL_RE = new RegExp(
  `<((?:[\\w.-]+:)?${AUTH_KEY})\\b([^>]*?)(?:/>|>([\\s\\S]*?)</\\1\\s*>)`,
  'gi'
);
const AUTH_ATTR_RE = new RegExp(
  `(\\b${AUTH_KEY}\\s*=\\s*)("[^"]*"|'[^']*'|[^\\s/>]+(?:/(?!>)[^\\s/>]*)*)`,
  'gi'
);
const SENSITIVE_INPUT_RE = new RegExp(
  `<input\\b(?=[^>]*(?:name|id)\\s*=\\s*(?:(['"])${AUTH_KEY}\\1|${AUTH_KEY}(?=[\\s/>])))[^>]*>`,
  'gi'
);
const INPUT_VALUE_RE = /(\bvalue\s*=\s*)("[^"]*"|'[^']*'|[^\s/>]+(?:\/(?!>)[^\s/>]*)*)/gi;
const XML_HEADER_RE = new RegExp(
  `<((?:[\\w.-]+:)?(?:header|item|entry))\\b(?=[^>]*(?:name|key)\\s*=\\s*(?:(['"])${HEADER_KEY}\\2|${HEADER_KEY}(?=[\\s/>])))([^>]*?)(?:/>|>([\\s\\S]*?)</\\1\\s*>)`,
  'gi'
);
const AUTH_HEADER_RE =
  /(\b(?:authorization|proxy-authorization|cookie|set-cookie|x-[\w-]*(?:csrf|xsrf|session|token)[\w-]*)\s*:\s*)([^\r\n]+)/gim;
const BEARER_RE = /(\bBearer\s+)[A-Za-z0-9._~+/-]+=*/gi;
const USER_INFO_RE = /(https?:\/\/)[^/@\s]+:[^/@\s]+@/gi;
const QUERY_AUTH_RE = new RegExp(`([?&]${AUTH_KEY}[^=&#]*=)[^&#\\s"'<>]*`, 'gi');

function preserveQuotes(value: string): string {
  if (value.length >= 2 && value.startsWith('"') && value.endsWith('"')) return '"[AUTH_REDACTED]"';
  if (value.length >= 2 && value.startsWith("'") && value.endsWith("'")) return "'[AUTH_REDACTED]'";
  return '[AUTH_REDACTED]';
}

function isInsideQuotesOnLine(text: string, pos: number): boolean {
  const lineStart = Math.max(text.lastIndexOf('\n', pos - 1), text.lastIndexOf('\r', pos - 1)) + 1;
  let quotes = 0;
  let i = lineStart;
  while (i < pos) {
    if (text[i] === '\\') i += 2;
    else if (text[i] === '"') {
      quotes++;
      i++;
    } else i++;
  }
  return quotes % 2 === 1;
}

function indexOfUnescapedQuote(text: string): number {
  let i = 0;
  while (i < text.length) {
    if (text[i] === '\\') i += 2;
    else if (text[i] === '"') return i;
    else i++;
  }
  return -1;
}

export const AuthMaterialFilter = {
  redactAuthentication(text: string | null | undefined): string {
    if (!text) return '';
    let out = text;
    for (let pass = 0; pass < 3; pass++) {
      const prev = out;
      out = out.replace(SENSITIVE_INPUT_RE, (tag) =>
        tag.replace(INPUT_VALUE_RE, (_m, p1, p2) => p1 + preserveQuotes(p2))
      );
      out = out.replace(XML_AUTH_EL_RE, (full, tagName, attrs) => {
        const cleanAttrs = String(attrs).replace(
          INPUT_VALUE_RE,
          (_m, p1, p2) => p1 + preserveQuotes(p2)
        );
        return full.endsWith('/>')
          ? `<${tagName}${cleanAttrs}/>`
          : `<${tagName}${cleanAttrs}>[AUTH_REDACTED]</${tagName}>`;
      });
      out = out.replace(XML_HEADER_RE, (full, tagName, _q, attrs, body) => {
        const cleanAttrs = String(attrs).replace(
          INPUT_VALUE_RE,
          (_m, p1, p2) => p1 + preserveQuotes(p2)
        );
        if (full.endsWith('/>')) return `<${tagName}${cleanAttrs}/>`;
        const b = String(body || '');
        return `<${tagName}${cleanAttrs}>${b.trim() ? '[AUTH_REDACTED]' : b}</${tagName}>`;
      });
      out = out.replace(KEY_VALUE_RE, (_m, p1, p2) => p1 + preserveQuotes(p2));
      out = out.replace(AUTH_ATTR_RE, (_m, p1, p2) => p1 + preserveQuotes(p2));
      if (out === prev) break;
    }

    out = out.replace(AUTH_HEADER_RE, (full, prefix, value, offset) => {
      if (isInsideQuotesOnLine(out, Number(offset))) {
        const endQuote = indexOfUnescapedQuote(String(value));
        if (endQuote >= 0) {
          return `${prefix}[AUTH_REDACTED]${String(value).slice(endQuote)}`;
        }
      }
      return `${prefix}[AUTH_REDACTED]`;
    });

    out = out.replace(BEARER_RE, (_m, p1) => `${p1}[AUTH_REDACTED]`);
    out = out.replace(USER_INFO_RE, (_m, p1) => `${p1}[AUTH_REDACTED]@`);
    out = out.replace(QUERY_AUTH_RE, (_m, p1) => `${p1}[AUTH_REDACTED]`);
    return out;
  },

  redactHeader(name: string, value: string): string {
    const lower = name.toLowerCase();
    if (
      lower === 'authorization' ||
      lower === 'proxy-authorization' ||
      lower === 'cookie' ||
      lower === 'set-cookie' ||
      lower.includes('csrf') ||
      lower.includes('xsrf') ||
      lower.includes('session') ||
      lower.includes('token')
    ) {
      return '[AUTH_REDACTED]';
    }
    return this.redactAuthentication(value);
  },
};
