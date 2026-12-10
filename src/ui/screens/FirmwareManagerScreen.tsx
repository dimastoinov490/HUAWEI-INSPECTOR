import React, { useRef } from 'react';
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  ClipboardCopy,
  FileUp,
  GitCompare,
  PackageCheck,
  ShieldAlert,
  Trash2,
} from 'lucide-react';
import { ComparisonStatusLabels } from '../../core/firmware/FirmwareComparison';
import {
  CrcStatusLabels,
  FirmwareCompatibilityStatusLabels,
  FirmwareCompressionLabels,
  FirmwarePackageFormatLabels,
  FirmwareResearchNotes,
  FirmwareVerdict,
  FirmwareVerdictLabels,
} from '../../core/firmware/FirmwareModels';
import { FirmwareReportExporter } from '../../core/firmware/FirmwareReport';
import { NetworkUtils } from '../../core/utils/NetworkUtils';
import { shareOrDownloadFile, useAppState } from '../../state/AppStateContext';
import { InspectorCard, KeyValueRow, SectionHeader, useThemeClass } from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

export const FirmwareManagerScreen: React.FC<{ onBack: () => void }> = ({ onBack }) => {
  const {
    snapshot,
    palette,
    firmwareAnalysis,
    firmwareComparison,
    firmwareHistory,
    firmwareBusy,
    analyzeFirmwareFile,
    compareFirmwareFile,
    clearFirmwareHistory,
    copyText,
    showToast,
  } = useAppState();

  const cls = useThemeClass(palette);
  const fileRef = useRef<HTMLInputElement>(null);
  const compareRef = useRef<HTMLInputElement>(null);

  const devCtx = {
    model: snapshot.deviceInfo.model.value,
    firmwareVersion: snapshot.deviceInfo.firmwareVersion.value,
    webUiVersion: snapshot.deviceInfo.webUiVersion.value,
  };

  const handleExportReport = async () => {
    if (!firmwareAnalysis) return;
    const text = FirmwareReportExporter.text(firmwareAnalysis, devCtx, firmwareComparison);
    await shareOrDownloadFile(`${firmwareAnalysis.file.fileName}.report.txt`, text, 'Firmware Analysis Report');
    showToast('Отчёт о прошивке выгружен');
  };

  return (
    <div className="space-y-4">
      <div className="flex items-center gap-2.5">
        <button
          type="button"
          onClick={onBack}
          className="p-2.5 rounded-xl bg-[#1A254D]/80 border border-[#283768] text-white hover:border-[#22D3EE]/50"
        >
          <ArrowLeft className="w-4 h-4" />
        </button>
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Менеджер прошивок</h1>
          <p className="text-xs text-[#98ACD0]">
            Локальный разбор образов Balong BIN (A55AAA55), CRC и проверка совместимости (без прошивки)
          </p>
        </div>
      </div>

      {/* File Upload Card */}
      <InspectorCard palette={palette} highlighted>
        <SectionHeader
          title="Выбрать локальный файл прошивки"
          subtitle="Проверка SHA-256, заголовка Balong, разделов, сжатия и CRC без отправки в роутер"
          icon={<PackageCheck className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <input
          ref={fileRef}
          type="file"
          accept=".bin,.exe,.zip,.img,*/*"
          className="hidden"
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) void analyzeFirmwareFile(file);
            e.target.value = '';
          }}
        />
        <input
          ref={compareRef}
          type="file"
          accept=".bin,.exe,.zip,.img,*/*"
          className="hidden"
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) void compareFirmwareFile(file);
            e.target.value = '';
          }}
        />
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            disabled={firmwareBusy}
            onClick={() => fileRef.current?.click()}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
          >
            <FileUp className="w-4 h-4" />
            <span>{firmwareBusy ? 'Разбор файла…' : 'Выбрать файл (.bin)'}</span>
          </button>

          {firmwareAnalysis && (
            <>
              <button
                type="button"
                disabled={firmwareBusy}
                onClick={() => compareRef.current?.click()}
                className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#7C3AED] text-white text-xs font-semibold disabled:opacity-45"
              >
                <GitCompare className="w-4 h-4" />
                <span>Сравнить с другим файлом</span>
              </button>
              <button
                type="button"
                onClick={() => void handleExportReport()}
                className="inline-flex items-center gap-1.5 px-3.5 py-2.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white"
              >
                <ClipboardCopy className="w-3.5 h-3.5 text-[#22D3EE]" />
                <span>Экспорт отчёта</span>
              </button>
            </>
          )}
        </div>
        <p className="mt-3 text-xs text-[#98ACD0] whitespace-pre-line">
          {FirmwareResearchNotes.onlineUpdateSummary()}
        </p>
      </InspectorCard>

      {/* Analysis Result */}
      {firmwareAnalysis && (
        <>
          <InspectorCard palette={palette}>
            <SectionHeader
              title={firmwareAnalysis.file.fileName}
              subtitle={`${NetworkUtils.formatBytes(firmwareAnalysis.file.sizeBytes)} • ${FirmwareCompatibilityStatusLabels[firmwareAnalysis.status]}`}
              icon={
                firmwareAnalysis.verdict === FirmwareVerdict.INCOMPATIBLE ? (
                  <ShieldAlert className="w-4 h-4" />
                ) : firmwareAnalysis.verdict === FirmwareVerdict.LIKELY_COMPATIBLE ? (
                  <CheckCircle2 className="w-4 h-4" />
                ) : (
                  <AlertTriangle className="w-4 h-4" />
                )
              }
              accentColor={
                firmwareAnalysis.verdict === FirmwareVerdict.INCOMPATIBLE
                  ? BrandColors.error
                  : firmwareAnalysis.verdict === FirmwareVerdict.LIKELY_COMPATIBLE
                    ? BrandColors.success
                    : BrandColors.warning
              }
            />

            <KeyValueRow
              label="Вердикт"
              value={FirmwareVerdictLabels[firmwareAnalysis.verdict]}
              valueColor={
                firmwareAnalysis.verdict === FirmwareVerdict.INCOMPATIBLE
                  ? BrandColors.error
                  : firmwareAnalysis.verdict === FirmwareVerdict.LIKELY_COMPATIBLE
                    ? BrandColors.success
                    : BrandColors.warning
              }
            />
            <KeyValueRow label="Причина" value={firmwareAnalysis.verdictReason} />
            <KeyValueRow
              label="SHA-256"
              value={firmwareAnalysis.file.sha256}
              monospace
              onCopy={() => copyText('SHA-256', firmwareAnalysis.file.sha256)}
            />
            {firmwareAnalysis.packageInfo && (
              <>
                <KeyValueRow
                  label="Формат контейнера"
                  value={FirmwarePackageFormatLabels[firmwareAnalysis.packageInfo.format]}
                />
                <KeyValueRow
                  label="Платформа / Версия"
                  value={`${firmwareAnalysis.packageInfo.platform || '—'} / ${firmwareAnalysis.packageInfo.firmwareVersion || '—'}`}
                  monospace
                />
                <KeyValueRow
                  label="Блок подписи"
                  value={
                    firmwareAnalysis.packageInfo.signature.present
                      ? `${firmwareAnalysis.packageInfo.signature.sizeBytes ?? 0} Б (${firmwareAnalysis.packageInfo.signature.note})`
                      : 'Не найден'
                  }
                />
              </>
            )}

            {/* Checks */}
            <div className="mt-3 pt-3 border-t border-[#283768] space-y-1.5">
              <div className="text-xs font-semibold text-white">Проверки:</div>
              {firmwareAnalysis.checks.map((chk, idx) => (
                <div
                  key={idx}
                  className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-2.5 text-xs`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-semibold text-white">{chk.title}</span>
                    <span
                      className={`font-mono-code text-[11px] ${
                        chk.passed === true
                          ? 'text-[#29D386]'
                          : chk.passed === false
                            ? 'text-[#FF5F77]'
                            : 'text-[#F5B749]'
                      }`}
                    >
                      {chk.passed === true ? 'OK' : chk.passed === false ? 'НЕТ' : '?'} • {chk.level}
                    </span>
                  </div>
                  <p className="text-[#98ACD0] mt-0.5">{chk.detail}</p>
                </div>
              ))}
            </div>

            {/* Partitions */}
            {firmwareAnalysis.packageInfo && firmwareAnalysis.packageInfo.partitions.length > 0 && (
              <div className="mt-3 pt-3 border-t border-[#283768] space-y-1.5">
                <div className="text-xs font-semibold text-white">
                  Разделы Balong ({firmwareAnalysis.packageInfo.partitions.length}):
                </div>
                {firmwareAnalysis.packageInfo.partitions.map((p) => (
                  <div
                    key={p.index}
                    className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-2.5 text-xs space-y-0.5`}
                  >
                    <div className="flex items-center justify-between">
                      <span className="font-semibold text-white">
                        #{p.index} {p.partitionName || 'раздел'} ({p.codeHex})
                      </span>
                      <span className="font-mono-code text-[#22D3EE]">{NetworkUtils.formatBytes(p.payloadSize)}</span>
                    </div>
                    <div className="text-[#98ACD0]">
                      Сжатие: {FirmwareCompressionLabels[p.compression]} • CRC заг.: {CrcStatusLabels[p.headerCrc]} • CRC бл.:{' '}
                      {CrcStatusLabels[p.blockCrc]}
                    </div>
                  </div>
                ))}
              </div>
            )}

            {/* Hex Dump */}
            {firmwareAnalysis.file.headHex && (
              <div className="mt-3 pt-3 border-t border-[#283768]">
                <div className="text-xs font-semibold text-white mb-1.5">Hex-заголовок (512 байт):</div>
                <pre className="p-3 rounded-xl bg-black/40 border border-[#283768] text-[10px] font-mono-code text-[#98ACD0] overflow-x-auto whitespace-pre">
                  {firmwareAnalysis.file.headHex}
                </pre>
              </div>
            )}
          </InspectorCard>

          {/* Comparison */}
          {firmwareComparison && (
            <InspectorCard palette={palette} highlighted>
              <SectionHeader
                title="Сравнение двух прошивок"
                subtitle={`${firmwareComparison.leftFileName} vs ${firmwareComparison.rightFileName}`}
                icon={<GitCompare className="w-4 h-4" />}
                accentColor={BrandColors.purple}
              />
              <p className="text-xs text-white mb-2">{firmwareComparison.summary}</p>
              <div className="space-y-1">
                {firmwareComparison.fields.map((f) => (
                  <div key={f.field} className="text-xs py-1 border-b border-white/5 flex justify-between gap-2">
                    <span className="text-[#98ACD0]">{f.field}</span>
                    <span className="font-mono-code text-white text-right">
                      {f.left || '—'} → {f.right || '—'} ({ComparisonStatusLabels[f.status]})
                    </span>
                  </div>
                ))}
              </div>
            </InspectorCard>
          )}
        </>
      )}

      {/* History */}
      {firmwareHistory.length > 0 && (
        <InspectorCard palette={palette}>
          <SectionHeader
            title="История проверок"
            icon={<PackageCheck className="w-4 h-4" />}
            accentColor={BrandColors.cyan}
            rightSlot={
              <button
                type="button"
                onClick={clearFirmwareHistory}
                className="inline-flex items-center gap-1 text-xs text-[#98ACD0] hover:text-[#FF5F77]"
              >
                <Trash2 className="w-3.5 h-3.5" />
                <span>Очистить</span>
              </button>
            }
          />
          <div className="space-y-2">
            {firmwareHistory.map((h) => (
              <div
                key={h.id}
                className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-2.5 text-xs flex items-center justify-between gap-2`}
              >
                <div className="min-w-0">
                  <div className="font-semibold text-white truncate">{h.fileName}</div>
                  <div className="text-[#98ACD0] font-mono-code">
                    {h.firmwareVersion || '—'} • {h.platform || '—'} • {NetworkUtils.formatBytes(h.sizeBytes)}
                  </div>
                </div>
                <span className="text-[#22D3EE] shrink-0">{FirmwareVerdictLabels[h.verdict]}</span>
              </div>
            ))}
          </div>
        </InspectorCard>
      )}
    </div>
  );
};
