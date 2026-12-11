import { RouterProbe } from '../diagnostics/RouterProbe';
import { ApiDiscoveryService } from '../hilink/ApiDiscoveryService';
import { HuaweiCryptoUtils } from '../hilink/HuaweiScramSha256';
import { type HiLinkAuthOutcome, HuaweiHiLinkClient, type HiLinkHttpResponse } from '../hilink/HuaweiHiLinkClient';
import { HuaweiSessionManager, type SavedCredentials } from '../hilink/HuaweiSessionManager';
import {
  ApiAvailabilityStatus,
  AuthFamily,
  AuthProtocolKind,
  AuthSessionState,
  ConnectionState,
  createInitialSnapshot,
  type DiagnosticErrorEntry,
  DiagnosticFailureCategory,
  type DiagnosticSnapshot,
  type DiagnosticStepResult,
  DiagnosticStepStatus,
  type ProtocolProbeResult,
  ProtocolScheme,
  ProvenanceTag,
  type SpeedSample,
} from '../models/diagnosticModels';
import {
  type CollectedResource,
  createInitialResearchRunState,
  type NetworkLogEntry,
  type ResearchReport,
  type ResearchRunState,
  ResearchStatus,
  type SkippedResource,
} from '../scanner/ResearchModels';
import { ResearchPackageExporter } from '../scanner/ResearchPackageExporter';
import { ResearchReportStore } from '../scanner/ResearchReportStore';
import { WebUiResearchScanner } from '../scanner/WebUiResearchScanner';
import { NetworkUtils } from '../utils/NetworkUtils';
import { DeviceInformationRepository } from './DeviceInformationRepository';
import { NetworkInformationRepository } from './NetworkInformationRepository';
import { TrafficRepository } from './TrafficRepository';
import { WifiInformationRepository } from './WifiInformationRepository';

export enum SessionVerification {
  ACTIVE = 'ACTIVE',
  EXPIRED = 'EXPIRED',
  UNREACHABLE = 'UNREACHABLE',
}

export class RouterDiagnosticRepository {
  readonly sessionManager: HuaweiSessionManager;
  readonly hiLinkClient: HuaweiHiLinkClient;
  readonly apiDiscoveryService: ApiDiscoveryService;

  private lastAuthOutcome: HiLinkAuthOutcome | null = null;
  private researchScanner: WebUiResearchScanner | null = null;
  private collectedResources: Record<string, CollectedResource> = {};
  private collectedNetworkLog: NetworkLogEntry[] = [];
  private collectedSkippedResources: SkippedResource[] = [];

  private currentSnapshot: DiagnosticSnapshot = { ...createInitialSnapshot(), targetHost: '192.168.8.1' };
  private currentResearchState: ResearchRunState = createInitialResearchRunState();

  private snapshotListeners: Array<(s: DiagnosticSnapshot) => void> = [];
  private researchListeners: Array<(r: ResearchRunState) => void> = [];

  constructor(
    sessionManager = new HuaweiSessionManager(),
    hiLinkClient?: HuaweiHiLinkClient
  ) {
    this.sessionManager = sessionManager;
    this.hiLinkClient = hiLinkClient ?? new HuaweiHiLinkClient(sessionManager);
    this.apiDiscoveryService = new ApiDiscoveryService(this.hiLinkClient);
    this.currentSnapshot = {
      ...this.currentSnapshot,
      sessionInfo: this.sessionManager.sessionInfo,
    };
  }

  get client(): HuaweiHiLinkClient {
    return this.hiLinkClient;
  }

  get snapshot(): DiagnosticSnapshot {
    return this.currentSnapshot;
  }

  get researchState(): ResearchRunState {
    return this.currentResearchState;
  }

  subscribeSnapshot(listener: (s: DiagnosticSnapshot) => void): () => void {
    this.snapshotListeners.push(listener);
    return () => {
      this.snapshotListeners = this.snapshotListeners.filter((l) => l !== listener);
    };
  }

  subscribeResearch(listener: (r: ResearchRunState) => void): () => void {
    this.researchListeners.push(listener);
    return () => {
      this.researchListeners = this.researchListeners.filter((l) => l !== listener);
    };
  }

  private setSnapshot(updater: (prev: DiagnosticSnapshot) => DiagnosticSnapshot) {
    this.currentSnapshot = updater(this.currentSnapshot);
    for (const l of this.snapshotListeners) l(this.currentSnapshot);
  }

  private setResearchState(updater: (prev: ResearchRunState) => ResearchRunState) {
    this.currentResearchState = updater(this.currentResearchState);
    for (const l of this.researchListeners) l(this.currentResearchState);
  }

  updateTargetHost(host: string) {
    this.setSnapshot((s) => ({ ...s, targetHost: host }));
  }

  updateProtocolMode(mode: ProtocolScheme) {
    this.setSnapshot((s) => ({ ...s, protocolMode: mode }));
  }

  loadSavedCredentials(): SavedCredentials | null {
    return this.sessionManager.loadVaultCredentials();
  }

  isRememberCredentialsEnabled(): boolean {
    return this.sessionManager.isRememberCredentialsEnabled();
  }

  clearSavedCredentials() {
    this.sessionManager.clearVaultCredentials();
  }

  resolveBaseUrl(host: string, activeScheme: string | null | undefined, mode: ProtocolScheme): string {
    const cleanHost = NetworkUtils.sanitizeHost(host);
    const scheme =
      mode === ProtocolScheme.HTTPS_ONLY
        ? 'https'
        : mode === ProtocolScheme.HTTP_ONLY
          ? 'http'
          : activeScheme === 'https'
            ? 'https'
            : 'http';
    return `${scheme}://${cleanHost}`;
  }

