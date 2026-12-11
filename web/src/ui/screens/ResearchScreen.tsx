import React, { useMemo, useState } from 'react';
import {
  ArrowLeft,
  Archive,
  ClipboardCopy,
  FileCode2,
  FileJson,
  FileText,
  FolderSearch,
  Play,
  RotateCw,
  Search,
  Share2,
  Square,
} from 'lucide-react';
import {
  ApiAvailabilityStatus,
  AuthSessionState,
} from '../../core/models/diagnosticModels';
import {
  CatalogStatusLabels,
  researchReportToJson,
  researchReportToText,
  ResearchStatus,
  ResearchStatusLabels,
} from '../../core/scanner/ResearchModels';
import { ResearchReportStore } from '../../core/scanner/ResearchReportStore';
import { shareOrDownloadFile, useAppState } from '../../state/AppStateContext';
import { ApiStatusBadge } from '../components/DiagnosticComponents';
import {
  FilterChip,
  InspectorCard,
  KeyValueRow,
  SectionHeader,
  useThemeClass,
} from '../components/InspectorUI';
import { BrandColors } from '../theme/palette';

type EndpointFilter =
  | 'ALL'
  | ApiAvailabilityStatus.AVAILABLE
  | ApiAvailabilityStatus.REDIRECT_307
  | ApiAvailabilityStatus.ERROR
  | ApiAvailabilityStatus.NOT_FOUND
  | ApiAvailabilityStatus.AUTH_REQUIRED;

type ResearchTab = 'ENDPOINTS' | 'DOCUMENTS' | 'CATALOG';

