import React, { useState } from 'react';
import {
  ArrowLeft,
  Bug,
  ClipboardCopy,
  FileCode,
  Globe,
  RefreshCw,
  ShieldCheck,
} from 'lucide-react';
import { ApiAvailabilityStatus, CapabilityStatus, CapabilityStatusLabels } from '../../core/models/diagnosticModels';
import { useAppState } from '../../state/AppStateContext';
import { ApiStatusBadge, DiagnosticStepRow, ProvenanceBadge } from '../components/DiagnosticComponents';
import { FilterChip, InspectorCard, KeyValueRow, SectionHeader, useThemeClass } from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

export const DiagnosticsScreen: React.FC<{ onBack: () => void }> = ({ onBack }) => {
  const { snapshot, palette, runDiagnostics, copyText, buildTextReport } = useAppState();
  const cls = useThemeClass(palette);
  const [apiFilter, setApiFilter] = useState<'ALL' | ApiAvailabilityStatus>('ALL');

  const filteredApis = snapshot.discoveredApis.filter(
    (api) => apiFilter === 'ALL' || api.status === apiFilter
  );

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2.5 min-w-0">
          <button
            type="button"
            onClick={onBack}
            className="p-2.5 rounded-xl bg-[#1A254D]/80 border border-[#283768] text-white hover:border-[#22D3EE]/50"
          >
            <ArrowLeft className="w-4 h-4" />
          </button>
          <div className="min-w-0">
            <h1 className="font-display text-2xl font-bold text-white truncate">Диагностика HiLink API</h1>
            <p className="text-xs text-[#98ACD0] truncate">{snapshot.targetHost}</p>
          </div>
        </div>
        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={() => copyText('Диагностический отчёт', buildTextReport())}
            className="p-2.5 rounded-xl bg-[#1A254D]/80 border border-[#283768] text-[#98ACD0] hover:text-white"
            title="Копировать отчёт"
          >
            <ClipboardCopy className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={() => void runDiagnostics()}
            className="p-2.5 rounded-xl bg-[#22D3EE] text-[#060A1F] font-bold"
            title="Перезапустить диагностику"
          >
            <RefreshCw className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* 13-step HiLink pipeline */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Пошаговый пайплайн подключения"
          subtitle="Этапы проверки сети, SesTokInfo, SCRAM-авторизации и API"
          icon={<Bug className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        <div className="space-y-2">
          {snapshot.diagnosticSteps.map((step) => (
            <DiagnosticStepRow key={step.stepNumber} step={step} palette={palette} />
          ))}
        </div>
      </InspectorCard>

      {/* HTTP vs HTTPS Probes */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Сетевые пробы HTTP / HTTPS"
          icon={<Globe className="w-4 h-4" />}
          accentColor={BrandColors.blue}
        />
        <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
          {[snapshot.httpProbe, snapshot.httpsProbe].map((probe, idx) =>
            probe ? (
              <div key={idx} className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3 space-y-1`}>
                <div className="flex items-center justify-between">
                  <span className="font-mono-code text-xs font-bold text-white">{probe.scheme}</span>
                  <span className={`text-xs font-semibold ${probe.reachable ? 'text-[#29D386]' : 'text-[#FF5F77]'}`}>
                    {probe.reachable ? `HTTP ${probe.statusCode ?? 200} (${probe.latencyMs} мс)` : 'Недоступен'}
                  </span>
                </div>
                {probe.serverHeader && <KeyValueRow label="Server" value={probe.serverHeader} monospace />}
                {probe.redirectLocation && (
                  <KeyValueRow label="Location" value={probe.redirectLocation} monospace valueColor={BrandColors.warning} />
                )}
                {probe.errorMessage && <p className="text-xs text-[#FF5F77]">{probe.errorMessage}</p>}
              </div>
            ) : null
          )}
        </div>
      </InspectorCard>

      {/* HTML Inspection */}
      {snapshot.htmlInspection && (
        <InspectorCard palette={palette}>
          <SectionHeader
            title="Анализ WebUI HTML"
            subtitle={snapshot.htmlInspection.sourceUrl}
            icon={<FileCode className="w-4 h-4" />}
            accentColor={BrandColors.purple}
          />
          <KeyValueRow label="Заголовок (title)" value={snapshot.htmlInspection.title || '—'} />
          <KeyValueRow
            label="Huawei WebUI"
            value={snapshot.htmlInspection.isHuaweiWebUi ? 'Подтверждён' : 'Не определён'}
            valueColor={snapshot.htmlInspection.isHuaweiWebUi ? BrandColors.success : BrandColors.warning}
          />
          <KeyValueRow label="Скриптов в HTML" value={String(snapshot.htmlInspection.scriptSrcs.length)} monospace />
          {snapshot.htmlInspection.firmwareVersionHints.length > 0 && (
            <KeyValueRow
              label="Подсказки версии"
              value={snapshot.htmlInspection.firmwareVersionHints.join(', ')}
              monospace
            />
          )}
        </InspectorCard>
      )}

      {/* Capability Matrix */}
      {snapshot.capabilityMatrix.length > 0 && (
        <InspectorCard palette={palette}>
          <SectionHeader
            title="Матрица возможностей роутера"
            icon={<ShieldCheck className="w-4 h-4" />}
            accentColor={BrandColors.success}
          />
          <div className="space-y-2">
            {snapshot.capabilityMatrix.map((cap) => (
              <div
                key={cap.name}
                className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3 flex items-start justify-between gap-2`}
              >
                <div className="min-w-0">
                  <div className="text-sm font-semibold text-white">{cap.name}</div>
                  <div className="font-mono-code text-xs text-[#22D3EE]">{cap.endpointPath}</div>
                  <div className="text-xs text-[#98ACD0] mt-0.5">{cap.details}</div>
                </div>
                <div className="flex flex-col items-end gap-1 shrink-0">
                  <span
                    className={`text-xs font-semibold ${
                      cap.status === CapabilityStatus.CONFIRMED_SUPPORTED
                        ? 'text-[#29D386]'
                        : cap.status === CapabilityStatus.AUTH_REQUIRED
                          ? 'text-[#F5B749]'
                          : 'text-[#6278A0]'
                    }`}
                  >
                    {CapabilityStatusLabels[cap.status]}
                  </span>
                  <ProvenanceBadge provenance={cap.provenance} />
                </div>
              </div>
            ))}
          </div>
        </InspectorCard>
      )}

      {/* Discovered APIs */}
      <InspectorCard palette={palette}>
        <SectionHeader
          title="Опрошенные эндпоинты HiLink"
          subtitle={`Всего: ${snapshot.discoveredApis.length}`}
          icon={<Bug className="w-4 h-4" />}
          accentColor={BrandColors.cyan}
        />
        <div className="flex flex-wrap gap-1.5 mb-3">
          <FilterChip selected={apiFilter === 'ALL'} label="Все" onClick={() => setApiFilter('ALL')} />
          <FilterChip
            selected={apiFilter === ApiAvailabilityStatus.AVAILABLE}
            label="Доступно"
            accent={BrandColors.success}
            onClick={() => setApiFilter(ApiAvailabilityStatus.AVAILABLE)}
          />
          <FilterChip
            selected={apiFilter === ApiAvailabilityStatus.AUTH_REQUIRED}
            label="Требует вход"
            accent={BrandColors.warning}
            onClick={() => setApiFilter(ApiAvailabilityStatus.AUTH_REQUIRED)}
          />
          <FilterChip
            selected={apiFilter === ApiAvailabilityStatus.NOT_FOUND}
            label="404"
            onClick={() => setApiFilter(ApiAvailabilityStatus.NOT_FOUND)}
          />
        </div>
        <div className="space-y-2">
          {filteredApis.map((api) => (
            <div
              key={api.path}
              className={`rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} p-3 flex items-start justify-between gap-2`}
            >
              <div className="min-w-0">
                <div className="font-mono-code text-xs font-bold text-white break-all">{api.path}</div>
                <div className="text-xs text-[#98ACD0] mt-0.5">
                  {api.category} • {api.format}
                  {api.latencyMs != null ? ` • ${api.latencyMs} мс` : ''}
                </div>
                {api.note && <div className="text-xs text-[#6278A0] mt-0.5">{api.note}</div>}
              </div>
              <ApiStatusBadge status={api.status} />
            </div>
          ))}
        </div>
      </InspectorCard>
    </div>
  );
};
