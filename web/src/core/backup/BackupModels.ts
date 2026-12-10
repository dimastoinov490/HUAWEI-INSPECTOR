import { EvidenceLevel } from '../hilink/EvidenceLevel';

export enum BackupContainer {
  HUAWEI_XML_CONFIG = 'HUAWEI_XML_CONFIG',
  HUAWEI_BINARY_CANDIDATE = 'HUAWEI_BINARY_CANDIDATE',
  GZIP = 'GZIP',
  ZIP = 'ZIP',
  PLAIN_TEXT = 'PLAIN_TEXT',
  UNKNOWN = 'UNKNOWN',
}

export const BackupContainerLabels: Record<BackupContainer, string> = {
  [BackupContainer.HUAWEI_XML_CONFIG]: 'XML-документ (текст)',
  [BackupContainer.HUAWEI_BINARY_CANDIDATE]: 'Двоичный контейнер Huawei (кандидат)',
  [BackupContainer.GZIP]: 'GZIP',
  [BackupContainer.ZIP]: 'ZIP',
  [BackupContainer.PLAIN_TEXT]: 'Обычный текст',
  [BackupContainer.UNKNOWN]: 'Формат не распознан',
};

export enum BackupKind {
  CONFIGURATION_BACKUP = 'CONFIGURATION_BACKUP',
  USER_DATA = 'USER_DATA',
  FIRMWARE_IMAGE = 'FIRMWARE_IMAGE',
  MEMORY_DUMP = 'MEMORY_DUMP',
  UNKNOWN = 'UNKNOWN',
}

export const BackupKindLabels: Record<BackupKind, string> = {
  [BackupKind.CONFIGURATION_BACKUP]: 'Резервная копия конфигурации',
  [BackupKind.USER_DATA]: 'Пользовательские данные',
  [BackupKind.FIRMWARE_IMAGE]: 'Образ прошивки',
  [BackupKind.MEMORY_DUMP]: 'Полный дамп памяти',
  [BackupKind.UNKNOWN]: 'Вид не установлен',
};

export enum IntegrityVerdict {
  CRC32_TRAILER_MATCH = 'CRC32_TRAILER_MATCH',
  CRC32_TRAILER_MISMATCH = 'CRC32_TRAILER_MISMATCH',
  CRC32_PREFIX_MATCH = 'CRC32_PREFIX_MATCH',
  NO_CHECKSUM_FOUND = 'NO_CHECKSUM_FOUND',
  TOO_SMALL = 'TOO_SMALL',
  NOT_EVALUATED = 'NOT_EVALUATED',
}

export const IntegrityVerdictLabels: Record<IntegrityVerdict, string> = {
  [IntegrityVerdict.CRC32_TRAILER_MATCH]: 'CRC32 в конце файла совпадает',
  [IntegrityVerdict.CRC32_TRAILER_MISMATCH]: 'CRC32 в конце файла не совпадает',
  [IntegrityVerdict.CRC32_PREFIX_MATCH]: 'CRC32 в начале файла совпадает',
  [IntegrityVerdict.NO_CHECKSUM_FOUND]: 'Контрольная сумма не найдена',
  [IntegrityVerdict.TOO_SMALL]: 'Файл слишком мал для проверки',
  [IntegrityVerdict.NOT_EVALUATED]: 'Не проверялось',
};

export interface EntropyBlock {
  offset: number;
  sizeBytes: number;
  bits: number;
}

export interface NvramString {
  offset: number;
  encoding: string;
  text: string;
  redacted: boolean;
}

export interface NvramFinding {
  title: string;
  detail: string;
  level: EvidenceLevel;
  passed: boolean | null;
}

export interface NvramFieldProbe {
  offset: number;
  rawHex: string;
  interpretation: string;
}

export interface BackupTlvRecord {
  offset: number;
  type: number;
  length: number;
}

export interface ContainerProfileMatch {
  name: string;
  level: EvidenceLevel;
  detail: string;
}

