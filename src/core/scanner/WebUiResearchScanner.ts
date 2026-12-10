import { type HiLinkHttpResponse } from '../hilink/HuaweiHiLinkClient';
import { HuaweiPayloadParser, PayloadFormat } from '../hilink/HuaweiPayloadParser';
import { ApiAvailabilityStatus } from '../models/diagnosticModels';
import {
  CatalogStatus,
  type CollectedResource,
  type NetworkLogEntry,
  type ResearchApiCall,
  type ResearchCatalogEntry,
  type ResearchDocument,
  type ResearchEndpoint,
  type ResearchJsFile,
  type ResearchMenuItem,
  type ResearchProgress,
  type ResearchReport,
  ResearchStatus,
  type ResearchUiControl,
  type SkippedResource,
} from './ResearchModels';
import { SecretRedactor } from './SecretRedactor';

type ItemKind = 'DOCUMENT' | 'ENDPOINT';

interface QueueItem {
  path: string;
  kind: ItemKind;
  depth: number;
  discoveredIn: string;
}

interface EndpointAccumulator {
  path: string;
  discoveredIn: string[];
}

const utf8Encoder = new TextEncoder();

function encodeUtf8(str: string): Uint8Array {
  return utf8Encoder.encode(str);
}

function uint8Equal(a: Uint8Array, b: Uint8Array): boolean {
  if (a.byteLength !== b.byteLength) return false;
  for (let i = 0; i < a.byteLength; i++) {
    if (a[i] !== b[i]) return false;
  }
  return true;
}

const MAX_RESOURCE_BYTES = 2 * 1024 * 1024;
const MAX_TOTAL_COLLECTED_BYTES = 64 * 1024 * 1024;
const DEFAULT_MAX_DOCUMENTS = 300;
const DEFAULT_MAX_ENDPOINT_PROBES = 320;
const MAX_DEPTH = 5;
const MAX_REFERENCES_PER_DOCUMENT = 150;
const MAX_PATH_LENGTH = 512;
const MAX_MENU_ITEMS = 300;
const MAX_UI_CONTROLS = 400;
const MAX_JS_FUNCTIONS = 60;
const MAX_DECLARED_CALLS = 800;
const MAX_RESPONSE_FIELDS = 40;
const DECLARED_CALL_WINDOW = 240;

const SEEDS = [
  '/',
  '/html/home.html',
  '/html/index.html',
  '/html/content.html',
  '/html/redirect.html',
  '/config/global/config.xml',
  '/config/pc/config.xml',
  '/config/wifi/configure.xml',
  '/config/dialup/config.xml',
  '/config/lan/config.xml',
  '/html/backup.html',
  '/html/restore.html',
  '/html/reset.html',
  '/html/upgrade.html',
  '/js/configuration.js',
  '/js/backup.js',
  '/js/restore.js',
  '/js/reset.js',
];

const DOCUMENT_EXTENSIONS = new Set(['html', 'htm', 'js', 'xml', 'json', 'txt']);

const SKIPPED_EXTENSIONS = new Set([
  'css', 'png', 'jpg', 'jpeg', 'gif', 'svg', 'ico', 'webp',
  'woff', 'woff2', 'ttf', 'eot', 'otf', 'mp4', 'mp3', 'wav',
  'pdf', 'zip', 'gz', 'map', 'apk',
]);

const BLOCKED_SEGMENT_PREFIXES = [
  'reboot', 'reset', 'factory', 'restore', 'backup', 'upgrade', 'firmware',
  'logout', 'plmn-list', 'erase', 'delete', 'unlock',
  'simlock', 'pin-manage', 'pin_enable', 'disconnect',
  'downloadcfg', 'uploadconfigfile', 'nvram',
];

const STATIC_SAFE_EXTENSIONS = new Set(['html', 'htm', 'js', 'css']);

const MODULE_FLAG_BY_PREFIX: Array<[string, string]> = [
  ['/api/ussd/', 'ussd_enabled'],
  ['/api/sdcard/', 'sdcard_enabled'],
  ['/api/stk/', 'stk_enabled'],
  ['/api/pb/', 'pb_enabled'],
  ['/api/cradle/', 'cradle_enabled'],
  ['/api/vpn/', 'vpn_enabled'],
  ['/api/sntp/', 'sntp_enabled'],
  ['/api/voice/', 'volte_enabled'],
  ['/api/staticroute/', 'static_route_enabled'],
  ['/api/dns/static-dns', 'staticdns_enabled'],
  ['/api/security/acl', 'aclEnabled'],
  ['/api/led/circle-switch', 'ledCtrlEnable'],
];

const POST_ONLY_PATHS = new Set([
  '/api/device/control',
  '/api/device/uploadconfigfile',
  '/api/device/antenna_set_type',
  '/api/device/usb-tethering-switch',
  '/api/sms/sms-list',
  '/api/sms/send-sms',
  '/api/sms/set-read',
  '/api/sms/delete-sms',
  '/api/sms/sms-delete-phone',
  '/api/sms/sms-list-phone',
  '/api/sms/sms-list-contact',
  '/api/online-update/check-new-version',
  '/api/online-update/ack-newversion',
  '/api/online-update/ack-readytoupdate',
  '/api/monitoring/clear-traffic',
  '/api/wlan/wifiaddprofile',
  '/api/wlan/wifidial',
  '/api/filemanager/upload',
  '/api/ntwk/uploadvpncerts',
  '/api/user/challenge_login',
  '/api/user/authentication_login',
  '/api/user/password_scram',
  '/api/user/session',
]);

const SECTIONS: Array<[string, string]> = [
  ['/api/sms/', 'SMS'],
  ['/api/ussd/', 'USSD'],
  ['/api/phonebook/', 'Контакты'],
  ['/api/contacts/', 'Контакты'],
  ['/api/wlan/', 'Wi-Fi'],
  ['/api/dhcp/', 'LAN и DHCP'],
  ['/api/lan/', 'LAN и DHCP'],
  ['/api/dialup/', 'Мобильная сеть'],
  ['/api/monitoring/', 'Мониторинг'],
  ['/api/device/', 'Устройство'],
  ['/api/information/', 'Устройство'],
  ['/api/user/', 'Администратор'],
  ['/api/account/', 'Администратор'],
  ['/api/security/', 'Безопасность'],
  ['/api/pin/', 'SIM и PIN'],
  ['/api/net/', 'Сеть и оператор'],
  ['/api/ntwk/', 'Сеть и оператор'],
  ['/api/online-update/', 'Обновление прошивки'],
  ['/api/statistics/', 'Статистика трафика'],
  ['/api/traffic/', 'Статистика трафика'],
  ['/api/time/', 'Время'],
  ['/api/sdcard/', 'SD-карта'],
  ['/api/redirection/', 'Редирект'],
];

const NON_REQUEST_TAGS = new Set([
  'html', 'head', 'body', 'script', 'style', 'div', 'span', 'p', 'a', 'br',
  'table', 'tr', 'td', 'th', 'img', 'link', 'meta', 'form', 'input', 'select',
  'option', 'textarea', 'button', 'iframe', 'ul', 'ol', 'li', 'label', 'h1', 'h2',
  'h3', 'h4', 'section', 'header', 'footer', 'nav', 'title',
]);

