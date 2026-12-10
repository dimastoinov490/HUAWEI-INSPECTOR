import { EvidenceLevel } from '../hilink/EvidenceLevel';
import { FirmwareBinParser } from './FirmwareBinParser';
import {
  FirmwareCompatibilityEvaluator,
  normalizeFirmwareModel,
} from './FirmwareCompatibility';
import {
  CrcStatus,
  CrcStatusLabels,
  type FirmwareAnalysisResult,
  type FirmwareCheck,
  FirmwareCompatibilityStatus,
  type FirmwareDeviceContext,
  type FirmwarePackage,
  FirmwarePackageFormat,
  FirmwarePackageFormatLabels,
  FirmwareVerdict,
} from './FirmwareModels';
import { FirmwareSignatures } from './FirmwareSignatures';

export const MAX_ANALYSIS_BYTES = 128 * 1024 * 1024;
export const SIGNATURE_SCAN_BYTES = 1024 * 1024;
const HEAD_DUMP_BYTES = 512;

export async function sha256HexBytes(bytes: Uint8Array): Promise<string> {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  const digest = await crypto.subtle.digest('SHA-256', copy.buffer);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export function formatHexDump(bytes: Uint8Array, limit = HEAD_DUMP_BYTES): string {
  const shown = Math.min(bytes.byteLength, limit);
  if (shown === 0) return 'Файл пуст.';
  const lines: string[] = [];
  for (let offset = 0; offset < shown; offset += 16) {
    const end = Math.min(offset + 16, shown);
    const hexParts: string[] = [];
    let ascii = '';
    for (let i = offset; i < end; i++) {
      const v = bytes[i];
      hexParts.push(v.toString(16).toUpperCase().padStart(2, '0'));
      ascii += v >= 32 && v <= 126 ? String.fromCharCode(v) : '.';
    }
    const pad = '   '.repeat(offset + 16 - end);
    lines.push(`${offset.toString(16).toUpperCase().padStart(8, '0')}  ${hexParts.join(' ')} ${pad} ${ascii}`);
  }
  if (bytes.byteLength > shown) {
    lines.push(`… показано ${shown} из ${bytes.byteLength} байт`);
  }
  return lines.join('\n');
}

function numbers(val: string): number[] {
  return (val.match(/\d+/g) ?? []).map((n) => parseInt(n, 10));
}

export function compareFirmwareVersions(left: string, right: string): number {
  const a = numbers(left);
  const b = numbers(right);
  const len = Math.max(a.length, b.length);
  for (let i = 0; i < len; i++) {
    const l = a[i] ?? 0;
    const r = b[i] ?? 0;
    if (l !== r) return l - r;
  }
  return 0;
}

const KNOWN_E5576_PLATFORMS = new Set(['BV7R11HS', 'BV7R11']);
const MODEL_RE = /E\d{4}-\d{2,3}/i;

function checkCompatibility(
  fileName: string,
  packageInfo: FirmwarePackage,
  device: FirmwareDeviceContext
): { verdict: FirmwareVerdict; checks: FirmwareCheck[]; warnings: string[] } {
  const checks: FirmwareCheck[] = [];
  const warnings: string[] = [];
  let incompatible = false;

  checks.push({
    title: 'Размер файла',
    detail: `${packageInfo.partitions.length} раздел(ов), хвост ${packageInfo.tailBytes} байт.`,
    level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
    passed: true,
  });

  if (packageInfo.format === FirmwarePackageFormat.UNKNOWN) {
    checks.push({
      title: 'Структура пакета',
      detail: packageInfo.problems.join(' ').trim() || 'Формат не распознан.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: false,
    });
    return { verdict: FirmwareVerdict.UNKNOWN, checks, warnings };
  }

  checks.push({
    title: 'Структура пакета',
    detail: `${FirmwarePackageFormatLabels[packageInfo.format]}, ${packageInfo.partitions.length} раздел(ов), сигнатура 0xA55AAA55 на смещении ${packageInfo.prefixBytes}.`,
    level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
    passed: true,
  });

  const crcProblems = packageInfo.partitions.filter(
    (p) => p.headerCrc === CrcStatus.MISMATCH || p.blockCrc === CrcStatus.MISMATCH
  );
  checks.push({
    title: 'Контрольные суммы CRC-16',
    detail:
      crcProblems.length === 0
        ? 'Заголовки и блоки данных совпадают с таблицами CRC.'
        : `Не совпадают: ${crcProblems
            .map((p) => `раздел ${p.index} (${CrcStatusLabels[p.headerCrc]}/${CrcStatusLabels[p.blockCrc]})`)
            .join(', ')}`,
    level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
    passed: crcProblems.length === 0,
  });
  if (crcProblems.length > 0) {
    incompatible = true;
    warnings.push('CRC не совпадает: файл повреждён или изменён после сборки.');
  }

  const modelInName = MODEL_RE.exec(fileName)?.[0]?.toUpperCase() ?? null;
  const deviceModel = normalizeFirmwareModel(device.model);
  let modelCheck: FirmwareCheck;
  if (!deviceModel) {
    modelCheck = {
      title: 'Модель устройства',
      detail: 'Модель роутера не определена. Совместимость проверить нельзя.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: null,
    };
  } else if (!modelInName) {
    modelCheck = {
      title: 'Модель в имени файла',
      detail:
        'Имя файла не содержит модель вида E5576-322. Идентификатор модели внутри контейнера не подтверждён.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: null,
    };
  } else if (modelInName === deviceModel) {
    modelCheck = {
      title: 'Модель в имени файла',
      detail: `Имя файла: ${modelInName}, роутер: ${deviceModel}. Имя файла — не подпись.`,
      level: EvidenceLevel.HYPOTHESIS,
      passed: true,
    };
  } else {
    incompatible = true;
    modelCheck = {
      title: 'Модель в имени файла',
      detail: `Имя файла: ${modelInName}, роутер: ${deviceModel}.`,
      level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
      passed: false,
    };
  }
  checks.push(modelCheck);
  if (modelCheck.passed === false) {
    warnings.push('Файл относится к другой модели. Установка может вывести роутер из строя.');
  }

  const platform = packageInfo.platform;
  let platformCheck: FirmwareCheck;
  if (!platform) {
    platformCheck = {
      title: 'Платформа',
      detail: 'Поле платформы пустое. Совместимость платформы не установлена.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: null,
    };
  } else if (KNOWN_E5576_PLATFORMS.has(platform)) {
    platformCheck = {
      title: 'Платформа',
      detail: `Платформа ${platform} совпадает с известной для семейства E5576. Связь E5576-322 с этой платформой — гипотеза сообщества.`,
      level: EvidenceLevel.HYPOTHESIS,
      passed: true,
    };
  } else {
    incompatible = true;
    platformCheck = {
      title: 'Платформа',
      detail: `Платформа файла: ${platform}. Для E5576 ожидается ${Array.from(KNOWN_E5576_PLATFORMS).join('/')}.`,
      level: EvidenceLevel.HYPOTHESIS,
      passed: false,
    };
  }
  checks.push(platformCheck);

  const packageVersion = packageInfo.firmwareVersion;
  let versionCheck: FirmwareCheck;
  if (!packageVersion) {
    versionCheck = {
      title: 'Версия прошивки',
      detail: 'Версия в контейнере не найдена.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: null,
    };
  } else if (!device.firmwareVersion) {
    versionCheck = {
      title: 'Версия прошивки',
      detail: `Версия файла: ${packageVersion}. Версия роутера не определена.`,
      level: EvidenceLevel.HYPOTHESIS,
      passed: null,
    };
  } else {
    const cmp = compareFirmwareVersions(packageVersion, device.firmwareVersion);
    if (cmp > 0) {
      versionCheck = {
        title: 'Версия прошивки',
        detail: `${packageVersion} выше установленной ${device.firmwareVersion}.`,
        level: EvidenceLevel.HYPOTHESIS,
        passed: true,
      };
    } else if (cmp === 0) {
      warnings.push('Версия файла равна установленной. Смысл повторной установки не установлен.');
      versionCheck = {
        title: 'Версия прошивки',
        detail: `${packageVersion} совпадает с установленной ${device.firmwareVersion}.`,
        level: EvidenceLevel.HYPOTHESIS,
        passed: null,
      };
    } else {
      warnings.push('Откат на старую версию не подтверждён. Роутер может отклонить файл.');
      versionCheck = {
        title: 'Версия прошивки',
        detail: `${packageVersion} ниже установленной ${device.firmwareVersion}. Ограничение отката не установлено.`,
        level: EvidenceLevel.NOT_ESTABLISHED,
        passed: null,
      };
    }
  }
  checks.push(versionCheck);

  checks.push({
    title: 'Цифровая подпись',
    detail: packageInfo.signature.note,
    level: packageInfo.signature.present ? EvidenceLevel.HYPOTHESIS : EvidenceLevel.NOT_ESTABLISHED,
    passed: packageInfo.signature.present ? null : false,
  });
  if (!packageInfo.signature.present) {
    warnings.push('Блок подписи не найден. Установка такого файла не подтверждена.');
  }

  checks.push({
    title: 'Способ установки',
    detail: 'Локальная передача BIN через WebUI не подтверждена. Приложение не отправляет файл.',
    level: EvidenceLevel.NOT_ESTABLISHED,
    passed: null,
  });

  for (const p of packageInfo.problems) {
    if (p.trim()) warnings.push(p);
  }

  const verdict = incompatible
    ? FirmwareVerdict.INCOMPATIBLE
    : packageInfo.signature.present &&
        modelCheck.passed === true &&
        platformCheck.passed === true &&
        versionCheck.passed === true &&
        crcProblems.length === 0 &&
        packageInfo.partitions.length > 0
      ? FirmwareVerdict.LIKELY_COMPATIBLE
      : FirmwareVerdict.UNKNOWN;

  return { verdict, checks, warnings: Array.from(new Set(warnings)) };
}

export const FirmwareAnalyzer = {
  async analyze(
    fileName: string,
    bytes: Uint8Array,
    device: FirmwareDeviceContext
  ): Promise<FirmwareAnalysisResult> {
    const size = bytes.byteLength;
    const sha256 = await sha256HexBytes(bytes);
    const file = {
      fileName,
      sizeBytes: size,
      sha256,
      headHex: size === 0 ? null : formatHexDump(bytes),
      analyzedFully: true,
      sizeFromMetadata: true,
    };

    if (size === 0) {
      return {
        file,
        packageInfo: null,
        verdict: FirmwareVerdict.UNKNOWN,
        verdictReason: 'Пустой файл. Структура не определена, совместимость не доказана.',
        checks: [
          {
            title: 'Структура пакета',
            detail: 'Файл пуст, разбор невозможен.',
            level: EvidenceLevel.NOT_ESTABLISHED,
            passed: false,
          },
        ],
        warnings: [],
        error: 'Файл пуст.',
        status: FirmwareCompatibilityStatus.DAMAGED,
        signatures: [],
        sizeKnownFromMetadata: true,
      };
    }

    if (size > MAX_ANALYSIS_BYTES) {
      return {
        file: { ...file, analyzedFully: false },
        packageInfo: null,
        verdict: FirmwareVerdict.UNKNOWN,
        verdictReason: `Файл больше ${MAX_ANALYSIS_BYTES} байт. Разбор не выполнен.`,
        checks: [
          {
            title: 'Размер файла',
            detail: `Файл ${size} байт превышает безопасный лимит чтения.`,
            level: EvidenceLevel.NOT_ESTABLISHED,
            passed: false,
          },
        ],
        warnings: ['Увеличьте лимит только после проверки размера файла вручную.'],
        error: 'Файл слишком большой для разбора.',
        status: FirmwareCompatibilityStatus.INSUFFICIENT_DATA,
        signatures: [],
        sizeKnownFromMetadata: true,
      };
    }

    const packageInfo = FirmwareBinParser.parse(bytes);
    const compatibility = checkCompatibility(fileName, packageInfo, device);
    const signatures = FirmwareSignatures.scan(bytes, 0, Math.min(size, SIGNATURE_SCAN_BYTES));
    const report = FirmwareCompatibilityEvaluator.evaluate({
      fileName,
      fileSizeBytes: size,
      packageInfo,
      device,
      signatures,
      analyzedFully: true,
    });

    return {
      file,
      packageInfo,
      verdict: compatibility.verdict,
      verdictReason: report.reason,
      checks: compatibility.checks,
      warnings: compatibility.warnings,
      status: report.status,
      signatures,
      sizeKnownFromMetadata: true,
    };
  },
};