export const ResearchScreen: React.FC<{ onBack: () => void }> = ({ onBack }) => {
  const {
    snapshot,
    researchState,
    palette,
    setShowLoginDialog,
    startResearch,
    resumeResearch,
    stopResearch,
    saveResearchReport,
    exportResearchPackage,
    copyText,
    showToast,
  } = useAppState();

  const cls = useThemeClass(palette);
  const isAuth = snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED;

  const [activeTab, setActiveTab] = useState<ResearchTab>('ENDPOINTS');
  const [filter, setFilter] = useState<EndpointFilter>('ALL');
  const [query, setQuery] = useState('');

  const report = researchState.report;
  const savedSummary = useMemo(() => ResearchReportStore.loadLatestSummary(), [researchState.savedFiles, report]);

  const filteredEndpoints = useMemo(() => {
    if (!report) return [];
    const q = query.trim().toLowerCase();
    return report.endpoints.filter((ep) => {
      if (filter !== 'ALL' && ep.status !== filter) return false;
      if (!q) return true;
      return (
        ep.path.toLowerCase().includes(q) ||
        ep.note.toLowerCase().includes(q) ||
        ep.responseFields.some((f) => f.toLowerCase().includes(q)) ||
        ep.discoveredIn.some((s) => s.toLowerCase().includes(q))
      );
    });
  }, [report, filter, query]);

  const filteredDocuments = useMemo(() => {
    if (!report) return [];
    const q = query.trim().toLowerCase();
    if (!q) return report.documents;
    return report.documents.filter(
      (d) =>
        d.path.toLowerCase().includes(q) ||
        (d.title || '').toLowerCase().includes(q) ||
        d.kind.toLowerCase().includes(q)
    );
  }, [report, query]);

  const filteredCatalog = useMemo(() => {
    if (!report) return [];
    const q = query.trim().toLowerCase();
    if (!q) return report.catalog;
    return report.catalog.filter(
      (c) =>
        c.title.toLowerCase().includes(q) ||
        c.section.toLowerCase().includes(q) ||
        (c.api || '').toLowerCase().includes(q)
    );
  }, [report, query]);

  const counts = useMemo(() => {
    const eps = report?.endpoints || [];
    return {
      total: eps.length,
      available: eps.filter((e) => e.status === ApiAvailabilityStatus.AVAILABLE).length,
      redirect: eps.filter((e) => e.status === ApiAvailabilityStatus.REDIRECT_307).length,
      error: eps.filter((e) => e.status === ApiAvailabilityStatus.ERROR || e.status === ApiAvailabilityStatus.FORBIDDEN).length,
      notFound: eps.filter((e) => e.status === ApiAvailabilityStatus.NOT_FOUND).length,
      authReq: eps.filter((e) => e.status === ApiAvailabilityStatus.AUTH_REQUIRED).length,
    };
  }, [report]);

  const handleDownloadJson = async () => {
    if (report) {
      const json = researchReportToJson(report);
      await shareOrDownloadFile('webui-research-report.json', json, 'WebUI Research JSON');
      showToast('JSON-отчёт выгружен');
    } else if (savedSummary) {
      await shareOrDownloadFile('webui-research-report.json', savedSummary.json, 'WebUI Research JSON');
      showToast('Сохранённый JSON-отчёт выгружен');
    }
  };

  const handleDownloadText = async () => {
    if (report) {
      const text = researchReportToText(report);
      await shareOrDownloadFile('webui-research-report.txt', text, 'WebUI Research Report');
      showToast('Текстовый отчёт выгружен');
    } else if (savedSummary) {
      await shareOrDownloadFile('webui-research-report.txt', savedSummary.text, 'WebUI Research Report');
      showToast('Сохранённый текстовый отчёт выгружен');
    }
  };

  return (
    <div className="space-y-4">
      {/* Header */}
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
            <h1 className="font-display text-2xl font-bold text-white truncate">Сканер WebUI (Research)</h1>
            <p className="text-xs text-[#98ACD0] truncate">
              Полный read-only обход HTML/JS и классификация /api/ маршрутов с экспортом ZIP/JSON
            </p>
          </div>
        </div>
      </div>

      {/* Launch & Live Progress Card */}
      <InspectorCard palette={palette} highlighted>
        <SectionHeader
          title="Управление сканером WebUI"
          subtitle="Только GET-запросы в авторизованной сессии (деструктивные пути заблокированы)"
          icon={<FolderSearch className="w-4 h-4" />}
          accentColor={BrandColors.purple}
        />

        {!isAuth && (
          <div className="mb-3 rounded-xl bg-[#362811] border border-[#F5B749]/40 p-3 flex flex-wrap items-center justify-between gap-2">
            <span className="text-xs text-[#F5B749]">
              Для полного сканирования HTML, JS и защищённых API войдите в WebUI роутера.
            </span>
            <button
              type="button"
              onClick={() => setShowLoginDialog(true)}
              className="px-3 py-1.5 rounded-lg bg-[#22D3EE] text-[#060A1F] text-xs font-bold"
            >
              Войти
            </button>
          </div>
        )}

        <div className="flex flex-wrap gap-2">
          {!researchState.running ? (
            <button
              type="button"
              onClick={() => void startResearch()}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold hover:brightness-110 transition"
            >
              <Play className="w-3.5 h-3.5" />
              <span>Запустить полное сканирование</span>
            </button>
          ) : (
            <button
              type="button"
              onClick={stopResearch}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#FF5F77] text-[#1E050A] text-xs font-bold"
            >
              <Square className="w-3.5 h-3.5" />
              <span>Остановить</span>
            </button>
          )}

          {!researchState.running && report?.status === ResearchStatus.PAUSED_SESSION && (
            <button
              type="button"
              onClick={() => void resumeResearch()}
              className="inline-flex items-center gap-2 px-4 py-2.5 rounded-xl bg-[#7C3AED] text-white text-xs font-bold"
            >
              <RotateCw className="w-3.5 h-3.5" />
              <span>Продолжить сканирование</span>
            </button>
          )}

          {report && !researchState.running && (
            <>
              <button
                type="button"
                onClick={() => void exportResearchPackage()}
                className="inline-flex items-center gap-1.5 px-3.5 py-2.5 rounded-xl bg-[#3B82F6] text-white text-xs font-semibold"
              >
                <Archive className="w-3.5 h-3.5" />
                <span>Экспорт ZIP + Share</span>
              </button>
              <button
                type="button"
                onClick={() => void handleDownloadJson()}
                className="inline-flex items-center gap-1.5 px-3.5 py-2.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-[#22D3EE]"
              >
                <FileJson className="w-3.5 h-3.5" />
                <span>JSON</span>
              </button>
              <button
                type="button"
                onClick={() => void handleDownloadText()}
                className="inline-flex items-center gap-1.5 px-3.5 py-2.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white"
              >
                <FileText className="w-3.5 h-3.5" />
                <span>TXT</span>
              </button>
              <button
                type="button"
                onClick={saveResearchReport}
                className="inline-flex items-center gap-1.5 px-3 py-2.5 rounded-xl bg-[#1A254D] border border-[#283768] text-xs text-[#98ACD0] hover:text-white"
              >
                <Share2 className="w-3.5 h-3.5" />
                <span>Сохранить локально</span>
              </button>
            </>
          )}
        </div>

        {/* Live Progress */}
        {researchState.running && (
          <div className="mt-4 rounded-xl bg-[#0C1438]/80 border border-[#22D3EE]/35 p-3 space-y-2">
            <div className="flex items-center justify-between text-xs">
              <span className="text-[#22D3EE] font-semibold">Текущий путь:</span>
              <span className="font-mono-code text-white truncate max-w-[65%]">
                {researchState.progress.currentPath || '/html/index.html'}
              </span>
            </div>
            <div className="w-full h-1.5 rounded-full bg-[#1A254D] overflow-hidden">
              <div className="h-full bg-gradient-to-r from-[#22D3EE] to-[#7C3AED] animate-pulse w-2/3" />
            </div>
            <div className="grid grid-cols-3 gap-2 text-xs font-mono-code pt-1">
              <div className="text-[#98ACD0]">
                Документы: <span className="text-white font-bold">{researchState.progress.documentsRead}</span>
              </div>
              <div className="text-[#98ACD0]">
                Пути: <span className="text-white font-bold">{researchState.progress.endpointsProbed}</span>
              </div>
              <div className="text-[#98ACD0]">
                Очередь: <span className="text-white font-bold">{researchState.progress.queued}</span>
              </div>
            </div>
          </div>
        )}

        {researchState.message && (
          <p className="mt-3 text-xs text-[#22D3EE] font-medium">{researchState.message}</p>
        )}
      </InspectorCard>

      {/* Report Summary & Interactive Explorer */}
      {report ? (
        <>
          <InspectorCard palette={palette}>
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-2.5 text-xs mb-3">
              <div className="rounded-xl bg-[#1A254D]/70 border border-[#283768] p-2.5">
                <div className="text-[#98ACD0]">Статус</div>
                <div className="font-semibold text-white mt-0.5">{ResearchStatusLabels[report.status]}</div>
              </div>
              <div className="rounded-xl bg-[#1A254D]/70 border border-[#283768] p-2.5">
                <div className="text-[#98ACD0]">HTML / JS документов</div>
                <div className="font-mono-code font-bold text-[#22D3EE] mt-0.5">{report.documents.length}</div>
              </div>
              <div className="rounded-xl bg-[#1A254D]/70 border border-[#283768] p-2.5">
                <div className="text-[#98ACD0]">Путей проверено</div>
                <div className="font-mono-code font-bold text-white mt-0.5">{report.endpoints.length}</div>
              </div>
              <div className="rounded-xl bg-[#1A254D]/70 border border-[#283768] p-2.5">
                <div className="text-[#98ACD0]">Доступно (GET 2xx)</div>
                <div className="font-mono-code font-bold text-[#29D386] mt-0.5">{counts.available}</div>
              </div>
            </div>
            <KeyValueRow label="Объявлено API в JS" value={String(report.declaredApiCalls.length)} monospace />
            <KeyValueRow label="Элементов меню / UI" value={`${report.menuItems.length} / ${report.uiControls.length}`} monospace />
            <KeyValueRow label="Сохранено тел в ZIP" value={String(report.storedResources)} monospace />
            {researchState.exportedZipName && (
              <KeyValueRow label="Последний ZIP" value={researchState.exportedZipName} monospace valueColor={BrandColors.success} />
            )}
          </InspectorCard>

          {/* Search & Tabs */}
          <div className="space-y-3">
            <div className="flex flex-wrap gap-2">
              <FilterChip
                selected={activeTab === 'ENDPOINTS'}
                label={`Маршруты и API (${report.endpoints.length})`}
                onClick={() => setActiveTab('ENDPOINTS')}
              />
              <FilterChip
                selected={activeTab === 'DOCUMENTS'}
                label={`Документы HTML/JS (${report.documents.length})`}
                onClick={() => setActiveTab('DOCUMENTS')}
              />
              <FilterChip
                selected={activeTab === 'CATALOG'}
                label={`Каталог функций (${report.catalog.length})`}
                onClick={() => setActiveTab('CATALOG')}
              />
            </div>

            <div className="relative">
              <Search className="w-4 h-4 text-[#98ACD0] absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
              <input
                type="text"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Фильтр по пути, XML/JSON-полям, источнику…"
                className={`w-full rounded-xl border ${cls.borderSubtle} ${cls.secondarySurfaceBg} pl-10 pr-4 py-2.5 text-sm text-white outline-none focus:border-[#22D3EE]`}
              />
            </div>

            {activeTab === 'ENDPOINTS' && (
              <>
                <div className="flex flex-wrap gap-1.5">
                  <FilterChip selected={filter === 'ALL'} label={`Все (${counts.total})`} onClick={() => setFilter('ALL')} />
                  <FilterChip
                    selected={filter === ApiAvailabilityStatus.AVAILABLE}
                    label={`AVAILABLE (${counts.available})`}
                    accent={BrandColors.success}
                    onClick={() => setFilter(ApiAvailabilityStatus.AVAILABLE)}
                  />
                  <FilterChip
                    selected={filter === ApiAvailabilityStatus.REDIRECT_307}
                    label={`REDIRECT_307 (${counts.redirect})`}
                    accent={BrandColors.warning}
                    onClick={() => setFilter(ApiAvailabilityStatus.REDIRECT_307)}
                  />
                  <FilterChip
                    selected={filter === ApiAvailabilityStatus.ERROR}
                    label={`ERROR (${counts.error})`}
                    accent={BrandColors.error}
                    onClick={() => setFilter(ApiAvailabilityStatus.ERROR)}
                  />
                  <FilterChip
                    selected={filter === ApiAvailabilityStatus.NOT_FOUND}
                    label={`UNSUPPORTED / 404 (${counts.notFound})`}
                    accent={BrandColors.textSecondary}
                    onClick={() => setFilter(ApiAvailabilityStatus.NOT_FOUND)}
                  />
                  <FilterChip
                    selected={filter === ApiAvailabilityStatus.AUTH_REQUIRED}
                    label={`AUTH (${counts.authReq})`}
                    accent={BrandColors.warning}
                    onClick={() => setFilter(ApiAvailabilityStatus.AUTH_REQUIRED)}
                  />
                </div>

                <div className="space-y-2">
                  {filteredEndpoints.map((ep) => (
                    <InspectorCard key={ep.path} palette={palette}>
                      <div className="flex items-start justify-between gap-2">
                        <div className="min-w-0">
                          <div className="flex items-center gap-2">
                            <span className="font-mono-code text-xs sm:text-sm font-bold text-[#22D3EE] break-all">
                              {ep.path}
                            </span>
                            <button
                              type="button"
                              onClick={() => copyText('Путь API', ep.path)}
                              className="text-[#6278A0] hover:text-white shrink-0"
                            >
                              <ClipboardCopy className="w-3.5 h-3.5" />
                            </button>
                          </div>
                          <p className="text-xs text-[#98ACD0] mt-1">{ep.note}</p>
                        </div>
                        <div className="flex flex-col items-end gap-1 shrink-0">
                          <ApiStatusBadge status={ep.status} />
                          {ep.httpCode != null && (
                            <span className="text-[11px] font-mono-code text-[#6278A0]">
                              HTTP {ep.httpCode}
                              {ep.apiErrorCode ? ` • err ${ep.apiErrorCode}` : ''}
                            </span>
                          )}
                        </div>
                      </div>

                      {ep.responseFields.length > 0 && (
                        <div className="mt-2 pt-2 border-t border-white/10">
                          <div className="text-[11px] text-[#98ACD0] mb-1">Обнаруженные поля ответа:</div>
                          <div className="flex flex-wrap gap-1">
                            {ep.responseFields.slice(0, 24).map((f) => (
                              <span
                                key={f}
                                className="px-1.5 py-0.5 rounded bg-[#0C1438] border border-[#283768] font-mono-code text-[10px] text-white"
                              >
                                {f}
                              </span>
                            ))}
                          </div>
                        </div>
                      )}

                      {(ep.declaredMethods.length > 0 || ep.discoveredIn.length > 0) && (
                        <div className="mt-2 flex flex-wrap gap-3 text-[11px] text-[#6278A0]">
                          {ep.declaredMethods.length > 0 && (
                            <span>Методы в JS: {ep.declaredMethods.join(', ')}</span>
                          )}
                          {ep.discoveredIn.length > 0 && (
                            <span className="truncate max-w-full">
                              Источник: {ep.discoveredIn.slice(0, 2).join(', ')}
                            </span>
                          )}
                        </div>
                      )}
                    </InspectorCard>
                  ))}
                  {filteredEndpoints.length === 0 && (
                    <InspectorCard palette={palette}>
                      <p className="text-xs text-[#98ACD0] text-center py-3">
                        Маршруты по выбранному фильтру не найдены.
                      </p>
                    </InspectorCard>
                  )}
                </div>
              </>
            )}

            {activeTab === 'DOCUMENTS' && (
              <div className="space-y-2">
                {filteredDocuments.map((doc) => (
                  <InspectorCard key={doc.path} palette={palette}>
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex items-center gap-2 min-w-0">
                        <FileCode2 className="w-4 h-4 text-[#22D3EE] shrink-0" />
                        <div className="min-w-0">
                          <div className="font-mono-code text-xs font-bold text-white truncate">{doc.path}</div>
                          <div className="text-[11px] text-[#98ACD0] truncate">
                            {doc.kind} • {doc.sizeBytes} Б • ссылок: {doc.linksFound} • API: {doc.apiPathsFound}
                            {doc.title ? ` • ${doc.title}` : ''}
                          </div>
                        </div>
                      </div>
                      <span className="font-mono-code text-xs text-[#29D386] shrink-0">
                        HTTP {doc.statusCode ?? '—'}
                      </span>
                    </div>
                  </InspectorCard>
                ))}
              </div>
            )}

            {activeTab === 'CATALOG' && (
              <div className="space-y-2">
                {filteredCatalog.map((entry) => (
                  <InspectorCard key={entry.id} palette={palette}>
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="text-sm font-semibold text-white">{entry.title}</div>
                        <div className="text-xs text-[#98ACD0]">{entry.section} • {entry.purpose}</div>
                        {entry.api && (
                          <div className="font-mono-code text-xs text-[#22D3EE] mt-1">{entry.api}</div>
                        )}
                      </div>
                      <span className="px-2 py-0.5 rounded-lg bg-[#1A254D] border border-[#283768] text-[11px] text-[#22D3EE] shrink-0">
                        {CatalogStatusLabels[entry.status]}
                      </span>
                    </div>
                  </InspectorCard>
                ))}
              </div>
            )}
          </div>
        </>
      ) : savedSummary ? (
        <InspectorCard palette={palette}>
          <SectionHeader
            title="Сохранённый снимок последнего сканирования"
            subtitle={`Базовый URL: ${savedSummary.baseUrl} • Документов: ${savedSummary.documentsCount}, маршрутов: ${savedSummary.endpointsCount} (доступно ${savedSummary.availableCount})`}
            icon={<FileJson className="w-4 h-4" />}
            accentColor={BrandColors.cyan}
          />
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => void handleDownloadJson()}
              className="px-3.5 py-2 rounded-xl bg-[#22D3EE] text-[#060A1F] text-xs font-bold"
            >
              Скачать сохранённый JSON
            </button>
            <button
              type="button"
              onClick={() => void handleDownloadText()}
              className="px-3.5 py-2 rounded-xl bg-[#1A254D] border border-[#283768] text-xs font-semibold text-white"
            >
              Скачать текстовый отчёт
            </button>
          </div>
        </InspectorCard>
      ) : (
        <InspectorCard palette={palette}>
          <p className="text-sm text-[#98ACD0]">
            Запустите сканер WebUI, чтобы исследовать все HTML-страницы, JavaScript-модули, доступные /api/ маршруты, их поля ответа и выгрузить полный исследовательский ZIP-архив.
          </p>
        </InspectorCard>
      )}
    </div>
  );
};