  async verifySession(baseUrl: string): Promise<SessionVerification> {
    const state = await this.hiLinkClient.getLoginState(baseUrl);
    if (!state.reachable) return SessionVerification.UNREACHABLE;
    if (state.stateCode === 0) {
      this.sessionManager.markSessionVerified();
      return SessionVerification.ACTIVE;
    }
    this.sessionManager.markSessionExpired('Сессия роутера завершена');
    return SessionVerification.EXPIRED;
  }

  async tryAutoRelogin(): Promise<boolean> {
    const activeUrl =
      this.currentSnapshot.sessionInfo.activeBaseUrl ||
      this.resolveBaseUrl(
        this.currentSnapshot.targetHost,
        this.currentSnapshot.activeProtocolUsed?.toLowerCase(),
        this.currentSnapshot.protocolMode
      );
    const creds = this.sessionManager.getActiveCredentialsForRelogin();
    if (!creds || !creds.password) return false;
    const outcome = await this.hiLinkClient.login(
      activeUrl,
      creds.username,
      creds.password,
      this.sessionManager.sessionInfo.authProfile
    );
    if (outcome.ok) {
      this.sessionManager.markAuthenticated({
        baseUrl: outcome.baseUrl,
        username: creds.username,
        password: creds.password,
        profile: outcome.profile,
        hostForVault: this.currentSnapshot.targetHost,
        rememberCredentials: this.sessionManager.isRememberCredentialsEnabled(),
      });
      return true;
    }
    return false;
  }

  async runDiagnostics(rawHost: string, protocolMode: ProtocolScheme): Promise<void> {
    const sanitizedHost = NetworkUtils.sanitizeHost(rawHost);
    this.setSnapshot((s) => ({
      ...s,
      targetHost: sanitizedHost,
      protocolMode,
      connectionState: ConnectionState.PROBING,
      summaryMessage: `Выполняется диагностика ${sanitizedHost}…`,
    }));

    const probe = new RouterProbe(this.hiLinkClient);
    const baseProbe = await probe.inspect(
      sanitizedHost,
      protocolMode,
      this.currentSnapshot.detectedGatewayIp ?? null
    );

    const redactProbe = (p: ProtocolProbeResult | null | undefined): ProtocolProbeResult | null =>
      p
        ? {
            ...p,
            headers: HuaweiCryptoUtils.redactHeaders(p.headers),
          }
        : null;

    const redactedHttp = redactProbe(baseProbe.httpProbe);
    const redactedHttps = redactProbe(baseProbe.httpsProbe);
    const redactedHtml = baseProbe.htmlInspection
      ? {
          ...baseProbe.htmlInspection,
          rawHtmlPreview: baseProbe.htmlInspection.rawHtmlPreview
            ? HuaweiCryptoUtils.redactSensitiveText(baseProbe.htmlInspection.rawHtmlPreview)
            : null,
        }
      : null;

    if (baseProbe.connectionState === ConnectionState.UNREACHABLE) {
      const errors = this.buildUnreachableErrors(sanitizedHost, redactedHttp, redactedHttps);
      const unreachableSnap: DiagnosticSnapshot = {
        ...baseProbe,
        httpProbe: redactedHttp,
        httpsProbe: redactedHttps,
        htmlInspection: redactedHtml,
        sessionInfo: this.sessionManager.sessionInfo,
        monitoringStatus: { available: false },
        mobileNetwork: {
          available: false,
          sourceNotes: [],
          apnProfiles: [],
          accessList: [],
          unavailableReason: 'Роутер недоступен',
        },
        radioSignal: { available: false, unavailableReason: 'Роутер недоступен' },
        trafficStats: {
          available: false,
          dailyHistory: [],
          unavailableReason: 'Роутер недоступен',
        },
        speedHistory: [],
        wifiInfo: {
          available: false,
          clients: [],
          clientsApiStatus: ApiAvailabilityStatus.NOT_CHECKED,
          macFilterList: [],
          unavailableReason: 'Роутер недоступен',
        },
        diagnosticErrors: errors,
      };
      this.setSnapshot(() => ({
        ...unreachableSnap,
        diagnosticSteps: this.buildDiagnosticSteps(unreachableSnap, this.lastAuthOutcome),
      }));
      return;
    }

    const activeScheme = baseProbe.activeProtocolUsed?.toLowerCase();
    const baseUrl = this.resolveBaseUrl(sanitizedHost, activeScheme, protocolMode);

    await this.hiLinkClient.inspectWebUiAuthProfile(baseUrl);
    let isAuthenticated = false;
    if (this.sessionManager.sessionInfo.state === AuthSessionState.AUTHENTICATED) {
      const ver = await this.verifySession(baseUrl);
      isAuthenticated = ver === SessionVerification.ACTIVE;
    } else {
      const state = await this.hiLinkClient.getLoginState(baseUrl);
      if (state.reachable && state.stateCode === 0) {
        this.sessionManager.markAuthenticated({
          baseUrl,
          username: state.username || 'admin',
          password: '',
          profile: this.sessionManager.sessionInfo.authProfile,
          hostForVault: sanitizedHost,
          rememberCredentials: false,
        });
        isAuthenticated = true;
      }
    }

    const enriched = await this.collectApiTelemetry(
      {
        ...baseProbe,
        httpProbe: redactedHttp,
        httpsProbe: redactedHttps,
        htmlInspection: redactedHtml,
      },
      baseUrl,
      isAuthenticated
    );
    this.setSnapshot(() => enriched);
  }

  async refreshTelemetryOnly(): Promise<void> {
    const current = this.currentSnapshot;
    if (
      current.connectionState === ConnectionState.PROBING ||
      current.connectionState === ConnectionState.UNREACHABLE ||
      current.timestampMillis == null
    ) {
      return;
    }
    const baseUrl =
      current.sessionInfo.activeBaseUrl ||
      this.resolveBaseUrl(
        current.targetHost,
        current.activeProtocolUsed?.toLowerCase(),
        current.protocolMode
      );
    const isAuthenticated = this.sessionManager.sessionInfo.state === AuthSessionState.AUTHENTICATED;
    const refreshed = await this.collectApiTelemetry(current, baseUrl, isAuthenticated);
    this.setSnapshot(() => refreshed);
  }

