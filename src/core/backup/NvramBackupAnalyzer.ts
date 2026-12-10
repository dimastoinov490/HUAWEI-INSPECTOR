import { sha256HexBytes } from '../firmware/FirmwareAnalyzer';
import { EvidenceLevel } from '../hilink/EvidenceLevel';
import { SecretRedactor } from '../scanner/SecretRedactor';
import { BackupAcquisition } from './BackupAcquisition';
import {
  BackupContainer,
  BackupContainerLabels,
  BackupKind,
  BackupKindLabels,
  type BackupTlvRecord,
  type EntropyBlock,
  IntegrityVerdict,
  IntegrityVerdictLabels,
  type NvramAnalysis,
  type NvramFieldProbe,
  type NvramFinding,
  type NvramString,
  BackupResearchNotes,
} from './BackupModels';

const HEAD_BYTES = 64 * 1024;
const TEXT_SCAN_BYTES = 1024 * 1024;
const ENTROPY_BLOCK_BYTES = 1024;
const MAX_ENTROPY_BLOCKS = 48;
const MAX_STRINGS = 400;
const MAX_STRING_LENGTH = 120;

const MODEL_RE = /E\d{4}-\d{3}(?!\d)/i;
const KNOWN_HINTS = [
  'E5576', 'H695SP3C983', 'CL3E5576M', 'W11SP1C7201', 'C965', '192.168.8.1',
  'HUAWEI', 'nvram', 'NVRAM', 'backup', 'cipher', 'encrypt', 'WPA', 'SSID', 'APN', 'IMSI', 'IMEI',
];

const CRC32_TABLE = (() => {
  const tbl = new Uint32Array(256);
  for (let i = 0; i < 256; i++) {
    let c = i;
    for (let k = 0; k < 8; k++) {
      c = (c & 1) !== 0 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    }
    tbl[i] = c >>> 0;
  }
  return tbl;
})();

function crc32(bytes: Uint8Array, start = 0, end = bytes.byteLength): number {
  let c = 0xffffffff;
  for (let i = start; i < end; i++) {
    c = CRC32_TABLE[(c ^ bytes[i]) & 0xff] ^ (c >>> 8);
  }
  return (c ^ 0xffffffff) >>> 0;
}

function shannon(counts: Int32Array | number[], total: number): number {
  if (total <= 0) return 0;
  let entropy = 0;
  for (let i = 0; i < counts.length; i++) {
    const c = counts[i];
    if (c <= 0) continue;
    const p = c / total;
    entropy -= p * Math.log2(p);
  }
  return entropy;
}

function asciiPrefix(bytes: Uint8Array, limit: number): string {
  const len = Math.min(bytes.byteLength, limit);
  let out = '';
  for (let i = 0; i < len; i++) {
    const v = bytes[i];
    out += v >= 32 && v <= 126 ? String.fromCharCode(v) : ' ';
  }
  return out;
}

function hexOnly(bytes: Uint8Array, limit = 256): string {
  const shown = Math.min(bytes.byteLength, limit);
  if (shown === 0) return 'Файл пуст.';
  const lines: string[] = [];
  for (let offset = 0; offset < shown; offset += 16) {
    const end = Math.min(offset + 16, shown);
    const hexParts: string[] = [];
    for (let i = offset; i < end; i++) {
      hexParts.push(bytes[i].toString(16).toUpperCase().padStart(2, '0'));
    }
    lines.push(`${offset.toString(16).toUpperCase().padStart(8, '0')}  ${hexParts.join(' ')}`);
  }
  if (bytes.byteLength > shown) {
    lines.push(`… показано ${shown} из ${bytes.byteLength} байт`);
  }
  return lines.join('\n');
}

function u32Be(bytes: Uint8Array, offset: number): number {
  return (
    ((bytes[offset] << 24) |
      (bytes[offset + 1] << 16) |
      (bytes[offset + 2] << 8) |
      bytes[offset + 3]) >>>
    0
  );
}

function u32Le(bytes: Uint8Array, offset: number): number {
  return (
    (bytes[offset] |
      (bytes[offset + 1] << 8) |
      (bytes[offset + 2] << 16) |
      (bytes[offset + 3] << 24)) >>>
    0
  );
}

