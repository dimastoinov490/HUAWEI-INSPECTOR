const GSM7_BASIC = new Set(
  Array.from(
    "@£$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞ\u001BÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà"
  )
);
const GSM7_EXTENSION = new Set(['^', '{', '}', '\\', '[', '~', ']', '|', '€']);

export interface SmsComposition {
  encoding: 'GSM-7' | 'UCS-2';
  units: number;
  segments: number;
  segmentSize: number;
  remainingInLastSegment: number;
  tooLong: boolean;
}

export const SmsComposer = {
  MAX_SEGMENTS: 10,

  isGsm7(text: string): boolean {
    for (const ch of text) {
      if (!GSM7_BASIC.has(ch) && !GSM7_EXTENSION.has(ch)) return false;
    }
    return true;
  },

  unitCount(text: string): number {
    let total = 0;
    for (const ch of text) {
      total += GSM7_EXTENSION.has(ch) ? 2 : 1;
    }
    return total;
  },

  compose(text: string): SmsComposition {
    const gsm = this.isGsm7(text);
    const units = this.unitCount(text);
    const single = gsm ? 160 : 70;
    const multi = gsm ? 153 : 67;
    const segments = units === 0 ? 0 : units <= single ? 1 : Math.floor((units + multi - 1) / multi);
    const perSegment = segments <= 1 ? single : multi;
    const usedInLast = segments === 0 ? 0 : units - (segments - 1) * perSegment;
    return {
      encoding: gsm ? 'GSM-7' : 'UCS-2',
      units,
      segments,
      segmentSize: perSegment,
      remainingInLastSegment: Math.max(0, perSegment - usedInLast),
      tooLong: segments > this.MAX_SEGMENTS,
    };
  },

  summary(text: string): string {
    const c = this.compose(text);
    const total = c.segmentSize * Math.max(1, c.segments);
    return `${c.encoding} · ${c.units}/${total} · ${c.segments} SMS`;
  },

  messageError(text: string): string | null {
    if (!text.trim()) return 'Введите текст сообщения';
    const c = this.compose(text);
    if (c.tooLong) {
      return `Слишком длинное сообщение: ${c.segments} частей, максимум ${this.MAX_SEGMENTS}`;
    }
    return null;
  },

  phoneError(raw: string | null | undefined): string | null {
    const text = (raw || '').trim();
    if (!text) return 'Введите номер получателя';
    if (/[a-zA-Zа-яА-ЯёЁ]/.test(text)) return 'Номер не должен содержать буквы';
    const digits = (text.match(/\d/g) || []).length;
    if (digits < 3) return 'В номере слишком мало цифр';
    if (digits > 20) return 'В номере слишком много цифр';
    if (text.startsWith('+') && text.slice(1).includes('+')) {
      return 'Знак + допускается только в начале';
    }
    if (!/^[0-9+\s\-()]+$/.test(text)) {
      return 'Номер содержит недопустимый символ';
    }
    return null;
  },

  normalizePhone(raw: string): string {
    return raw.replace(/\D+/g, '');
  },
};