const NON_MENU_XML_TAGS = new Set([
  'config', 'menu', 'menu_v2', 'main', 'sub', 'item', 'index', 'enable', 'title',
  'id', 'name', 'type', 'value', 'response', 'error', 'code', 'message', 'xml',
  'true', 'false', '0', '1',
]);

const PAGENAME_VALUE_RE = /^[a-zA-Z0-9_-]{2,48}$/;

export type ResearchFetchFn = (path: string) => Promise<HiLinkHttpResponse>;

export class WebUiResearchScanner {
  static readonly MAX_RESOURCE_BYTES = MAX_RESOURCE_BYTES;
  static readonly MAX_TOTAL_COLLECTED_BYTES = MAX_TOTAL_COLLECTED_BYTES;
  static readonly DEFAULT_MAX_DOCUMENTS = DEFAULT_MAX_DOCUMENTS;
  static readonly DEFAULT_MAX_ENDPOINT_PROBES = DEFAULT_MAX_ENDPOINT_PROBES;

  private readonly fetch: ResearchFetchFn;
  private readonly maxDocuments: number;
  private readonly maxEndpointProbes: number;

  private queue: QueueItem[] = [];
  private queuedPaths = new Set<string>();
  private visitedDocuments = new Set<string>();
  private documents: ResearchDocument[] = [];
  private endpoints = new Map<string, EndpointAccumulator>();
  private endpointResults = new Map<string, ResearchEndpoint>();
  private skippedPaths = new Set<string>();
  private probeLimitPaths = new Set<string>();
  private errors: string[] = [];

  private menuItems: ResearchMenuItem[] = [];
  private menuKeys = new Set<string>();

  private collected = new Map<string, CollectedResource>();
  private skipped: SkippedResource[] = [];
  private netLog: NetworkLogEntry[] = [];
  private collectedBytesTotal = 0;

  private uiControls: ResearchUiControl[] = [];
  private uiControlKeys = new Set<string>();
  private jsFiles: ResearchJsFile[] = [];
  private declaredCalls = new Map<string, ResearchApiCall>();

  private baseUrl = '';
  private startedAtMillis = 0;
  private finishedAtMillis: number | null = null;
  private status: ResearchStatus = ResearchStatus.IDLE;
  private note = '';
  private endpointProbes = 0;
  private documentLimitReached = false;
  private moduleFlags = new Map<string, boolean>();
  private abortRequested = false;

  constructor(
    fetch: ResearchFetchFn,
    maxDocuments = DEFAULT_MAX_DOCUMENTS,
    maxEndpointProbes = DEFAULT_MAX_ENDPOINT_PROBES
  ) {
    this.fetch = fetch;
    this.maxDocuments = maxDocuments;
    this.maxEndpointProbes = maxEndpointProbes;
  }

  get isRunning(): boolean {
    return this.status === ResearchStatus.RUNNING;
  }

  hasResumableSession(): boolean {
    return this.status === ResearchStatus.PAUSED_SESSION && this.queue.length > 0;
  }

  stop(): void {
    this.abortRequested = true;
  }

  collectedResources(): Record<string, CollectedResource> {
    const out: Record<string, CollectedResource> = {};
    for (const [k, v] of this.collected.entries()) {
      out[k] = v;
    }
    return out;
  }

  skippedResources(): SkippedResource[] {
    return [...this.skipped];
  }

  networkLog(): NetworkLogEntry[] {
    return [...this.netLog];
  }

  async start(
    baseUrl: string,
    onProgress: (progress: ResearchProgress) => void = () => {}
  ): Promise<ResearchReport> {
    this.reset();
    this.baseUrl = baseUrl.replace(/\/+$/, '');
    this.startedAtMillis = Date.now();
    this.status = ResearchStatus.RUNNING;
    this.note = 'Сканирование выполняется в авторизованной сессии приложения, только GET-запросы';
    for (const seed of SEEDS) {
      this.enqueue(seed, 'DOCUMENT', 0, 'seed');
    }
    this.enqueue('/api/global/module-switch', 'ENDPOINT', 0, 'seed');
    return this.drain(onProgress);
  }

  async resume(onProgress: (progress: ResearchProgress) => void = () => {}): Promise<ResearchReport> {
    if (this.status !== ResearchStatus.PAUSED_SESSION) return this.currentReport();
    this.abortRequested = false;
    this.status = ResearchStatus.RUNNING;
    this.finishedAtMillis = null;
    this.note = 'Сканирование продолжено после повторного входа';
    return this.drain(onProgress);
  }

  currentReport(): ResearchReport {
    return {
      baseUrl: this.baseUrl,
      status: this.status,
      startedAtMillis: this.startedAtMillis,
      finishedAtMillis: this.finishedAtMillis,
      documents: [...this.documents],
      endpoints: Array.from(this.endpointResults.values()),
      skippedPaths: Array.from(this.skippedPaths),
      probeLimitPaths: Array.from(this.probeLimitPaths),
      skippedResources: [...this.skipped],
      storedResources: this.collected.size,
      errors: [...this.errors],
      note: this.note,
      context: {},
      menuItems: [...this.menuItems],
      uiControls: [...this.uiControls],
      jsFiles: [...this.jsFiles],
      declaredApiCalls: Array.from(this.declaredCalls.values()),
      catalog: this.buildCatalog(),
    };
  }

  reset(): void {
    this.queue = [];
    this.queuedPaths.clear();
    this.visitedDocuments.clear();
    this.documents = [];
    this.endpoints.clear();
    this.endpointResults.clear();
    this.skippedPaths.clear();
    this.probeLimitPaths.clear();
    this.errors = [];
    this.menuItems = [];
    this.menuKeys.clear();
    this.uiControls = [];
    this.uiControlKeys.clear();
    this.jsFiles = [];
    this.declaredCalls.clear();
    this.collected.clear();
    this.skipped = [];
    this.netLog = [];
    this.collectedBytesTotal = 0;
    this.baseUrl = '';
    this.startedAtMillis = 0;
    this.finishedAtMillis = null;
    this.status = ResearchStatus.IDLE;
    this.note = '';
    this.endpointProbes = 0;
    this.documentLimitReached = false;
    this.moduleFlags.clear();
    this.abortRequested = false;
  }