function detectContainer(head: Uint8Array, textLike: boolean): BackupContainer {
  if (head.byteLength >= 2 && head[0] === 0x1f && head[1] === 0x8b) return BackupContainer.GZIP;
  if (head.byteLength >= 4 && head[0] === 0x50 && head[1] === 0x4b && head[2] === 3 && head[3] === 4) {
    return BackupContainer.ZIP;
  }
  if (head.byteLength >= 4 && head[0] === 0xa5 && head[1] === 0x5a && head[2] === 0xaa && head[3] === 0x55) {
    return BackupContainer.HUAWEI_BINARY_CANDIDATE;
  }
  const prefix = asciiPrefix(head, 4096);
  const lower = prefix.trimStart().toLowerCase();
  if (lower.startsWith('<')) return BackupContainer.HUAWEI_XML_CONFIG;
  if (textLike) return BackupContainer.PLAIN_TEXT;
  if (prefix.toLowerCase().includes('huawei')) return BackupContainer.HUAWEI_BINARY_CANDIDATE;
  return BackupContainer.UNKNOWN;
}

function classifyKind(
  container: BackupContainer,
  head: Uint8Array,
  textLike: boolean,
  sizeBytes: number
): BackupKind {
  const text = asciiPrefix(head, 4096).toLowerCase();
  if (container === BackupContainer.HUAWEI_XML_CONFIG) return BackupKind.CONFIGURATION_BACKUP;
  if (container === BackupContainer.PLAIN_TEXT && text.includes('nvram')) return BackupKind.CONFIGURATION_BACKUP;
  if (text.includes('firmware') || text.includes('balong')) return BackupKind.FIRMWARE_IMAGE;
  if (!textLike && sizeBytes > 0 && sizeBytes < 4 * 1024 * 1024) return BackupKind.CONFIGURATION_BACKUP;
  return BackupKind.UNKNOWN;
}

function checkCrc(bytes: Uint8Array): IntegrityVerdict {
  const total = bytes.byteLength;
  if (total < 8) return IntegrityVerdict.TOO_SMALL;
  const crcBodyVal = crc32(bytes, 0, total - 4);
  const tailOffset = total - 4;
  const tailBe = u32Be(bytes, tailOffset);
  const tailLe = u32Le(bytes, tailOffset);
  if (tailBe === crcBodyVal || tailLe === crcBodyVal) {
    return IntegrityVerdict.CRC32_TRAILER_MATCH;
  }
  const crcAllVal = crc32(bytes, 0, total);
  const headBe = u32Be(bytes, 0);
  const headLe = u32Le(bytes, 0);
  if (headBe === crcAllVal || headLe === crcAllVal) {
    return IntegrityVerdict.CRC32_PREFIX_MATCH;
  }
  return IntegrityVerdict.NO_CHECKSUM_FOUND;
}

function probes(head: Uint8Array): NvramFieldProbe[] {
  if (head.byteLength === 0) return [];
  const offsets = [0, 4, 8, 12, 16, 24, 32];
  const out: NvramFieldProbe[] = [];
  for (const offset of offsets) {
    if (offset + 4 > head.byteLength) break;
    const be = u32Be(head, offset) | 0;
    const le = u32Le(head, offset);
    const rawHex = Array.from(head.slice(offset, offset + 4))
      .map((b) => b.toString(16).toUpperCase().padStart(2, '0'))
      .join(' ');
    out.push({
      offset,
      rawHex,
      interpretation: `BE=${be} • LE=${le}`,
    });
  }
  return out;
}

