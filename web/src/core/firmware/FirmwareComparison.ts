import {
  type CrcStatus,
  type FirmwareAnalysisResult,
  FirmwarePackageFormatLabels,
  FirmwareVerdictLabels,
} from './FirmwareModels';

export enum ComparisonStatus {
  SAME = 'SAME',
  DIFFERENT = 'DIFFERENT',
  UNKNOWN = 'UNKNOWN',
}

export const ComparisonStatusLabels: Record<ComparisonStatus, string> = {
  [ComparisonStatus.SAME]: 'Совпадает',
  [ComparisonStatus.DIFFERENT]: 'Отличается',
  [ComparisonStatus.UNKNOWN]: 'Нет данных',
};

export interface FirmwareFieldDiff {
  field: string;
  left: string | null;
  right: string | null;
  status: ComparisonStatus;
}

export interface FirmwarePartitionDiff {
  code: string;
  leftSize: number | null;
  rightSize: number | null;
  leftCrc: CrcStatus | null;
  rightCrc: CrcStatus | null;
  status: ComparisonStatus;
}

export interface FirmwareComparisonResult {
  leftFileName: string;
  rightFileName: string;
  fields: FirmwareFieldDiff[];
  partitions: FirmwarePartitionDiff[];
  onlyInLeft: string[];
  onlyInRight: string[];
  summary: string;
  warnings: string[];
  compatibilityProven: boolean;
}

function fieldDiff(field: string, left: string | null | undefined, right: string | null | undefined): FirmwareFieldDiff {
  const l = left ?? null;
  const r = right ?? null;
  const status =
    l === null && r === null
      ? ComparisonStatus.SAME
      : l === null || r === null
        ? ComparisonStatus.UNKNOWN
        : l === r
          ? ComparisonStatus.SAME
          : ComparisonStatus.DIFFERENT;
  return { field, left: l, right: r, status };
}

export const FirmwareComparison = {
  compare(left: FirmwareAnalysisResult, right: FirmwareAnalysisResult): FirmwareComparisonResult {
    const lp = left.packageInfo;
    const rp = right.packageInfo;

    const fields: FirmwareFieldDiff[] = [
      fieldDiff('Размер файла', String(left.file.sizeBytes), String(right.file.sizeBytes)),
      fieldDiff('SHA-256', left.file.sha256, right.file.sha256),
      fieldDiff(
        'Формат',
        lp ? FirmwarePackageFormatLabels[lp.format] : null,
        rp ? FirmwarePackageFormatLabels[rp.format] : null
      ),
      fieldDiff('Платформа', lp?.platform, rp?.platform),
      fieldDiff('Версия', lp?.firmwareVersion, rp?.firmwareVersion),
      fieldDiff('Дата сборки', lp?.buildDate, rp?.buildDate),
      fieldDiff(
        'Разделов',
        lp ? String(lp.partitions.length) : null,
        rp ? String(rp.partitions.length) : null
      ),
      fieldDiff(
        'Блок подписи',
        lp?.signature.sizeBytes != null ? String(lp.signature.sizeBytes) : 'нет',
        rp?.signature.sizeBytes != null ? String(rp.signature.sizeBytes) : 'нет'
      ),
      fieldDiff('Итог проверки', FirmwareVerdictLabels[left.verdict], FirmwareVerdictLabels[right.verdict]),
    ];

    const leftParts = new Map((lp?.partitions ?? []).map((p) => [p.partitionCode, p]));
    const rightParts = new Map((rp?.partitions ?? []).map((p) => [p.partitionCode, p]));
    const codes = Array.from(new Set([...leftParts.keys(), ...rightParts.keys()])).sort((a, b) => a - b);

    const partitions: FirmwarePartitionDiff[] = codes.map((code) => {
      const a = leftParts.get(code);
      const b = rightParts.get(code);
      return {
        code: `0x${code.toString(16).toUpperCase().padStart(6, '0')}`,
        leftSize: a?.payloadSize ?? null,
        rightSize: b?.payloadSize ?? null,
        leftCrc: a?.blockCrc ?? null,
        rightCrc: b?.blockCrc ?? null,
        status:
          !a || !b
            ? ComparisonStatus.DIFFERENT
            : a.payloadSize === b.payloadSize &&
                a.compression === b.compression &&
                a.blockCrc === b.blockCrc
              ? ComparisonStatus.SAME
              : ComparisonStatus.DIFFERENT,
      };
    });

    const onlyInLeft = Array.from(leftParts.keys())
      .filter((c) => !rightParts.has(c))
      .map((c) => `0x${c.toString(16).toUpperCase().padStart(6, '0')}`);
    const onlyInRight = Array.from(rightParts.keys())
      .filter((c) => !leftParts.has(c))
      .map((c) => `0x${c.toString(16).toUpperCase().padStart(6, '0')}`);

    const diffFields = fields.filter((f) => f.status === ComparisonStatus.DIFFERENT).length;
    const diffParts = partitions.filter((p) => p.status === ComparisonStatus.DIFFERENT).length;

    const summary =
      left.file.sha256 === right.file.sha256
        ? 'Файлы идентичны по SHA-256.'
        : diffFields === 0 && diffParts === 0 && onlyInLeft.length === 0 && onlyInRight.length === 0
          ? 'Метаданные и разделы совпадают, но SHA-256 различается: содержимое файлов не одинаково.'
          : `Различаются полей: ${diffFields}, разделов: ${diffParts}, только слева: ${onlyInLeft.length}, только справа: ${onlyInRight.length}.`;

    const warnings: string[] = ['Совпадение структуры не доказывает совместимость с E5576-322.'];
    if (left.verdict !== right.verdict) {
      warnings.push(
        `Итоговые проверки файлов различаются: ${FirmwareVerdictLabels[left.verdict]} / ${FirmwareVerdictLabels[right.verdict]}.`
      );
    }
    if (left.file.sha256 === right.file.sha256 && left.file.fileName !== right.file.fileName) {
      warnings.push('Файлы одинаковы по содержимому, но названы по-разному.');
    }

    return {
      leftFileName: left.file.fileName,
      rightFileName: right.file.fileName,
      fields,
      partitions,
      onlyInLeft,
      onlyInRight,
      summary,
      warnings,
      compatibilityProven: false,
    };
  },
};
