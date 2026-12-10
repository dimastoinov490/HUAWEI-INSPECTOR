export interface HuaweiXmlErrorBlock {
  code: string;
  message?: string | null;
  count?: number | null;
  waitTime?: number | null;
}

export type XmlParseResult<T> =
  | { ok: true; value: T }
  | { ok: false; reason: string };

function hasChildElements(element: Element): boolean {
  for (let i = 0; i < element.childNodes.length; i++) {
    if (element.childNodes[i].nodeType === 1) return true;
  }
  return false;
}

function collectLeafElements(element: Element, out: Record<string, string>): void {
  let hasChild = false;
  for (let i = 0; i < element.childNodes.length; i++) {
    const node = element.childNodes[i];
    if (node.nodeType === 1) {
      hasChild = true;
      collectLeafElements(node as Element, out);
    }
  }
  if (!hasChild) {
    const tag = element.tagName?.trim() || '';
    const text = element.textContent?.trim() || '';
    if (tag && !(tag in out)) {
      out[tag] = text;
    }
  }
}

function collectAllLeafElements(element: Element, out: Record<string, string[]>): void {
  let hasChild = false;
  for (let i = 0; i < element.childNodes.length; i++) {
    const node = element.childNodes[i];
    if (node.nodeType === 1) {
      hasChild = true;
      collectAllLeafElements(node as Element, out);
    }
  }
  if (!hasChild) {
    const tag = element.tagName?.trim() || '';
    if (tag) {
      if (!out[tag]) out[tag] = [];
      out[tag].push(element.textContent?.trim() || '');
    }
  }
}

function parseXmlDoc(xml: string): Document | null {
  const trimmed = xml.trim();
  if (!trimmed || /<!DOCTYPE|<!ENTITY/i.test(trimmed)) return null;
  if (typeof DOMParser !== 'undefined') {
    const parser = new DOMParser();
    const doc = parser.parseFromString(trimmed, 'application/xml');
    if (doc.getElementsByTagName('parsererror').length > 0) return null;
    if (!doc.documentElement) return null;
    return doc;
  }
  return null;
}

export const HuaweiXmlCodec = {
  escapeXml(input: string): string {
    return input
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&apos;');
  },

  sanitizeTagName(tag: string): string {
    const cleaned = tag.replace(/[^A-Za-z0-9_:-]/g, '');
    if (!cleaned) throw new Error(`Invalid XML tag name: ${tag}`);
    return cleaned;
  },

  buildRequestXml(fields: Record<string, string>): string {
    let out = '<?xml version="1.0" encoding="UTF-8"?><request>';
    for (const [key, value] of Object.entries(fields)) {
      const safe = this.sanitizeTagName(key);
      out += `<${safe}>${this.escapeXml(value)}</${safe}>`;
    }
    out += '</request>';
    return out;
  },

  parseFlatFieldsStrict(xml: string | null | undefined): XmlParseResult<Record<string, string>> {
    if (!xml || !xml.trim()) {
      return { ok: false, reason: 'Пустой XML-ответ' };
    }
    if (/<!DOCTYPE|<!ENTITY/i.test(xml)) {
      return { ok: false, reason: 'Обнаружен запрещённый DOCTYPE/ENTITY' };
    }
    const doc = parseXmlDoc(xml);
    if (!doc || !doc.documentElement) {
      return { ok: false, reason: 'Некорректный XML-документ' };
    }
    const result: Record<string, string> = {};
    collectLeafElements(doc.documentElement, result);
    return { ok: true, value: result };
  },

  parseFlatFields(xml: string | null | undefined): Record<string, string> {
    const res = this.parseFlatFieldsStrict(xml);
    return res.ok ? res.value : {};
  },

  parseAllFields(xml: string | null | undefined): XmlParseResult<Record<string, string[]>> {
    if (!xml || !xml.trim()) return { ok: false, reason: 'Пустой XML-ответ' };
    const doc = parseXmlDoc(xml);
    if (!doc || !doc.documentElement) return { ok: false, reason: 'Некорректный XML' };
    const result: Record<string, string[]> = {};
    collectAllLeafElements(doc.documentElement, result);
    return { ok: true, value: result };
  },

  parseTag(xml: string | null | undefined, tagName: string): string | null {
    if (!xml || !xml.trim()) return null;
    const doc = parseXmlDoc(xml);
    if (!doc) return null;
    const nodes = doc.getElementsByTagName(tagName);
    for (let i = 0; i < nodes.length; i++) {
      const node = nodes[i];
      if (!hasChildElements(node)) {
        const text = node.textContent?.trim();
        if (text) return text;
      }
    }
    return null;
  },

  parseTagValues(xml: string | null | undefined, tagName: string): string[] {
    if (!xml || !xml.trim()) return [];
    const doc = parseXmlDoc(xml);
    if (!doc) return [];
    const nodes = doc.getElementsByTagName(tagName);
    const out: string[] = [];
    for (let i = 0; i < nodes.length; i++) {
      const node = nodes[i];
      if (!hasChildElements(node)) {
        const text = node.textContent?.trim();
        if (text) out.push(text);
      }
    }
    return out;
  },

  parseRepeatedBlocks(xml: string | null | undefined, itemTag: string): Array<Record<string, string>> {
    if (!xml || !xml.trim()) return [];
    const doc = parseXmlDoc(xml);
    if (!doc) return [];
    const nodes = doc.getElementsByTagName(itemTag);
    const list: Array<Record<string, string>> = [];
    for (let i = 0; i < nodes.length; i++) {
      const map: Record<string, string> = {};
      collectLeafElements(nodes[i], map);
      if (Object.keys(map).length > 0) {
        list.push(map);
      }
    }
    return list;
  },

  extractErrorBlock(xml: string | null | undefined): HuaweiXmlErrorBlock | null {
    if (!xml || !xml.trim()) return null;
    const doc = parseXmlDoc(xml);
    if (!doc || !doc.documentElement) return null;
    const root = doc.documentElement;
    let errorEl: Element | null = null;
    if (root.tagName.toLowerCase() === 'error') {
      errorEl = root;
    } else {
      const found = root.getElementsByTagName('error');
      if (found.length > 0) errorEl = found[0];
    }
    if (!errorEl) return null;
    const fields: Record<string, string> = {};
    collectLeafElements(errorEl, fields);
    const code = fields['code']?.trim();
    if (!code) return null;
    const countRaw = fields['count']?.trim();
    const waitRaw = (fields['waitTime'] || fields['waittime'])?.trim();
    return {
      code,
      message: fields['message']?.trim() || null,
      count: countRaw && /^\d+$/.test(countRaw) ? Number(countRaw) : null,
      waitTime: waitRaw && /^\d+$/.test(waitRaw) ? Number(waitRaw) : null,
    };
  },
};