function extractStrings(bytes: Uint8Array): NvramString[] {
  const result: NvramString[] = [];
  const seen = new Set<string>();
  let index = 0;
  while (index < bytes.byteLength && result.length < MAX_STRINGS) {
    const val = bytes[index];
    if (val >= 32 && val <= 126) {
      const start = index;
      while (index < bytes.byteLength && bytes[index] >= 32 && bytes[index] <= 126) index++;
      const len = index - start;
      if (len >= 6) {
        const end = start + Math.min(len, MAX_STRING_LENGTH);
        let raw = '';
        for (let k = start; k < end; k++) raw += String.fromCharCode(bytes[k]);
        const redacted = SecretRedactor.redact(raw);
        if (!seen.has(redacted)) {
          seen.add(redacted);
          result.push({
            offset: start,
            encoding: 'ASCII',
            text: redacted,
            redacted: redacted !== raw,
          });
        }
      }
    } else {
      index++;
    }
  }

  let pos = 0;
  while (pos + 8 <= bytes.byteLength && result.length < MAX_STRINGS) {
    if (bytes[pos + 1] === 0 && bytes[pos] >= 32 && bytes[pos] <= 126) {
      const start = pos;
      let raw = '';
      while (
        pos + 1 < bytes.byteLength &&
        bytes[pos + 1] === 0 &&
        bytes[pos] >= 32 &&
        bytes[pos] <= 126 &&
        raw.length < MAX_STRING_LENGTH
      ) {
        raw += String.fromCharCode(bytes[pos]);
        pos += 2;
      }
      if (raw.length >= 4) {
        const redacted = SecretRedactor.redact(raw);
        if (!seen.has(`utf16:${redacted}`)) {
          seen.add(`utf16:${redacted}`);
          result.push({
            offset: start,
            encoding: 'UTF-16LE',
            text: redacted,
            redacted: redacted !== raw,
          });
        }
      }
    } else {
      pos++;
    }
  }
  return result;
}

function deviceHints(textBytes: Uint8Array, head: Uint8Array): string[] {
  const text = asciiPrefix(textBytes, 4096);
  const hints = new Set<string>();
  const m1 = MODEL_RE.exec(text);
  if (m1) hints.add(m1[0].toUpperCase());
  const lowerText = text.toLowerCase();
  for (const known of KNOWN_HINTS) {
    if (lowerText.includes(known.toLowerCase())) hints.add(known);
  }
  if (head.byteLength > 0) {
    const headText = asciiPrefix(head, 1024);
    const m2 = MODEL_RE.exec(headText);
    if (m2) hints.add(m2[0].toUpperCase());
  }
  return Array.from(hints).slice(0, 24);
}

function findPossibleTlvRecords(bytes: Uint8Array): BackupTlvRecord[] {
  if (bytes.byteLength < 16) return [];
  const searchLimit = Math.min(bytes.byteLength, 256);
  let best: BackupTlvRecord[] = [];
  for (let start = 0; start < searchLimit; start++) {
    const recs: BackupTlvRecord[] = [];
    let offset = start;
    while (offset + 8 <= bytes.byteLength && recs.length < 64) {
      const type = u32Be(bytes, offset);
      const length = u32Be(bytes, offset + 4);
      if (type < 1 || type > 16) break;
      if (offset + 8 + length > bytes.byteLength) break;
      recs.push({ offset, type, length });
      offset += 8 + length;
    }
    if (recs.length > best.length) best = recs;
  }
  return best.length >= 2 ? best : [];
}

function tryDecodeBase64Bytes(textPrefix: Uint8Array): Uint8Array | null {
  if (textPrefix.byteLength < 64) return null;
  let cleaned = '';
  for (let i = 0; i < textPrefix.byteLength; i++) {
    const c = textPrefix[i];
    if (c === 9 || c === 10 || c === 13 || c === 32) continue;
    cleaned += String.fromCharCode(c);
  }
  if (cleaned.length < 64 || cleaned.length % 4 !== 0) return null;
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(cleaned)) return null;
  try {
    const bin = atob(cleaned);
    if (bin.length < 8) return null;
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  } catch {
    return null;
  }
}

