import {
  CrcStatus,
  FirmwareCompression,
  type FirmwarePackage,
  FirmwarePackageFormat,
  type FirmwarePartition,
  type FirmwareSignature,
} from './FirmwareModels';

export const PREFIX_BYTES = 0x5c;
export const PARTITION_HEADER_BYTES = 98;
export const PARTITION_MAGIC = 0xa55aaa55;

const KNOWN_SIGNATURE_SIZES = new Set([2958, 2694, 1110, 846, 3750]);

const PARTITION_NAMES: Record<number, string> = {
  0x110000: 'Fastboot',
  0x200000: 'M3Boot_R11',
  0x090000: 'Kernel_R11',
  0x220000: 'VxWorks_R11',
  0x590000: 'System',
  0x100000: 'System',
  0x560000: 'WEBUI',
  0x5b0000: 'WEBUI',
  0x570000: 'APP',
  0x5a0000: 'APP',
  0x5c0000: 'CUST',
};

function readU32Le(bytes: Uint8Array, offset: number): number {
  return (
    (bytes[offset] |
      (bytes[offset + 1] << 8) |
      (bytes[offset + 2] << 16) |
      (bytes[offset + 3] << 24)) >>>
    0
  );
}

function readU16Le(bytes: Uint8Array, offset: number): number {
  return (bytes[offset] | (bytes[offset + 1] << 8)) & 0xffff;
}

function readAscii(bytes: Uint8Array, offset: number, length: number): string | null {
  if (offset < 0 || offset + length > bytes.byteLength) return null;
  let end = offset + length;
  for (let i = offset; i < offset + length; i++) {
    if (bytes[i] === 0) {
      end = i;
      break;
    }
  }
  let out = '';
  for (let i = offset; i < end; i++) {
    out += String.fromCharCode(bytes[i] & 0x7f);
  }
  const trimmed = out.trim();
  return trimmed || null;
}

function splitVersion(raw: string | null): [string | null, string | null] {
  if (!raw || !raw.trim()) return [null, null];
  const parts = raw
    .split(':')
    .map((p) => p.trim())
    .filter(Boolean);
  if (parts.length === 0) return [null, null];
  if (parts.length === 1) return [null, parts[0]];
  return [parts[0], parts[1]];
}

function crc16(bytes: Uint8Array, from: number, to: number): number {
  let crc = 0xffff;
  for (let i = from; i < to; i++) {
    crc ^= bytes[i];
    for (let b = 0; b < 8; b++) {
      crc = (crc & 1) !== 0 ? (crc >>> 1) ^ 0x8408 : crc >>> 1;
    }
  }
  return (~crc) & 0xffff;
}

function checkHeaderCrc(bytes: Uint8Array, headerOffset: number): CrcStatus {
  const stored = readU16Le(bytes, headerOffset + 0x5c);
  let crc = 0xffff;
  for (let i = 0; i < PARTITION_HEADER_BYTES; i++) {
    const val = i === 0x5c || i === 0x5d ? 0 : bytes[headerOffset + i];
    crc ^= val;
    for (let b = 0; b < 8; b++) {
      crc = (crc & 1) !== 0 ? (crc >>> 1) ^ 0x8408 : crc >>> 1;
    }
  }
  crc = (~crc) & 0xffff;
  return crc === stored ? CrcStatus.VERIFIED : CrcStatus.MISMATCH;
}

function checkBlockCrc(
  bytes: Uint8Array,
  tableOffset: number,
  imageOffset: number,
  payloadSize: number,
  blockSize: number
): { status: CrcStatus; checked: number; mismatched: number } {
  const blocks = Math.floor((payloadSize + blockSize - 1) / blockSize);
  let mismatched = 0;
  for (let i = 0; i < blocks; i++) {
    const start = imageOffset + i * blockSize;
    const end = Math.min(imageOffset + payloadSize, start + blockSize);
    const computed = crc16(bytes, start, end);
    const stored = readU16Le(bytes, tableOffset + i * 2);
    if (computed !== stored) mismatched++;
  }
  return {
    status: mismatched === 0 ? CrcStatus.VERIFIED : CrcStatus.MISMATCH,
    checked: blocks,
    mismatched,
  };
}

function detectCompression(bytes: Uint8Array, offset: number, size: number): FirmwareCompression {
  if (size < 2 || offset + 2 > bytes.byteLength) return FirmwareCompression.UNKNOWN;
  const b0 = bytes[offset];
  const b1 = bytes[offset + 1];
  if (b0 === 0x78 && b1 === 0xda) return FirmwareCompression.ZLIB;
  if (b0 === 0x5d && size >= 13 && offset + 13 <= bytes.byteLength) {
    let allFf = true;
    for (let i = 5; i <= 12; i++) {
      if (bytes[offset + i] !== 0xff) {
        allFf = false;
        break;
      }
    }
    if (allFf) return FirmwareCompression.LZMA;
  }
  return FirmwareCompression.NONE;
}

function detectSignature(tailBytes: number): FirmwareSignature {
  if (KNOWN_SIGNATURE_SIZES.has(tailBytes)) {
    return {
      present: true,
      sizeBytes: tailBytes,
      note:
        'Хвост совпадает по размеру с известным блоком подписи balongflash. ' +
        'Подпись не проверена: ключ и алгоритм для E5576-322 не подтверждены.',
    };
  }
  return {
    present: false,
    sizeBytes: null,
    note:
      tailBytes === 0
        ? 'После последнего раздела нет данных: блок подписи не найден.'
        : `Хвост ${tailBytes} байт не совпадает с известными размерами блока подписи. Наличие подписи не установлено.`,
  };
}

