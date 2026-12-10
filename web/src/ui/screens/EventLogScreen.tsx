import React, { useMemo, useState } from 'react';
import { ClipboardCopy, History, Terminal } from 'lucide-react';
import {
  ApiAvailabilityLabels,
  ApiAvailabilityStatus,
  DiagnosticStepStatus,
} from '../../core/models/diagnosticModels';
import { useAppState } from '../../state/AppStateContext';
import { FilterChip, InspectorCard, SectionHeader } from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

interface LogRow {
  category: 'error' | 'info' | 'auth';
  title: string;
  detail: string;
  source: string;
}

export const EventLogScreen: React.FC = () => {
  const { snapshot, palette, copyText } = useAppState();
  const [filter, setFilter] = useState<'all' | 'error' | 'info'>('all');

  const events = useMemo<LogRow[]>(() => {
    const out: LogRow[] = [];
    for (const err of snapshot.diagnosticErrors) {
      out.push({
        category: 'error',
        title: err.title,
        detail: err.explanation + (err.technicalDetail ? ` (${err.technicalDetail})` : ''),
        source: err.source,
      });
    }
    for (const step of snapshot.diagnosticSteps) {
      out.push({
        category: step.status === DiagnosticStepStatus.FAIL ? 'error' : 'info',
        title: `Шаг ${step.stepNumber}: ${step.title}`,
        detail: step.detail,
        source: step.httpCode ? `HTTP ${step.httpCode}` : step.status,
      });
    }
    for (const ep of snapshot.discoveredApis) {
      out.push({
        category: ep.status === ApiAvailabilityStatus.ERROR ? 'error' : 'info',
        title: ep.path,
        detail: `${ApiAvailabilityLabels[ep.status]} • ${ep.note}`,
        source: ep.httpCode ? `HTTP ${ep.httpCode}` : ep.category,
      });
    }
    for (const line of snapshot.sessionInfo.authTraceLogs) {
      out.push({
        category: 'auth',
        title: 'Auth / SCRAM Trace',
        detail: line,
        source: 'SessionManager',
      });
    }
    return out;
  }, [snapshot]);

  const filtered = useMemo(() => {
    if (filter === 'all') return events;
    if (filter === 'error') return events.filter((e) => e.category === 'error');
    return events.filter((e) => e.category !== 'error');
  }, [events, filter]);

  const copyAllLogs = () => {
    const text = filtered.map((e) => `[${e.source}] ${e.title}: ${e.detail}`).join('\n');
    copyText('Журнал событий', text);
  };

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <h1 className="font-display text-2xl font-bold text-white">Журнал событий</h1>
          <p className="text-xs text-[#98ACD0]">
            Сводка шагов диагностики, ответов эндпоинтов HiLink и трассировки авторизации
          </p>
        </div>
        <button
          type="button"
          onClick={copyAllLogs}
          className="px-3.5 py-2 rounded-xl border border-[#283768] text-xs font-semibold text-white hover:bg-white/5 flex items-center gap-1.5"
        >
          <ClipboardCopy className="w-3.5 h-3.5 text-[#22D3EE]" />
          <span>Копировать журнал</span>
        </button>
      </div>

      <div className="flex flex-wrap gap-2">
        <FilterChip selected={filter === 'all'} label={`Все (${events.length})`} onClick={() => setFilter('all')} />
        <FilterChip
          selected={filter === 'error'}
          label={`Ошибки (${events.filter((e) => e.category === 'error').length})`}
          accent={BrandColors.error}
          onClick={() => setFilter('error')}
        />
        <FilterChip
          selected={filter === 'info'}
          label={`Инфо и запросы (${events.filter((e) => e.category !== 'error').length})`}
          accent={BrandColors.cyan}
          onClick={() => setFilter('info')}
        />
      </div>

      <InspectorCard palette={palette}>
        <SectionHeader
          title="Лента событий"
          subtitle={`Показано записей: ${filtered.length}`}
          icon={<History className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        {filtered.length === 0 ? (
          <p className="text-xs text-[#98ACD0]">Записи отсутствуют для выбранного фильтра.</p>
        ) : (
          <div className="space-y-2 max-h-[65vh] overflow-y-auto pr-1">
            {filtered.map((row, idx) => (
              <div
                key={idx}
                className={`rounded-xl border p-3 text-xs ${
                  row.category === 'error'
                    ? 'border-[#FF5F77]/45 bg-[#3B1824]/45'
                    : row.category === 'auth'
                      ? 'border-[#7C3AED]/45 bg-[#2A1942]/45'
                      : 'border-[#283768] bg-[#1A254D]/55'
                }`}
              >
                <div className="flex items-center justify-between gap-2 mb-1">
                  <span className="font-semibold font-mono-code text-white flex items-center gap-1.5">
                    <Terminal className="w-3.5 h-3.5 text-[#22D3EE] shrink-0" />
                    {row.title}
                  </span>
                  <span className="text-[11px] font-mono-code text-[#98ACD0] shrink-0">{row.source}</span>
                </div>
                <div className="text-[#D4E2FA] break-words leading-relaxed">{row.detail}</div>
              </div>
            ))}
          </div>
        )}
      </InspectorCard>
    </div>
  );
};