async function analyzeRawBytes(
  name: string,
  bytes: Uint8Array,
  truncated = false
): Promise<NvramAnalysis> {
  const total = bytes.byteLength;
  const sha256 = await sha256HexBytes(bytes);

  const counts = new Int32Array(256);
  const blockCounts = new Int32Array(256);
  const entropyBlocks: EntropyBlock[] = [];
  let blockFilled = 0;
  let blockOffset = 0;
  let totalBlocks = 0;
  let printable = 0;

  for (let i = 0; i < total; i++) {
    const v = bytes[i];
    counts[v]++;
    if ((v >= 32 && v <= 126) || v === 9 || v === 10 || v === 13) printable++;
    blockCounts[v]++;
    blockFilled++;
    if (blockFilled === ENTROPY_BLOCK_BYTES) {
      if (entropyBlocks.length < MAX_ENTROPY_BLOCKS) {
        entropyBlocks.push({
          offset: blockOffset,
          sizeBytes: ENTROPY_BLOCK_BYTES,
          bits: shannon(blockCounts, ENTROPY_BLOCK_BYTES),
        });
      }
      totalBlocks++;
      blockOffset += ENTROPY_BLOCK_BYTES;
      blockCounts.fill(0);
      blockFilled = 0;
    }
  }
  if (blockFilled > 0) {
    if (entropyBlocks.length < MAX_ENTROPY_BLOCKS) {
      entropyBlocks.push({
        offset: blockOffset,
        sizeBytes: blockFilled,
        bits: shannon(blockCounts, blockFilled),
      });
    }
    totalBlocks++;
  }

  const headBytes = bytes.slice(0, Math.min(total, HEAD_BYTES));
  const textBytes = bytes.slice(0, Math.min(total, TEXT_SCAN_BYTES));
  const isTruncated = truncated || total > TEXT_SCAN_BYTES;
  const entropy = total > 0 ? shannon(counts, total) : 0;
  const printableRatio = total > 0 ? printable / total : 0;
  const textLike = printableRatio >= 0.9 && total > 0;

  const container = detectContainer(headBytes, textLike);
  const kind = classifyKind(container, headBytes, textLike, total);
  const integrity = checkCrc(bytes);
  const strings = extractStrings(textBytes);
  const hints = deviceHints(textBytes, headBytes);
  const compressedLikely =
    container === BackupContainer.GZIP ||
    container === BackupContainer.ZIP ||
    (container === BackupContainer.HUAWEI_BINARY_CANDIDATE && entropy >= 7.5 && !textLike);
  const encryptedLikely = container === BackupContainer.UNKNOWN && entropy >= 7.85 && !textLike;
  const possibleTlvRecords = findPossibleTlvRecords(headBytes);

  const findings: NvramFinding[] = [
    {
      title: 'Размер',
      detail: `${total} байт. Размер не равен размеру прошивки и не доказывает полноту копии.`,
      level: EvidenceLevel.CONFIRMED_IN_SOURCE,
      passed: null,
    },
    {
      title: 'Контейнер',
      detail: `Заголовок прочитан как «${BackupContainerLabels[container]}».`,
      level: EvidenceLevel.CONFIRMED_IN_SOURCE,
      passed: null,
    },
    {
      title: 'Вид файла',
      detail: `Классификация: ${BackupKindLabels[kind]}. Это вывод по байтам, а не заявление WebUI.`,
      level: kind === BackupKind.UNKNOWN ? EvidenceLevel.HYPOTHESIS : EvidenceLevel.PARTIALLY_CONFIRMED,
      passed: null,
    },
    {
      title: 'Энтропия',
      detail: `${entropy.toFixed(2)} бита на байт; печатных байт ${Math.round(printableRatio * 100)}%.`,
      level: EvidenceLevel.CONFIRMED_IN_SOURCE,
      passed: null,
    },
  ];
  if (compressedLikely) {
    findings.push({
      title: 'Признаки сжатия',
      detail: 'Контейнер или высокая энтропия допускают сжатие. Распаковка не выполнялась.',
      level: EvidenceLevel.HYPOTHESIS,
      passed: null,
    });
  }
  if (encryptedLikely) {
    findings.push({
      title: 'Признаки шифрования',
      detail: 'Нет читаемого текста, энтропия близка к максимуму. Это гипотеза, а не найденный алгоритм.',
      level: EvidenceLevel.HYPOTHESIS,
      passed: null,
    });
  }
  if (textLike) {
    findings.push({
      title: 'Открытый текст',
      detail: 'Файл в основном читаемый. Секретные значения замаскированы.',
      level: EvidenceLevel.CONFIRMED_IN_SOURCE,
      passed: null,
    });
  }
  findings.push(
    {
      title: 'Строки',
      detail: `Найдено ${strings.length} строк в начале файла. ${isTruncated ? 'Остаток файла читался только потоком.' : 'Прочитан весь файл.'}`,
      level: EvidenceLevel.CONFIRMED_IN_SOURCE,
      passed: null,
    },
    {
      title: 'Целостность',
      detail: IntegrityVerdictLabels[integrity],
      level: EvidenceLevel.CONFIRMED_IN_SOURCE,
      passed:
        integrity === IntegrityVerdict.CRC32_TRAILER_MATCH ||
        integrity === IntegrityVerdict.CRC32_PREFIX_MATCH
          ? true
          : integrity === IntegrityVerdict.NO_CHECKSUM_FOUND || integrity === IntegrityVerdict.TOO_SMALL
            ? null
            : false,
    },
    {
      title: 'Алгоритм шифрования',
      detail: 'По байтам не определяется. Нужен обработчик экспорта в JavaScript WebUI.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: null,
    },
    {
      title: 'Ключ и пароль',
      detail: 'Не найдены и не проверялись. Перебор не выполняется.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: null,
    },
    {
      title: 'Соль и IV',
      detail: 'Структура соли и вектора не подтверждена. Совпадение размера блока не является IV.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: null,
    }
  );
  if (possibleTlvRecords.length > 0) {
    findings.push({
      title: 'Возможная TLV-структура',
      detail:
        `Найдено ${possibleTlvRecords.length} записей: ` +
        possibleTlvRecords
          .slice(0, 8)
          .map((r) => `тип ${r.type}, длина ${r.length}`)
          .join(', ') +
        '. Структура не подтверждена.',
      level: EvidenceLevel.HYPOTHESIS,
      passed: null,
    });
  }

  let conclusion = `Файл прочитан как «${BackupContainerLabels[container]}», вид: ${BackupKindLabels[kind]}. Энтропия ${entropy.toFixed(2)} бита, строк: ${strings.length}. `;
  if (encryptedLikely) {
    conclusion += 'Данные выглядят зашифрованными или сжатыми. Алгоритм не подтверждён.';
  } else if (compressedLikely) {
    conclusion += 'Данные выглядят сжатыми. Распаковка не выполнялась.';
  } else if (container === BackupContainer.HUAWEI_XML_CONFIG) {
    conclusion += 'Файл текстовый: структуру можно показать, значения секретов скрыты.';
  } else {
    conclusion += 'Формат не подтверждён. Расшифровка не выполнялась.';
  }

  return {
    fileName: name,
    sizeBytes: total,
    sha256,
    container,
    kind,
    entropyBits: entropy,
    entropyBlocks,
    totalBlocks,
    printableRatio,
    headHex: hexOnly(headBytes, 256),
    fields: probes(headBytes),
    strings,
    stringsLimitedToHead: isTruncated,
    deviceHints: hints,
    integrity,
    encryptedLikely,
    compressedLikely,
    findings,
    conclusion,
    decryptAttempted: false,
    truncated: isTruncated,
    base64Wrapped: false,
    containerProfiles: BackupAcquisition.matchProfiles(headBytes, total),
    possibleTlvRecords,
  };
}

