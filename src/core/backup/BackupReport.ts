import { type FirmwareDeviceContext } from '../firmware/FirmwareModels';
import { SecretRedactor } from '../scanner/SecretRedactor';
import { BackupAcquisition } from './BackupAcquisition';
import {
  type BackupComparisonResult,
  BackupContainerLabels,
  BackupKindLabels,
  BackupResearchNotes,
  IntegrityVerdictLabels,
  type NvramAnalysis,
} from './BackupModels';

export const BackupReportExporter = {
  text(
    analysis: NvramAnalysis,
    device: FirmwareDeviceContext,
    comparison: BackupComparisonResult | null = null,
    generatedAtMillis = Date.now()
  ): string {
    const lines: string[] = [];
    const dt = new Date(generatedAtMillis).toLocaleString('ru-RU');
    lines.push('ОТЧЁТ О РЕЗЕРВНОЙ КОПИИ');
    lines.push(`Сформирован: ${dt}`);
    lines.push('');
    lines.push('Устройство (данные приложения)');
    lines.push(`  Модель: ${device.model ?? 'не определена'}`);
    lines.push(`  Прошивка: ${device.firmwareVersion ?? 'не определена'}`);
    lines.push(`  WebUI: ${device.webUiVersion ?? 'не определена'}`);
    lines.push('');
    lines.push('Файл');
    lines.push(`  Имя: ${analysis.fileName}`);
    lines.push(`  Размер: ${analysis.sizeBytes} байт`);
    lines.push(`  SHA-256: ${analysis.sha256 || 'не посчитан'}`);
    lines.push(`  Контейнер: ${BackupContainerLabels[analysis.container]}`);
    lines.push(`  Вид: ${BackupKindLabels[analysis.kind]}`);
    lines.push(`  Энтропия: ${analysis.entropyBits.toFixed(2)} бита на байт`);
    lines.push(`  Печатных байт: ${Math.round(analysis.printableRatio * 100)}%`);
    lines.push(`  Целостность: ${IntegrityVerdictLabels[analysis.integrity]}`);
    lines.push(`  Шифрование (гипотеза): ${analysis.encryptedLikely ? 'возможно' : 'не установлено'}`);
    lines.push(`  Сжатие (гипотеза): ${analysis.compressedLikely ? 'возможно' : 'не установлено'}`);
    lines.push('  Расшифровка: не выполнялась');
    lines.push(`  Обёртка base64: ${analysis.base64Wrapped ? 'есть' : 'не найдена'}`);
    if (analysis.decodedSizeBytes != null) {
      lines.push(`  Размер после декодирования: ${analysis.decodedSizeBytes} байт`);
      lines.push(`  SHA-256 содержимого: ${analysis.decodedSha256 || 'не посчитан'}`);
    }
    if (analysis.containerProfiles.length > 0) {
      lines.push(
        `  Похожие форматы: ${analysis.containerProfiles.map((p) => `${p.name} (${p.level})`).join('; ')}`
      );
    }
    if (analysis.possibleTlvRecords.length > 0) {
      lines.push(`  Возможные TLV-записи: ${analysis.possibleTlvRecords.length}`);
      for (const rec of analysis.possibleTlvRecords.slice(0, 12)) {
        lines.push(
          `    0x${rec.offset.toString(16).toUpperCase().padStart(8, '0')}  тип ${rec.type}  длина ${rec.length}`
        );
      }
    }
    lines.push('');
    lines.push('Как роутер отдаёт копию (приложение не вызывает)');
    for (const step of BackupAcquisition.steps) {
      lines.push(`  ${step.number}. ${step.title} [${step.level}]`);
    }
    lines.push(`  ${BackupAcquisition.NO_AUTOMATIC_DOWNLOAD}`);
    lines.push('');
    lines.push('Вывод');
    lines.push(`  ${analysis.conclusion}`);
    lines.push('');
    lines.push('Наблюдения');
    for (const finding of analysis.findings) {
      lines.push(`  [${finding.level}] ${finding.title}: ${finding.detail}`);
    }
    if (analysis.deviceHints.length > 0) {
      lines.push('');
      lines.push('Идентификаторы в тексте файла');
      for (const h of analysis.deviceHints) lines.push(`  ${h}`);
    }
    if (analysis.strings.length > 0) {
      lines.push('');
      lines.push('Строки (до 40, секреты замаскированы)');
      for (const hit of analysis.strings.slice(0, 40)) {
        lines.push(`  ${hit.offset} ${hit.encoding}: ${SecretRedactor.redact(hit.text)}`);
      }
    }
    lines.push('');
    lines.push('Заголовок файла');
    for (const l of analysis.headHex.split(/\r?\n/).slice(0, 16)) {
      lines.push(`  ${l}`);
    }
    if (comparison) {
      lines.push('');
      lines.push('Сравнение');
      lines.push(`  A: ${comparison.leftFileName}`);
      lines.push(`  B: ${comparison.rightFileName}`);
      lines.push(`  ${comparison.summary}`);
      if (comparison.byteRanges.length > 0) {
        lines.push(
          `  Побайтовые различия: ${comparison.byteRanges.length} областей, сравнено ${comparison.comparedBytes} байт`
        );
        for (const r of comparison.byteRanges.slice(0, 16)) {
          lines.push(
            `    0x${r.offset.toString(16).toUpperCase().padStart(8, '0')} +${r.length} A=${r.leftHex} B=${r.rightHex}`
          );
        }
      }
      for (const f of comparison.fields) {
        lines.push(
          `  ${f.field}: ${SecretRedactor.redact(f.left ?? '—')} / ${SecretRedactor.redact(f.right ?? '—')} ${
            f.same ? '(совпадает)' : '(разные)'
          }`
        );
      }
      for (const w of comparison.warnings) lines.push(`  ! ${w}`);
    }
    lines.push('');
    lines.push('Ограничения');
    lines.push(`  ${BackupResearchNotes.FORMAT_LEVEL_NOTE}`);
    for (const lim of BackupResearchNotes.base64Limits()) lines.push(`  ${lim}`);
    lines.push(`  ${BackupResearchNotes.restoreBlockReason()}`);
    lines.push(`  ${BackupResearchNotes.passwordPolicy()}`);
    return lines.join('\n');
  },
};