  async loginAndInspect(
    rawHost: string,
    protocolMode: ProtocolScheme,
    username: string,
    password: string,
    rememberCredentials: boolean
  ): Promise<HiLinkAuthOutcome> {
    const sanitizedHost = NetworkUtils.sanitizeHost(rawHost);
    const currentSnap = this.currentSnapshot;
    const activeScheme =
      currentSnap.targetHost === sanitizedHost
        ? currentSnap.activeProtocolUsed?.toLowerCase()
        : null;
    const baseUrl = this.resolveBaseUrl(sanitizedHost, activeScheme, protocolMode);

    this.sessionManager.markAuthenticating(username, baseUrl);
    const outcome = await this.hiLinkClient.login(
      baseUrl,
      username,
      password,
      this.sessionManager.sessionInfo.authProfile
    );
    this.lastAuthOutcome = outcome;

    if (outcome.ok) {
      this.sessionManager.markAuthenticated({
        baseUrl: outcome.baseUrl,
        username,
        password,
        profile: outcome.profile,
        hostForVault: sanitizedHost,
        rememberCredentials,
      });

      this.setResearchState((state) =>
        state.report?.status === ResearchStatus.PAUSED_SESSION
          ? {
              ...state,
              requiresLogin: false,
              message: 'Сессия восстановлена. Нажмите «Продолжить сканирование».',
            }
          : state
      );
    } else {
      this.sessionManager.markAuthError({
        message: outcome.reason,
        errorCode: outcome.errorCode,
        detail: outcome.reason,
        remainingAttempts: outcome.remainingAttempts,
        waitTimeSeconds: outcome.waitTimeSeconds,
      });
    }

    this.setSnapshot((snap) => {
      const updated: DiagnosticSnapshot = { ...snap, sessionInfo: this.sessionManager.sessionInfo };
      return updated.timestampMillis != null
        ? { ...updated, diagnosticSteps: this.buildDiagnosticSteps(updated, outcome) }
        : updated;
    });

    if (outcome.ok) {
      if (
        currentSnap.timestampMillis == null ||
        currentSnap.targetHost !== sanitizedHost ||
        currentSnap.connectionState === ConnectionState.UNREACHABLE
      ) {
        await this.runDiagnostics(sanitizedHost, protocolMode);
      } else {
        const enriched = await this.collectApiTelemetry(this.currentSnapshot, outcome.baseUrl, true);
        this.setSnapshot(() => enriched);
      }
    }

    return outcome;
  }

  async logoutAndRefresh(): Promise<void> {
    const current = this.currentSnapshot;
    const baseUrl =
      current.sessionInfo.activeBaseUrl ||
      this.resolveBaseUrl(
        current.targetHost,
        current.activeProtocolUsed?.toLowerCase(),
        current.protocolMode
      );

    await this.hiLinkClient.logout(baseUrl);
    this.lastAuthOutcome = null;

    if (current.timestampMillis != null && current.connectionState !== ConnectionState.UNREACHABLE) {
      const reScanned = await this.collectApiTelemetry(current, baseUrl, false);
      this.setSnapshot(() => reScanned);
    } else {
      this.setSnapshot((snap) => {
        const updated: DiagnosticSnapshot = {
          ...snap,
          sessionInfo: this.sessionManager.sessionInfo,
          monitoringStatus: { available: false },
          mobileNetwork: {
            available: false,
            sourceNotes: [],
            apnProfiles: [],
            accessList: [],
            unavailableReason: 'Сессия завершена',
          },
          radioSignal: { available: false, unavailableReason: 'Сессия завершена' },
          trafficStats: {
            available: false,
            dailyHistory: [],
            unavailableReason: 'Сессия завершена',
          },
          speedHistory: [],
          wifiInfo: {
            available: false,
            clients: [],
            clientsApiStatus: ApiAvailabilityStatus.NOT_CHECKED,
            macFilterList: [],
            unavailableReason: 'Сессия завершена',
          },
        };
        return { ...updated, diagnosticSteps: this.buildDiagnosticSteps(updated, null) };
      });
    }
  }

  async startResearch(): Promise<void> {
    return this.runResearch(false);
  }

  async resumeResearch(): Promise<void> {
    return this.runResearch(true);
  }

  stopResearch(): void {
    this.researchScanner?.stop();
  }

  currentResearchReport(): ResearchReport | null {
    return this.currentResearchState.report;
  }

  saveResearchReport(): string[] {
    const report = this.currentResearchState.report;
    if (!report) return [];
    const files = ResearchReportStore.save(report);
    this.setResearchState((state) => ({
      ...state,
      savedFiles: files.length === 0 ? state.savedFiles : files,
      message:
        files.length === 0
          ? 'Не удалось сохранить файлы отчёта'
          : `Отчёт сохранён: ${files.join(' и ')}`,
    }));
    return files;
  }

