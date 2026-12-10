import { EvidenceLevel } from '../hilink/EvidenceLevel';
import {
  CrcStatus,
  type FirmwareCheck,
  FirmwareCompatibilityStatus,
  type FirmwareDeviceContext,
  type FirmwarePackage,
  FirmwarePackageFormat,
  FirmwarePackageFormatLabels,
  type FirmwareSignatureHit,
} from './FirmwareModels';

export interface CompatibilityReport {
  status: FirmwareCompatibilityStatus;
  reason: string;
  checks: FirmwareCheck[];
  warnings: string[];
  installAllowed: boolean;
  installBlockReason: string;
}

export const INSTALL_BLOCK_REASON =
  'Установка заблокирована: способ передачи файла и проверка подписи для E5576-322 не подтверждены.';

const MODEL_RE = /E\d{4}-\d{3}(?!\d)/i;

export function normalizeFirmwareModel(raw: string | null | undefined): string | null {
  const text = raw?.trim().toUpperCase();
  if (!text) return null;
  const m = MODEL_RE.exec(text);
  return m ? m[0].toUpperCase() : text;
}

export function platformsOfModel(model: string | null | undefined): string[] {
  const normalized = normalizeFirmwareModel(model);
  if (!normalized) return [];
  if (normalized.startsWith('E5576-')) return ['BV7R11HS', 'BV7R11'];
  return [];
}

