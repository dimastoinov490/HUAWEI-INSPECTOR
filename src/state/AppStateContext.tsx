import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { BackupByteDiff, BackupComparison } from '../core/backup/BackupComparison';
import { BackupLibraryStore } from '../core/backup/BackupLibraryStore';
import { type BackupComparisonResult, type BackupEntry, type NvramAnalysis } from '../core/backup/BackupModels';
import { NvramBackupAnalyzer } from '../core/backup/NvramBackupAnalyzer';
import { FirmwareAnalyzer } from '../core/firmware/FirmwareAnalyzer';
import { FirmwareComparison, type FirmwareComparisonResult } from '../core/firmware/FirmwareComparison';
import { FirmwareHistoryStore } from '../core/firmware/FirmwareHistoryStore';
import {
  type FirmwareAnalysisResult,
  type FirmwareDeviceContext,
  type FirmwareHistoryEntry,
} from '../core/firmware/FirmwareModels';
import {
  AuthSessionState,
  ConnectionState,
  type DiagnosticSnapshot,
  ProtocolScheme,
  RefreshIntervalConfig,
  RefreshIntervalOption,
  ThemeStyleOption,
} from '../core/models/diagnosticModels';
import {
  createInitialRouterControlState,
  type NetworkToolResult,
  type RouterActionResult,
  type RouterControlState,
} from '../core/models/controlModels';
import {
  type ClientEvent,
  ClientMonitor,
  ClientRowMapper,
  type ClientUpdate,
  LocalStorageClientEventStore,
} from '../core/monitor/ClientMonitor';
import {
  MONITOR_INTERVAL_META,
  MonitorInterval,
  type SignalEvent,
  SignalHistoryTools,
  type SignalSample,
  SignalSampleFactory,
} from '../core/monitor/MonitorModels';
import { SignalHistoryRecorder } from '../core/monitor/SignalHistory';
import { LocalStorageTrafficHistoryStore, TrafficHistoryRecorder, type TrafficSample } from '../core/monitor/TrafficMonitor';
import { RouterControlRepository } from '../core/repository/RouterControlRepository';
import { RouterDiagnosticRepository } from '../core/repository/RouterDiagnosticRepository';
import { type ResearchRunState } from '../core/scanner/ResearchModels';
import { NetworkUtils } from '../core/utils/NetworkUtils';
import { getPalette, type ThemePalette } from '../ui/theme/palette';

const PREFS_KEY = 'hri_ui_prefs_v1';

interface StoredPrefs {
  themeStyle: ThemeStyleOption;
  refreshInterval: RefreshIntervalOption;
  monitorInterval: MonitorInterval;
  hostInput: string;
  protocolMode: ProtocolScheme;
}

function loadPrefs(): StoredPrefs {
  try {
    const raw = localStorage.getItem(PREFS_KEY);
    if (raw) {
      const p = JSON.parse(raw) as Partial<StoredPrefs>;
      return {
        themeStyle:
          p.themeStyle === ThemeStyleOption.AMOLED_DARK
            ? ThemeStyleOption.AMOLED_DARK
            : ThemeStyleOption.DEEP_TECH_NAVY,
        refreshInterval:
          p.refreshInterval && p.refreshInterval in RefreshIntervalConfig
            ? p.refreshInterval
            : RefreshIntervalOption.OFF,
        monitorInterval:
          p.monitorInterval && p.monitorInterval in MONITOR_INTERVAL_META
            ? p.monitorInterval
            : MonitorInterval.MIN_1,
        hostInput: typeof p.hostInput === 'string' && p.hostInput.trim() ? p.hostInput : '192.168.8.1',
        protocolMode:
          p.protocolMode && Object.values(ProtocolScheme).includes(p.protocolMode)
            ? p.protocolMode
            : ProtocolScheme.AUTO,
      };
    }
  } catch {
    // ignore
  }
  return {
    themeStyle: ThemeStyleOption.DEEP_TECH_NAVY,
    refreshInterval: RefreshIntervalOption.OFF,
    monitorInterval: MonitorInterval.MIN_1,
    hostInput: '192.168.8.1',
    protocolMode: ProtocolScheme.AUTO,
  };
}

function savePrefs(prefs: StoredPrefs): void {
  try {
    localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
  } catch {
    // ignore
  }
}