  async exportResearchPackage(): Promise<{ fileName: string; blob: Blob } | null> {
    const report = this.currentResearchState.report;
    if (!report) return null;
    const snap = this.currentSnapshot;
    const deviceInfo: Record<string, string> = { baseUrl: report.baseUrl };
    if (snap.deviceInfo.model.value) deviceInfo['model'] = snap.deviceInfo.model.value;
    if (snap.deviceInfo.manufacturer.value) deviceInfo['manufacturer'] = snap.deviceInfo.manufacturer.value;
    if (snap.deviceInfo.firmwareVersion.value) deviceInfo['firmware'] = snap.deviceInfo.firmwareVersion.value;
    if (snap.deviceInfo.webUiVersion.value) deviceInfo['webUiVersion'] = snap.deviceInfo.webUiVersion.value;

    const result = await ResearchPackageExporter.export({
      report,
      rawResources: this.collectedResources,
      networkLog: this.collectedNetworkLog,
      deviceInfo,
      skippedResources: this.collectedSkippedResources,
    });

    this.setResearchState((state) => ({
      ...state,
      exportedZipName: result.succeeded ? result.fileName : state.exportedZipName,
      exportedZipBlob: result.succeeded ? result.blob : state.exportedZipBlob,
      message: !result.succeeded
        ? `ZIP не создан: ${result.errors.join('; ') || 'архив не открылся'}`
        : result.complete
          ? `ZIP создан: ${result.fileName} (${result.fileCount} файлов, ${result.totalBytes} Б)`
          : `ZIP создан: ${result.fileName} (${result.fileCount} файлов, ${result.totalBytes} Б). Не всё включено: ${result.incompleteReasons.join('; ')}`,
    }));

    return result.succeeded && result.blob
      ? { fileName: result.fileName, blob: result.blob }
      : null;
  }

  private async runResearch(resume: boolean): Promise<void> {
    if (this.currentResearchState.running) return;
    const session = this.sessionManager.sessionInfo;
    if (session.state !== AuthSessionState.AUTHENTICATED) {
      this.setResearchState((s) => ({
        ...s,
        requiresLogin: true,
        message: 'Сканирование работает только в авторизованной сессии. Войдите в роутер и запустите снова.',
      }));
      return;
    }

    const snap = this.currentSnapshot;
    const baseUrl =
      session.activeBaseUrl ||
      this.resolveBaseUrl(
        snap.targetHost,
        snap.activeProtocolUsed?.toLowerCase(),
        snap.protocolMode
      );

    const ver = await this.verifySession(baseUrl);
    if (ver === SessionVerification.UNREACHABLE) {
      this.setResearchState((s) => ({
        ...s,
        requiresLogin: false,
        message:
          'Роутер недоступен по сети. Проверьте подключение к Wi-Fi роутера и повторите запуск: ' +
          'это не ошибка авторизации, сессия сохранена.',
      }));
      return;
    }
    if (ver === SessionVerification.EXPIRED) {
      this.setResearchState((s) => ({
        ...s,
        requiresLogin: true,
        message: 'Сессия роутера завершена. Войдите снова, чтобы запустить или продолжить исследование.',
      }));
      return;
    }

    const resumable = this.researchScanner?.hasResumableSession() ? this.researchScanner : null;
    if (resume && !resumable) {
      this.setResearchState((s) => ({
        ...s,
        requiresLogin: false,
        message: 'Нет приостановленного сканирования. Запустите новое исследование.',
      }));
      return;
    }

    const scanner =
      resumable ??
      new WebUiResearchScanner((path) =>
        this.hiLinkClient.authorizedGet(baseUrl, path, {
          reloginProvider: () => this.tryAutoRelogin(),
          timeoutMs: 5000,
          maxBytes: WebUiResearchScanner.MAX_RESOURCE_BYTES,
        })
      );
    this.researchScanner = scanner;

    this.setResearchState((s) => ({
      ...s,
      running: true,
      requiresLogin: false,
      message: null,
      progress: { currentPath: '', documentsRead: 0, endpointsProbed: 0, queued: 0 },
    }));

    try {
      const onProgress = (progress: { currentPath: string; documentsRead: number; endpointsProbed: number; queued: number }) => {
        this.setResearchState((s) => ({ ...s, progress }));
      };
      const rawReport = resume ? await scanner.resume(onProgress) : await scanner.start(baseUrl, onProgress);
      this.collectedResources = scanner.collectedResources();
      this.collectedNetworkLog = scanner.networkLog();
      this.collectedSkippedResources = scanner.skippedResources();

      const report: ResearchReport = {
        ...rawReport,
        context: this.buildResearchContext(baseUrl),
      };

      const savedFiles =
        report.status === ResearchStatus.COMPLETED || report.status === ResearchStatus.PAUSED_SESSION
          ? ResearchReportStore.save(report)
          : [];

      this.setResearchState((s) => ({
        ...s,
        running: false,
        report,
        savedFiles,
        requiresLogin: report.status === ResearchStatus.PAUSED_SESSION,
        message:
          report.status === ResearchStatus.COMPLETED
            ? `Прочитано ${report.documents.length} документов, проверено ${report.endpoints.length} путей${savedFiles.length === 0 ? '.' : '. Отчёт сохранён.'}`
            : report.status === ResearchStatus.PAUSED_SESSION
              ? 'Сессия роутера завершилась. Войдите снова и нажмите «Продолжить сканирование».'
              : report.status === ResearchStatus.FAILED
                ? report.note
                : null,
      }));
    } finally {
      this.setResearchState((s) => ({ ...s, running: false }));
    }
  }

  private buildResearchContext(baseUrl: string): Record<string, string> {
    const snap = this.currentSnapshot;
    const session = this.sessionManager.sessionInfo;
    const dev = snap.deviceInfo;
    const ctx: Record<string, string> = {
      generatedBy: 'Huawei Router Inspector — WebUiResearchScanner',
      baseUrl,
      sessionUser: session.username,
      sessionState: session.state,
      authProtocol: `${session.authProfile.family} / ${session.authProfile.protocolKind}`,
      targetHost: snap.targetHost,
      generatedAtLocal: new Date().toISOString().replace('T', ' ').slice(0, 19),
      scope: 'HTML, JavaScript, XML/JSON и /api/ пути, доступные после входа',
      methods: 'GET (только чтение)',
    };
    if (dev.model.value) ctx['model'] = dev.model.value;
    if (dev.manufacturer.value) ctx['manufacturer'] = dev.manufacturer.value;
    if (dev.firmwareVersion.value) ctx['firmware'] = dev.firmwareVersion.value;
    if (dev.webUiVersion.value) ctx['webUiVersion'] = dev.webUiVersion.value;
    return ctx;
  }

