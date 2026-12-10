import {
  type BackupByteDiffResult,
  type BackupByteRange,
  type BackupComparisonResult,
  BackupContainerLabels,
  type BackupFieldDiff,
  BackupKindLabels,
  IntegrityVerdictLabels,
  type NvramAnalysis,
} from './BackupModels';

const MAX_SCAN_BYTES = 8 * 1024 * 1024;
const MAX_RANGES = 64;
const MAX_RANGE_BYTES = 32;

export const BackupByteDiff = {
  compare(left: Uint8Array, right: Uint8Array, maxBytes = MAX_SCAN_BYTES): BackupByteDiffResult {
    const maxLen = Math.max(left.byteLength, right.byteLength);
    const limit = Math.min(maxLen, maxBytes);
    const truncatedBySize = maxLen > maxBytes;

    const ranges: BackupByteRange[] = [];
    let currentStart = -1;
    let currentLength = 0;
    let currentLeft: number[] = [];
    let currentRight: number[] = [];
    let equal = true;
    let truncatedByRanges = false;

    const flush = () => {
      if (currentStart < 0) return;
      ranges.push({
        offset: currentStart,
        length: currentLength,
        leftHex: currentLeft.map((b) => (b >= 0 ? b.toString(16).toUpperCase().padStart(2, '0') : '--')).join(' '),
        rightHex: currentRight.map((b) => (b >= 0 ? b.toString(16).toUpperCase().padStart(2, '0') : '--')).join(' '),
      });
      currentStart = -1;
      currentLength = 0;
      currentLeft = [];
      currentRight = [];
    };

    let compared = 0;
    for (let i = 0; i < limit; i++) {
      const a = i < left.byteLength ? left[i] : -1;
      const b = i < right.byteLength ? right[i] : -1;
      if (a === b) {
        flush();
      } else {
        equal = false;
        if (currentStart < 0) {
          if (ranges.length >= MAX_RANGES) {
            truncatedByRanges = true;
            break;
          }
          currentStart = i;
        }
        currentLength++;
        if (currentLeft.length < MAX_RANGE_BYTES) {
          currentLeft.push(a);
          currentRight.push(b);
        }
      }
      compared++;
    }
    flush();

    return {
      comparedBytes: compared,
      ranges,
      identicalPrefix: ranges.length === 0,
      truncated: truncatedBySize || truncatedByRanges,
      equalFiles: equal && !truncatedBySize && !truncatedByRanges,
    };
  },
};

export const BackupComparison = {
  compare(
    left: NvramAnalysis,
    right: NvramAnalysis,
    byteDiff: BackupByteDiffResult | null = null
  ): BackupComparisonResult {
    const fields: BackupFieldDiff[] = [];
    const add = (field: string, a: string | null, b: string | null) => {
      fields.push({ field, left: a, right: b, same: a === b });
    };

    add('Контейнер', BackupContainerLabels[left.container], BackupContainerLabels[right.container]);
    add('Вид', BackupKindLabels[left.kind], BackupKindLabels[right.kind]);
    add('Размер', String(left.sizeBytes), String(right.sizeBytes));
    add('SHA-256', left.sha256, right.sha256);
    add('Энтропия', left.entropyBits.toFixed(2), right.entropyBits.toFixed(2));
    add('Целостность', IntegrityVerdictLabels[left.integrity], IntegrityVerdictLabels[right.integrity]);
    add('Строк', String(left.strings.length), String(right.strings.length));
    add('Идентификаторы', left.deviceHints.join(', ') || 'нет', right.deviceHints.join(', ') || 'нет');
    add('Обёртка base64', left.base64Wrapped ? 'есть' : 'нет', right.base64Wrapped ? 'есть' : 'нет');

    const leftSet = new Set(left.strings.slice(0, 300).map((s) => s.text));
    const rightSet = new Set(right.strings.slice(0, 300).map((s) => s.text));
    const onlyInLeft = Array.from(leftSet).filter((s) => !rightSet.has(s)).slice(0, 20);
    const onlyInRight = Array.from(rightSet).filter((s) => !leftSet.has(s)).slice(0, 20);

    const sizeEqual = left.sizeBytes === right.sizeBytes;
    const shaEqual = Boolean(left.sha256) && left.sha256 === right.sha256;
    const unionCount = new Set([...leftSet, ...rightSet]).size;
    const interCount = Array.from(leftSet).filter((s) => rightSet.has(s)).length;

    let summary = shaEqual
      ? 'Файлы побайтово совпадают (одинаковый SHA-256). '
      : 'Файлы различаются. ';
    summary += sizeEqual ? 'Размер одинаковый. ' : 'Размер разный. ';
    summary += `Различий в строках: ${unionCount - interCount}.`;
    if (byteDiff) {
      summary +=
        byteDiff.ranges.length === 0
          ? ' Побайтовое сравнение: различий нет.'
          : ` Областей различий: ${byteDiff.ranges.length}.`;
    }

    const warnings = [
      'Сравнение не доказывает, что копия подходит для восстановления.',
      'Секретные значения в строках замаскированы до сравнения.',
    ];
    if (byteDiff) {
      warnings.push('Совпадение размеров областей не связывает байты с конкретными настройками.');
      if (byteDiff.truncated) {
        warnings.push('Побайтовое сравнение остановлено на лимите; остаток файлов не сравнивался.');
      }
    }

    return {
      leftFileName: left.fileName,
      rightFileName: right.fileName,
      sizeEqual,
      shaEqual,
      fields,
      onlyInLeft,
      onlyInRight,
      summary,
      warnings,
      compatibilityProven: false,
      byteRanges: byteDiff?.ranges ?? [],
      comparedBytes: byteDiff?.comparedBytes ?? 0,
      byteScanTruncated: byteDiff?.truncated ?? false,
    };
  },
};
