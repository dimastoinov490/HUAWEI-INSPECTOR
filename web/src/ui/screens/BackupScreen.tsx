import React, { useRef } from 'react';
import {
  Archive,
  ArrowLeft,
  ClipboardCopy,
  FileUp,
  GitCompare,
  Lock,
  Trash2,
} from 'lucide-react';
import { BackupAcquisition } from '../../core/backup/BackupAcquisition';
import {
  BackupContainerLabels,
  BackupKindLabels,
  BackupResearchNotes,
  IntegrityVerdictLabels,
} from '../../core/backup/BackupModels';
import { BackupReportExporter } from '../../core/backup/BackupReport';
import { NetworkUtils } from '../../core/utils/NetworkUtils';
import { shareOrDownloadFile, useAppState } from '../../state/AppStateContext';
import { InspectorCard, KeyValueRow, SectionHeader, useThemeClass } from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

export const BackupScreen: React.FC<{ onBack: () => void }> = ({ onBack }) => {
  const {
    snapshot,
    palette,
    backupEntries,
    nvramAnalysis,
    backupComparison,
    backupBusy,
    importAndAnalyzeBackup,
    selectBackupEntry,
    compareBackupFile,
    deleteBackupEntry,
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
    if (!nvramAnalysis) return;
    const text = BackupReportExporter.text(nvramAnalysis, devCtx, backupComparison);
    await shareOrDownloadFile(`${nvramAnalysis.fileName}.nvram-report.txt`, text, 'NVRAM Backup Report');
    showToast('Редактированный отчёт выгружен');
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
          <h1 className="font-display text-2xl font-bold text-white">Резервные копии (NVRAM)</h1>
          <p className="text-xs text-[#98ACD0]">
            Локальный анализ nvram.bak / XML-копий, энтропия, TLV, сравнение и отчёты без расшифровки и записи
          </p>
        </div>
      </div>

      {/* Import Card */}
      <InspectorCard palette={palette} highlighted>
        <SectionHeader
          title="Импорт и исследование файла копии"
          subtitle="Анализ локального файла (base64, TLV, CRC32, энтропия, маскирование секретов)"
          icon={<Archive className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />

        <input
          ref={fileRef}
          type="file"
          accept=".bak,.bin,.xml,.cfg,.gz,.zip,*/*"
          className="hidden"
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) void importAndAnalyzeBackup(file);
            e.target.value = '';
          }}
        />
        <input
          ref={compareRef}
          type="file"
          accept=".bak,.bin,.xml,.cfg,.gz,.zip,*/*"
          className="hidden"
          onChange={(e) => {
            const file = e.target.files?.[0];
            if (file) void compareBackupFile(file);
            e.target.value = '';
          }}
        />

        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            disabled={backupBusy}
            onClick={() => fileRef.current?.click()}
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold disabled:opacity-45"
          >
            <FileUp className="w-4 h-4" />
            <span>{backupBusy ? 'Анализ файла…' : 'Выбрать nvram.bak / копию'}</span>
          </button>

          {nvramAnalysis && (
            <>
              <button
                type="button"
                disabled={backupBusy}
                onClick={() => compareRef.current?.click()}
                className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#7C3AED] text-white text-xs font-semibold disabled:opacity-45"
              >
                <GitCompare className="w-4 h-4" />
                <span>Сравнить с другой копией</span>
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

        <div className="mt-3 rounded-xl bg-[#0C1438]/70 border border-[#283768] p-3 text-xs text-[#98ACD0] space-y-1">
          <div className="flex items-center gap-1.5 text-white font-semibold">
            <Lock className="w-3.5 h-3.5 text-[#F5B749]" />
            <span>Безопасный исследовательский режим</span>
          </div>
          <p>{BackupResearchNotes.restoreBlockReason()}</p>
          <p>{BackupAcquisition.NO_AUTOMATIC_DOWNLOAD}</p>
        </div>
      </InspectorCard>

      {/* Active Analysis */}
      {nvramAnalysis && (
        <InspectorCard palette={palette}>
          <SectionHeader
            title={nvramAnalysis.fileName}
            subtitle={BackupKindLabels[nvramAnalysis.kind]}
            icon={<Archive className="w-4 h-4" />}
            accentColor={BrandColors.purple}
          />
          <KeyValueRow label="Контейнер" value={BackupContainerLabels[nvramAnalysis.container]} />
          <KeyValueRow label="Размер" value={NetworkUtils.formatBytes(nvramAnalysis.sizeBytes)} monospace />
          <KeyValueRow
            label="SHA-256"
            value={nvramAnalysis.sha256}
            monospace
            onCopy={() => copyText('SHA-256', nvramAnalysis.sha256)}
          />
          <KeyValueRow
            label="Энтропия / Печатные"
            value={`${nvramAnalysis.entropyBits.toFixed(2)} бит/Б • ${Math.round(nvramAnalysis.printableRatio * 100)}%`}
            monospace
          />
          <KeyValueRow label="Целостность" value={IntegrityVerdictLabels[nvramAnalysis.integrity]} />
          <KeyValueRow
            label="Обёртка Base64"
            value={
              nvramAnalysis.base64Wrapped
                ? `Да (${nvramAnalysis.decodedSizeBytes ?? 0} Б после декодирования)`
                : 'Не найдена'
            }
          />

          <p className="mt-2 text-xs text-white bg-[#1A254D]/60 rounded-xl p-3 border border-[#283768]">
            {nvramAnalysis.conclusion}
          </p>

          {nvramAnalysis.findings.length > 0 && (
            <div className="mt-3 space-y-1.5">
              <div className="text-xs font-semibold text-white">Наблюдения:</div>
              {nvramAnalysis.findings.map((f, i) => (
                <div key={i} className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-2.5 text-xs`}>
                  <div className="flex justify-between gap-2">
                    <span className="font-semibold text-white">{f.title}</span>
                    <span className="font-mono-code text-[11px] text-[#22D3EE]">{f.level}</span>
                  </div>
                  <p className="text-[#98ACD0] mt-0.5">{f.detail}</p>
                </div>
              ))}
            </div>
          )}

          {nvramAnalysis.possibleTlvRecords.length > 0 && (
            <div className="mt-3 pt-3 border-t border-[#283768]">
              <div className="text-xs font-semibold text-white mb-1">
                Возможные TLV-записи ({nvramAnalysis.possibleTlvRecords.length}):
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-1 font-mono-code text-[11px] text-[#98ACD0]">
                {nvramAnalysis.possibleTlvRecords.slice(0, 12).map((rec, i) => (
                  <div key={i} className="px-2 py-1 rounded bg-black/30">
                    0x{rec.offset.toString(16).toUpperCase().padStart(8, '0')} • тип {rec.type} • {rec.length} Б
                  </div>
                ))}
              </div>
            </div>
          )}

          {nvramAnalysis.strings.length > 0 && (
            <div className="mt-3 pt-3 border-t border-[#283768]">
              <div className="text-xs font-semibold text-white mb-1">
                Найденные строки (до 30, секреты замаскированы):
              </div>
              <div className="max-h-48 overflow-y-auto space-y-1 font-mono-code text-[11px] text-[#98ACD0] bg-black/30 p-2.5 rounded-xl">
                {nvramAnalysis.strings.slice(0, 30).map((s, i) => (
                  <div key={i} className="break-all">
                    <span className="text-[#6278A0]">{s.offset}</span> [{s.encoding}] {s.text}
                  </div>
                ))}
              </div>
            </div>
          )}

          <div className="mt-3 pt-3 border-t border-[#283768]">
            <div className="text-xs font-semibold text-white mb-1">Hex-заголовок:</div>
            <pre className="p-2.5 rounded-xl bg-black/40 border border-[#283768] text-[10px] font-mono-code text-[#98ACD0] overflow-x-auto whitespace-pre">
              {nvramAnalysis.headHex}
            </pre>
          </div>
        </InspectorCard>
      )}

      {/* Comparison */}
      {backupComparison && (
        <InspectorCard palette={palette} highlighted>
          <SectionHeader
            title="Сравнение резервных копий"
            subtitle={`${backupComparison.leftFileName} vs ${backupComparison.rightFileName}`}
            icon={<GitCompare className="w-4 h-4" />}
            accentColor={BrandColors.purple}
          />
          <p className="text-xs text-white mb-2">{backupComparison.summary}</p>
          {backupComparison.fields.map((f) => (
            <div key={f.field} className="text-xs py-1 border-b border-white/5 flex justify-between gap-2">
              <span className="text-[#98ACD0]">{f.field}</span>
              <span className="font-mono-code text-white text-right">
                {f.left || '—'} → {f.right || '—'} ({f.same ? 'совпадает' : 'отличается'})
              </span>
            </div>
          ))}
          {backupComparison.byteRanges.length > 0 && (
            <div className="mt-3 space-y-1">
              <div className="text-xs font-semibold text-[#22D3EE]">
                Побайтовые отличия ({backupComparison.byteRanges.length} областей):
              </div>
              {backupComparison.byteRanges.slice(0, 16).map((r, i) => (
                <div key={i} className="font-mono-code text-[11px] text-[#98ACD0] bg-black/30 p-1.5 rounded">
                  0x{r.offset.toString(16).toUpperCase().padStart(8, '0')} (+{r.length} Б): A={r.leftHex} | B={r.rightHex}
                </div>
              ))}
            </div>
          )}
        </InspectorCard>
      )}

      {/* Library */}
      {backupEntries.length > 0 && (
        <InspectorCard palette={palette}>
          <SectionHeader
            title="Библиотека копий"
            subtitle="Локальный журнал импортированных резервных копий"
            icon={<Archive className="w-4 h-4" />}
            accentColor={BrandColors.cyan}
          />
          <div className="space-y-2">
            {backupEntries.map((entry) => (
              <div
                key={entry.id}
                className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3 flex items-center justify-between gap-2`}
              >
                <button
                  type="button"
                  onClick={() => void selectBackupEntry(entry)}
                  className="min-w-0 text-left flex-1"
                >
                  <div className="text-sm font-semibold text-white truncate">{entry.fileName}</div>
                  <div className="text-xs font-mono-code text-[#98ACD0]">
                    {NetworkUtils.formatBytes(entry.sizeBytes)} • SHA {entry.sha256.slice(0, 12)}…
                  </div>
                </button>
                <button
                  type="button"
                  onClick={() => deleteBackupEntry(entry.id)}
                  className="p-2 rounded-lg text-[#98ACD0] hover:text-[#FF5F77]"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            ))}
          </div>
        </InspectorCard>
      )}
    </div>
  );
};