export interface NvramAnalysis {
  fileName: string;
  sizeBytes: number;
  sha256: string;
  container: BackupContainer;
  kind: BackupKind;
  entropyBits: number;
  entropyBlocks: EntropyBlock[];
  totalBlocks: number;
  printableRatio: number;
  headHex: string;
  fields: NvramFieldProbe[];
  strings: NvramString[];
  stringsLimitedToHead: boolean;
  deviceHints: string[];
  integrity: IntegrityVerdict;
  encryptedLikely: boolean;
  compressedLikely: boolean;
  findings: NvramFinding[];
  conclusion: string;
  decryptAttempted: boolean;
  truncated: boolean;
  error?: string | null;
  base64Wrapped: boolean;
  decodedSizeBytes?: number | null;
  decodedSha256?: string | null;
  containerProfiles: ContainerProfileMatch[];
  possibleTlvRecords: BackupTlvRecord[];
}

export interface BackupEntry {
  id: string;
  fileName: string;
  sizeBytes: number;
  sha256: string;
  importedAtMillis: number;
  note?: string | null;
}

export interface BackupFieldDiff {
  field: string;
  left: string | null;
  right: string | null;
  same: boolean;
}

export interface BackupByteRange {
  offset: number;
  length: number;
  leftHex: string;
  rightHex: string;
}

export interface BackupByteDiffResult {
  comparedBytes: number;
  ranges: BackupByteRange[];
  identicalPrefix: boolean;
  truncated: boolean;
  equalFiles: boolean;
}

export interface BackupComparisonResult {
  leftFileName: string;
  rightFileName: string;
  sizeEqual: boolean;
  shaEqual: boolean;
  fields: BackupFieldDiff[];
  onlyInLeft: string[];
  onlyInRight: string[];
  summary: string;
  warnings: string[];
  compatibilityProven: boolean;
  byteRanges: BackupByteRange[];
  comparedBytes: number;
  byteScanTruncated: boolean;
}

export const BackupResearchNotes = {
  FORMAT_LEVEL_NOTE:
    'Формат nvram.bak: зашифрованный контейнер заявлен пользователем. ' +
    'Алгоритм, ключ и проверка целостности в исходниках WebUI E5576-322 не подтверждены.',

  BASE64_NOTE:
    'По комментариям трёх открытых клиентов HiLink файл nvram.bak — это NVRAM-дамп в base64. ' +
    'Приложение проверяет обёртку локально и, если она есть, разбирает байты после декодирования. ' +
    'Уровень: PARTIALLY CONFIRMED, на E5576-322 не проверено.',

  decryptLevel: EvidenceLevel.NOT_ESTABLISHED,

  restoreBlockReason(): string {
    return (
      'Восстановление из файла не подключено: штатный обработчик импорта и формат не подтверждены. ' +
      'Неверная запись в NVRAM может сделать роутер недоступным.'
    );
  },

  passwordPolicy(): string {
    return (
      'Пароль администратора в приложении не проверяется и не хранится для расшифровки. ' +
      'Приложение не перебирает пароли и не обходит защиту.'
    );
  },

  requiredEvidence(): string[] {
    return [
      'Файл nvram.bak с реального E5576-322 (около 27 КБ) и его SHA-256.',
      'Исходник страницы резервирования WebUI и её JavaScript (обработчик экспорта и импорта).',
      'Ответ роутера на скачивание копии: заголовки, имя файла, размер.',
      'Повторная копия с другим паролем администратора: сравнение покажет, входит ли пароль в ключ.',
      'Две копии с разными настройками: сравнение покажет, какие блоки меняются.',
    ];
  },

  base64Limits(): string[] {
    return [
      'Base64 — это кодирование, а не шифрование. Декодирование не даёт ключ.',
      'После декодирования байты могут быть снова зашифрованы или сжаты.',
      'Совпадение размера с 27 КБ не доказывает тот же формат.',
    ];
  },
};
