import { EvidenceLevel } from '../hilink/EvidenceLevel';

export enum FirmwarePackageFormat {
  BALONG_BIN = 'BALONG_BIN',
  UNKNOWN = 'UNKNOWN',
}

export const FirmwarePackageFormatLabels: Record<FirmwarePackageFormat, string> = {
  [FirmwarePackageFormat.BALONG_BIN]: 'Balong BIN (A55AAA55)',
  [FirmwarePackageFormat.UNKNOWN]: 'Неизвестный формат',
};

export enum FirmwareCompression {
  NONE = 'NONE',
  ZLIB = 'ZLIB',
  LZMA = 'LZMA',
  UNKNOWN = 'UNKNOWN',
}

export const FirmwareCompressionLabels: Record<FirmwareCompression, string> = {
  [FirmwareCompression.NONE]: 'Без сжатия',
  [FirmwareCompression.ZLIB]: 'zlib (78 DA)',
  [FirmwareCompression.LZMA]: 'LZMA (5D … FF)',
  [FirmwareCompression.UNKNOWN]: 'Не определено',
};

export enum CrcStatus {
  VERIFIED = 'VERIFIED',
  MISMATCH = 'MISMATCH',
  NOT_CHECKED = 'NOT_CHECKED',
  NOT_AVAILABLE = 'NOT_AVAILABLE',
}

export const CrcStatusLabels: Record<CrcStatus, string> = {
  [CrcStatus.VERIFIED]: 'Совпадает',
  [CrcStatus.MISMATCH]: 'Не совпадает',
  [CrcStatus.NOT_CHECKED]: 'Не проверено',
  [CrcStatus.NOT_AVAILABLE]: 'Нет данных',
};

export enum FirmwareVerdict {
  INCOMPATIBLE = 'INCOMPATIBLE',
  UNKNOWN = 'UNKNOWN',
  LIKELY_COMPATIBLE = 'LIKELY_COMPATIBLE',
}

export const FirmwareVerdictLabels: Record<FirmwareVerdict, string> = {
  [FirmwareVerdict.INCOMPATIBLE]: 'Несовместим',
  [FirmwareVerdict.UNKNOWN]: 'Не подтверждено',
  [FirmwareVerdict.LIKELY_COMPATIBLE]: 'Похоже совместим (не доказано)',
};

export enum FirmwareCompatibilityStatus {
  CONFIRMED = 'CONFIRMED',
  PARTIALLY_CONFIRMED = 'PARTIALLY_CONFIRMED',
  LIKELY = 'LIKELY',
  NOT_ESTABLISHED = 'NOT_ESTABLISHED',
  MODEL_MISMATCH = 'MODEL_MISMATCH',
  PLATFORM_MISMATCH = 'PLATFORM_MISMATCH',
  VERSION_UNKNOWN = 'VERSION_UNKNOWN',
  UNKNOWN_FORMAT = 'UNKNOWN_FORMAT',
  DAMAGED = 'DAMAGED',
  INSUFFICIENT_DATA = 'INSUFFICIENT_DATA',
}

export const FirmwareCompatibilityStatusLabels: Record<FirmwareCompatibilityStatus, string> = {
  [FirmwareCompatibilityStatus.CONFIRMED]: 'Совместимость подтверждена',
  [FirmwareCompatibilityStatus.PARTIALLY_CONFIRMED]: 'Совместимость частично подтверждена',
  [FirmwareCompatibilityStatus.LIKELY]: 'Совместимость вероятна, но не доказана',
  [FirmwareCompatibilityStatus.NOT_ESTABLISHED]: 'Совместимость не установлена',
  [FirmwareCompatibilityStatus.MODEL_MISMATCH]: 'Модель не совпадает',
  [FirmwareCompatibilityStatus.PLATFORM_MISMATCH]: 'Платформа не совпадает',
  [FirmwareCompatibilityStatus.VERSION_UNKNOWN]: 'Версия неизвестна',
  [FirmwareCompatibilityStatus.UNKNOWN_FORMAT]: 'Формат неизвестен',
  [FirmwareCompatibilityStatus.DAMAGED]: 'Файл повреждён',
  [FirmwareCompatibilityStatus.INSUFFICIENT_DATA]: 'Недостаточно данных',
};

export interface FirmwareSignatureHit {
  name: string;
  offset: number;
  note: string;
}

export interface FirmwarePartition {
  index: number;
  headerOffset: number;
  headerSizeBytes: number;
  partitionCode: number;
  codeHex: string;
  partitionName: string | null;
  payloadOffset: number;
  payloadSize: number;
  compression: FirmwareCompression;
  versionRaw: string | null;
  platform: string | null;
  firmwareVersion: string | null;
  compatibilityCode: string | null;
  buildDate: string | null;
  buildTime: string | null;
  headerCrc: CrcStatus;
  blockCrc: CrcStatus;
  blocksExpected: number;
  blocksChecked: number;
  blocksMismatched: number;
}

export interface FirmwareSignature {
  present: boolean;
  sizeBytes: number | null;
  note: string;
}

export interface FirmwarePackage {
  format: FirmwarePackageFormat;
  prefixBytes: number;
  dloadId: number | null;
  partitions: FirmwarePartition[];
  tailBytes: number;
  signature: FirmwareSignature;
  platform: string | null;
  firmwareVersion: string | null;
  buildDate: string | null;
  problems: string[];
}

export interface FirmwareFileInfo {
  fileName: string;
  sizeBytes: number;
  sha256: string;
  headHex: string | null;
  analyzedFully: boolean;
  sizeFromMetadata: boolean;
}

export interface FirmwareCheck {
  title: string;
  detail: string;
  level: EvidenceLevel;
  passed: boolean | null;
}

export interface FirmwareAnalysisResult {
  file: FirmwareFileInfo;
  packageInfo: FirmwarePackage | null;
  verdict: FirmwareVerdict;
  verdictReason: string;
  checks: FirmwareCheck[];
  warnings: string[];
  error?: string | null;
  status: FirmwareCompatibilityStatus;
  signatures: FirmwareSignatureHit[];
  sizeKnownFromMetadata: boolean;
}

export interface FirmwareDeviceContext {
  model: string | null;
  firmwareVersion: string | null;
  webUiVersion: string | null;
}

export interface FirmwareHistoryEntry {
  id: number;
  fileName: string;
  sizeBytes: number;
  sha256: string;
  firmwareVersion: string | null;
  platform: string | null;
  verdict: FirmwareVerdict;
  checkedAtMillis: number;
  status: FirmwareCompatibilityStatus;
}

export const FirmwareResearchNotes = {
  ONLINE_CHECK_LEVEL: EvidenceLevel.HYPOTHESIS,
  TRANSFER_LEVEL: EvidenceLevel.NOT_ESTABLISHED,

  onlineUpdateSummary(): string {
    return [
      `Проверка новой версии: POST/GET /api/online-update/check-new-version — ${EvidenceLevel.HYPOTHESIS}.`,
      `Статус обновления: GET /api/online-update/status — ${EvidenceLevel.HYPOTHESIS}.`,
      `Список компонентов: GET /api/online-update/url-list — ${EvidenceLevel.HYPOTHESIS}.`,
      `Локальная передача BIN через WebUI: ${EvidenceLevel.NOT_ESTABLISHED}.`,
      'Передача локальной прошивки в приложении не подключена.',
    ].join('\n');
  },
};