export function triggerFileDownload(fileName: string, content: Blob | string, mime = 'text/plain;charset=utf-8'): void {
  const blob = content instanceof Blob ? content : new Blob([content], { type: mime });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = fileName;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

export async function shareOrDownloadFile(fileName: string, content: Blob | string, title: string): Promise<'shared' | 'downloaded'> {
  const blob = content instanceof Blob ? content : new Blob([content], { type: 'text/plain;charset=utf-8' });
  try {
    const file = new File([blob], fileName, { type: blob.type || 'application/octet-stream' });
    if (navigator.share && navigator.canShare && navigator.canShare({ files: [file] })) {
      await navigator.share({ title, files: [file] });
      return 'shared';
    }
  } catch {
    // fall back to download
  }
  triggerFileDownload(fileName, blob);
  return 'downloaded';
}

export interface AppToast {
  id: number;
  message: string;
  isError?: boolean;
}

interface AppStateContextValue {
  snapshot: DiagnosticSnapshot;
  controlState: RouterControlState;
  researchState: ResearchRunState;
  palette: ThemePalette;
  themeStyle: ThemeStyleOption;
  refreshInterval: RefreshIntervalOption;
  monitorInterval: MonitorInterval;
  hostInput: string;
  hostError: string | null;
  selectedProtocol: ProtocolScheme;
  usernameInput: string;
  passwordInput: string;
  rememberCredentials: boolean;
  lockoutRemainingSeconds: number;
  isLoggingIn: boolean;
  showLoginDialog: boolean;
  setShowLoginDialog: (open: boolean) => void;
  toasts: AppToast[];
  dismissToast: (id: number) => void;
  showToast: (message: string, isError?: boolean) => void;
  copyText: (label: string, text: string) => void;

  // Input / settings setters
  setHostInput: (val: string) => void;
  applyHostPreset: (ip: string) => void;
  setProtocolMode: (mode: ProtocolScheme) => void;
  setUsernameInput: (val: string) => void;
  setPasswordInput: (val: string) => void;
  setRememberCredentials: (val: boolean) => void;
  setThemeStyle: (style: ThemeStyleOption) => void;
  setRefreshInterval: (opt: RefreshIntervalOption) => void;
  setMonitorInterval: (opt: MonitorInterval) => void;

  // Core diagnostics & auth
  runDiagnostics: () => Promise<void>;
  refreshTelemetryOnly: () => Promise<void>;
  refreshControlState: () => Promise<void>;
  login: () => Promise<void>;
  logout: () => Promise<void>;
  clearSavedCredentials: () => void;
  buildTextReport: () => string;

  // Controls
  setMobileDataEnabled: (enabled: boolean) => Promise<void>;
  setWifiEnabled: (enabled: boolean) => Promise<void>;
  setNetworkMode: (modeCode: string) => Promise<void>;
  setLteBandLock: (networkMode: string, networkBand: string | null | undefined, bands: string[]) => Promise<void>;
  setConnectMode: (autoConnect: boolean, idleMinutes: number | null) => Promise<void>;
  fetchApnProfiles: () => Promise<void>;
  setActiveApnProfile: (profileId: string) => Promise<void>;
  searchPlmnList: () => Promise<void>;
  registerPlmnOperator: (manual: boolean, numeric?: string | null, rat?: string | null) => Promise<void>;

  updatePrimaryWifiSettings: (params: {
    ssid: string;
    password: string | null;
    hiddenBroadcast: boolean;
    authMode: string | null;
    encryption: string | null;
  }) => Promise<void>;
  setWifiChannelAndMode: (channel: string, wifiMode: string) => Promise<void>;
  setWpsEnabled: (enabled: boolean) => Promise<void>;
  triggerWpsPbc: () => Promise<void>;
  setGuestWifiEnabled: (enabled: boolean) => Promise<void>;
  setGuestWifiDuration: (hours: number) => Promise<void>;
  fetchWpsApPin: () => Promise<void>;
  setWpsApPin: (pin: string) => Promise<void>;
  fetchHandoverSetting: () => Promise<void>;
  setHandoverSetting: (enabled: boolean, priority?: string | null) => Promise<void>;
  fetchMacFilterFull: () => Promise<void>;
  updateMacFilter: (modeCode: string, macs: string[]) => Promise<void>;

  fetchRepeaterStatusAndProfiles: () => Promise<void>;
  scanRepeaterNetworks: () => Promise<void>;
  connectRepeaterNetwork: (params: {
    ssid: string;
    mac?: string | null;
    securityMode?: string | null;
    password?: string | null;
  }) => Promise<void>;

  clearTrafficStats: () => Promise<void>;
  updateTrafficSettings: (
    startDay: number,
    dataLimit: string,
    thresholdPercent: number,
    turnOffOnLimit: boolean
  ) => Promise<void>;

  rebootRouter: () => Promise<void>;
  shutdownRouter: () => Promise<void>;
  factoryResetRouter: () => Promise<void>;
  setAutoRebootSchedule: (enabled: boolean, intervalDays: number, time: string) => Promise<void>;
  setLedEnabled: (enabled: boolean) => Promise<void>;
  setNatType: (natType: string) => Promise<void>;
  setSipAlg: (enabled: boolean) => Promise<void>;
  setHttpsRemote: (enabled: boolean) => Promise<void>;
  checkForUpdates: () => Promise<void>;
  changeAdminPassword: (currentPass: string, newPass: string) => Promise<void>;
  fetchPinStatus: () => Promise<void>;
  operatePin: (type: number, pin?: string | null, newPin?: string | null, puk?: string | null) => Promise<void>;

  fetchSmsInbox: () => Promise<void>;
  fetchSmsSent: () => Promise<void>;
  markSmsRead: (index: string) => Promise<void>;
  sendSms: (phone: string, content: string) => Promise<void>;
  deleteSms: (index: string) => Promise<void>;

  pingResult: NetworkToolResult | null;
  tracerouteResult: NetworkToolResult | null;
  oneKeyDiagResult: NetworkToolResult | null;
  runPing: (host: string) => Promise<void>;
  runTraceroute: (host: string) => Promise<void>;
  runOneKeyDiag: () => Promise<void>;

  setDhcpEnabled: (enabled: boolean) => Promise<void>;
  setFirewallEnabled: (enabled: boolean) => Promise<void>;
  setDmzSettings: (enabled: boolean, ipAddress: string) => Promise<void>;
  setUpnpEnabled: (enabled: boolean) => Promise<void>;
  fetchAdvancedNetwork: () => Promise<void>;
  fetchApnRetry: () => Promise<void>;
  fetchEngineeringExtras: () => Promise<void>;
  fetchDeviceSecurityDetails: () => Promise<void>;
  fetchSystemLog: () => Promise<void>;

  // Research Scanner (Task 2)
  startResearch: () => Promise<void>;
  resumeResearch: () => Promise<void>;
  stopResearch: () => void;
  saveResearchReport: () => void;
  exportResearchPackage: () => Promise<void>;

  // Monitors
  signalSamples: SignalSample[];
  signalEvents: SignalEvent[];
  trafficSamples: TrafficSample[];
  clientUpdate: ClientUpdate | null;
  clientEvents: ClientEvent[];
  clearSignalHistory: () => void;
  clearTrafficHistory: () => void;
  clearClientMonitor: () => void;

  // Firmware Manager
  firmwareAnalysis: FirmwareAnalysisResult | null;
  firmwareCompareAnalysis: FirmwareAnalysisResult | null;
  firmwareComparison: FirmwareComparisonResult | null;
  firmwareHistory: FirmwareHistoryEntry[];
  firmwareBusy: boolean;
  analyzeFirmwareFile: (file: File) => Promise<void>;
  compareFirmwareFile: (file: File) => Promise<void>;
  clearFirmwareHistory: () => void;

  // Backup Manager
  backupEntries: BackupEntry[];
  nvramAnalysis: NvramAnalysis | null;
  backupCompareAnalysis: NvramAnalysis | null;
  backupComparison: BackupComparisonResult | null;
  backupBusy: boolean;
  importAndAnalyzeBackup: (file: File) => Promise<void>;
  selectBackupEntry: (entry: BackupEntry) => Promise<void>;
  compareBackupFile: (file: File) => Promise<void>;
  deleteBackupEntry: (id: string) => void;
}

const AppStateContext = createContext<AppStateContextValue | null>(null);

export const AppStateProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const initialPrefs = useMemo(() => loadPrefs(), []);

  const diagRepoRef = useRef<RouterDiagnosticRepository | null>(null);
  if (!diagRepoRef.current) {
    diagRepoRef.current = new RouterDiagnosticRepository();
  }
  const diagRepo = diagRepoRef.current;

  const ctrlRepoRef = useRef<RouterControlRepository | null>(null);
  if (!ctrlRepoRef.current) {
    ctrlRepoRef.current = new RouterControlRepository(diagRepo.hiLinkClient);
  }
  const ctrlRepo = ctrlRepoRef.current;

  const signalRecorderRef = useRef<SignalHistoryRecorder | null>(null);
  if (!signalRecorderRef.current) signalRecorderRef.current = new SignalHistoryRecorder();
  const trafficRecorderRef = useRef<TrafficHistoryRecorder | null>(null);
  if (!trafficRecorderRef.current) trafficRecorderRef.current = new TrafficHistoryRecorder();
  const clientMonitorRef = useRef<ClientMonitor | null>(null);
  const clientEventStoreRef = useRef<LocalStorageClientEventStore | null>(null);
  if (!clientEventStoreRef.current) clientEventStoreRef.current = new LocalStorageClientEventStore();
  if (!clientMonitorRef.current) {
    clientMonitorRef.current = new ClientMonitor();
    clientMonitorRef.current.restoreEvents(clientEventStoreRef.current.load());
  }

  const [snapshot, setSnapshot] = useState<DiagnosticSnapshot>(() => diagRepo.snapshot);
  const [researchState, setResearchState] = useState<ResearchRunState>(() => diagRepo.researchState);
  const [controlState, setControlState] = useState<RouterControlState>(() => createInitialRouterControlState());

  const [themeStyle, setThemeStyleState] = useState<ThemeStyleOption>(initialPrefs.themeStyle);
  const [refreshInterval, setRefreshIntervalState] = useState<RefreshIntervalOption>(initialPrefs.refreshInterval);
  const [monitorInterval, setMonitorIntervalState] = useState<MonitorInterval>(initialPrefs.monitorInterval);
  const [hostInput, setHostInputState] = useState<string>(initialPrefs.hostInput);
  const [hostError, setHostError] = useState<string | null>(null);
  const [selectedProtocol, setSelectedProtocolState] = useState<ProtocolScheme>(initialPrefs.protocolMode);

  const savedCreds = useMemo(() => diagRepo.loadSavedCredentials(), [diagRepo]);
  const [usernameInput, setUsernameInput] = useState<string>(savedCreds?.username || 'admin');
  const [passwordInput, setPasswordInput] = useState<string>(savedCreds?.password || '');
  const [rememberCredentials, setRememberCredentials] = useState<boolean>(() =>
    diagRepo.isRememberCredentialsEnabled()
  );
  const [isLoggingIn, setIsLoggingIn] = useState(false);
  const [showLoginDialog, setShowLoginDialog] = useState(false);
  const [lockoutRemainingSeconds, setLockoutRemainingSeconds] = useState(0);

  const [toasts, setToasts] = useState<AppToast[]>([]);
  const toastIdRef = useRef(1);

  const [pingResult, setPingResult] = useState<NetworkToolResult | null>(null);
  const [tracerouteResult, setTracerouteResult] = useState<NetworkToolResult | null>(null);
  const [oneKeyDiagResult, setOneKeyDiagResult] = useState<NetworkToolResult | null>(null);

  // Monitors state
  const [signalSamples, setSignalSamples] = useState<SignalSample[]>(() => signalRecorderRef.current!.load());
  const [trafficSamples, setTrafficSamples] = useState<TrafficSample[]>(() => trafficRecorderRef.current!.load());
  const [clientEvents, setClientEvents] = useState<ClientEvent[]>(() => clientMonitorRef.current!.events());
  const [clientUpdate, setClientUpdate] = useState<ClientUpdate | null>(null);

  // Firmware & Backup state
  const [firmwareAnalysis, setFirmwareAnalysis] = useState<FirmwareAnalysisResult | null>(null);
  const [firmwareCompareAnalysis, setFirmwareCompareAnalysis] = useState<FirmwareAnalysisResult | null>(null);
  const [firmwareComparison, setFirmwareComparison] = useState<FirmwareComparisonResult | null>(null);
  const [firmwareHistory, setFirmwareHistory] = useState<FirmwareHistoryEntry[]>(() => FirmwareHistoryStore.load());
  const [firmwareBusy, setFirmwareBusy] = useState(false);

  const [backupEntries, setBackupEntries] = useState<BackupEntry[]>(() => BackupLibraryStore.entries());
  const [nvramAnalysis, setNvramAnalysis] = useState<NvramAnalysis | null>(null);
  const [backupCompareAnalysis, setBackupCompareAnalysis] = useState<NvramAnalysis | null>(null);
  const [backupComparison, setBackupComparison] = useState<BackupComparisonResult | null>(null);
  const [backupBusy, setBackupBusy] = useState(false);

  const palette = useMemo(() => getPalette(themeStyle), [themeStyle]);

  const showToast = useCallback((message: string, isError = false) => {
    const id = toastIdRef.current++;
    setToasts((prev) => [...prev.slice(-2), { id, message, isError }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4000);
  }, []);

  const dismissToast = useCallback((id: number) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const copyText = useCallback(
    (label: string, text: string) => {
      if (navigator.clipboard?.writeText) {
        navigator.clipboard.writeText(text).then(
          () => showToast(`${label} скопировано`),
          () => showToast('Не удалось скопировать в буфер обмена', true)
        );
      } else {
        showToast('Буфер обмена недоступен', true);
      }
    },
    [showToast]
  );

  // Persist prefs
  useEffect(() => {
    savePrefs({
      themeStyle,
      refreshInterval,
      monitorInterval,
      hostInput,
      protocolMode: selectedProtocol,
    });
  }, [themeStyle, refreshInterval, monitorInterval, hostInput, selectedProtocol]);

  // Subscribe to repositories
  useEffect(() => {
    const unsubSnap = diagRepo.subscribeSnapshot((snap) => {
      setSnapshot(snap);
      const now = snap.timestampMillis || Date.now();
      if (snap.radioSignal.available || snap.mobileNetwork.available) {
        const sample = SignalSampleFactory.from(snap.radioSignal, snap.mobileNetwork, now);
        if (signalRecorderRef.current!.append(sample, 1000)) {
          signalRecorderRef.current!.persist();
          setSignalSamples(signalRecorderRef.current!.snapshot());
        }
      }
      if (snap.trafficStats.available) {
        const step = trafficRecorderRef.current!.append(
          now,
          {
            downloadBytes: snap.trafficStats.totalDownloadBytes ?? null,
            uploadBytes: snap.trafficStats.totalUploadBytes ?? null,
            routerDownloadRate: snap.trafficStats.currentDownloadRateBytesPerSec ?? null,
            routerUploadRate: snap.trafficStats.currentUploadRateBytesPerSec ?? null,
            connected: snap.mobileNetwork.internetConnected ?? null,
          },
          1000
        );
        if (step.kind === 'stored') {
          trafficRecorderRef.current!.persist();
          setTrafficSamples(trafficRecorderRef.current!.snapshot());
        }
      }
      if (snap.wifiInfo.available) {
        const rows = ClientRowMapper.from(snap.wifiInfo.clients);
        const upd =
          rows.length > 0
            ? clientMonitorRef.current!.update(now, rows)
            : clientMonitorRef.current!.noteEmptyAnswer(now);
        setClientUpdate(upd);
        if (upd.events.length > 0) {
          clientEventStoreRef.current!.save(clientMonitorRef.current!.events());
        }
        setClientEvents(clientMonitorRef.current!.events());
      }
    });
    const unsubRes = diagRepo.subscribeResearch((r) => setResearchState(r));
    return () => {
      unsubSnap();
      unsubRes();
    };
  }, [diagRepo]);

  // Lockout timer
  useEffect(() => {
    const until = snapshot.sessionInfo.lockoutUntilMillis;
    if (!until || until <= Date.now()) {
      setLockoutRemainingSeconds(0);
      return;
    }
    const update = () => {
      const rem = Math.max(0, Math.ceil((until - Date.now()) / 1000));
      setLockoutRemainingSeconds(rem);
    };
    update();
    const t = setInterval(update, 1000);
    return () => clearInterval(t);
  }, [snapshot.sessionInfo.lockoutUntilMillis]);

  const activeBaseUrl = useCallback((): string => {
    return (
      snapshot.sessionInfo.activeBaseUrl ||
      diagRepo.resolveBaseUrl(
        snapshot.targetHost,
        snapshot.activeProtocolUsed?.toLowerCase(),
        snapshot.protocolMode
      )
    );
  }, [diagRepo, snapshot]);

  const reloginProvider = useCallback(() => diagRepo.tryAutoRelogin(), [diagRepo]);

  const refreshControlState = useCallback(async () => {
    const s = diagRepo.snapshot;
    if (s.sessionInfo.state !== AuthSessionState.AUTHENTICATED) {
      setControlState(createInitialRouterControlState());
      return;
    }
    const url =
      s.sessionInfo.activeBaseUrl ||
      diagRepo.resolveBaseUrl(s.targetHost, s.activeProtocolUsed?.toLowerCase(), s.protocolMode);
    const fresh = await ctrlRepo.refreshControlState(url, true, reloginProvider);
    setControlState((prev) => ({
      ...fresh,
      apnProfiles: prev.apnProfiles,
      plmnOperators: prev.plmnOperators,
      repeaterStatus: prev.repeaterStatus,
      repeaterScanList: prev.repeaterScanList,
      repeaterProfiles: prev.repeaterProfiles,
      macFilterModeCode: prev.macFilterModeCode,
      macFilterModeLabel: prev.macFilterModeLabel,
      macFilterList: prev.macFilterList,
      smsInbox: prev.smsInbox,
      smsSent: prev.smsSent,
      advancedNetworkEntries: prev.advancedNetworkEntries,
      cellInfo: prev.cellInfo,
      cspsState: prev.cspsState,
      wanPath: prev.wanPath,
      simLockStatus: prev.simLockStatus,
      wpsApPin: prev.wpsApPin,
      handoverSetting: prev.handoverSetting,
      specialApplications: prev.specialApplications,
      upnpPortMappings: prev.upnpPortMappings,
      whiteLanIpFilter: prev.whiteLanIpFilter,
      developerModeInfo: prev.developerModeInfo,
      factoryMac: prev.factoryMac,
      deviceCapacity: prev.deviceCapacity,
      adminLoginHistory: prev.adminLoginHistory,
      systemLogContent: prev.systemLogContent,
      onlineUpdateStatus: prev.onlineUpdateStatus,
    }));
  }, [ctrlRepo, diagRepo, reloginProvider]);

  // Initial diagnostics on mount
  useEffect(() => {
    diagRepo.runDiagnostics(hostInput, selectedProtocol).then(() => {
      if (diagRepo.snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED) {
        void refreshControlState();
      }
    });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  // Auto refresh interval
  useEffect(() => {
    const cfg = RefreshIntervalConfig[refreshInterval];
    if (!cfg.seconds) return;
    const id = setInterval(() => {
      if (
        diagRepo.snapshot.connectionState !== ConnectionState.UNREACHABLE &&
        diagRepo.snapshot.connectionState !== ConnectionState.PROBING
      ) {
        void diagRepo.refreshTelemetryOnly();
      }
    }, cfg.seconds * 1000);
    return () => clearInterval(id);
  }, [diagRepo, refreshInterval]);

  const setHostInput = useCallback((val: string) => {
    setHostInputState(val);
    setHostError(null);
    diagRepo.updateTargetHost(val);
  }, [diagRepo]);

  const applyHostPreset = useCallback(
    (ip: string) => {
      setHostInputState(ip);
      setHostError(null);
      diagRepo.updateTargetHost(ip);
    },
    [diagRepo]
  );

  const setProtocolMode = useCallback(
    (mode: ProtocolScheme) => {
      setSelectedProtocolState(mode);
      diagRepo.updateProtocolMode(mode);
    },
    [diagRepo]
  );

  const runDiagnostics = useCallback(async () => {
    const clean = NetworkUtils.sanitizeHost(hostInput);
    if (!NetworkUtils.isValidHostOrIp(clean)) {
      setHostError('Укажите корректный IPv4-адрес или локальный домен');
      return;
    }
    setHostError(null);
    await diagRepo.runDiagnostics(clean, selectedProtocol);
    if (diagRepo.snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED) {
      await refreshControlState();
    }
  }, [diagRepo, hostInput, refreshControlState, selectedProtocol]);

  const refreshTelemetryOnly = useCallback(async () => {
    await diagRepo.refreshTelemetryOnly();
    if (diagRepo.snapshot.sessionInfo.state === AuthSessionState.AUTHENTICATED) {
      await refreshControlState();
    }
  }, [diagRepo, refreshControlState]);

  const login = useCallback(async () => {
    const clean = NetworkUtils.sanitizeHost(hostInput);
    if (!NetworkUtils.isValidHostOrIp(clean)) {
      setHostError('Укажите корректный IPv4-адрес или локальный домен');
      return;
    }
    setHostError(null);
    setIsLoggingIn(true);
    try {
      const outcome = await diagRepo.loginAndInspect(
        clean,
        selectedProtocol,
        usernameInput.trim() || 'admin',
        passwordInput,
        rememberCredentials
      );
      if (outcome.ok) {
        showToast('Вход выполнен успешно');
        setShowLoginDialog(false);
        await refreshControlState();
      } else {
        showToast(outcome.reason, true);
      }
    } finally {
      setIsLoggingIn(false);
    }
  }, [
    diagRepo,
    hostInput,
    passwordInput,
    refreshControlState,
    rememberCredentials,
    selectedProtocol,
    showToast,
    usernameInput,
  ]);

  const logout = useCallback(async () => {
    await diagRepo.logoutAndRefresh();
    setControlState(createInitialRouterControlState());
    showToast('Сессия завершена');
  }, [diagRepo, showToast]);

  const clearSavedCredentials = useCallback(() => {
    diagRepo.clearSavedCredentials();
    setPasswordInput('');
    setRememberCredentials(false);
    showToast('Сохранённый пароль удалён');
  }, [diagRepo, showToast]);

  const buildTextReport = useCallback(() => {
    const s = snapshot;
    return [
      '=== Huawei Router Inspector — Диагностический отчёт ===',
      `Цель: ${s.targetHost} (${s.activeProtocolUsed || s.protocolMode})`,
      `Состояние: ${s.summaryMessage}`,
      `Модель: ${s.deviceInfo.model.value || '—'}`,
      `Прошивка: ${s.deviceInfo.firmwareVersion.value || '—'}`,
      `WebUI: ${s.deviceInfo.webUiVersion.value || '—'}`,
      `IMEI: ${s.deviceInfo.imei.value || '—'}`,
      `Сеть: ${s.mobileNetwork.operatorName || '—'} • ${s.mobileNetwork.networkType || '—'} • WAN ${s.mobileNetwork.wanIpAddress || '—'}`,
      `Сигнал: RSRP=${s.radioSignal.rsrpRaw || '—'} SINR=${s.radioSignal.sinrRaw || '—'} Band=${s.radioSignal.lteBand || '—'}`,
      `Wi-Fi: SSID=${s.wifiInfo.ssid || '—'} • Клиентов=${s.wifiInfo.connectedClientsCount ?? '—'}`,
      '',
      'Шаги диагностики:',
      ...s.diagnosticSteps.map((st) => `${st.stepNumber}. [${st.status}] ${st.title}: ${st.detail}`),
    ].join('\n');
  }, [snapshot]);

  const runAction = useCallback(
    async (fn: () => Promise<RouterActionResult>, refreshAfter = true) => {
      if (diagRepo.snapshot.sessionInfo.state !== AuthSessionState.AUTHENTICATED) {
        showToast('Требуется вход администратора', true);
        setShowLoginDialog(true);
        return;
      }
      setControlState((s) => ({ ...s, isBusy: true }));
      try {
        const res = await fn();
        setControlState((s) => ({ ...s, isBusy: false, lastActionMessage: res.message }));
        showToast(res.message, !res.success);
        if (res.success && refreshAfter) {
          await diagRepo.refreshTelemetryOnly();
          await refreshControlState();
        }
      } catch (e) {
        setControlState((s) => ({ ...s, isBusy: false }));
        showToast(e instanceof Error ? e.message : 'Ошибка выполнения команды', true);
      }
    },
    [diagRepo, refreshControlState, showToast]
  );

  // --- Controls ---
  const setMobileDataEnabled = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setMobileDataEnabled(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setWifiEnabled = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setWifiEnabled(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setNetworkMode = useCallback(
    (modeCode: string) => runAction(() => ctrlRepo.setNetworkMode(activeBaseUrl(), modeCode, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setLteBandLock = useCallback(
    (networkMode: string, networkBand: string | null | undefined, bands: string[]) => {
      return import('../core/repository/LteBandMask').then(({ LteBandMask }) => {
        const maskHex = LteBandMask.calculate(bands);
        return runAction(() =>
          ctrlRepo.setLteBandLock(activeBaseUrl(), networkMode, networkBand, maskHex, reloginProvider)
        );
      });
    },
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setConnectMode = useCallback(
    (autoConnect: boolean, idleMinutes: number | null) =>
      runAction(() => ctrlRepo.setConnectMode(activeBaseUrl(), autoConnect, idleMinutes, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const fetchApnProfiles = useCallback(async () => {
    setControlState((s) => ({ ...s, isBusy: true }));
    const res = await ctrlRepo.fetchApnProfiles(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({
      ...s,
      isBusy: false,
      apnProfiles: res.entries,
      lastActionMessage: res.message,
    }));
    if (res.message) showToast(res.message);
  }, [activeBaseUrl, ctrlRepo, reloginProvider, showToast]);

  const setActiveApnProfile = useCallback(
    (profileId: string) =>
      runAction(async () => {
        const res = await ctrlRepo.setActiveApnProfile(activeBaseUrl(), profileId, reloginProvider);
        if (res.success) {
          const apnRes = await ctrlRepo.fetchApnProfiles(activeBaseUrl(), reloginProvider);
          setControlState((s) => ({ ...s, apnProfiles: apnRes.entries }));
        }
        return res;
      }),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const searchPlmnList = useCallback(async () => {
    setControlState((s) => ({ ...s, isSearchingPlmn: true }));
    const res = await ctrlRepo.searchPlmnList(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({
      ...s,
      isSearchingPlmn: false,
      plmnOperators: res.operators,
      lastActionMessage: res.message,
    }));
    if (res.message) showToast(res.message);
  }, [activeBaseUrl, ctrlRepo, reloginProvider, showToast]);

  const registerPlmnOperator = useCallback(
    (manual: boolean, numeric?: string | null, rat?: string | null) =>
      runAction(() => ctrlRepo.registerPlmnOperator(activeBaseUrl(), manual, numeric, rat, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const updatePrimaryWifiSettings = useCallback(
    (params: {
      ssid: string;
      password: string | null;
      hiddenBroadcast: boolean;
      authMode: string | null;
      encryption: string | null;
    }) => runAction(() => ctrlRepo.updatePrimaryWifiSettings(activeBaseUrl(), params, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setWifiChannelAndMode = useCallback(
    (channel: string, wifiMode: string) =>
      runAction(() => ctrlRepo.setWifiChannelAndMode(activeBaseUrl(), channel, wifiMode, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setWpsEnabled = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setWpsEnabled(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const triggerWpsPbc = useCallback(
    () => runAction(() => ctrlRepo.triggerWpsPbc(activeBaseUrl(), reloginProvider), false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setGuestWifiEnabled = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setGuestWifiEnabled(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setGuestWifiDuration = useCallback(
    (hours: number) => runAction(() => ctrlRepo.setGuestWifiDuration(activeBaseUrl(), hours, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const fetchWpsApPin = useCallback(async () => {
    const pin = await ctrlRepo.fetchWpsApPin(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({ ...s, wpsApPin: pin }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const setWpsApPin = useCallback(
    (pin: string) => runAction(() => ctrlRepo.setWpsApPin(activeBaseUrl(), pin, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const fetchHandoverSetting = useCallback(async () => {
    const ho = await ctrlRepo.fetchHandoverSetting(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({ ...s, handoverSetting: ho }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const setHandoverSetting = useCallback(
    (enabled: boolean, priority?: string | null) =>
      runAction(async () => {
        const res = await ctrlRepo.setHandoverSetting(activeBaseUrl(), enabled, priority, reloginProvider);
        if (res.success) {
          const ho = await ctrlRepo.fetchHandoverSetting(activeBaseUrl(), reloginProvider);
          setControlState((s) => ({ ...s, handoverSetting: ho }));
        }
        return res;
      }, false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const fetchMacFilterFull = useCallback(async () => {
    setControlState((s) => ({ ...s, isBusy: true }));
    const res = await ctrlRepo.fetchMacFilterFull(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({
      ...s,
      isBusy: false,
      macFilterModeCode: res.modeCode,
      macFilterModeLabel: res.modeLabel,
      macFilterList: res.macs,
      lastActionMessage: res.message,
    }));
    if (res.message) showToast(res.message);
  }, [activeBaseUrl, ctrlRepo, reloginProvider, showToast]);

  const updateMacFilter = useCallback(
    (modeCode: string, macs: string[]) =>
      runAction(async () => {
        const res = await ctrlRepo.updateMacFilter(activeBaseUrl(), modeCode, macs, reloginProvider);
        if (res.success) {
          const fresh = await ctrlRepo.fetchMacFilterFull(activeBaseUrl(), reloginProvider);
          setControlState((s) => ({
            ...s,
            macFilterModeCode: fresh.modeCode,
            macFilterModeLabel: fresh.modeLabel,
            macFilterList: fresh.macs,
          }));
        }
        return res;
      }, false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const fetchRepeaterStatusAndProfiles = useCallback(async () => {
    setControlState((s) => ({ ...s, isBusy: true }));
    const res = await ctrlRepo.fetchRepeaterStatusAndProfiles(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({
      ...s,
      isBusy: false,
      repeaterStatus: res.status,
      repeaterProfiles: res.profiles,
      lastActionMessage: res.message,
    }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const scanRepeaterNetworks = useCallback(async () => {
    setControlState((s) => ({ ...s, isScanningRepeater: true }));
    const res = await ctrlRepo.scanRepeaterNetworks(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({
      ...s,
      isScanningRepeater: false,
      repeaterScanList: res.networks,
      lastActionMessage: res.message,
    }));
    if (res.message) showToast(res.message);
  }, [activeBaseUrl, ctrlRepo, reloginProvider, showToast]);

  const connectRepeaterNetwork = useCallback(
    (params: { ssid: string; mac?: string | null; securityMode?: string | null; password?: string | null }) =>
      runAction(async () => {
        const res = await ctrlRepo.connectRepeaterNetwork(activeBaseUrl(), params, reloginProvider);
        if (res.success) {
          const fresh = await ctrlRepo.fetchRepeaterStatusAndProfiles(activeBaseUrl(), reloginProvider);
          setControlState((s) => ({
            ...s,
            repeaterStatus: fresh.status,
            repeaterProfiles: fresh.profiles,
          }));
        }
        return res;
      }),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const clearTrafficStats = useCallback(
    () => runAction(() => ctrlRepo.clearTrafficStats(activeBaseUrl(), reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const updateTrafficSettings = useCallback(
    (startDay: number, dataLimit: string, thresholdPercent: number, turnOffOnLimit: boolean) =>
      runAction(() =>
        ctrlRepo.updateTrafficSettings(
          activeBaseUrl(),
          startDay,
          dataLimit,
          thresholdPercent,
          turnOffOnLimit,
          reloginProvider
        )
      ),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const rebootRouter = useCallback(
    () => runAction(() => ctrlRepo.rebootRouter(activeBaseUrl(), reloginProvider), false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const shutdownRouter = useCallback(
    () => runAction(() => ctrlRepo.shutdownRouter(activeBaseUrl(), reloginProvider), false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const factoryResetRouter = useCallback(
    () => runAction(() => ctrlRepo.factoryResetRouter(activeBaseUrl(), reloginProvider), false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setAutoRebootSchedule = useCallback(
    (enabled: boolean, intervalDays: number, time: string) =>
      runAction(() => ctrlRepo.setAutoRebootSchedule(activeBaseUrl(), enabled, intervalDays, time, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setLedEnabled = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setLedEnabled(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setNatType = useCallback(
    (natType: string) => runAction(() => ctrlRepo.setNatType(activeBaseUrl(), natType, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setSipAlg = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setSipAlg(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setHttpsRemote = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setHttpsRemote(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const checkForUpdates = useCallback(async () => {
    setControlState((s) => ({ ...s, isBusy: true }));
    const { result, statusSummary } = await ctrlRepo.checkForUpdates(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({
      ...s,
      isBusy: false,
      onlineUpdateStatus: statusSummary || result.message,
      lastActionMessage: result.message,
    }));
    showToast(result.message, !result.success);
  }, [activeBaseUrl, ctrlRepo, reloginProvider, showToast]);

  const changeAdminPassword = useCallback(
    (currentPass: string, newPass: string) =>
      runAction(() => ctrlRepo.changeAdminPassword(activeBaseUrl(), currentPass, newPass, reloginProvider), false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const fetchPinStatus = useCallback(async () => {
    const info = await ctrlRepo.fetchPinStatus(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({ ...s, pinStatus: info }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const operatePin = useCallback(
    (type: number, pin?: string | null, newPin?: string | null, puk?: string | null) =>
      runAction(async () => {
        const res = await ctrlRepo.operatePin(activeBaseUrl(), type, pin, newPin, puk, reloginProvider);
        const info = await ctrlRepo.fetchPinStatus(activeBaseUrl(), reloginProvider);
        setControlState((s) => ({ ...s, pinStatus: info }));
        return res;
      }, false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const fetchSmsInbox = useCallback(async () => {
    setControlState((s) => ({ ...s, isBusy: true }));
    const res = await ctrlRepo.fetchSmsList(activeBaseUrl(), 1, reloginProvider);
    setControlState((s) => ({
      ...s,
      isBusy: false,
      smsInbox: res.items,
      smsStatusMessage: res.message,
    }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const fetchSmsSent = useCallback(async () => {
    setControlState((s) => ({ ...s, isBusy: true }));
    const res = await ctrlRepo.fetchSmsList(activeBaseUrl(), 2, reloginProvider);
    setControlState((s) => ({
      ...s,
      isBusy: false,
      smsSent: res.items,
      smsStatusMessage: res.message,
    }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const markSmsRead = useCallback(
    (index: string) =>
      runAction(async () => {
        const res = await ctrlRepo.markSmsRead(activeBaseUrl(), index, reloginProvider);
        if (res.success) {
          const inbox = await ctrlRepo.fetchSmsList(activeBaseUrl(), 1, reloginProvider);
          setControlState((s) => ({ ...s, smsInbox: inbox.items }));
        }
        return res;
      }, false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const sendSms = useCallback(
    (phone: string, content: string) =>
      runAction(async () => {
        const res = await ctrlRepo.sendSms(activeBaseUrl(), phone, content, reloginProvider);
        if (res.success) {
          const sent = await ctrlRepo.fetchSmsList(activeBaseUrl(), 2, reloginProvider);
          setControlState((s) => ({ ...s, smsSent: sent.items }));
        }
        return res;
      }, false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const deleteSms = useCallback(
    (index: string) =>
      runAction(async () => {
        const res = await ctrlRepo.deleteSms(activeBaseUrl(), index, reloginProvider);
        if (res.success) {
          const [inbox, sent] = await Promise.all([
            ctrlRepo.fetchSmsList(activeBaseUrl(), 1, reloginProvider),
            ctrlRepo.fetchSmsList(activeBaseUrl(), 2, reloginProvider),
          ]);
          setControlState((s) => ({ ...s, smsInbox: inbox.items, smsSent: sent.items }));
        }
        return res;
      }, false),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const runPing = useCallback(
    async (host: string) => {
      setControlState((s) => ({ ...s, isRunningTool: true }));
      const res = await ctrlRepo.runPing(activeBaseUrl(), host, reloginProvider);
      setPingResult(res);
      setControlState((s) => ({ ...s, isRunningTool: false, toolResult: res }));
    },
    [activeBaseUrl, ctrlRepo, reloginProvider]
  );

  const runTraceroute = useCallback(
    async (host: string) => {
      setControlState((s) => ({ ...s, isRunningTool: true }));
      const res = await ctrlRepo.runTraceroute(activeBaseUrl(), host, reloginProvider);
      setTracerouteResult(res);
      setControlState((s) => ({ ...s, isRunningTool: false, toolResult: res }));
    },
    [activeBaseUrl, ctrlRepo, reloginProvider]
  );

  const runOneKeyDiag = useCallback(async () => {
    setControlState((s) => ({ ...s, isRunningTool: true }));
    const res = await ctrlRepo.runOneKeyDiag(activeBaseUrl(), reloginProvider);
    setOneKeyDiagResult(res);
    setControlState((s) => ({ ...s, isRunningTool: false, toolResult: res }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const setDhcpEnabled = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setDhcpEnabled(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setFirewallEnabled = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setFirewallEnabled(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setDmzSettings = useCallback(
    (enabled: boolean, ipAddress: string) =>
      runAction(() => ctrlRepo.setDmzSettings(activeBaseUrl(), enabled, ipAddress, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const setUpnpEnabled = useCallback(
    (enabled: boolean) => runAction(() => ctrlRepo.setUpnpEnabled(activeBaseUrl(), enabled, reloginProvider)),
    [activeBaseUrl, ctrlRepo, reloginProvider, runAction]
  );

  const fetchAdvancedNetwork = useCallback(async () => {
    setControlState((s) => ({ ...s, isBusy: true }));
    const entries = await ctrlRepo.fetchAdvancedNetwork(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({ ...s, isBusy: false, advancedNetworkEntries: entries }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const fetchApnRetry = useCallback(async () => {
    const info = await ctrlRepo.fetchApnRetry(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({ ...s, apnRetryInfo: info }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const fetchEngineeringExtras = useCallback(async () => {
    const url = activeBaseUrl();
    const [cellInfo, cspsState, wanPath, simLockStatus] = await Promise.all([
      ctrlRepo.fetchCellInfo(url, reloginProvider),
      ctrlRepo.fetchCspsState(url, reloginProvider),
      ctrlRepo.fetchWanPath(url, reloginProvider),
      ctrlRepo.fetchSimLockStatus(url, reloginProvider),
    ]);
    setControlState((s) => ({ ...s, cellInfo, cspsState, wanPath, simLockStatus }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const fetchDeviceSecurityDetails = useCallback(async () => {
    const url = activeBaseUrl();
    const [factoryMac, deviceCapacity, adminLoginHistory, developerModeInfo, onlineUpdateStatus] = await Promise.all([
      ctrlRepo.fetchFactoryMac(url, reloginProvider),
      ctrlRepo.fetchDeviceCapacity(url, reloginProvider),
      ctrlRepo.fetchAdminLoginHistory(url, reloginProvider),
      ctrlRepo.fetchDeveloperMode(url, reloginProvider),
      ctrlRepo.fetchOnlineUpdateStatus(url, reloginProvider),
    ]);
    setControlState((s) => ({
      ...s,
      factoryMac,
      deviceCapacity,
      adminLoginHistory,
      developerModeInfo,
      onlineUpdateStatus,
    }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  const fetchSystemLog = useCallback(async () => {
    setControlState((s) => ({ ...s, isBusy: true }));
    const log = await ctrlRepo.fetchSystemLog(activeBaseUrl(), reloginProvider);
    setControlState((s) => ({ ...s, isBusy: false, systemLogContent: log }));
  }, [activeBaseUrl, ctrlRepo, reloginProvider]);

  // --- Research Scanner (Task 2) ---
  const startResearch = useCallback(() => diagRepo.startResearch(), [diagRepo]);
  const resumeResearch = useCallback(() => diagRepo.resumeResearch(), [diagRepo]);
  const stopResearch = useCallback(() => diagRepo.stopResearch(), [diagRepo]);
  const saveResearchReport = useCallback(() => {
    const files = diagRepo.saveResearchReport();
    if (files.length > 0) showToast(`Отчёт сохранён: ${files.join(', ')}`);
  }, [diagRepo, showToast]);
  const exportResearchPackage = useCallback(async () => {
    const res = await diagRepo.exportResearchPackage();
    if (res) {
      await shareOrDownloadFile(res.fileName, res.blob, 'WebUI Research Package');
      showToast(`Архив ${res.fileName} готов`);
    } else {
      showToast('Сначала выполните сканирование WebUI', true);
    }
  }, [diagRepo, showToast]);

  // --- Monitors ---
  const signalEvents = useMemo(() => SignalHistoryTools.events(signalSamples), [signalSamples]);
  const clearSignalHistory = useCallback(() => {
    signalRecorderRef.current!.clear();
    setSignalSamples([]);
    showToast('История сигнала очищена');
  }, [showToast]);

  const clearTrafficHistory = useCallback(() => {
    trafficRecorderRef.current!.clear();
    setTrafficSamples([]);
    showToast('История трафика очищена');
  }, [showToast]);

  const clearClientMonitor = useCallback(() => {
    clientMonitorRef.current!.clear();
    clientEventStoreRef.current!.clear();
    setClientUpdate(null);
    setClientEvents([]);
    showToast('Список и события клиентов очищены');
  }, [showToast]);

  // --- Firmware Manager ---
  const firmwareDeviceContext: FirmwareDeviceContext = useMemo(
    () => ({
      model: snapshot.deviceInfo.model.value,
      firmwareVersion: snapshot.deviceInfo.firmwareVersion.value,
      webUiVersion: snapshot.deviceInfo.webUiVersion.value,
    }),
    [snapshot]
  );

  const analyzeFirmwareFile = useCallback(
    async (file: File) => {
      setFirmwareBusy(true);
      try {
        const buf = new Uint8Array(await file.arrayBuffer());
        const result = await FirmwareAnalyzer.analyze(file.name, buf, firmwareDeviceContext);
        setFirmwareAnalysis(result);
        setFirmwareComparison(null);
        setFirmwareHistory(FirmwareHistoryStore.record(result));
        showToast(`Файл прошивки ${file.name} проанализирован`);
      } catch (e) {
        showToast(e instanceof Error ? e.message : 'Ошибка разбора файла прошивки', true);
      } finally {
        setFirmwareBusy(false);
      }
    },
    [firmwareDeviceContext, showToast]
  );

  const compareFirmwareFile = useCallback(
    async (file: File) => {
      if (!firmwareAnalysis) return;
      setFirmwareBusy(true);
      try {
        const buf = new Uint8Array(await file.arrayBuffer());
        const other = await FirmwareAnalyzer.analyze(file.name, buf, firmwareDeviceContext);
        setFirmwareCompareAnalysis(other);
        setFirmwareComparison(FirmwareComparison.compare(firmwareAnalysis, other));
      } finally {
        setFirmwareBusy(false);
      }
    },
    [firmwareAnalysis, firmwareDeviceContext]
  );

  const clearFirmwareHistory = useCallback(() => {
    FirmwareHistoryStore.clear();
    setFirmwareHistory([]);
    showToast('История проверок прошивок очищена');
  }, [showToast]);

  // --- Backup Manager ---
  const importAndAnalyzeBackup = useCallback(
    async (file: File) => {
      setBackupBusy(true);
      try {
        const bytes = new Uint8Array(await file.arrayBuffer());
        const entry = await BackupLibraryStore.importBytes(file.name, bytes);
        setBackupEntries(BackupLibraryStore.entries());
        const analysis = await NvramBackupAnalyzer.analyzeBytes(entry?.fileName || file.name, bytes);
        setNvramAnalysis(analysis);
        setBackupComparison(null);
        showToast(`Копия ${file.name} добавлена и проанализирована`);
      } catch (e) {
        showToast(e instanceof Error ? e.message : 'Ошибка анализа резервной копии', true);
      } finally {
        setBackupBusy(false);
      }
    },
    [showToast]
  );

  const selectBackupEntry = useCallback(
    async (entry: BackupEntry) => {
      const bytes = BackupLibraryStore.bytesOf(entry.id);
      if (!bytes) {
        showToast('Бинарные байты файла не сохранились между сессиями браузера (превышен лимит хранилища). Импортируйте файл заново.', true);
        return;
      }
      setBackupBusy(true);
      try {
        const analysis = await NvramBackupAnalyzer.analyzeBytes(entry.fileName, bytes);
        setNvramAnalysis(analysis);
        setBackupComparison(null);
      } finally {
        setBackupBusy(false);
      }
    },
    [showToast]
  );

  const compareBackupFile = useCallback(
    async (file: File) => {
      if (!nvramAnalysis) return;
      setBackupBusy(true);
      try {
        const rightBytes = new Uint8Array(await file.arrayBuffer());
        const rightAnalysis = await NvramBackupAnalyzer.analyzeBytes(file.name, rightBytes);
        setBackupCompareAnalysis(rightAnalysis);
        const matchEntry = backupEntries.find((e) => e.sha256 === nvramAnalysis.sha256);
        const leftBytes = matchEntry ? BackupLibraryStore.bytesOf(matchEntry.id) : null;
        const byteDiff = leftBytes ? BackupByteDiff.compare(leftBytes, rightBytes) : null;
        setBackupComparison(BackupComparison.compare(nvramAnalysis, rightAnalysis, byteDiff));
      } finally {
        setBackupBusy(false);
      }
    },
    [backupEntries, nvramAnalysis]
  );

  const deleteBackupEntry = useCallback(
    (id: string) => {
      BackupLibraryStore.delete(id);
      setBackupEntries(BackupLibraryStore.entries());
      showToast('Запись удалена из библиотеки');
    },
    [showToast]
  );

  const value: AppStateContextValue = {
    snapshot,
    controlState,
    researchState,
    palette,
    themeStyle,
    refreshInterval,
    monitorInterval,
    hostInput,
    hostError,
    selectedProtocol,
    usernameInput,
    passwordInput,
    rememberCredentials,
    lockoutRemainingSeconds,
    isLoggingIn,
    showLoginDialog,
    setShowLoginDialog,
    toasts,
    dismissToast,
    showToast,
    copyText,
    setHostInput,
    applyHostPreset,
    setProtocolMode,
    setUsernameInput,
    setPasswordInput,
    setRememberCredentials,
    setThemeStyle: setThemeStyleState,
    setRefreshInterval: setRefreshIntervalState,
    setMonitorInterval: setMonitorIntervalState,
    runDiagnostics,
    refreshTelemetryOnly,
    refreshControlState,
    login,
    logout,
    clearSavedCredentials,
    buildTextReport,
    setMobileDataEnabled,
    setWifiEnabled,
    setNetworkMode,
    setLteBandLock,
    setConnectMode,
    fetchApnProfiles,
    setActiveApnProfile,
    searchPlmnList,
    registerPlmnOperator,
    updatePrimaryWifiSettings,
    setWifiChannelAndMode,
    setWpsEnabled,
    triggerWpsPbc,
    setGuestWifiEnabled,
    setGuestWifiDuration,
    fetchWpsApPin,
    setWpsApPin,
    fetchHandoverSetting,
    setHandoverSetting,
    fetchMacFilterFull,
    updateMacFilter,
    fetchRepeaterStatusAndProfiles,
    scanRepeaterNetworks,
    connectRepeaterNetwork,
    clearTrafficStats,
    updateTrafficSettings,
    rebootRouter,
    shutdownRouter,
    factoryResetRouter,
    setAutoRebootSchedule,
    setLedEnabled,
    setNatType,
    setSipAlg,
    setHttpsRemote,
    checkForUpdates,
    changeAdminPassword,
    fetchPinStatus,
    operatePin,
    fetchSmsInbox,
    fetchSmsSent,
    markSmsRead,
    sendSms,
    deleteSms,
    pingResult,
    tracerouteResult,
    oneKeyDiagResult,
    runPing,
    runTraceroute,
    runOneKeyDiag,
    setDhcpEnabled,
    setFirewallEnabled,
    setDmzSettings,
    setUpnpEnabled,
    fetchAdvancedNetwork,
    fetchApnRetry,
    fetchEngineeringExtras,
    fetchDeviceSecurityDetails,
    fetchSystemLog,
    startResearch,
    resumeResearch,
    stopResearch,
    saveResearchReport,
    exportResearchPackage,
    signalSamples,
    signalEvents,
    trafficSamples,
    clientUpdate,
    clientEvents,
    clearSignalHistory,
    clearTrafficHistory,
    clearClientMonitor,
    firmwareAnalysis,
    firmwareCompareAnalysis,
    firmwareComparison,
    firmwareHistory,
    firmwareBusy,
    analyzeFirmwareFile,
    compareFirmwareFile,
    clearFirmwareHistory,
    backupEntries,
    nvramAnalysis,
    backupCompareAnalysis,
    backupComparison,
    backupBusy,
    importAndAnalyzeBackup,
    selectBackupEntry,
    compareBackupFile,
    deleteBackupEntry,
  };

  return <AppStateContext.Provider value={value}>{children}</AppStateContext.Provider>;
};

export function useAppState(): AppStateContextValue {
  const ctx = useContext(AppStateContext);
  if (!ctx) throw new Error('useAppState must be used inside AppStateProvider');
  return ctx;
}