export const NvramBackupAnalyzer = {
  async analyzeBytes(name: string, bytes: Uint8Array, truncated = false): Promise<NvramAnalysis> {
    const outer = await analyzeRawBytes(name, bytes, truncated);
    if (outer.error || outer.truncated || outer.container !== BackupContainer.PLAIN_TEXT) {
      return outer;
    }
    const decoded = tryDecodeBase64Bytes(bytes.slice(0, Math.min(bytes.byteLength, TEXT_SCAN_BYTES)));
    if (!decoded) return outer;
    const inner = await analyzeRawBytes(name, decoded, false);
    const wrapperFinding: NvramFinding = {
      title: 'Обёртка base64',
      detail: `Файл — текст base64. Локально декодировано ${decoded.byteLength} байт. ${BackupResearchNotes.BASE64_NOTE}`,
      level: EvidenceLevel.PARTIALLY_CONFIRMED,
      passed: null,
    };
    return {
      ...inner,
      fileName: outer.fileName,
      sizeBytes: outer.sizeBytes,
      sha256: outer.sha256,
      base64Wrapped: true,
      decodedSizeBytes: decoded.byteLength,
      decodedSha256: inner.sha256,
      truncated: outer.truncated,
      findings: [wrapperFinding, ...inner.findings],
      conclusion: `Файл — base64-обёртка (${decoded.byteLength} байт после декодирования). ${inner.conclusion}`,
    };
  },
};
