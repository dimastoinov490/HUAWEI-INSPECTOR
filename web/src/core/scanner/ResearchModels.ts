import { type ApiAvailabilityStatus } from '../models/diagnosticModels';

export enum ResearchStatus {
  IDLE = 'IDLE',
  RUNNING = 'RUNNING',
  PAUSED_SESSION = 'PAUSED_SESSION',
  COMPLETED = 'COMPLETED',
  FAILED = 'FAILED',
}

export const ResearchStatusLabels: Record<ResearchStatus, string> = {
  [ResearchStatus.IDLE]: 'Не запускалось',
  [ResearchStatus.RUNNING]: 'Сканирование…',
  [ResearchStatus.PAUSED_SESSION]: 'Пауза: сессия истекла',
  [ResearchStatus.COMPLETED]: 'Завершено',
  [ResearchStatus.FAILED]: 'Ошибка',
};

export enum CatalogStatus {
  FOUND = 'FOUND',
  API_IDENTIFIED = 'API_IDENTIFIED',
  CONFIRMED_ON_ROUTER = 'CONFIRMED_ON_ROUTER',
  IMPLEMENTED = 'IMPLEMENTED',
  TESTED = 'TESTED',
  UNSUPPORTED = 'UNSUPPORTED',
  ACCESS_DENIED = 'ACCESS_DENIED',
  UNKNOWN = 'UNKNOWN',
}

export const CatalogStatusLabels: Record<CatalogStatus, string> = {
  [CatalogStatus.FOUND]: 'Обнаружена',
  [CatalogStatus.API_IDENTIFIED]: 'API найден',
  [CatalogStatus.CONFIRMED_ON_ROUTER]: 'Проверена на роутере',
  [CatalogStatus.IMPLEMENTED]: 'Реализована',
  [CatalogStatus.TESTED]: 'Проверена после реализации',
  [CatalogStatus.UNSUPPORTED]: 'Не поддерживается',
  [CatalogStatus.ACCESS_DENIED]: 'Доступ запрещён',
  [CatalogStatus.UNKNOWN]: 'Не установлено',
};

export interface ResearchDocument {
  path: string;
  kind: string;
  statusCode?: number | null;
  contentType?: string | null;
  sizeBytes: number;
  title?: string | null;
  linksFound: number;
  apiPathsFound: number;
  truncated: boolean;
  declaredBytes?: number | null;
}

export interface CollectedResource {
  path: string;
  requestPath: string;
  bytes: Uint8Array;
  originalBytes: number;
  truncated: boolean;
  httpStatus?: number | null;
  contentType?: string | null;
  source: string;
}

export interface SkippedResource {
  path: string;
  reason: string;
  sizeBytes?: number | null;
}

export interface ResearchMenuItem {
  page: string;
  label: string;
  target: string;
}

export interface ResearchUiControl {
  page: string;
  kind: string;
  name?: string | null;
  label?: string | null;
  options: string[];
}

export interface ResearchJsFile {
  path: string;
  functions: string[];
  apiCallsFound: number;
}

export interface ResearchApiCall {
  path: string;
  declaredIn: string;
  declaredMethod: string;
  requestFields: string[];
}

export interface ResearchEndpoint {
  path: string;
  methods: string[];
  discoveredIn: string[];
  status: ApiAvailabilityStatus;
  httpCode?: number | null;
  apiErrorCode?: string | null;
  format?: string | null;
  note: string;
  responseFields: string[];
  declaredMethods: string[];
  truncated: boolean;
}

export interface ResearchCatalogEntry {
  id: string;
  title: string;
  section: string;
  page?: string | null;
  purpose: string;
  api?: string | null;
  params: string[];
  status: CatalogStatus;
  note: string;
}

export interface NetworkLogEntry {
  url: string;
  method: string;
  requestTimeMillis: number;
  safeHeaders: Record<string, string>;
  requestParamsRedacted: string;
  httpStatus?: number | null;
  apiErrorCode?: string | null;
  responseSnippetRedacted: string;
  latencyMs: number;
  error?: string | null;
}