function unknownPackage(problems: string[]): FirmwarePackage {
  return {
    format: FirmwarePackageFormat.UNKNOWN,
    prefixBytes: PREFIX_BYTES,
    dloadId: null,
    partitions: [],
    tailBytes: 0,
    signature: {
      present: false,
      sizeBytes: null,
      note: 'Формат не распознан, блок подписи не определён.',
    },
    platform: null,
    firmwareVersion: null,
    buildDate: null,
    problems,
  };
}

export const FirmwareBinParser = {
  PREFIX_BYTES,
  PARTITION_HEADER_BYTES,
  PARTITION_MAGIC,

  parse(bytes: Uint8Array): FirmwarePackage {
    const problems: string[] = [];
    if (bytes.byteLength < PREFIX_BYTES + PARTITION_HEADER_BYTES) {
      return unknownPackage([`Файл короче заголовка контейнера (${bytes.byteLength} байт).`]);
    }

    const magic = readU32Le(bytes, PREFIX_BYTES);
    if (magic !== PARTITION_MAGIC) {
      return unknownPackage([
        `Сигнатура 0xA55AAA55 не найдена по смещению ${PREFIX_BYTES} (найдено 0x${magic.toString(16).toUpperCase().padStart(8, '0')}).`,
      ]);
    }

    const dloadId = bytes[0];
    const partitions: FirmwarePartition[] = [];
    let offset = PREFIX_BYTES;
    let tailStart = bytes.byteLength;

    while (offset + PARTITION_HEADER_BYTES <= bytes.byteLength) {
      if (readU32Le(bytes, offset) !== PARTITION_MAGIC) {
        tailStart = offset;
        break;
      }
      const headerSize = readU32Le(bytes, offset + 4);
      const payloadSize = readU32Le(bytes, offset + 0x18);
      const blockSize = readU16Le(bytes, offset + 0x5e);

      if (headerSize < PARTITION_HEADER_BYTES) {
        problems.push(`Раздел ${partitions.length}: размер заголовка ${headerSize} меньше 98.`);
        tailStart = offset;
        break;
      }
      const imageOffset = offset + headerSize;
      const imageEnd = imageOffset + payloadSize;
      if (payloadSize <= 0 || imageEnd > bytes.byteLength) {
        problems.push(`Раздел ${partitions.length}: размер данных ${payloadSize} выходит за конец файла.`);
        tailStart = offset;
        break;
      }

      const headerCrc = checkHeaderCrc(bytes, offset);
      const blockTableBytes = headerSize - PARTITION_HEADER_BYTES;
      const blocksExpected = blockSize > 0 ? Math.floor((payloadSize + blockSize - 1) / blockSize) : 0;
      const blockResult =
        blockSize > 0 && blockTableBytes === blocksExpected * 2
          ? checkBlockCrc(bytes, offset + PARTITION_HEADER_BYTES, imageOffset, payloadSize, blockSize)
          : { status: CrcStatus.NOT_AVAILABLE, checked: 0, mismatched: 0 };

      const versionRaw = readAscii(bytes, offset + 0x3c, 32);
      const [platform, fwVer] = splitVersion(versionRaw);
      const code = readU32Le(bytes, offset + 0x14);

      partitions.push({
        index: partitions.length,
        headerOffset: offset,
        headerSizeBytes: headerSize,
        partitionCode: code,
        codeHex: `0x${code.toString(16).toUpperCase().padStart(6, '0')}`,
        partitionName: PARTITION_NAMES[code] ?? null,
        payloadOffset: imageOffset,
        payloadSize,
        compression: detectCompression(bytes, imageOffset, payloadSize),
        versionRaw,
        platform,
        firmwareVersion: fwVer,
        compatibilityCode: readAscii(bytes, offset + 0x0c, 8),
        buildDate: readAscii(bytes, offset + 0x1c, 16),
        buildTime: readAscii(bytes, offset + 0x2c, 16),
        headerCrc,
        blockCrc: blockResult.status,
        blocksExpected,
        blocksChecked: blockResult.checked,
        blocksMismatched: blockResult.mismatched,
      });

      const next = imageEnd + ((4 - (imageEnd % 4)) % 4);
      if (next <= offset) {
        problems.push(`Раздел ${partitions.length - 1}: нулевой шаг цепочки, разбор остановлен.`);
        tailStart = imageEnd;
        break;
      }
      offset = next;
      tailStart = offset;
    }

    if (partitions.length === 0) {
      problems.push('Разделы не найдены.');
    }

    const tailBytes = Math.max(0, bytes.byteLength - tailStart);
    return {
      format: FirmwarePackageFormat.BALONG_BIN,
      prefixBytes: PREFIX_BYTES,
      dloadId,
      partitions,
      tailBytes,
      signature: detectSignature(tailBytes),
      platform: partitions.find((p) => p.platform)?.platform ?? null,
      firmwareVersion: partitions.find((p) => p.firmwareVersion)?.firmwareVersion ?? null,
      buildDate: partitions.find((p) => p.buildDate)?.buildDate ?? null,
      problems,
    };
  },
};
