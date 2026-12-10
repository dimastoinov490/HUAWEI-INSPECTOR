export function hexToBytes(hex: string): Uint8Array {
  const clean = hex.trim().replace(/\s+/g, '');
  if (clean.length % 2 !== 0 || !/^[0-9a-fA-F]*$/.test(clean)) {
    throw new Error('Некорректный hex-буфер');
  }
  const out = new Uint8Array(clean.length / 2);
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(clean.slice(i * 2, i * 2 + 2), 16);
  }
  return out;
}

export function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
}

export function xorBytes(a: Uint8Array, b: Uint8Array): Uint8Array {
  if (a.length !== b.length) throw new Error('Длины массивов XOR не совпадают');
  const out = new Uint8Array(a.length);
  for (let i = 0; i < a.length; i++) out[i] = a[i] ^ b[i];
  return out;
}

export function constantTimeEquals(a: string, b: string): boolean {
  const normA = a.trim().toLowerCase();
  const normB = b.trim().toLowerCase();
  if (normA.length !== normB.length) return false;
  let diff = 0;
  for (let i = 0; i < normA.length; i++) {
    diff |= normA.charCodeAt(i) ^ normB.charCodeAt(i);
  }
  return diff === 0;
}

async function sha256Bytes(data: Uint8Array): Promise<Uint8Array> {
  const copy = new Uint8Array(data);
  const digest = await crypto.subtle.digest('SHA-256', copy.buffer);
  return new Uint8Array(digest);
}

/**
 * Huawei HiLink SCRAM-SHA256 helper using Web Crypto.
 * IMPORTANT: Huawei's WebUI swaps HMAC key and message arguments relative to RFC 5802!
 */
async function hmacSha256(key: Uint8Array, data: Uint8Array): Promise<Uint8Array> {
  const keyCopy = new Uint8Array(key);
  const dataCopy = new Uint8Array(data);
  const cryptoKey = await crypto.subtle.importKey(
    'raw',
    keyCopy.buffer,
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign']
  );
  const sig = await crypto.subtle.sign('HMAC', cryptoKey, dataCopy.buffer);
  return new Uint8Array(sig);
}

async function pbkdf2HmacSha256(
  password: string,
  salt: Uint8Array,
  iterations: number
): Promise<Uint8Array> {
  const enc = new TextEncoder();
  const keyMaterial = await crypto.subtle.importKey(
    'raw',
    enc.encode(password),
    'PBKDF2',
    false,
    ['deriveBits']
  );
  const saltCopy = new Uint8Array(salt);
  const bits = await crypto.subtle.deriveBits(
    {
      name: 'PBKDF2',
      salt: saltCopy.buffer,
      iterations,
      hash: 'SHA-256',
    },
    keyMaterial,
    256
  );
  return new Uint8Array(bits);
}

export interface ScramProofResult {
  clientProofHex: string;
  expectedServerSignatureHex: string;
  serverKeyBytes: Uint8Array;
  authMessage: string;
}

export const HuaweiScramSha256 = {
  generateFirstNonce(): string {
    const bytes = new Uint8Array(32);
    crypto.getRandomValues(bytes);
    return bytesToHex(bytes);
  },

  validateChallengeParameters(
    saltHex: string | undefined,
    iterations: number | undefined,
    firstNonce: string,
    serverNonce: string | undefined
  ): { valid: true } | { valid: false; reason: string } {
    if (!saltHex || !/^[0-9a-fA-F]+$/.test(saltHex) || saltHex.length % 2 !== 0) {
      return { valid: false, reason: 'Некорректная соль (salt) в ответе challenge_login' };
    }
    if (!iterations || !Number.isFinite(iterations) || iterations < 1 || iterations > 1_000_000) {
      return { valid: false, reason: 'Некорректное число итераций PBKDF2' };
    }
    if (!serverNonce || serverNonce.length < firstNonce.length) {
      return { valid: false, reason: 'Отсутствует или слишком короткий servernonce' };
    }
    return { valid: true };
  },

  async computeProof(
    password: string,
    saltHex: string,
    iterations: number,
    firstNonce: string,
    serverNonce: string
  ): Promise<ScramProofResult> {
    const enc = new TextEncoder();
    const saltBytes = hexToBytes(saltHex);
    const saltedPassword = await pbkdf2HmacSha256(password, saltBytes, iterations);

    // Inverted Huawei HMAC order confirmed against HuaweiScramSha256.kt:
    // ClientKey = HMAC(key="Client Key", msg=SaltedPassword)
    // ServerKey = HMAC(key="Server Key", msg=SaltedPassword)
    const clientKey = await hmacSha256(enc.encode('Client Key'), saltedPassword);
    const serverKey = await hmacSha256(enc.encode('Server Key'), saltedPassword);
    const storedKey = await sha256Bytes(clientKey);

    const authMessage = `${firstNonce},${serverNonce},${serverNonce}`;
    const authBytes = enc.encode(authMessage);

    // ClientSignature = HMAC(key=authMessage, msg=StoredKey)
    const clientSignature = await hmacSha256(authBytes, storedKey);
    const clientProof = xorBytes(clientKey, clientSignature);

    // ServerSignature = HMAC(key=authMessage, msg=ServerKey)
    const serverSignature = await hmacSha256(authBytes, serverKey);

    return {
      clientProofHex: bytesToHex(clientProof),
      expectedServerSignatureHex: bytesToHex(serverSignature),
      serverKeyBytes: serverKey,
      authMessage,
    };
  },
};

export async function sha256HexString(input: string): Promise<string> {
  const bytes = await sha256Bytes(new TextEncoder().encode(input));
  return bytesToHex(bytes);
}

export async function sha256HexBytes(bytes: Uint8Array): Promise<string> {
  const digest = await sha256Bytes(bytes);
  return bytesToHex(digest);
}

export const HuaweiCryptoUtils = {
  async encodePasswordType4(username: string, password: string, csrfToken: string): Promise<string> {
    const pwShaHex = await sha256HexString(password);
    const pwB64 = btoa(pwShaHex);
    const combined = `${username}${pwB64}${csrfToken}`;
    const fullHex = await sha256HexString(combined);
    return btoa(fullHex);
  },

  encodePasswordType3(password: string): string {
    return btoa(password);
  },

  redactSensitiveText(text: string): string {
    return text
      .replace(/(__RequestVerificationToken[:=]\s*)([^\s;"'<]+)/gi, '$1[REDACTED]')
      .replace(/(SessionID=)([^;\s]+)/gi, '$1[REDACTED]')
      .replace(/(<(?:Password|WifiWpapsk|WifiWepKey1|clientproof)>)(.*?)(<\/)/gi, '$1[REDACTED]$3');
  },

  redactHeaders<T extends { name: string; value: string }>(headers: T[]): T[] {
    return headers.map((h) => {
      const lower = h.name.toLowerCase();
      if (lower === 'set-cookie' || lower === 'cookie' || lower.includes('token') || lower === 'authorization') {
        return { ...h, value: this.redactSensitiveText(h.value) || '[REDACTED]' };
      }
      return h;
    });
  },
};