export interface ResearchProgress {
  currentPath: string;
  documentsRead: number;
  endpointsProbed: number;
  queued: number;
}

export interface ResearchReport {
  baseUrl: string;
  status: ResearchStatus;
  startedAtMillis: number;
  finishedAtMillis?: number | null;
  documents: ResearchDocument[];
  endpoints: ResearchEndpoint[];
  skippedPaths: string[];
  probeLimitPaths: string[];
  skippedResources: SkippedResource[];
  storedResources: number;
  errors: string[];
  note: string;
  context: Record<string, string>;
  menuItems: ResearchMenuItem[];
  uiControls: ResearchUiControl[];
  jsFiles: ResearchJsFile[];
  declaredApiCalls: ResearchApiCall[];
  catalog: ResearchCatalogEntry[];
}

export interface ResearchRunState {
  running: boolean;
  progress: ResearchProgress;
  report: ResearchReport | null;
  savedFiles: string[];
  exportedZipName: string | null;
  exportedZipBlob: Blob | null;
  message: string | null;
  requiresLogin: boolean;
}

export function createInitialResearchRunState(): ResearchRunState {
  return {
    running: false,
    progress: { currentPath: '', documentsRead: 0, endpointsProbed: 0, queued: 0 },
    report: null,
    savedFiles: [],
    exportedZipName: null,
    exportedZipBlob: null,
    message: null,
    requiresLogin: false,
  };
}