  private async collectApiTelemetry(
    baseSnapshot: DiagnosticSnapshot,
    baseUrl: string,
    isAuthenticated: boolean
  ): Promise<DiagnosticSnapshot> {
    const discovery = await this.apiDiscoveryService.discover(
      baseUrl,
      isAuthenticated,
      isAuthenticated ? () => this.tryAutoRelogin() : null
    );

    const currentSession = this.sessionManager.sessionInfo;
    const effectiveAuth = currentSession.state === AuthSessionState.AUTHENTICATED;

    const deviceInfo = DeviceInformationRepository.parseDeviceInformation(
      discovery.responsesByPath,
      baseSnapshot.deviceInfo,
      effectiveAuth
    );
    const monStatus = NetworkInformationRepository.parseMonitoringStatus(discovery.responsesByPath);
    const mobileNet = NetworkInformationRepository.parseMobileNetworkInfo(
      discovery.responsesByPath,
      effectiveAuth
    );
    const radioSignal = NetworkInformationRepository.parseRadioSignalInfo(
      discovery.responsesByPath,
      effectiveAuth
    );
    const traffic = TrafficRepository.parseTrafficStats(
      discovery.responsesByPath,
      mobileNet.connectionStatus,
      effectiveAuth
    );

    const clientPaths = [
      '/api/wlan/host-list',
      '/api/wlan/station-information',
      '/api/lan/HostInfo',
      '/api/ntwk/lan_host',
    ];
    const clientsStatus =
      clientPaths
        .map((p) => discovery.discoveredEndpoints.find((e) => e.path === p)?.status)
        .find((s) => s === ApiAvailabilityStatus.AVAILABLE) ??
      discovery.discoveredEndpoints.find((e) => e.path === '/api/wlan/host-list')?.status ??
      ApiAvailabilityStatus.NOT_CHECKED;

    const wifiInfo = WifiInformationRepository.parseWifiInfo(
      discovery.responsesByPath,
      clientsStatus,
      effectiveAuth
    );

    const summaryParts: string[] = [deviceInfo.model.value || baseSnapshot.targetHost];
    summaryParts.push(effectiveAuth ? 'Авторизован' : 'Гостевой режим');
    if (mobileNet.networkType) summaryParts.push(mobileNet.networkType);
    const summary = summaryParts.join(' • ') + (mobileNet.operatorName ? ` (${mobileNet.operatorName})` : '');

    const combinedErrors: DiagnosticErrorEntry[] = [];
    if (baseSnapshot.httpProbe && !baseSnapshot.httpProbe.reachable && baseSnapshot.httpsProbe?.reachable) {
      combinedErrors.push({
        source: 'HTTP (порт 80)',
        title: 'HTTP недоступен, используется HTTPS',
        explanation: baseSnapshot.httpProbe.errorMessage || 'Порт 80 не отвечает',
      });
    }
    combinedErrors.push(...discovery.errors);

    const nowMillis = Date.now();
    let updatedSpeedHistory: SpeedSample[] = baseSnapshot.speedHistory;
    if (
      traffic.available &&
      (traffic.currentDownloadRateBytesPerSec != null || traffic.currentUploadRateBytesPerSec != null)
    ) {
      updatedSpeedHistory = [
        ...baseSnapshot.speedHistory,
        {
          timestampMillis: nowMillis,
          downloadBytesPerSec: Math.max(0, traffic.currentDownloadRateBytesPerSec ?? 0),
          uploadBytesPerSec: Math.max(0, traffic.currentUploadRateBytesPerSec ?? 0),
        },
      ].slice(-24);
    } else if (!effectiveAuth && !traffic.available) {
      updatedSpeedHistory = [];
    }

    const result: DiagnosticSnapshot = {
      ...baseSnapshot,
      timestampMillis: nowMillis,
      sessionInfo: currentSession,
      deviceInfo,
      monitoringStatus: monStatus,
      mobileNetwork: mobileNet,
      radioSignal,
      trafficStats: traffic,
      speedHistory: updatedSpeedHistory,
      wifiInfo,
      capabilityMatrix: discovery.capabilityMatrix,
      discoveredApis: discovery.discoveredEndpoints,
      diagnosticErrors: combinedErrors,
      summaryMessage: summary,
    };

    return {
      ...result,
      diagnosticSteps: this.buildDiagnosticSteps(result, this.lastAuthOutcome),
    };
  }