  private async drain(onProgress: (progress: ResearchProgress) => void): Promise<ResearchReport> {
    try {
      while (this.queue.length > 0) {
        if (this.abortRequested) {
          this.status = ResearchStatus.PAUSED_SESSION;
          this.finishedAtMillis = Date.now();
          this.note = 'Сканирование остановлено пользователем.';
          onProgress(this.progress(''));
          return this.currentReport();
        }

        if (this.documents.length >= this.maxDocuments && !this.documentLimitReached) {
          this.documentLimitReached = true;
          const retained = this.queue.filter((i) => i.kind !== 'DOCUMENT');
          this.queuedPaths.clear();
          this.queue = [];
          for (const it of retained) {
            this.queue.push(it);
            this.queuedPaths.add(it.path);
          }
          this.note = `Достигнут лимит документов (${this.maxDocuments}); непроверенные ссылки не запрашивались`;
          if (this.queue.length === 0) break;
        }

        const item = this.queue.shift()!;
        this.queuedPaths.delete(item.path);

        const resp = await this.fetch(item.path);
        if (this.isSessionExpired(resp)) {
          this.queue.unshift(item);
          this.queuedPaths.add(item.path);
          this.status = ResearchStatus.PAUSED_SESSION;
          this.finishedAtMillis = Date.now();
          this.note =
            'Сессия WebUI истекла или была завершена роутером. ' +
            `Сканирование приостановлено на ${item.path}; после повторного входа его можно продолжить.`;
          this.errors.push(`Сессия истекла на ${item.path} (HTTP ${resp.statusCode ?? '—'})`);
          onProgress(this.progress(item.path));
          return this.currentReport();
        }

        if (item.kind === 'DOCUMENT') {
          this.handleDocument(item, resp);
        } else {
          this.handleEndpoint(item, resp);
        }
        onProgress(this.progress(item.path));
      }

      if (this.status === ResearchStatus.RUNNING) {
        this.status = ResearchStatus.COMPLETED;
        this.finishedAtMillis = Date.now();
        let limits = '';
        if (this.documentLimitReached) {
          limits += ` Предел документов (${this.maxDocuments}) достигнут: часть ссылок не читалась.`;
        }
        if (this.probeLimitPaths.size > 0) {
          limits += ` Опрос API остановлен на лимите ${this.maxEndpointProbes}; не опрошено путей: ${this.probeLimitPaths.size}.`;
        }
        this.note =
          `Сканирование завершено: прочитано ${this.documents.length} документов, ` +
          `проверено ${this.endpointResults.size} путей, в каталоге ${this.buildCatalog().length} записей.${limits}`;
      }
    } catch (err) {
      this.status = ResearchStatus.FAILED;
      this.finishedAtMillis = Date.now();
      this.note = `Сканирование прервано: ${err instanceof Error ? err.message : String(err)}`;
      this.errors.push(this.note);
    }
    return this.currentReport();
  }

  private storeResource(
    archiveKey: string,
    requestPath: string,
    resp: HiLinkHttpResponse,
    body: string,
    source: string
  ): void {
    const raw = encodeUtf8(body);
    const declaredLength = resp.contentLength ?? null;
    if (raw.byteLength === 0) {
      this.skipped.push({
        path: requestPath,
        reason: resp.reachable
          ? 'Пустой ответ (0 байт)'
          : `Нет ответа: ${resp.errorMessage ?? resp.errorType ?? 'сеть'}`,
        sizeBytes: declaredLength,
      });
      return;
    }
    if (this.collected.has(archiveKey)) {
      const existing = this.collected.get(archiveKey);
      if (existing && !uint8Equal(existing.bytes, raw)) {
        this.skipped.push({
          path: requestPath,
          reason: 'Повторный ответ по тому же архиву (сохранён первый вариант)',
          sizeBytes: raw.byteLength,
        });
      }
      return;
    }

    let stored = raw;
    let truncated = resp.truncated;
    if (stored.byteLength > MAX_RESOURCE_BYTES) {
      stored = stored.slice(0, MAX_RESOURCE_BYTES);
      truncated = true;
    }
    if (this.collectedBytesTotal + stored.byteLength > MAX_TOTAL_COLLECTED_BYTES) {
      this.skipped.push({
        path: requestPath,
        reason: `Исчерпан бюджет архива ${MAX_TOTAL_COLLECTED_BYTES} Б (уже собрано ${this.collectedBytesTotal} Б)`,
        sizeBytes: stored.byteLength,
      });
      return;
    }

    const contentType =
      resp.headers.find((h) => h.name.toLowerCase() === 'content-type')?.value ?? null;

    this.collected.set(archiveKey, {
      path: archiveKey,
      requestPath,
      bytes: stored,
      originalBytes: Math.max(resp.bytesRead || 0, declaredLength ?? 0, raw.byteLength),
      truncated,
      httpStatus: resp.statusCode ?? null,
      contentType,
      source,
    });
    this.collectedBytesTotal += stored.byteLength;
  }