function formatTs(millis: number): string {
  const d = new Date(millis);
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

export function researchReportToJson(report: ResearchReport): string {
  const availableCount = report.endpoints.filter((e) => e.status === 'AVAILABLE').length;
  const confirmedCount = report.catalog.filter(
    (c) => c.status === CatalogStatus.CONFIRMED_ON_ROUTER
  ).length;

  const catalogSummary: Record<string, number> = {};
  for (const s of Object.values(CatalogStatus)) {
    catalogSummary[s] = report.catalog.filter((c) => c.status === s).length;
  }

  const obj = {
    report: 'Huawei Router Inspector — полное исследование WebUI',
    schemaVersion: 2,
    generatedAt: formatTs(report.finishedAtMillis ?? report.startedAtMillis),
    generatedAtMillis: report.finishedAtMillis ?? report.startedAtMillis,
    router: {
      baseUrl: report.baseUrl,
      status: report.status,
      statusLabel: ResearchStatusLabels[report.status],
      note: report.note,
    },
    session: {
      interrupted: report.status === ResearchStatus.PAUSED_SESSION,
      ...report.context,
    },
    statistics: {
      documents: report.documents.length,
      pages: report.documents.filter((d) => d.kind === 'HTML').length,
      javascriptFiles: report.jsFiles.length,
      menuItems: report.menuItems.length,
      uiControls: report.uiControls.length,
      endpoints: report.endpoints.length,
      availableEndpoints: availableCount,
      declaredApiCalls: report.declaredApiCalls.length,
      catalogEntries: report.catalog.length,
      confirmedOnRouter: confirmedCount,
      skippedPaths: report.skippedPaths.length,
      probeLimitPaths: report.probeLimitPaths.length,
      storedResources: report.storedResources,
      skippedResources: report.skippedResources.length,
      errors: report.errors.length,
    },
    catalogSummary,
    documents: report.documents.map((doc) => ({
      path: doc.path,
      kind: doc.kind,
      httpCode: doc.statusCode ?? null,
      contentType: doc.contentType ?? null,
      sizeBytes: doc.sizeBytes,
      declaredBytes: doc.declaredBytes ?? null,
      truncated: doc.truncated,
      title: doc.title ?? null,
      linksFound: doc.linksFound,
      apiPathsFound: doc.apiPathsFound,
    })),
    menuItems: report.menuItems,
    uiControls: report.uiControls,
    jsFiles: report.jsFiles,
    endpoints: report.endpoints.map((ep) => ({
      path: ep.path,
      methods: ep.methods,
      declaredMethods: ep.declaredMethods,
      discoveredIn: ep.discoveredIn,
      status: ep.status,
      httpCode: ep.httpCode ?? null,
      apiErrorCode: ep.apiErrorCode ?? null,
      format: ep.format ?? null,
      responseFields: ep.responseFields,
      note: ep.note,
    })),
    declaredApiCalls: report.declaredApiCalls,
    catalog: report.catalog.map((c) => ({
      id: c.id,
      title: c.title,
      section: c.section,
      page: c.page ?? null,
      purpose: c.purpose,
      api: c.api ?? null,
      params: c.params,
      status: c.status,
      statusLabel: CatalogStatusLabels[c.status],
      note: c.note,
    })),
    skippedResources: report.skippedResources,
    skippedPaths: report.skippedPaths,
    probeLimitPaths: report.probeLimitPaths,
    errors: report.errors,
    safety: {
      readOnly: true,
      methodsIssued: ['GET'],
      blockedOperations: [
        'reboot',
        'reset',
        'factory',
        'firmware upgrade',
        'restore',
        'backup',
        'logout',
        'plmn-list',
      ],
      bodiesInReport: false,
      bodiesInZipArchive: true,
      cookiesStored: false,
    },
  };
  return JSON.stringify(obj, null, 2);
}

export function researchReportToText(report: ResearchReport): string {
  const lines: string[] = [];
  const availableCount = report.endpoints.filter((e) => e.status === 'AVAILABLE').length;
  lines.push('Huawei Router Inspector — полное исследование WebUI');
  lines.push('='.repeat(56));
  lines.push(`Время: ${formatTs(report.finishedAtMillis ?? report.startedAtMillis)}`);
  lines.push(`Роутер: ${report.baseUrl}`);
  lines.push(`Статус: ${ResearchStatusLabels[report.status]}`);
  if (report.note) lines.push(`Примечание: ${report.note}`);
  if (Object.keys(report.context).length > 0) {
    lines.push('');
    lines.push('[Контекст]');
    for (const [k, v] of Object.entries(report.context)) {
      lines.push(`${k}: ${v}`);
    }
  }
  lines.push('');
  lines.push('[Статистика]');
  lines.push(`Документов прочитано: ${report.documents.length}`);
  lines.push(`  из них страниц HTML: ${report.documents.filter((d) => d.kind === 'HTML').length}`);
  lines.push(`  из них JavaScript: ${report.jsFiles.length}`);
  lines.push(`Пунктов меню найдено: ${report.menuItems.length}`);
  lines.push(`Элементов управления найдено: ${report.uiControls.length}`);
  lines.push(`Путей найдено/опрошено: ${report.endpoints.length}`);
  lines.push(`Доступно (GET 2xx): ${availableCount}`);
  lines.push(`API, объявленных в JS: ${report.declaredApiCalls.length}`);
  lines.push(`Записей в каталоге функций: ${report.catalog.length}`);
  lines.push(`Пропущено намеренно: ${report.skippedPaths.length}`);
  lines.push(`Не опрошено из-за лимита: ${report.probeLimitPaths.length}`);
  lines.push(`Сохранено тел в ZIP-архив: ${report.storedResources}`);
  lines.push(`Ошибок: ${report.errors.length}`);

  lines.push('');
  lines.push('[Найденные пути и API (только GET)]');
  for (const ep of report.endpoints) {
    lines.push(
      `${ep.path} — ${ep.status}${ep.httpCode ? ` (HTTP ${ep.httpCode})` : ''}${ep.apiErrorCode ? ` (код ${ep.apiErrorCode})` : ''} · ${ep.note}`
    );
    if (ep.declaredMethods.length > 0) {
      lines.push(`  объявлено в JS: ${ep.declaredMethods.join(', ')} (не выполнялось)`);
    }
    if (ep.responseFields.length > 0) {
      lines.push(`  поля ответа: ${ep.responseFields.join(', ')}`);
    }
  }

  lines.push('');
  lines.push('Безопасность: сканер выполняет только GET-запросы в авторизованной сессии приложения.');
  return lines.join('\n');
}