  buildDiagnosticSteps(
    snap: DiagnosticSnapshot,
    authOutcome: HiLinkAuthOutcome | null
  ): DiagnosticStepResult[] {
    const isLocal = snap.targetHost.startsWith('127.0.0.1') || snap.targetHost.startsWith('localhost');
    const reachable =
      snap.connectionState !== ConnectionState.UNREACHABLE &&
      Boolean(snap.httpProbe?.reachable || snap.httpsProbe?.reachable);
    const primaryProbe = snap.httpProbe?.reachable ? snap.httpProbe : snap.httpsProbe?.reachable ? snap.httpsProbe : null;
    const profile = snap.sessionInfo.authProfile;
    const session = snap.sessionInfo;
    const isAuth = session.state === AuthSessionState.AUTHENTICATED;

    const step1: DiagnosticStepResult = snap.wifiConnected
      ? {
          stepNumber: 1,
          title: 'Локальная сеть',
          status: DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          detail: 'Подключено через локальный сервер-прокси',
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : {
          stepNumber: 1,
          title: 'Локальная сеть',
          status: DiagnosticStepStatus.WARN,
          category: DiagnosticFailureCategory.NONE,
          detail: `Используется прокси до ${snap.targetHost}`,
          provenance: ProvenanceTag.NOT_ESTABLISHED,
        };

    const step2: DiagnosticStepResult = snap.detectedGatewayIp
      ? {
          stepNumber: 2,
          title: 'Адрес роутера',
          status: DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          detail: `Шлюз: ${snap.detectedGatewayIp} (цель: ${snap.targetHost})`,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : {
          stepNumber: 2,
          title: 'Адрес роутера',
          status: isLocal ? DiagnosticStepStatus.WARN : DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          detail: `Целевой узел: ${snap.targetHost}`,
          provenance: ProvenanceTag.HYPOTHESIS,
        };

    const webUiEndpoint = snap.webUiEndpoints.find(
      (e) => (e.path === '/html/home.html' || e.path === '/html/index.html' || e.path === '/') && e.accessible
    );
    const redirectProbe = [snap.httpProbe, snap.httpsProbe].find(
      (p) => p && ((p.statusCode != null && p.statusCode >= 300 && p.statusCode < 400) || p.redirectLocation)
    );
    const step3: DiagnosticStepResult = !reachable
      ? {
          stepNumber: 3,
          title: 'Доступность WebUI',
          status: DiagnosticStepStatus.FAIL,
          category: DiagnosticFailureCategory.NETWORK_ERROR,
          detail: snap.diagnosticErrors[0]?.explanation || 'Роутер не отвечает по HTTP/HTTPS',
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : primaryProbe?.webUiAccessible || snap.htmlInspection?.isHuaweiWebUi || webUiEndpoint
        ? {
            stepNumber: 3,
            title: 'Доступность WebUI',
            status: DiagnosticStepStatus.PASS,
            category: DiagnosticFailureCategory.NONE,
            httpCode: primaryProbe?.statusCode ?? null,
            redirectLocation: redirectProbe?.redirectLocation ?? null,
            detail: `${snap.activeProtocolUsed ?? 'HTTP'} ${primaryProbe?.statusCode ?? 200}${redirectProbe?.redirectLocation ? ` (редирект -> ${redirectProbe.redirectLocation})` : ''}`,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : redirectProbe
          ? {
              stepNumber: 3,
              title: 'Доступность WebUI',
              status: DiagnosticStepStatus.WARN,
              category: DiagnosticFailureCategory.HTTP_307_REDIRECT,
              httpCode: redirectProbe.statusCode ?? null,
              redirectLocation: redirectProbe.redirectLocation ?? null,
              detail: redirectProbe.redirectDiagnosis || `HTTP ${redirectProbe.statusCode} -> ${redirectProbe.redirectLocation}`,
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            }
          : {
              stepNumber: 3,
              title: 'Доступность WebUI',
              status: DiagnosticStepStatus.WARN,
              category: DiagnosticFailureCategory.NONE,
              httpCode: primaryProbe?.statusCode ?? null,
              detail: `Хост отвечает (HTTP ${primaryProbe?.statusCode ?? '—'}), но Huawei WebUI HTML не подтверждён`,
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            };

    if (!reachable) {
      const rest: DiagnosticStepResult[] = [];
      for (let num = 4; num <= 13; num++) {
        rest.push({
          stepNumber: num,
          title: this.stepTitle(num),
          status: DiagnosticStepStatus.SKIPPED,
          category: DiagnosticFailureCategory.NETWORK_ERROR,
          detail: `Пропущено: узел ${snap.targetHost} недоступен`,
          provenance: ProvenanceTag.NOT_ESTABLISHED,
        });
      }
      return [step1, step2, step3, ...rest];
    }

    const sesCode = profile.sesTokInfoStatusCode;
    const step4: DiagnosticStepResult =
      session.hasSessionCookie || profile.cookieBasedSession
        ? {
            stepNumber: 4,
            title: 'Получение SessionID',
            status: DiagnosticStepStatus.PASS,
            category: DiagnosticFailureCategory.NONE,
            httpCode: sesCode ?? null,
            detail: 'SessionID / Cookie получены и активны',
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : profile.family === AuthFamily.HOME
          ? {
              stepNumber: 4,
              title: 'Получение SessionID',
              status: DiagnosticStepStatus.WARN,
              category: DiagnosticFailureCategory.NONE,
              detail: 'Семья HOME выдаёт SessionID после login proof',
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            }
          : {
              stepNumber: 4,
              title: 'Получение SessionID',
              status: DiagnosticStepStatus.FAIL,
              category: DiagnosticFailureCategory.SESSION_ID_ERROR,
              httpCode: sesCode ?? null,
              detail: 'Cookie SessionID не выдана роутером',
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            };

    const step5: DiagnosticStepResult = session.hasCsrfToken
      ? {
          stepNumber: 5,
          title: 'Получение CSRF',
          status: DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          httpCode: sesCode ?? null,
          detail: `CSRF-токен получен (${profile.csrfTokenSource ?? 'SesTokInfo'})${profile.lowercaseSesTokInfoResult ? ` • sestokinfo: ${profile.lowercaseSesTokInfoResult}` : ''}`,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : profile.family === AuthFamily.HOME
        ? {
            stepNumber: 5,
            title: 'Получение CSRF',
            status: DiagnosticStepStatus.WARN,
            category: DiagnosticFailureCategory.NONE,
            detail: 'В семье HOME CSRF может не требоваться до входа',
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : {
            stepNumber: 5,
            title: 'Получение CSRF',
            status: DiagnosticStepStatus.FAIL,
            category: DiagnosticFailureCategory.CSRF_ERROR,
            httpCode: sesCode ?? null,
            detail: 'CSRF-токен (__RequestVerificationToken / TokInfo) не получен',
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          };

    const stateLoginNote = profile.notes.find((n) => n.toLowerCase().includes('state-login'));
    const step6: DiagnosticStepResult =
      profile.family === AuthFamily.MBB
        ? {
            stepNumber: 6,
            title: 'Получение state-login',
            status: DiagnosticStepStatus.PASS,
            category: DiagnosticFailureCategory.NONE,
            httpCode: 200,
            detail: `extern_password_type=${profile.externPasswordType ?? '—'}, password_type=${profile.detectedPasswordType ?? '—'}, rsapadingtype=${profile.rsaPaddingType ?? '—'}`,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : profile.family === AuthFamily.HOME
          ? {
              stepNumber: 6,
              title: 'Получение state-login',
              status: DiagnosticStepStatus.WARN,
              category: DiagnosticFailureCategory.NONE,
              detail: 'MBB state-login отсутствует (обнаружена семья HOME JSON)',
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            }
          : {
              stepNumber: 6,
              title: 'Получение state-login',
              status: DiagnosticStepStatus.FAIL,
              category: DiagnosticFailureCategory.STATE_LOGIN_ERROR,
              detail: stateLoginNote || 'Не удалось получить /api/user/state-login',
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            };

    const step7: DiagnosticStepResult =
      profile.protocolKind !== AuthProtocolKind.UNKNOWN &&
      profile.protocolKind !== AuthProtocolKind.UNSUPPORTED &&
      profile.protocolKind !== AuthProtocolKind.HOME_LEGACY_JSON
        ? {
            stepNumber: 7,
            title: 'Определение протокола',
            status: DiagnosticStepStatus.PASS,
            category: DiagnosticFailureCategory.NONE,
            detail: `${profile.family} • ${profile.protocolKind}`,
            provenance: profile.provenance,
          }
        : {
            stepNumber: 7,
            title: 'Определение протокола',
            status: DiagnosticStepStatus.FAIL,
            category: DiagnosticFailureCategory.UNSUPPORTED_PROTOCOL,
            detail: `Протокол не подтверждён (${profile.protocolKind})`,
            provenance: profile.provenance,
          };

    const failOutcome = authOutcome && !authOutcome.ok ? authOutcome : null;
    const step8: DiagnosticStepResult = isAuth
      ? {
          stepNumber: 8,
          title: 'Авторизация',
          status: DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          detail: `Авторизован (${session.username})${session.rsaKeyVerified ? ' • ServerSignature проверена, RSA-ключ получен' : ''}`,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : failOutcome
        ? {
            stepNumber: 8,
            title: 'Авторизация',
            status: DiagnosticStepStatus.FAIL,
            category: failOutcome.isLockedOut
              ? DiagnosticFailureCategory.LOCKED_OUT
              : failOutcome.isWrongCredentials
                ? DiagnosticFailureCategory.WRONG_PASSWORD
                : failOutcome.isCsrfError
                  ? DiagnosticFailureCategory.CSRF_ERROR
                  : failOutcome.isSessionIdError
                    ? DiagnosticFailureCategory.SESSION_ID_ERROR
                    : failOutcome.isHttp307
                      ? DiagnosticFailureCategory.HTTP_307_REDIRECT
                      : failOutcome.isNetworkError
                        ? DiagnosticFailureCategory.NETWORK_ERROR
                        : DiagnosticFailureCategory.AUTH_REQUIRED,
            redirectLocation: failOutcome.redirectLocation ?? null,
            detail: failOutcome.reason,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : session.state === AuthSessionState.SESSION_EXPIRED
          ? {
              stepNumber: 8,
              title: 'Авторизация',
              status: DiagnosticStepStatus.WARN,
              category: DiagnosticFailureCategory.SESSION_ID_ERROR,
              detail: 'Сессия истекла, требуется повторный вход',
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            }
          : {
              stepNumber: 8,
              title: 'Авторизация',
              status: DiagnosticStepStatus.WARN,
              category: DiagnosticFailureCategory.AUTH_REQUIRED,
              detail: 'Гостевой режим (введите пароль для защищённых API)',
              provenance: ProvenanceTag.NOT_ESTABLISHED,
            };

    const protectedProbe =
      snap.discoveredApis.find((a) => a.path === '/api/device/information') ??
      snap.discoveredApis.find((a) => a.path === '/api/system/deviceinfo') ??
      snap.discoveredApis.find((a) => a.path === '/api/monitoring/traffic-statistics');

    const step9: DiagnosticStepResult =
      !protectedProbe || protectedProbe.status === ApiAvailabilityStatus.NOT_CHECKED
        ? {
            stepNumber: 9,
            title: 'Проверка защищённого API',
            status: DiagnosticStepStatus.SKIPPED,
            category: DiagnosticFailureCategory.AUTH_REQUIRED,
            detail: 'Требуется авторизация',
            provenance: ProvenanceTag.NOT_ESTABLISHED,
          }
        : protectedProbe.status === ApiAvailabilityStatus.AVAILABLE
          ? {
              stepNumber: 9,
              title: 'Проверка защищённого API',
              status: DiagnosticStepStatus.PASS,
              category: DiagnosticFailureCategory.NONE,
              httpCode: protectedProbe.httpCode ?? null,
              detail: `${protectedProbe.path} доступен (${protectedProbe.format ?? 'XML'})`,
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            }
          : {
              stepNumber: 9,
              title: 'Проверка защищённого API',
              status: DiagnosticStepStatus.WARN,
              category: DiagnosticFailureCategory.API_UNSUPPORTED_OR_404,
              httpCode: protectedProbe.httpCode ?? null,
              detail: protectedProbe.note,
              provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
            };

    const devOk = Boolean(snap.deviceInfo.model.value || snap.deviceInfo.imei.value);
    const step10: DiagnosticStepResult = devOk
      ? {
          stepNumber: 10,
          title: 'Получение данных устройства',
          status: DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          detail:
            [snap.deviceInfo.model.value, snap.deviceInfo.firmwareVersion.value, snap.deviceInfo.imei.value]
              .filter(Boolean)
              .join(' • ') || 'Данные получены',
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : !isAuth
        ? {
            stepNumber: 10,
            title: 'Получение данных устройства',
            status: DiagnosticStepStatus.WARN,
            category: DiagnosticFailureCategory.AUTH_REQUIRED,
            detail: 'Частичные или недоступные данные без входа',
            provenance: ProvenanceTag.NOT_ESTABLISHED,
          }
        : {
            stepNumber: 10,
            title: 'Получение данных устройства',
            status: DiagnosticStepStatus.FAIL,
            category: DiagnosticFailureCategory.API_UNSUPPORTED_OR_404,
            detail: 'Эндпоинты устройства не вернули данных',
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          };

    const step11: DiagnosticStepResult = snap.mobileNetwork.available
      ? {
          stepNumber: 11,
          title: 'Получение сетевых данных',
          status: DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          detail:
            [snap.mobileNetwork.operatorName, snap.mobileNetwork.networkType, snap.mobileNetwork.wanIpAddress]
              .filter(Boolean)
              .join(' • ') || 'Данные сети получены',
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : !isAuth
        ? {
            stepNumber: 11,
            title: 'Получение сетевых данных',
            status: DiagnosticStepStatus.SKIPPED,
            category: DiagnosticFailureCategory.AUTH_REQUIRED,
            detail: 'Требуется авторизация',
            provenance: ProvenanceTag.NOT_ESTABLISHED,
          }
        : {
            stepNumber: 11,
            title: 'Получение сетевых данных',
            status: DiagnosticStepStatus.WARN,
            category: DiagnosticFailureCategory.API_UNSUPPORTED_OR_404,
            detail: snap.mobileNetwork.unavailableReason || 'Сетевые API недоступны',
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          };

    const step12: DiagnosticStepResult = snap.wifiInfo.available
      ? {
          stepNumber: 12,
          title: 'Получение данных Wi-Fi',
          status: DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          detail:
            [
              snap.wifiInfo.ssid,
              snap.wifiInfo.frequencyBand,
              snap.wifiInfo.connectedClientsCount != null ? `Клиентов: ${snap.wifiInfo.connectedClientsCount}` : null,
            ]
              .filter(Boolean)
              .join(' • ') || 'Данные Wi-Fi получены',
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : !isAuth
        ? {
            stepNumber: 12,
            title: 'Получение данных Wi-Fi',
            status: DiagnosticStepStatus.SKIPPED,
            category: DiagnosticFailureCategory.AUTH_REQUIRED,
            detail: 'Требуется авторизация',
            provenance: ProvenanceTag.NOT_ESTABLISHED,
          }
        : {
            stepNumber: 12,
            title: 'Получение данных Wi-Fi',
            status: DiagnosticStepStatus.WARN,
            category: DiagnosticFailureCategory.API_UNSUPPORTED_OR_404,
            detail: snap.wifiInfo.unavailableReason || 'Wi-Fi API недоступны',
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          };

    const step13: DiagnosticStepResult = snap.trafficStats.available
      ? {
          stepNumber: 13,
          title: 'Получение статистики',
          status: DiagnosticStepStatus.PASS,
          category: DiagnosticFailureCategory.NONE,
          detail: `↓ ${NetworkUtils.formatBytes(snap.trafficStats.totalDownloadBytes)} / ↑ ${NetworkUtils.formatBytes(snap.trafficStats.totalUploadBytes)}`,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : !isAuth
        ? {
            stepNumber: 13,
            title: 'Получение статистики',
            status: DiagnosticStepStatus.SKIPPED,
            category: DiagnosticFailureCategory.AUTH_REQUIRED,
            detail: 'Требуется авторизация',
            provenance: ProvenanceTag.NOT_ESTABLISHED,
          }
        : {
            stepNumber: 13,
            title: 'Получение статистики',
            status: DiagnosticStepStatus.WARN,
            category: DiagnosticFailureCategory.API_UNSUPPORTED_OR_404,
            detail: snap.trafficStats.unavailableReason || 'Статистика трафика недоступна',
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          };

    return [step1, step2, step3, step4, step5, step6, step7, step8, step9, step10, step11, step12, step13];
  }

  private stepTitle(num: number): string {
    const map: Record<number, string> = {
      1: 'Локальная сеть',
      2: 'Адрес роутера',
      3: 'Доступность WebUI',
      4: 'Получение SessionID',
      5: 'Получение CSRF',
      6: 'Получение state-login',
      7: 'Определение протокола',
      8: 'Авторизация',
      9: 'Проверка защищённого API',
      10: 'Получение данных устройства',
      11: 'Получение сетевых данных',
      12: 'Получение данных Wi-Fi',
      13: 'Получение статистики',
    };
    return map[num] ?? `Шаг ${num}`;
  }

  private buildUnreachableErrors(
    host: string,
    httpProbe: ProtocolProbeResult | null,
    httpsProbe: ProtocolProbeResult | null
  ): DiagnosticErrorEntry[] {
    const list: DiagnosticErrorEntry[] = [];
    if (httpProbe && !httpProbe.reachable) {
      list.push({
        source: `HTTP://${host}`,
        title: 'Не удалось подключиться по HTTP',
        explanation: httpProbe.errorMessage || 'Роутер не отвечает по HTTP',
        technicalDetail: httpProbe.errorType,
      });
    }
    if (httpsProbe && !httpsProbe.reachable) {
      list.push({
        source: `HTTPS://${host}`,
        title: 'Не удалось подключиться по HTTPS',
        explanation: httpsProbe.errorMessage || 'Роутер не отвечает по HTTPS',
        technicalDetail: httpsProbe.errorType,
      });
    }
    return list;
  }
}

export type { HiLinkHttpResponse };