export const FirmwareCompatibilityEvaluator = {
  evaluate(params: {
    fileName: string;
    fileSizeBytes: number | null;
    packageInfo: FirmwarePackage | null;
    device: FirmwareDeviceContext;
    signatures?: FirmwareSignatureHit[];
    analyzedFully?: boolean;
  }): CompatibilityReport {
    const {
      fileName,
      fileSizeBytes,
      packageInfo,
      device,
      signatures = [],
      analyzedFully = true,
    } = params;

    const checks: FirmwareCheck[] = [];
    const warnings: string[] = [];

    if (fileSizeBytes === 0) {
      return {
        status: FirmwareCompatibilityStatus.DAMAGED,
        reason: 'Файл пуст. Разбор невозможен.',
        checks: [
          {
            title: 'Размер файла',
            detail: '0 байт.',
            level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
            passed: false,
          },
        ],
        warnings: [],
        installAllowed: false,
        installBlockReason: INSTALL_BLOCK_REASON,
      };
    }

    checks.push({
      title: 'Размер файла',
      detail:
        fileSizeBytes === null
          ? 'Размер в метаданных отсутствует. Файл прочитан потоком.'
          : `${fileSizeBytes} байт.`,
      level:
        fileSizeBytes === null
          ? EvidenceLevel.NOT_ESTABLISHED
          : EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
      passed: fileSizeBytes !== null,
    });

    if (signatures.length > 0) {
      checks.push({
        title: 'Найденные сигнатуры',
        detail: signatures
          .slice(0, 8)
          .map((s) => `${s.name} @ ${s.offset}`)
          .join(', '),
        level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
        passed: true,
      });
    }

    if (!packageInfo || packageInfo.format === FirmwarePackageFormat.UNKNOWN) {
      checks.push({
        title: 'Структура пакета',
        detail: packageInfo?.problems.join(' ').trim() || 'Формат не распознан.',
        level: EvidenceLevel.NOT_ESTABLISHED,
        passed: false,
      });
      return {
        status: FirmwareCompatibilityStatus.UNKNOWN_FORMAT,
        reason: 'Формат контейнера не распознан. Неизвестный формат не считается совместимым.',
        checks,
        warnings,
        installAllowed: false,
        installBlockReason: INSTALL_BLOCK_REASON,
      };
    }

    checks.push({
      title: 'Структура пакета',
      detail: `${FirmwarePackageFormatLabels[packageInfo.format]}, разделов: ${packageInfo.partitions.length}.`,
      level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
      passed: packageInfo.partitions.length > 0,
    });

    const crcProblem = packageInfo.partitions.some(
      (p) => p.headerCrc === CrcStatus.MISMATCH || p.blockCrc === CrcStatus.MISMATCH
    );
    checks.push({
      title: 'Контрольные суммы',
      detail: crcProblem
        ? 'CRC заголовка или блоков не совпадает.'
        : 'CRC заголовков и блоков совпадают.',
      level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
      passed: !crcProblem,
    });
    if (crcProblem) {
      return {
        status: FirmwareCompatibilityStatus.DAMAGED,
        reason: 'Файл повреждён: CRC не совпадает. Такой файл нельзя считать совместимым.',
        checks,
        warnings: ['CRC не совпадает. Файл изменён после сборки или скачан с ошибкой.'],
        installAllowed: false,
        installBlockReason: INSTALL_BLOCK_REASON,
      };
    }

    const reportedModel = normalizeFirmwareModel(device.model);
    const modelInName = MODEL_RE.exec(fileName)?.[0]?.toUpperCase() ?? null;
    let modelCheck: FirmwareCheck;
    if (!reportedModel) {
      modelCheck = {
        title: 'Модель устройства',
        detail: 'Модель роутера не определена: сравнивать не с чем.',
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
    } else if (modelInName === reportedModel) {
      modelCheck = {
        title: 'Модель в имени файла',
        detail: `Имя файла: ${modelInName}, роутер: ${reportedModel}. Имя файла не является подписью.`,
        level: EvidenceLevel.HYPOTHESIS,
        passed: true,
      };
    } else {
      modelCheck = {
        title: 'Модель в имени файла',
        detail: `Имя файла: ${modelInName}, роутер: ${reportedModel}.`,
        level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
        passed: false,
      };
    }
    checks.push(modelCheck);
    if (modelCheck.passed === false) {
      return {
        status: FirmwareCompatibilityStatus.MODEL_MISMATCH,
        reason: `Файл относится к другой модели (${modelInName}). Установка может вывести роутер из строя.`,
        checks,
        warnings: ['Совместимые модели не взаимозаменяемы, даже на общей платформе.'],
        installAllowed: false,
        installBlockReason: INSTALL_BLOCK_REASON,
      };
    }

    const expectedPlatforms = platformsOfModel(reportedModel ?? device.model);
    const filePlatform = packageInfo.platform;
    let platformCheck: FirmwareCheck;
    if (!filePlatform || expectedPlatforms.length === 0) {
      platformCheck = {
        title: 'Платформа',
        detail: `Платформа файла: ${filePlatform ?? 'не найдена'}, ожидаемая для устройства: ${expectedPlatforms.join('/') || 'не определена'}.`,
        level: EvidenceLevel.NOT_ESTABLISHED,
        passed: null,
      };
    } else if (expectedPlatforms.some((p) => p.toLowerCase() === filePlatform.toLowerCase())) {
      platformCheck = {
        title: 'Платформа',
        detail: `Платформа файла: ${filePlatform}. Для семейства E5576 ожидается ${expectedPlatforms.join('/')}; связь E5576-322 с этой платформой — гипотеза.`,
        level: EvidenceLevel.HYPOTHESIS,
        passed: true,
      };
    } else {
      platformCheck = {
        title: 'Платформа',
        detail: `Платформа файла: ${filePlatform}, ожидается ${expectedPlatforms.join('/')}.`,
        level: EvidenceLevel.HYPOTHESIS,
        passed: false,
      };
    }
    checks.push(platformCheck);
    if (platformCheck.passed === false) {
      return {
        status: FirmwareCompatibilityStatus.PLATFORM_MISMATCH,
        reason: 'Платформа файла не совпадает с платформой устройства.',
        checks,
        warnings: ['Прошивка другой платформы не устанавливается на это устройство.'],
        installAllowed: false,
        installBlockReason: INSTALL_BLOCK_REASON,
      };
    }

    const sig = packageInfo.signature;
    checks.push({
      title: 'Цифровая подпись',
      detail: sig.present
        ? `Хвостовой блок ${sig.sizeBytes} байт. Содержимое не проверено: ключ E5576-322 неизвестен.`
        : 'Блок подписи не найден.',
      level: EvidenceLevel.NOT_ESTABLISHED,
      passed: null,
    });
    warnings.push('Подпись не проверена, поэтому полная совместимость не подтверждается.');

    if (!analyzedFully) {
      warnings.push('Прочитана только часть файла: CRC и разделы не проверены.');
      return {
        status: FirmwareCompatibilityStatus.INSUFFICIENT_DATA,
        reason: 'Файл прочитан не полностью. Совместимость не установлена.',
        checks,
        warnings,
        installAllowed: false,
        installBlockReason: INSTALL_BLOCK_REASON,
      };
    }

    const version = packageInfo.firmwareVersion;
    const currentVersion = device.firmwareVersion;
    if (version && currentVersion) {
      checks.push({
        title: 'Версия',
        detail:
          version === currentVersion
            ? `Версия в файле совпадает с установленной (${version}).`
            : `Версия в файле: ${version}, установлена: ${currentVersion}.`,
        level: EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE,
        passed: version !== currentVersion,
      });
      if (version === currentVersion) {
        warnings.push('Такая версия уже установлена. Обновление ничего не изменит.');
      }
    } else {
      checks.push({
        title: 'Версия',
        detail: `Версия файла: ${version ?? 'не найдена'}, установленная: ${currentVersion ?? 'не определена'}.`,
        level: EvidenceLevel.NOT_ESTABLISHED,
        passed: null,
      });
    }

    const modelProven = modelCheck.passed === true;
    const status =
      modelProven && version && sig.present
        ? FirmwareCompatibilityStatus.PARTIALLY_CONFIRMED
        : modelProven && version
          ? FirmwareCompatibilityStatus.NOT_ESTABLISHED
          : FirmwareCompatibilityStatus.INSUFFICIENT_DATA;

    const reason =
      status === FirmwareCompatibilityStatus.PARTIALLY_CONFIRMED
        ? 'Контейнер цел, модель и версия совпадают с устройством. Подпись и способ установки не подтверждены, поэтому установка по-прежнему заблокирована.'
        : status === FirmwareCompatibilityStatus.NOT_ESTABLISHED
          ? 'Контейнер цел, модель в имени файла совпадает. Блок подписи не найден, полная совместимость не установлена.'
          : 'Данных недостаточно: модель или версия не определены.';

    return {
      status,
      reason,
      checks,
      warnings,
      installAllowed: false,
      installBlockReason: INSTALL_BLOCK_REASON,
    };
  },
};