  private sanitizeResourceName(path: string, extension?: string): string {
    const base = path.replace(/^\/+/, '').replace(/\//g, '_');
    const lower = base.toLowerCase();
    const ext =
      extension ??
      (lower.endsWith('.json')
        ? 'json'
        : lower.endsWith('.xml')
          ? 'xml'
          : lower.endsWith('.html') || lower.endsWith('.htm')
            ? 'html'
            : lower.endsWith('.js')
              ? 'js'
              : lower.endsWith('.css')
                ? 'css'
                : 'txt');
    const safe = base.replace(/[^A-Za-z0-9._-]/g, '_').slice(0, 120);
    return safe.toLowerCase().endsWith(`.${ext.toLowerCase()}`) ? safe : `${safe}.${ext}`;
  }

  private documentArchiveKey(path: string): string {
    const key = path.replace(/^\/+/, '');
    return key.trim() ? key : 'index-root.html';
  }

  private progress(currentPath: string): ResearchProgress {
    return {
      currentPath,
      documentsRead: this.documents.length,
      endpointsProbed: this.endpointResults.size,
      queued: this.queue.length,
    };
  }

  private handleDocument(item: QueueItem, resp: HiLinkHttpResponse): void {
    this.visitedDocuments.add(item.path);
    const body = resp.body || '';
    if (this.isSoft404ErrorStub(resp, body)) {
      this.skipped.push({
        path: item.path,
        reason: 'Отсутствует в прошивке (код 100003)',
        sizeBytes: encodeUtf8(body).byteLength,
      });
      return;
    }

    const kind = this.detectKind(item.path, resp, body);
    const refs = this.extractReferences(item.path, body, kind);

    this.storeResource(this.documentArchiveKey(item.path), item.path, resp, body, 'webui');
    const qIdx = resp.url.indexOf('?');
    const queryStr = qIdx >= 0 ? resp.url.slice(qIdx + 1) : '';
    this.netLog.push({
      url: SecretRedactor.redactUrl(resp.url),
      method: 'GET',
      requestTimeMillis: Date.now(),
      safeHeaders: SecretRedactor.redactHeaders(resp.headers),
      requestParamsRedacted: queryStr ? SecretRedactor.redactUrl(queryStr) : '',
      httpStatus: resp.statusCode ?? null,
      apiErrorCode: resp.apiError?.code ?? null,
      responseSnippetRedacted: SecretRedactor.redact(body.slice(0, 512)),
      latencyMs: resp.latencyMs,
      error: this.describeFailure(resp),
    });

    const contentType =
      resp.headers.find((h) => h.name.toLowerCase() === 'content-type')?.value ?? null;
    const sizeBytes = resp.bytesRead > 0 ? resp.bytesRead : encodeUtf8(body).byteLength;

    this.documents.push({
      path: item.path,
      kind,
      statusCode: resp.statusCode ?? null,
      contentType,
      sizeBytes,
      title: this.extractTitle(body, kind),
      linksFound: refs.documents.length,
      apiPathsFound: refs.apiPaths.length,
      truncated: resp.truncated,
      declaredBytes: resp.contentLength ?? null,
    });

    if (!resp.reachable) {
      this.errors.push(`${item.path}: ${this.describeFailure(resp) ?? 'нет ответа'}`);
    } else {
      if (resp.readError) this.errors.push(`${item.path}: ${resp.readError}`);
      if (resp.truncated) {
        this.errors.push(
          `${item.path}: ответ усечён на лимите ${MAX_RESOURCE_BYTES} Б (заявлено ${resp.contentLength ?? 'неизвестно'} Б); сохранён фрагмент`
        );
      }
    }

    if (kind === 'HTML') {
      this.collectMenuItems(item.path, body);
      this.collectUiControls(item.path, body);
      this.collectScriptAnalysis(item.path, body);
    } else if (kind === 'JS') {
      this.jsFiles.push(this.collectScriptAnalysis(item.path, body));
    } else if (kind === 'XML') {
      const scripts = this.collectXmlMenuItems(item.path, body);
      for (const scriptPath of scripts) {
        this.enqueue(scriptPath, 'DOCUMENT', item.depth + 1, item.path);
      }
    }

    for (const docPath of refs.documents) {
      this.enqueue(docPath, 'DOCUMENT', item.depth + 1, item.path);
    }
    for (const apiPath of refs.apiPaths) {
      this.enqueue(apiPath, 'ENDPOINT', item.depth, item.path);
    }
  }

  private handleEndpoint(item: QueueItem, resp: HiLinkHttpResponse): void {
    if (this.endpointResults.has(item.path)) return;
    let acc = this.endpoints.get(item.path);
    if (!acc) {
      acc = { path: item.path, discoveredIn: [] };
      this.endpoints.set(item.path, acc);
    }
    if (!acc.discoveredIn.includes(item.discoveredIn)) {
      acc.discoveredIn.push(item.discoveredIn);
    }

    if (this.endpointProbes >= this.maxEndpointProbes) {
      this.probeLimitPaths.add(item.path);
      return;
    }
    this.endpointProbes++;

    const body = resp.body || '';
    const pf = HuaweiPayloadParser.detectFormat(resp.body);
    const format =
      pf === PayloadFormat.XML
        ? 'XML'
        : pf === PayloadFormat.JSON
          ? 'JSON'
          : pf === PayloadFormat.HTML
            ? 'HTML'
            : pf === PayloadFormat.EMPTY
              ? 'Пусто'
              : 'Текст';
    const archiveExt =
      format === 'XML' ? 'xml' : format === 'JSON' ? 'json' : format === 'HTML' ? 'html' : 'txt';

    this.storeResource(
      `api-responses/${this.sanitizeResourceName(item.path, archiveExt)}`,
      item.path,
      resp,
      body,
      'api'
    );

    const qIdx = resp.url.indexOf('?');
    const queryStr = qIdx >= 0 ? resp.url.slice(qIdx + 1) : '';
    this.netLog.push({
      url: SecretRedactor.redactUrl(resp.url),
      method: 'GET',
      requestTimeMillis: Date.now(),
      safeHeaders: SecretRedactor.redactHeaders(resp.headers),
      requestParamsRedacted: queryStr ? SecretRedactor.redactUrl(queryStr) : '',
      httpStatus: resp.statusCode ?? null,
      apiErrorCode: resp.apiError?.code ?? null,
      responseSnippetRedacted: SecretRedactor.redact(body.slice(0, 512)),
      latencyMs: resp.latencyMs,
      error: this.describeFailure(resp),
    });

    const endpointStatus = this.classify(resp);
    if (item.path === '/api/global/module-switch' && endpointStatus === ApiAvailabilityStatus.AVAILABLE) {
      this.captureModuleFlags(body);
    }

    const apiError = resp.apiError;
    let note = '';
    if (!resp.reachable) {
      note = `Сетевой сбой: ${this.describeFailure(resp) ?? 'роутер недоступен'}`;
    } else if (resp.endpointUnsupported) {
      note = 'Не поддерживается этой прошивкой: 100003 при активной сессии (аналог 404)';
    } else if (endpointStatus === ApiAvailabilityStatus.AVAILABLE) {
      note = 'Отвечает на GET';
    } else if (endpointStatus === ApiAvailabilityStatus.AUTH_REQUIRED) {
      note = apiError?.userMessage ?? resp.redirectDiagnosis ?? 'Требуются права администратора';
    } else if (endpointStatus === ApiAvailabilityStatus.NOT_FOUND) {
      note = 'Путь не опубликован прошивкой';
    } else if (endpointStatus === ApiAvailabilityStatus.FORBIDDEN) {
      note = 'Доступ запрещён (HTTP 403)';
    } else if (endpointStatus === ApiAvailabilityStatus.REDIRECT_307) {
      note = resp.redirectDiagnosis ?? `HTTP ${resp.statusCode} -> ${resp.redirectLocation ?? '—'}`;
    } else {
      note = apiError?.userMessage ?? `Некорректный ответ (HTTP ${resp.statusCode ?? '—'})`;
    }

    const declaredMethods = Array.from(
      new Set(
        Array.from(this.declaredCalls.values())
          .filter((c) => c.path === item.path && c.declaredMethod !== 'не указан')
          .map((c) => c.declaredMethod)
      )
    );

    this.endpointResults.set(item.path, {
      path: item.path,
      methods: ['GET'],
      discoveredIn: [...acc.discoveredIn],
      status: endpointStatus,
      httpCode: resp.statusCode ?? null,
      apiErrorCode: apiError?.code ?? null,
      format,
      note,
      responseFields: this.extractResponseFields(resp.body),
      truncated: resp.truncated,
      declaredMethods,
    });
  }

  private collectMenuItems(page: string, body: string): void {
    if (!body.trim() || this.menuItems.length >= MAX_MENU_ITEMS) return;
    for (const match of body.matchAll(/<a\b([^>]*)>([\s\S]*?)<\/a>/gi)) {
      if (this.menuItems.length >= MAX_MENU_ITEMS) break;
      const attrs = this.parseAttributes(match[1]);
      const href = attrs['href'];
      if (!href) continue;
      const label = this.cleanText(match[2]).slice(0, 80);
      if (!label) continue;
      const target = this.normalizeReference(page, href);
      if (!target) continue;
      const key = `${page}|${label}|${target}`;
      if (!this.menuKeys.has(key)) {
        this.menuKeys.add(key);
        this.menuItems.push({ page, label, target });
      }
    }
  }

  private collectXmlMenuItems(page: string, body: string): string[] {
    const lower = body.toLowerCase();
    if (!body.trim() || (!lower.includes('<menu_v2') && !lower.includes('<menu'))) {
      return [];
    }
    const discoveredScripts = new Set<string>();
    const menuMatch = /<menu_v2[^>]*>([\s\S]*?)<\/menu_v2>/i.exec(body);
    const block = menuMatch ? menuMatch[1] : body;

    for (const m of block.matchAll(/<([A-Za-z0-9_.-]+)>([^<]+)<\/\1>/g)) {
      const tag = m[1].trim();
      const value = m[2].trim();
      if (
        tag.toLowerCase() === 'pagename' ||
        (value.length > 0 &&
          PAGENAME_VALUE_RE.test(value) &&
          !NON_MENU_XML_TAGS.has(tag.toLowerCase()))
      ) {
        const pageName = value || tag;
        const jsTarget = `/js/${pageName}.js`;
        discoveredScripts.add(jsTarget);
        const key = `${page}|${tag}|${jsTarget}`;
        if (this.menuItems.length < MAX_MENU_ITEMS && !this.menuKeys.has(key)) {
          this.menuKeys.add(key);
          this.menuItems.push({ page, label: tag, target: jsTarget });
        }
      }
    }

    for (const m of block.matchAll(/<([A-Za-z0-9_.-]+)(?:\s*\/)?\s*>/g)) {
      const tag = m[1].trim();
      const lowerTag = tag.toLowerCase();
      if (!NON_MENU_XML_TAGS.has(lowerTag) && PAGENAME_VALUE_RE.test(tag) && !tag.startsWith('/')) {
        const jsTarget = `/js/${tag}.js`;
        const key = `${page}|${tag}|${jsTarget}`;
        if (
          !discoveredScripts.has(jsTarget) &&
          this.menuItems.length < MAX_MENU_ITEMS &&
          !this.menuKeys.has(key)
        ) {
          discoveredScripts.add(jsTarget);
          this.menuKeys.add(key);
          this.menuItems.push({ page, label: tag, target: jsTarget });
        } else {
          discoveredScripts.add(jsTarget);
        }
      }
    }

    return Array.from(discoveredScripts);
  }

  private collectUiControls(page: string, body: string): void {
    if (!body.trim() || this.uiControls.length >= MAX_UI_CONTROLS) return;

    for (const match of body.matchAll(/<form\b([^>]*)>/gi)) {
      const attrs = this.parseAttributes(match[1]);
      const rawAction = attrs['action']?.trim();
      const action = rawAction ? this.normalizeReference(page, rawAction) : null;
      const method = attrs['method']?.trim().toUpperCase() || null;
      this.addControl({
        page,
        kind: 'форма',
        name: action,
        label: method ? `метод ${method}` : null,
        options: [],
      });
    }

    for (const match of body.matchAll(/<input\b([^>]*)>/gi)) {
      if (this.uiControls.length >= MAX_UI_CONTROLS) break;
      const attrs = this.parseAttributes(match[1]);
      const type = (attrs['type'] || 'text').toLowerCase();
      const kind =
        type === 'checkbox'
          ? 'переключатель'
          : type === 'radio'
            ? 'выбор варианта'
            : type === 'submit' || type === 'button' || type === 'reset' || type === 'image'
              ? 'кнопка'
              : type === 'file'
                ? 'загрузка файла'
                : type === 'range'
                  ? 'ползунок'
                  : type === 'hidden'
                    ? 'скрытое поле'
                    : 'поле ввода';
      const label = (attrs['placeholder'] || attrs['aria-label'] || attrs['title'] || '').slice(0, 80) || null;
      this.addControl({
        page,
        kind,
        name: attrs['name'] || attrs['id'] || null,
        label,
        options: [],
      });
    }

    for (const match of body.matchAll(/<select\b([^>]*)>([\s\S]*?)<\/select>/gi)) {
      if (this.uiControls.length >= MAX_UI_CONTROLS) break;
      const attrs = this.parseAttributes(match[1]);
      const opts = new Set<string>();
      for (const opt of match[2].matchAll(/<option\b([^>]*)>([\s\S]*?)<\/option>/gi)) {
        const optAttrs = this.parseAttributes(opt[1]);
        const text = this.cleanText(opt[2]);
        const val = (text || optAttrs['value'] || '').slice(0, 60);
        if (val) opts.add(val);
        if (opts.size >= 20) break;
      }
      this.addControl({
        page,
        kind: 'список',
        name: attrs['name'] || attrs['id'] || null,
        label: (attrs['aria-label'] || attrs['title'] || '').slice(0, 80) || null,
        options: Array.from(opts),
      });
    }

    for (const match of body.matchAll(/<textarea\b([^>]*)>/gi)) {
      if (this.uiControls.length >= MAX_UI_CONTROLS) break;
      const attrs = this.parseAttributes(match[1]);
      this.addControl({
        page,
        kind: 'многострочное поле',
        name: attrs['name'] || attrs['id'] || null,
        label: (attrs['placeholder'] || attrs['aria-label'] || attrs['title'] || '').slice(0, 80) || null,
        options: [],
      });
    }

    for (const match of body.matchAll(/<button\b([^>]*)>([\s\S]*?)<\/button>/gi)) {
      if (this.uiControls.length >= MAX_UI_CONTROLS) break;
      const attrs = this.parseAttributes(match[1]);
      const label = this.cleanText(match[2]).slice(0, 60) || attrs['aria-label']?.slice(0, 60) || null;
      this.addControl({
        page,
        kind: 'кнопка',
        name: attrs['name'] || attrs['id'] || null,
        label,
        options: [],
      });
    }
  }

  private addControl(control: ResearchUiControl): void {
    if (!control.name?.trim() && !control.label?.trim()) return;
    const key = `${control.page}|${control.kind}|${control.name ?? ''}|${control.label ?? ''}`;
    if (!this.uiControlKeys.has(key)) {
      this.uiControlKeys.add(key);
      this.uiControls.push(control);
    }
  }

  private collectScriptAnalysis(path: string, body: string): ResearchJsFile {
    const text = body.replace(/\\\//g, '/');
    const functions = new Set<string>();
    for (const m of text.matchAll(/\bfunction\s+([A-Za-z_$][A-Za-z0-9_$]*)\s*\(/g)) {
      functions.add(m[1]);
    }
    for (const m of text.matchAll(/([A-Za-z_$][A-Za-z0-9_$]{0,63})\s*[:=]\s*function\s*\(/g)) {
      functions.add(m[1]);
    }

    let calls = 0;
    const matchedCallRanges: Array<{ apiPath: string; startIdx: number; endIdx: number }> = [];

    for (const m of text.matchAll(/["'(]((?:\/?api\/|\/?config\/)[A-Za-z0-9_./\\-]+)/g)) {
      const raw = m[1];
      const rooted =
        raw.toLowerCase().startsWith('api/') || raw.toLowerCase().startsWith('config/')
          ? `/${raw}`
          : raw;
      const apiPath = this.normalize(rooted);
      if (apiPath) {
        const idx = m.index ?? 0;
        matchedCallRanges.push({ apiPath, startIdx: idx, endIdx: idx + m[0].length - 1 });
      }
    }

    for (const m of text.matchAll(/objName\s*:\s*["']([A-Za-z0-9_./?=&-]+)["']/g)) {
      const rawObj = m[1].split('?')[0].replace(/^\/+/, '');
      if (!rawObj || rawObj.includes(' ')) continue;
      const candidate =
        rawObj.startsWith('api/') || rawObj.startsWith('config/') ? `/${rawObj}` : `/api/${rawObj}`;
      const apiPath = this.normalize(candidate);
      if (apiPath) {
        const idx = m.index ?? 0;
        matchedCallRanges.push({ apiPath, startIdx: idx, endIdx: idx + m[0].length - 1 });
      }
    }

    for (const { apiPath, startIdx, endIdx } of matchedCallRanges) {
      if (!this.isApiPath(apiPath)) continue;
      calls++;
      if (this.declaredCalls.size >= MAX_DECLARED_CALLS) continue;

      const winStart = Math.max(0, startIdx - DECLARED_CALL_WINDOW);
      const winEnd = Math.min(text.length, endIdx + DECLARED_CALL_WINDOW + 1);
      if (winEnd <= winStart) continue;
      const window = text.slice(winStart, winEnd);
      const anchor = startIdx - winStart;

      let bestMethod: string | null = null;
      let bestDist = Infinity;
      for (const m of window.matchAll(/\b(GET|POST|PUT|DELETE|PATCH)\b/gi)) {
        const dist = Math.abs((m.index ?? 0) - anchor);
        if (dist < bestDist) {
          bestDist = dist;
          bestMethod = m[1].toUpperCase();
        }
      }
      const declaredMethod = bestMethod ?? 'не указан';

      const reqSet = new Set<string>();
      for (const m of window.matchAll(/<\s*\/?\s*([A-Za-z][A-Za-z0-9_.-]*)\s*\/?\s*>/g)) {
        const tag = m[1];
        if (!NON_REQUEST_TAGS.has(tag.toLowerCase())) {
          reqSet.add(tag);
          if (reqSet.size >= 12) break;
        }
      }
      const requestFields = Array.from(reqSet);

      const key = `${apiPath}|${declaredMethod}`;
      const existing = this.declaredCalls.get(key);
      if (!existing) {
        this.declaredCalls.set(key, {
          path: apiPath,
          declaredIn: path,
          declaredMethod,
          requestFields,
        });
      } else if (requestFields.length > 0) {
        this.declaredCalls.set(key, {
          ...existing,
          requestFields: Array.from(new Set([...existing.requestFields, ...requestFields])).slice(0, 20),
        });
      }
    }

    return {
      path,
      functions: Array.from(functions).slice(0, MAX_JS_FUNCTIONS),
      apiCallsFound: calls,
    };
  }

  private buildCatalog(): ResearchCatalogEntry[] {
    const entries: ResearchCatalogEntry[] = [];
    let index = 0;
    const nextId = () => `C${String(++index).padStart(3, '0')}`;

    for (const page of this.documents.filter((d) => d.kind === 'HTML')) {
      const pageStatus =
        page.statusCode != null && page.statusCode >= 200 && page.statusCode <= 299
          ? CatalogStatus.FOUND
          : page.statusCode === 404
            ? CatalogStatus.UNSUPPORTED
            : CatalogStatus.UNKNOWN;
      entries.push({
        id: nextId(),
        title: page.title?.trim() || page.path.split('/').pop() || page.path,
        section: 'Страница WebUI',
        page: page.path,
        purpose: 'Документ WebUI; назначение подтверждается только на устройстве',
        api: null,
        params: [],
        status: pageStatus,
        note:
          pageStatus === CatalogStatus.FOUND
            ? `Прочитана в авторизованной сессии, HTTP ${page.statusCode}, ссылок: ${page.linksFound}, API: ${page.apiPathsFound}`
            : `Прошивка не отдала страницу по ссылке из WebUI (HTTP ${page.statusCode ?? '—'})`,
      });
    }

    const sortedEndpoints = Array.from(this.endpointResults.values()).sort((a, b) =>
      a.path.localeCompare(b.path)
    );
    for (const ep of sortedEndpoints) {
      const disabledFlag = this.disabledModuleFlagFor(ep.path);
      const isPostOnlyOrParams =
        ep.status !== ApiAvailabilityStatus.AVAILABLE &&
        (ep.apiErrorCode === '100005' ||
          ep.declaredMethods.some((m) => m === 'POST' || m === 'DELETE' || m === 'PUT') ||
          this.isKnownPostOnlyEndpoint(ep.path));

      const catalogStatus = disabledFlag
        ? CatalogStatus.UNSUPPORTED
        : ep.status === ApiAvailabilityStatus.AVAILABLE
          ? CatalogStatus.CONFIRMED_ON_ROUTER
          : isPostOnlyOrParams
            ? CatalogStatus.API_IDENTIFIED
            : ep.status === ApiAvailabilityStatus.NOT_FOUND
              ? CatalogStatus.UNSUPPORTED
              : ep.status === ApiAvailabilityStatus.AUTH_REQUIRED ||
                  ep.status === ApiAvailabilityStatus.FORBIDDEN
                ? CatalogStatus.ACCESS_DENIED
                : CatalogStatus.UNKNOWN;

      let note = disabledFlag
        ? `Отключено в прошивке (${disabledFlag}=0)`
        : isPostOnlyOrParams
          ? `Требует POST/DELETE или XML-параметры (GET не применим; код ${ep.apiErrorCode ?? ep.httpCode ?? '—'})`
          : ep.note;

      if (ep.declaredMethods.length > 0) {
        note += `. Объявлено в WebUI: ${ep.declaredMethods.join(', ')} (сканер выполняет только GET)`;
      }
      if (ep.responseFields.length > 0) {
        note += `. Поля ответа: ${ep.responseFields.slice(0, 10).join(', ')}`;
      }

      entries.push({
        id: nextId(),
        title: this.titleFromPath(ep.path),
        section: this.sectionFor(ep.path),
        page: ep.discoveredIn[0] ?? null,
        purpose: this.purposeFor(ep.path),
        api: ep.path,
        params: ep.responseFields.slice(0, 10),
        status: catalogStatus,
        note,
      });
    }

    const sortedDeclared = Array.from(this.declaredCalls.values())
      .filter((c) => !this.endpointResults.has(c.path))
      .sort((a, b) => a.path.localeCompare(b.path));

    for (const call of sortedDeclared) {
      let note = `Встречается в ${call.declaredIn}, объявленный метод: `;
      if (call.declaredMethod !== 'не указан') {
        note += `${call.declaredMethod}. Вызов не выполнялся`;
      } else {
        note += 'не указан';
      }
      if (this.skippedPaths.has(call.path)) {
        note += '. GET не выполнялся: сканер не запрашивает потенциально изменяющие операции';
      }
      if (this.probeLimitPaths.has(call.path)) {
        note += `. GET не выполнялся: исчерпан лимит опроса (${this.maxEndpointProbes} путей)`;
      }
      entries.push({
        id: nextId(),
        title: this.titleFromPath(call.path),
        section: this.sectionFor(call.path),
        page: call.declaredIn,
        purpose: this.purposeFor(call.path),
        api: call.path,
        params: call.requestFields,
        status: CatalogStatus.API_IDENTIFIED,
        note,
      });
    }

    const declaredPaths = new Set(Array.from(this.declaredCalls.values()).map((c) => c.path));
    for (const path of this.skippedPaths) {
      if (this.endpointResults.has(path) || declaredPaths.has(path)) continue;
      entries.push({
        id: nextId(),
        title: this.titleFromPath(path),
        section: this.sectionFor(path),
        page: null,
        purpose: this.purposeFor(path),
        api: path,
        params: [],
        status: CatalogStatus.API_IDENTIFIED,
        note: 'Обнаружено как потенциально изменяющая операция; сканер не запрашивал этот путь',
      });
    }

    for (const path of this.probeLimitPaths) {
      if (this.endpointResults.has(path) || declaredPaths.has(path)) continue;
      entries.push({
        id: nextId(),
        title: this.titleFromPath(path),
        section: this.sectionFor(path),
        page: null,
        purpose: this.purposeFor(path),
        api: path,
        params: [],
        status: CatalogStatus.API_IDENTIFIED,
        note: `Путь найден в WebUI, но GET не выполнялся: исчерпан лимит опроса (${this.maxEndpointProbes} путей за запуск)`,
      });
    }

    return entries;
  }

  private titleFromPath(path: string): string {
    const tail = path.split('/').pop() || path;
    return tail.replace(/-/g, ' ').replace(/_/g, ' ').replace(/\.xml$/i, '') || path;
  }

  private sectionFor(path: string): string {
    const lower = path.toLowerCase();
    for (const [prefix, section] of SECTIONS) {
      if (lower.includes(prefix)) return section;
    }
    return 'Прочее';
  }

  private purposeFor(path: string): string {
    const section = this.sectionFor(path);
    return (
      `Раздел «${section}», операция «${this.titleFromPath(path)}». ` +
      'Назначение выведено из пути и контекста WebUI и не подтверждено на устройстве.'
    );
  }

  private enqueue(path: string, kind: ItemKind, depth: number, discoveredIn: string): void {
    if (!path.trim()) return;
    const normalized = this.normalize(path);
    if (!normalized) return;
    if (this.isBlocked(normalized)) {
      this.skippedPaths.add(normalized);
      return;
    }
    if (depth > MAX_DEPTH) return;
    if (kind === 'DOCUMENT') {
      if (!this.isDocumentPath(normalized) || this.visitedDocuments.has(normalized)) return;
    } else {
      if (this.endpointResults.has(normalized)) return;
    }
    if (this.queuedPaths.has(normalized)) return;
    this.queuedPaths.add(normalized);
    this.queue.push({ path: normalized, kind, depth, discoveredIn });
  }

  private describeFailure(resp: HiLinkHttpResponse): string | null {
    if (resp.reachable) {
      if (resp.readError) return resp.readError;
      if (resp.truncated) return 'Ответ усечён на лимите чтения';
      return null;
    }
    if (resp.timedOut) return `Таймаут запроса (${resp.latencyMs} мс)`;
    if (resp.errorMessage) return `${resp.errorType ?? 'Сетевая ошибка'}: ${resp.errorMessage}`;
    return resp.errorType ?? 'Нет ответа от роутера';
  }

  private isSoft404ErrorStub(resp: HiLinkHttpResponse, body: string): boolean {
    if (resp.apiError?.code === '100003') return true;
    const trimmed = body.trim().toLowerCase();
    return (
      trimmed.length <= 256 &&
      trimmed.includes('<error>') &&
      trimmed.includes('<code>100003</code>')
    );
  }

  private captureModuleFlags(body: string): void {
    for (const m of body.matchAll(/<([A-Za-z0-9_.-]+)>([^<]+)<\/\1>/g)) {
      const key = m[1].trim();
      const val = m[2].trim();
      if (val === '0' || val === '1') {
        this.moduleFlags.set(key, val === '1');
      }
    }
  }

  private disabledModuleFlagFor(path: string): string | null {
    const lower = path.toLowerCase();
    const match = MODULE_FLAG_BY_PREFIX.find(([prefix]) => lower.startsWith(prefix));
    if (!match) return null;
    return this.moduleFlags.get(match[1]) === false ? match[1] : null;
  }

  private isKnownPostOnlyEndpoint(path: string): boolean {
    const lower = path.toLowerCase();
    for (const p of POST_ONLY_PATHS) {
      if (lower === p || lower.startsWith(`${p}/`)) return true;
    }
    return false;
  }

  private isSessionExpired(resp: HiLinkHttpResponse): boolean {
    if (!resp.reachable) return false;
    if (resp.statusCode === 401) return true;
    if (!resp.apiError) {
      return resp.statusCode === 403 && !(resp.body && resp.body.trim().length > 0);
    }
    if (resp.apiError.isSessionExpired) return true;
    return resp.apiError.code === '125002' || resp.apiError.code === '125003';
  }

  private classify(resp: HiLinkHttpResponse): ApiAvailabilityStatus {
    if (!resp.reachable) return ApiAvailabilityStatus.ERROR;
    if (resp.statusCode != null && resp.statusCode >= 300 && resp.statusCode <= 399) {
      return ApiAvailabilityStatus.REDIRECT_307;
    }
    if (resp.statusCode === 404) return ApiAvailabilityStatus.NOT_FOUND;
    if (resp.statusCode === 401) return ApiAvailabilityStatus.AUTH_REQUIRED;
    if (resp.statusCode === 403) return ApiAvailabilityStatus.FORBIDDEN;
    if (resp.endpointUnsupported) return ApiAvailabilityStatus.NOT_FOUND;

    const err = resp.apiError;
    if (err) {
      if (err.isUnsupportedApi) return ApiAvailabilityStatus.NOT_FOUND;
      if (err.isAuthRequired || err.isSessionExpired) return ApiAvailabilityStatus.AUTH_REQUIRED;
      return ApiAvailabilityStatus.ERROR;
    }
    if (resp.statusCode != null && resp.statusCode >= 200 && resp.statusCode <= 299) {
      const pf = HuaweiPayloadParser.detectFormat(resp.body);
      if (pf === PayloadFormat.XML || pf === PayloadFormat.JSON) {
        return ApiAvailabilityStatus.AVAILABLE;
      }
      if (pf === PayloadFormat.EMPTY) return ApiAvailabilityStatus.ERROR;
      return ApiAvailabilityStatus.AUTH_REQUIRED;
    }
    return ApiAvailabilityStatus.ERROR;
  }

  private detectKind(path: string, resp: HiLinkHttpResponse, body: string): string {
    const contentType = (
      resp.headers.find((h) => h.name.toLowerCase() === 'content-type')?.value ?? ''
    ).toLowerCase();
    const lastSegment = path.split('/').pop() || '';
    const dotIdx = lastSegment.lastIndexOf('.');
    const ext = dotIdx >= 0 ? lastSegment.slice(dotIdx + 1).toLowerCase() : '';
    if (contentType.includes('javascript') || ext === 'js') return 'JS';
    if (contentType.includes('json') || ext === 'json') return 'JSON';
    if (contentType.includes('xml') || ext === 'xml') return 'XML';
    if (contentType.includes('html') || ext === 'html' || ext === 'htm') return 'HTML';
    const trimmed = body.trimStart();
    if (trimmed.startsWith('{')) return 'JSON';
    if (trimmed.startsWith('<')) return 'XML';
    return 'Текст';
  }

  private extractReferences(
    currentPath: string,
    body: string,
    kind: string
  ): { documents: string[]; apiPaths: string[] } {
    if (!body.trim()) return { documents: [], apiPaths: [] };
    const text = body.replace(/\\\//g, '/');
    const docs = new Set<string>();
    const apis = new Set<string>();

    if (kind === 'HTML' || kind === 'JS' || kind === 'Текст') {
      for (const m of text.matchAll(/(?:href|src|action)\s*=\s*["']([^"']+)["']/gi)) {
        const resolved = this.normalizeReference(currentPath, m[1]);
        if (resolved) {
          if (this.isApiPath(resolved)) apis.add(resolved);
          else docs.add(resolved);
        }
      }
    }

    for (const m of text.matchAll(/["'(]((?:\/?api\/|\/?config\/)[A-Za-z0-9_./\\-]+)/g)) {
      const raw = m[1];
      const rooted =
        raw.toLowerCase().startsWith('api/') || raw.toLowerCase().startsWith('config/')
          ? `/${raw}`
          : raw;
      const resolved = this.normalizeReference(currentPath, rooted);
      if (resolved) apis.add(resolved);
    }

    for (const m of text.matchAll(/objName\s*:\s*["']([A-Za-z0-9_./?=&-]+)["']/g)) {
      const rawObj = m[1].split('?')[0].replace(/^\/+/, '');
      if (rawObj && !rawObj.includes(' ')) {
        const candidate =
          rawObj.startsWith('api/') || rawObj.startsWith('config/') ? `/${rawObj}` : `/api/${rawObj}`;
        const resolved = this.normalize(candidate);
        if (resolved) apis.add(resolved);
      }
    }

    for (const m of text.matchAll(/\/html\/[A-Za-z0-9_./\\-]+\.(?:html|htm|js)/g)) {
      const resolved = this.normalizeReference(currentPath, m[0]);
      if (resolved) docs.add(resolved);
    }

    for (const m of text.matchAll(
      /["']((?:\.{0,2}\/)?[A-Za-z0-9_%./\\-]{1,200}\.(?:html|htm|js|xml|json|css))["']/gi
    )) {
      const resolved = this.normalizeReference(currentPath, m[1]);
      if (resolved && this.isDocumentPath(resolved)) docs.add(resolved);
    }

    return {
      documents: Array.from(docs).filter((p) => this.isDocumentPath(p)).slice(0, MAX_REFERENCES_PER_DOCUMENT),
      apiPaths: Array.from(apis).filter((p) => this.isApiPath(p)).slice(0, MAX_REFERENCES_PER_DOCUMENT),
    };
  }

  private extractTitle(body: string, kind: string): string | null {
    if (!body.trim() || kind !== 'HTML') return null;
    const m = /<title[^>]*>([\s\S]*?)<\/title>/i.exec(body);
    if (!m) return null;
    const cleaned = m[1].replace(/\s+/g, ' ').trim();
    return cleaned ? cleaned.slice(0, 160) : null;
  }

  private extractResponseFields(body: string | null | undefined): string[] {
    const text = (body || '').trim();
    if (!text) return [];
    const fields = new Set<string>();
    if (text.startsWith('<')) {
      for (const m of text.matchAll(/<\s*([A-Za-z_][A-Za-z0-9_.:-]*)/g)) {
        fields.add(m[1]);
        if (fields.size >= MAX_RESPONSE_FIELDS) break;
      }
      return Array.from(fields);
    }
    if (text.startsWith('{') || text.startsWith('[')) {
      for (const m of text.matchAll(/"([A-Za-z_][A-Za-z0-9_.-]*)"\s*:/g)) {
        fields.add(m[1]);
        if (fields.size >= MAX_RESPONSE_FIELDS) break;
      }
      return Array.from(fields);
    }
    return [];
  }

  private parseAttributes(raw: string): Record<string, string> {
    const attrs: Record<string, string> = {};
    for (const m of raw.matchAll(/([A-Za-z_:][-A-Za-z0-9_:.]*)\s*=\s*(?:"([^"]*)"|'([^']*)')/g)) {
      const name = m[1].toLowerCase();
      const val = m[2] || m[3] || '';
      if (!(name in attrs)) attrs[name] = val;
    }
    return attrs;
  }

  private cleanText(raw: string): string {
    return raw
      .replace(/<[^>]+>/g, ' ')
      .replace(/&nbsp;/g, ' ')
      .replace(/&amp;/g, '&')
      .replace(/&lt;/g, '<')
      .replace(/&gt;/g, '>')
      .replace(/&quot;/g, '"')
      .replace(/&#39;/g, "'")
      .replace(/\s+/g, ' ')
      .trim();
  }

  private normalizeReference(currentPath: string, raw: string): string | null {
    const value = raw.trim();
    if (!value) return null;
    if (
      value.startsWith('data:') ||
      value.startsWith('javascript:') ||
      value.startsWith('mailto:') ||
      value.startsWith('#')
    ) {
      return null;
    }
    let absPath: string;
    if (value.startsWith('http://') || value.startsWith('https://')) {
      try {
        absPath = new URL(value).pathname;
      } catch {
        return null;
      }
    } else if (value.startsWith('//')) {
      return null;
    } else if (value.startsWith('/')) {
      absPath = value;
    } else {
      const slash = currentPath.lastIndexOf('/');
      const baseDir = slash >= 0 ? currentPath.slice(0, slash) : '';
      absPath = `${baseDir}/${value}`;
    }
    return this.normalize(absPath);
  }

  private normalize(raw: string): string | null {
    const withoutFrag = raw.split('#')[0].split('?')[0];
    if (!withoutFrag.trim()) return null;
    const segments: string[] = [];
    for (const seg of withoutFrag.split('/')) {
      if (seg === '' || seg === '.') continue;
      if (seg === '..') {
        if (segments.length > 0) segments.pop();
      } else {
        segments.push(seg);
      }
    }
    const path = `/${segments.join('/')}`;
    if (path.length > MAX_PATH_LENGTH) return null;
    return path;
  }

  private isApiPath(path: string): boolean {
    if (this.isConfigXmlDocument(path)) return false;
    return (
      path.startsWith('/api/') ||
      path.startsWith('/config/') ||
      path.includes('/api/') ||
      (path.endsWith('.xml') && path.includes('/api/'))
    );
  }

  private isConfigXmlDocument(path: string): boolean {
    const lower = path.toLowerCase();
    return lower.startsWith('/config/') && lower.endsWith('.xml');
  }

  private isDocumentPath(path: string): boolean {
    if (this.isApiPath(path)) return false;
    const lastSeg = path.split('/').pop() || '';
    const dot = lastSeg.lastIndexOf('.');
    const ext = dot >= 0 ? lastSeg.slice(dot + 1).toLowerCase() : '';
    if (SKIPPED_EXTENSIONS.has(ext)) return false;
    return DOCUMENT_EXTENSIONS.has(ext) || !lastSeg.includes('.');
  }

  private isBlocked(path: string): boolean {
    const lower = path.toLowerCase();
    const lastSeg = lower.split('/').pop() || '';
    const dot = lastSeg.lastIndexOf('.');
    const ext = dot >= 0 ? lastSeg.slice(dot + 1) : '';
    if (STATIC_SAFE_EXTENSIONS.has(ext)) return false;

    const segments = lower.split('/').filter(Boolean);
    if (segments.includes('update')) return true;
    if (lower.includes('online-update/update')) return true;
    if (lower.includes('online-update/ack-')) return true;
    if (lower.includes('online-update/cancel')) return true;
    if (lower.includes('dialup/connect')) return true;
    return segments.some((seg) =>
      BLOCKED_SEGMENT_PREFIXES.some(
        (prefix) => seg === prefix || seg.startsWith(`${prefix}-`) || seg.startsWith(`${prefix}_`)
      )
    );
  }
}
