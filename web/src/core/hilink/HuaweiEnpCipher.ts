import { constantTimeEquals } from './HuaweiScramSha256';
import { HuaweiErrorMapper } from './HuaweiErrorMapper';

export interface HuaweiRsaPublicKey {
  n: bigint;
  e: bigint;
  modulusHex: string;
  exponentHex: string;
  keyBytes: number;
}

function modPow(base: bigint, exp: bigint, mod: bigint): bigint {
  if (mod === 1n) return 0n;
  let result = 1n;
  let b = base % mod;
  let e = exp;
  while (e > 0n) {
    if ((e & 1n) === 1n) {
      result = (result * b) % mod;
    }
    e >>= 1n;
    b = (b * b) % mod;
  }
  return result;
}

function bytesToBigInt(bytes: Uint8Array): bigint {
  let result = 0n;
  for (const byte of bytes) {
    result = (result << 8n) | BigInt(byte);
  }
  return result;
}

function bigIntToFixedHex(value: bigint, lengthBytes: number): string {
  const raw = value.toString(16);
  const targetChars = lengthBytes * 2;
  if (raw.length >= targetChars) return raw.slice(raw.length - targetChars);
  return raw.padStart(targetChars, '0');
}

function padPkcs1Type2(block: Uint8Array, keyBytes: number): Uint8Array {
  // EM = 0x00 || 0x02 || PS || 0x00 || M
  const psLen = keyBytes - block.length - 3;
  if (psLen < 8) {
    throw new Error('Блок данных слишком велик для PKCS#1 v1.5 padding');
  }
  const em = new Uint8Array(keyBytes);
  em[0] = 0x00;
  em[1] = 0x02;
  const randomBuf = new Uint8Array(psLen * 2);
  let idx = 0;
  while (idx < psLen) {
    crypto.getRandomValues(randomBuf);
    for (let i = 0; i < randomBuf.length && idx < psLen; i++) {
      if (randomBuf[i] !== 0) {
        em[2 + idx] = randomBuf[i];
        idx++;
      }
    }
  }
  em[2 + psLen] = 0x00;
  em.set(block, 3 + psLen);
  return em;
}

export const HuaweiEnpCipher = {
  buildRsaPublicKey(nHex: string, eHex: string): HuaweiRsaPublicKey | null {
    const cleanN = nHex.trim().replace(/^0x/i, '');
    const cleanE = eHex.trim().replace(/^0x/i, '');
    if (!cleanN || !cleanE || !/^[0-9a-fA-F]+$/.test(cleanN) || !/^[0-9a-fA-F]+$/.test(cleanE)) {
      return null;
    }
    try {
      const n = BigInt(`0x${cleanN}`);
      const e = BigInt(`0x${cleanE}`);
      if (n <= 0n || e <= 1n) return null;
      const bitLen = n.toString(2).length;
      const keyBytes = Math.ceil(bitLen / 8);
      if (keyBytes < 32) return null;
      return {
        n,
        e,
        modulusHex: cleanN.toLowerCase(),
        exponentHex: cleanE.toLowerCase(),
        keyBytes,
      };
    } catch {
      return null;
    }
  },

  encryptBlocksHex(pubKey: HuaweiRsaPublicKey, plainText: string): string | null {
    const bytes = new TextEncoder().encode(plainText);
    const maxChunk = pubKey.keyBytes - 11;
    if (maxChunk <= 0) return null;
    try {
      let outHex = '';
      for (let offset = 0; offset < bytes.length; offset += maxChunk) {
        const slice = bytes.subarray(offset, Math.min(offset + maxChunk, bytes.length));
        const padded = padPkcs1Type2(slice, pubKey.keyBytes);
        const m = bytesToBigInt(padded);
        const c = modPow(m, pubKey.e, pubKey.n);
        outHex += bigIntToFixedHex(c, pubKey.keyBytes);
      }
      if (bytes.length === 0) {
        const padded = padPkcs1Type2(new Uint8Array(0), pubKey.keyBytes);
        const c = modPow(bytesToBigInt(padded), pubKey.e, pubKey.n);
        outHex = bigIntToFixedHex(c, pubKey.keyBytes);
      }
      return outHex;
    } catch {
      return null;
    }
  },
};

export type ScramServerVerificationResult =
  | {
      verified: true;
      rsaPublicKey: HuaweiRsaPublicKey | null;
      serverNonceMatchesPrefix: boolean;
    }
  | {
      verified: false;
      reason: string;
      errorCode?: string | null;
    };

export const HuaweiRsaVerifier = {
  verifyServerAuthResponse(params: {
    errorCode?: number | null;
    serverSignature?: string | null;
    expectedServerSignature: string;
    rsaNHex?: string | null;
    rsaEHex?: string | null;
    firstNonce: string;
    serverNonce: string;
  }): ScramServerVerificationResult {
    if (params.errorCode != null && params.errorCode !== 0) {
      const codeStr = String(params.errorCode);
      const mapped = HuaweiErrorMapper.fromCode(codeStr);
      return {
        verified: false,
        reason: mapped.userMessage,
        errorCode: codeStr,
      };
    }
    const sig = params.serverSignature?.trim();
    if (!sig) {
      return {
        verified: false,
        reason: 'Ответ authentication_login не содержит serversignature',
      };
    }
    if (!constantTimeEquals(sig, params.expectedServerSignature)) {
      return {
        verified: false,
        reason: 'Проверка serversignature не пройдена (неверный ключ или ответ подменён)',
      };
    }
    const rsaKey =
      params.rsaNHex && params.rsaEHex
        ? HuaweiEnpCipher.buildRsaPublicKey(params.rsaNHex, params.rsaEHex)
        : null;
    return {
      verified: true,
      rsaPublicKey: rsaKey,
      serverNonceMatchesPrefix: params.serverNonce.startsWith(params.firstNonce),
    };
  },
};
