import { INSTALL_BLOCK_REASON } from './FirmwareCompatibility';
import { type FirmwareComparisonResult } from './FirmwareComparison';
import {
  CrcStatusLabels,
  type FirmwareAnalysisResult,
  FirmwareCompatibilityStatusLabels,
  FirmwareCompressionLabels,
  type FirmwareDeviceContext,
  FirmwarePackageFormatLabels,
  FirmwareVerdictLabels,
} from './FirmwareModels';

export const FirmwareReportExporter = {
  text(
    result: FirmwareAnalysisResult,
    device: FirmwareDeviceContext,
    comparison: FirmwareComparisonResult | null = null,
    generatedAtMillis = Date.now()
  ): string {
    const lines: string[] = [];
    const dt = new Date(generatedAtMillis).toLocaleString('ru-RU');
    lines.push('HUAWEI ROUTER INSPECTOR — ОТЧЁТ О ПРОШИВКЕ');
    lines.push(`Создан: ${dt}`);
    lines.push('');
    lines.push('УСТРОЙСТВО');
    lines.push(`  Модель: ${device.model ?? 'не определена'}`);
    lines.push(`  Прошивка: ${device.firmwareVersion ?? 'не определена'}`);
    lines.push(`  WebUI: ${device.webUiVersion ?? 'не определена'}`);
    lines.push('');
    lines.push('ФАЙЛ');
    lines.push(`  Имя: ${result.file.fileName}`);
    lines.push(`  Размер: ${result.file.sizeBytes} байт`);
    lines.push(`  SHA-256: ${result.file.sha256}`);
    lines.push(`  Прочитан полностью: ${result.file.analyzedFully ? 'да' : 'только голова'}`);
    lines.push('');
    lines.push('ИТОГ');
    lines.push(`  Статус: ${FirmwareCompatibilityStatusLabels[result.status]} (${result.status})`);
    lines.push(`  Вердикт: ${FirmwareVerdictLabels[result.verdict]} (${result.verdict})`);
    lines.push(`  Причина: ${result.verdictReason}`);
    lines.push(`  Установка: запрещена — ${INSTALL_BLOCK_REASON}`);
    lines.push('');
    lines.push('КОНТЕЙНЕР');
    const pkg = result.packageInfo;
    if (!pkg) {
      lines.push('  Формат не разобран.');
    } else {
      lines.push(`  Формат: ${FirmwarePackageFormatLabels[pkg.format]}`);
      lines.push(`  Платформа: ${pkg.platform ?? 'не найдена'}`);
      lines.push(`  Версия: ${pkg.firmwareVersion ?? 'не найдена'}`);
      lines.push(`  Разделов: ${pkg.partitions.length}`);
      lines.push(
        `  Блок подписи: ${pkg.signature.present ? `${pkg.signature.sizeBytes} байт (не проверен)` : 'не найден'}`
      );
      for (const p of pkg.partitions) {
        lines.push(
          `  - ${p.index}. ${p.partitionName ?? 'раздел'} ${p.codeHex}: данные ${p.payloadSize} Б, сжатие ${FirmwareCompressionLabels[p.compression]}, CRC заголовка ${CrcStatusLabels[p.headerCrc]}, CRC блоков ${CrcStatusLabels[p.blockCrc]}`
        );
      }
      for (const prob of pkg.problems) lines.push(`  ! ${prob}`);
    }
    lines.push('');
    lines.push('СИГНАТУРЫ');
    if (result.signatures.length === 0) {
      lines.push('  Не найдены.');
    } else {
      for (const hit of result.signatures) {
        lines.push(`  - ${hit.name} @ ${hit.offset}: ${hit.note}`);
      }
    }
    lines.push('');
    lines.push('ПРОВЕРКИ');
    for (const chk of result.checks) {
      const mark = chk.passed === true ? 'OK' : chk.passed === false ? 'НЕТ' : '?';
      lines.push(`  [${mark}] ${chk.title}: ${chk.detail} (${chk.level})`);
    }
    if (result.warnings.length > 0) {
      lines.push('');
      lines.push('ПРЕДУПРЕЖДЕНИЯ');
      for (const w of result.warnings) lines.push(`  - ${w}`);
    }
    if (comparison) {
      lines.push('');
      lines.push('СРАВНЕНИЕ');
      lines.push(`  A: ${comparison.leftFileName}`);
      lines.push(`  B: ${comparison.rightFileName}`);
      lines.push(`  Итог: ${comparison.summary}`);
      for (const diff of comparison.fields) {
        lines.push(`  - ${diff.field}: ${diff.left ?? '—'} / ${diff.right ?? '—'} (${diff.status})`);
      }
    }
    lines.push('');
    lines.push('ОГРАНИЧЕНИЯ');
    lines.push('  Подпись не проверена: ключ и алгоритм E5576-322 не подтверждены.');
    lines.push('  Способ передачи файла роутеру не подтверждён.');
    lines.push('  Приложение не отправляло запросы роутеру при создании отчёта.');
    return lines.join('\n');
  },
};
