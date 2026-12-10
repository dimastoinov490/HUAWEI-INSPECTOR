import { HuaweiErrorMapper, type HuaweiApiError } from './HuaweiErrorMapper';
import { HuaweiXmlCodec } from './HuaweiXmlCodec';

export enum PayloadFormat {
  XML = 'XML',
  JSON = 'JSON',
  HTML = 'HTML',
  EMPTY = 'EMPTY',
  OTHER = 'OTHER',
}

function flattenJson(obj: unknown, out: Record<string, string>, prefix = ''): void {
  if (obj === null || obj === undefined) return;
  if (typeof obj === 'string' || typeof obj === 'number' || typeof obj === 'boolean') {
    if (prefix && !(prefix in out)) {
      out[prefix] = String(obj);
    }
    return;
  }
  if (Array.isArray(obj)) {
    obj.forEach((item) => flattenJson(item, out, prefix));
    return;
  }
  if (typeof obj === 'object') {
    for (const [key, val] of Object.entries(obj as Record<string, unknown>)) {
      if (val !== null && typeof val === 'object') {
        flattenJson(val, out, key);
      } else if (val !== null && val !== undefined) {
        if (!(key in out)) {
          out[key] = String(val);
        }
      }
    }
  }
}

export const HuaweiJsonCodec = {
  toJson(data: Record<string, unknown>): string {
    return JSON.stringify(data);
  },

  parseObjectStrict(raw: string | null | undefined): Record<string, unknown> | null {
    if (!raw || !raw.trim()) return null;
    try {
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed === 'object' && !Array.isArray(parsed)) {
        return parsed as Record<string, unknown>;
      }
      return null;
    } catch {
      return null;
    }
  },

  parseFlatFields(raw: string | null | undefined): Record<string, string> {
    if (!raw || !raw.trim()) return {};
    try {
      const parsed = JSON.parse(raw);
      const out: Record<string, string> = {};
      flattenJson(parsed, out);
      return out;
    } catch {
      return {};
    }
  },

  parseObjectArray(
    raw: string | null | undefined,
    arrayKeyCandidates: string[]
  ): Array<Record<string, string>> {
    if (!raw || !raw.trim()) return [];
    try {
      const parsed = JSON.parse(raw) as Record<string, unknown>;
      let arr: unknown[] | null = null;
      if (Array.isArray(parsed)) {
        arr = parsed;
      } else if (parsed && typeof parsed === 'object') {
        for (const key of arrayKeyCandidates) {
          if (Array.isArray(parsed[key])) {
            arr = parsed[key] as unknown[];
            break;
          }
        }
      }
      if (!arr) return [];
      return arr
        .filter((item): item is Record<string, unknown> => Boolean(item && typeof item === 'object'))
        .map((item) => {
          const flat: Record<string, string> = {};
          flattenJson(item, flat);
          return flat;
        });
    } catch {
      return [];
    }
  },

  extractErrorBlock(raw: string | null | undefined) {
    const obj = this.parseObjectStrict(raw);
    if (!obj) return null;
    const errObj = (obj['error'] && typeof obj['error'] === 'object'
      ? (obj['error'] as Record<string, unknown>)
      : obj) as Record<string, unknown>;
    const rawCode = errObj['code'] ?? errObj['errcode'] ?? errObj['errorCode'];
    if (rawCode === undefined || rawCode === null) return null;
    const code = String(rawCode).trim();
    if (!code || code === '0') return null;
    const countVal = Number(errObj['count']);
    const waitVal = Number(errObj['waitTime'] ?? errObj['waittime']);
    return {
      code,
      message: typeof errObj['message'] === 'string' ? errObj['message'] : null,
      count: Number.isFinite(countVal) ? countVal : null,
      waitTime: Number.isFinite(waitVal) ? waitVal : null,
    };
  },
};

export const HuaweiPayloadParser = {
  detectFormat(payload: string | null | undefined): PayloadFormat {
    const trimmed = payload?.trim() || '';
    if (!trimmed) return PayloadFormat.EMPTY;
    if (trimmed.startsWith('{') || trimmed.startsWith('[')) return PayloadFormat.JSON;
    if (
      /^<!doctype\s+html/i.test(trimmed) ||
      /^<html/i.test(trimmed) ||
      /<body/i.test(trimmed)
    ) {
      return PayloadFormat.HTML;
    }
    if (trimmed.startsWith('<')) return PayloadFormat.XML;
    return PayloadFormat.OTHER;
  },

  parseFlatFields(payload: string | null | undefined): Record<string, string> {
    if (!payload || !payload.trim()) return {};
    const fmt = this.detectFormat(payload);
    if (fmt === PayloadFormat.XML) return HuaweiXmlCodec.parseFlatFields(payload);
    if (fmt === PayloadFormat.JSON) return HuaweiJsonCodec.parseFlatFields(payload);
    return {};
  },

  parseXmlRepeatedBlocks(xml: string | null | undefined, itemTag: string): Array<Record<string, string>> {
    return HuaweiXmlCodec.parseRepeatedBlocks(xml, itemTag);
  },

  parseJsonObjectArray(json: string | null | undefined, keys: string[]): Array<Record<string, string>> {
    return HuaweiJsonCodec.parseObjectArray(json, keys);
  },

  extractApiError(payload: string | null | undefined): HuaweiApiError | null {
    if (!payload || !payload.trim()) return null;
    const fmt = this.detectFormat(payload);
    if (fmt === PayloadFormat.XML) {
      const errBlock = HuaweiXmlCodec.extractErrorBlock(payload);
      const fields = errBlock ? {} : HuaweiXmlCodec.parseFlatFields(payload);
      return HuaweiErrorMapper.fromXmlOrJsonResponse(errBlock, fields);
    }
    if (fmt === PayloadFormat.JSON) {
      const errBlock = HuaweiJsonCodec.extractErrorBlock(payload);
      const fields = errBlock ? {} : HuaweiJsonCodec.parseFlatFields(payload);
      return HuaweiErrorMapper.fromXmlOrJsonResponse(errBlock, fields);
    }
    return null;
  },
};
