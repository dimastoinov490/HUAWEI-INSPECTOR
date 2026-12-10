export enum ConnectionState {
  IDLE = 'IDLE',
  PROBING = 'PROBING',
  CONNECTED = 'CONNECTED',
  PARTIAL = 'PARTIAL',
  UNREACHABLE = 'UNREACHABLE',
}

export enum ProtocolScheme {
  AUTO = 'AUTO',
  HTTP_ONLY = 'HTTP_ONLY',
  HTTPS_ONLY = 'HTTPS_ONLY',
}

export const ProtocolSchemeLabels: Record<ProtocolScheme, string> = {
  [ProtocolScheme.AUTO]: 'Авто (HTTP -> HTTPS)',
  [ProtocolScheme.HTTP_ONLY]: 'Только HTTP',
  [ProtocolScheme.HTTPS_ONLY]: 'Только HTTPS',
};

export enum ThemeStyleOption {
  DEEP_TECH_NAVY = 'DEEP_TECH_NAVY',
  AMOLED_DARK = 'AMOLED_DARK',
}

export const ThemeStyleLabels: Record<ThemeStyleOption, string> = {
  [ThemeStyleOption.DEEP_TECH_NAVY]: 'Deep Tech Navy',
  [ThemeStyleOption.AMOLED_DARK]: 'AMOLED Dark',
};

export enum RefreshIntervalOption {
  OFF = 'OFF',
  SEC_5 = 'SEC_5',
  SEC_10 = 'SEC_10',
  SEC_30 = 'SEC_30',
}

export const RefreshIntervalConfig: Record<
  RefreshIntervalOption,
  { seconds: number; labelRu: string }
> = {
  [RefreshIntervalOption.OFF]: { seconds: 0, labelRu: 'Выкл' },
  [RefreshIntervalOption.SEC_5]: { seconds: 5, labelRu: '5 сек' },
  [RefreshIntervalOption.SEC_10]: { seconds: 10, labelRu: '10 сек' },
  [RefreshIntervalOption.SEC_30]: { seconds: 30, labelRu: '30 сек' },
};

export enum ConfidenceStatus {
  CONFIRMED = 'CONFIRMED',
  HEURISTIC = 'HEURISTIC',
  UNAVAILABLE = 'UNAVAILABLE',
}

export const ConfidenceStatusLabels: Record<ConfidenceStatus, string> = {
  [ConfidenceStatus.CONFIRMED]: 'Подтверждено',
  [ConfidenceStatus.HEURISTIC]: 'Предположение',
  [ConfidenceStatus.UNAVAILABLE]: 'Нет данных',
};

export enum ProvenanceTag {
  CONFIRMED_ON_ROUTER = 'CONFIRMED_ON_ROUTER',
  CONFIRMED_IN_DEX = 'CONFIRMED_IN_DEX',
  HYPOTHESIS = 'HYPOTHESIS',
  NOT_ESTABLISHED = 'NOT_ESTABLISHED',
}

export const ProvenanceLabels: Record<ProvenanceTag, string> = {
  [ProvenanceTag.CONFIRMED_ON_ROUTER]: 'CONFIRMED ON ROUTER',
  [ProvenanceTag.CONFIRMED_IN_DEX]: 'CONFIRMED IN DEX',
  [ProvenanceTag.HYPOTHESIS]: 'HYPOTHESIS',
  [ProvenanceTag.NOT_ESTABLISHED]: 'NOT ESTABLISHED',
};

export enum ApiAvailabilityStatus {
  AVAILABLE = 'AVAILABLE',
  AUTH_REQUIRED = 'AUTH_REQUIRED',
  NOT_FOUND = 'NOT_FOUND',
  FORBIDDEN = 'FORBIDDEN',
  REDIRECT_307 = 'REDIRECT_307',
  ERROR = 'ERROR',
  NOT_CHECKED = 'NOT_CHECKED',
}

export const ApiAvailabilityLabels: Record<ApiAvailabilityStatus, string> = {
  [ApiAvailabilityStatus.AVAILABLE]: 'Доступно',
  [ApiAvailabilityStatus.AUTH_REQUIRED]: 'Требуется вход',
  [ApiAvailabilityStatus.NOT_FOUND]: 'Не поддерживается (404)',
  [ApiAvailabilityStatus.FORBIDDEN]: 'Запрещено (403)',
  [ApiAvailabilityStatus.REDIRECT_307]: 'Редирект 307',
  [ApiAvailabilityStatus.ERROR]: 'Ошибка',
  [ApiAvailabilityStatus.NOT_CHECKED]: 'Не проверялось',
};

export enum AuthFamily {
  MBB = 'MBB',
  HOME = 'HOME',
  UNKNOWN = 'UNKNOWN',
}

export const AuthFamilyLabels: Record<AuthFamily, string> = {
  [AuthFamily.MBB]: 'MBB (XML HiLink)',
  [AuthFamily.HOME]: 'HOME (JSON Gateway)',
  [AuthFamily.UNKNOWN]: 'Не определено',
};

export enum AuthProtocolKind {
  HILINK_SCRAM_SHA256 = 'HILINK_SCRAM_SHA256',
  HILINK_SHA256_B64 = 'HILINK_SHA256_B64',
  HILINK_LEGACY_B64 = 'HILINK_LEGACY_B64',
  HOME_SCRAM_JSON = 'HOME_SCRAM_JSON',
  HOME_LEGACY_JSON = 'HOME_LEGACY_JSON',
  NO_AUTH_REQUIRED = 'NO_AUTH_REQUIRED',
  UNSUPPORTED = 'UNSUPPORTED',
  UNKNOWN = 'UNKNOWN',
}

export const AuthProtocolLabels: Record<AuthProtocolKind, string> = {
  [AuthProtocolKind.HILINK_SCRAM_SHA256]: 'MBB SCRAM-SHA256 (WebUI)',
  [AuthProtocolKind.HILINK_SHA256_B64]: 'MBB Legacy (password_type=4)',
  [AuthProtocolKind.HILINK_LEGACY_B64]: 'MBB Legacy Base64 (type=3)',
  [AuthProtocolKind.HOME_SCRAM_JSON]: 'HOME SCRAM-SHA256 JSON',
  [AuthProtocolKind.HOME_LEGACY_JSON]: 'HOME Legacy JSON',
  [AuthProtocolKind.NO_AUTH_REQUIRED]: 'Без авторизации',
  [AuthProtocolKind.UNSUPPORTED]: 'Не поддерживается',
  [AuthProtocolKind.UNKNOWN]: 'Не определено',
};

export enum AuthSessionState {
  GUEST_READ_ONLY = 'GUEST_READ_ONLY',
  AUTHENTICATING = 'AUTHENTICATING',
  AUTHENTICATED = 'AUTHENTICATED',
  SESSION_EXPIRED = 'SESSION_EXPIRED',
  ERROR = 'ERROR',
}

export const AuthSessionStateLabels: Record<AuthSessionState, string> = {
  [AuthSessionState.GUEST_READ_ONLY]: 'Гостевой режим (Read-Only)',
  [AuthSessionState.AUTHENTICATING]: 'Выполняется вход…',
  [AuthSessionState.AUTHENTICATED]: 'Авторизован',
  [AuthSessionState.SESSION_EXPIRED]: 'Сессия истекла',
  [AuthSessionState.ERROR]: 'Ошибка авторизации',
};

export enum DiagnosticFailureCategory {
  NONE = 'NONE',
  WIFI_DISCONNECTED = 'WIFI_DISCONNECTED',
  NETWORK_ERROR = 'NETWORK_ERROR',
  CSRF_ERROR = 'CSRF_ERROR',
  SESSION_ID_ERROR = 'SESSION_ID_ERROR',
  HTTP_307_REDIRECT = 'HTTP_307_REDIRECT',
  STATE_LOGIN_ERROR = 'STATE_LOGIN_ERROR',
  UNSUPPORTED_PROTOCOL = 'UNSUPPORTED_PROTOCOL',
  AUTH_REQUIRED = 'AUTH_REQUIRED',
  WRONG_PASSWORD = 'WRONG_PASSWORD',
  LOCKED_OUT = 'LOCKED_OUT',
  CHALLENGE_RESPONSE_ERROR = 'CHALLENGE_RESPONSE_ERROR',
  XML_PARSE_ERROR = 'XML_PARSE_ERROR',
  API_UNSUPPORTED_OR_404 = 'API_UNSUPPORTED_OR_404',
}

export const FailureCategoryLabels: Record<DiagnosticFailureCategory, string> = {
  [DiagnosticFailureCategory.NONE]: 'Норма',
  [DiagnosticFailureCategory.WIFI_DISCONNECTED]: 'Wi-Fi не подключён',
  [DiagnosticFailureCategory.NETWORK_ERROR]: 'Сетевая ошибка',
  [DiagnosticFailureCategory.CSRF_ERROR]: 'Ошибка CSRF (125001/125003)',
  [DiagnosticFailureCategory.SESSION_ID_ERROR]: 'Ошибка SessionID (125002)',
  [DiagnosticFailureCategory.HTTP_307_REDIRECT]: 'HTTP 307 редирект',
  [DiagnosticFailureCategory.STATE_LOGIN_ERROR]: 'Ошибка state-login',
  [DiagnosticFailureCategory.UNSUPPORTED_PROTOCOL]: 'Неподдерживаемый протокол',
  [DiagnosticFailureCategory.AUTH_REQUIRED]: 'Требуется авторизация',
  [DiagnosticFailureCategory.WRONG_PASSWORD]: 'Неверный логин или пароль',
  [DiagnosticFailureCategory.LOCKED_OUT]: 'Временная блокировка (108007)',
  [DiagnosticFailureCategory.CHALLENGE_RESPONSE_ERROR]: 'Ошибка SCRAM / подписи сервера',
  [DiagnosticFailureCategory.XML_PARSE_ERROR]: 'Ошибка разбора XML',
  [DiagnosticFailureCategory.API_UNSUPPORTED_OR_404]: 'Эндпоинт не поддерживается',
};

export enum DiagnosticStepStatus {
  PASS = 'PASS',
  WARN = 'WARN',
  FAIL = 'FAIL',
  SKIPPED = 'SKIPPED',
}

export const DiagnosticStepStatusLabels: Record<DiagnosticStepStatus, string> = {
  [DiagnosticStepStatus.PASS]: 'Успешно',
  [DiagnosticStepStatus.WARN]: 'Предупреждение',
  [DiagnosticStepStatus.FAIL]: 'Ошибка',
  [DiagnosticStepStatus.SKIPPED]: 'Пропущено',
};

export interface VerifiedField {
  label: string;
  value: string | null;
  source: string;
  confidence: ConfidenceStatus;
  provenance?: ProvenanceTag;
}

export function createUnavailableField(
  label: string,
  source = 'Не получено'
): VerifiedField {
  return {
    label,
    value: null,
    source,
    confidence: ConfidenceStatus.UNAVAILABLE,
    provenance: ProvenanceTag.NOT_ESTABLISHED,
  };
}

export interface DeviceIdentityInfo {
  model: VerifiedField;
  hardwareVersion: VerifiedField;
  firmwareVersion: VerifiedField;
  webUiVersion: VerifiedField;
  manufacturer: VerifiedField;
  imei: VerifiedField;
  imsi: VerifiedField;
  iccid: VerifiedField;
  temperature: VerifiedField;
  serialNumber: VerifiedField;
  deviceIdentifiers: VerifiedField;
  platformInfo: VerifiedField;
  featureSummary: VerifiedField;
  extraAttributes: Record<string, string>;
  overallDetectionStatus: string;
}

export function createEmptyDeviceIdentityInfo(): DeviceIdentityInfo {
  return {
    model: createUnavailableField('Модель роутера'),
    hardwareVersion: createUnavailableField('Аппаратная ревизия'),
    firmwareVersion: createUnavailableField('Версия прошивки'),
    webUiVersion: createUnavailableField('Версия WebUI'),
    manufacturer: createUnavailableField('Производитель'),
    imei: createUnavailableField('IMEI'),
    imsi: createUnavailableField('IMSI'),
    iccid: createUnavailableField('ICCID'),
    temperature: createUnavailableField('Температура'),
    serialNumber: createUnavailableField('Серийный номер'),
    deviceIdentifiers: createUnavailableField('Идентификаторы устройства'),
    platformInfo: createUnavailableField('Аппаратная платформа'),
    featureSummary: createUnavailableField('Поддерживаемые функции'),
    extraAttributes: {},
    overallDetectionStatus: 'Не определено',
  };
}

export interface MonitoringStatusInfo {
  available: boolean;
  connectionStatusCode?: string | null;
  connectionStatusText?: string | null;
  signalIcon?: number | null;
  signalStrength?: string | null;
  maxSignal?: number | null;
  currentNetworkType?: string | null;
  currentNetworkTypeEx?: string | null;
  currentServiceDomain?: string | null;
  currentSysmode?: string | null;
  simStatus?: string | null;
  simlockStatus?: string | null;
  roamingStatus?: string | null;
  flyMode?: boolean | null;
  currentWifiUser?: number | null;
  totalWifiUser?: number | null;
  uptimeSeconds?: number | null;
  batteryLevel?: number | null;
  batteryPercent?: number | null;
  batteryStatusCode?: string | null;
  batteryStatusText?: string | null;
  wanIpAddress?: string | null;
  wanIpv6Address?: string | null;
  defaultGateway?: string | null;
  dnsServers?: string | null;
  primaryDns?: string | null;
  secondaryDns?: string | null;
  msisdn?: string | null;
  wanAccessType?: string | null;
  wifiConnectionStatus?: string | null;
}

export interface MobileNetworkInfo {
  available: boolean;
  connectionStatus?: string | null;
  internetConnected?: boolean | null;
  operatorName?: string | null;
  mcc?: string | null;
  mnc?: string | null;
  networkType?: string | null;
  registrationState?: string | null;
  serviceDomain?: string | null;
  sysMode?: string | null;
  simStatus?: string | null;
  simLockStatus?: string | null;
  pinStatus?: string | null;
  roamingStatus?: string | null;
  flyMode?: boolean | null;
  networkMode?: string | null;
  wanIpAddress?: string | null;
  wanIpv6Address?: string | null;
  defaultGateway?: string | null;
  primaryDns?: string | null;
  secondaryDns?: string | null;
  dnsServers?: string | null;
  wanAccessType?: string | null;
  signalBars?: number | null;
  maxSignalBars?: number | null;
  signalStrengthRaw?: string | null;
  uptimeSeconds?: number | null;
  batteryPercent?: number | null;
  batteryLevel?: number | null;
  batteryStatusText?: string | null;
  sourceNotes: string[];
  wifiConnectionStatus?: string | null;
  mobileDataSwitch?: boolean | null;
  apnProfiles: string[];
  accessList: string[];
  unavailableReason?: string | null;
}

export interface RadioSignalInfo {
  available: boolean;
  rssiDbm?: number | null;
  rssiRaw?: string | null;
  rsrpDbm?: number | null;
  rsrpRaw?: string | null;
  rsrqDb?: number | null;
  rsrqRaw?: string | null;
  sinrDb?: number | null;
  sinrRaw?: string | null;
  signalLevelText?: string | null;
  lteBand?: string | null;
  channelNumber?: string | null;
  cellId?: string | null;
  pci?: string | null;
  tac?: string | null;
  lac?: string | null;
  earfcn?: string | null;
  frequencyInfo?: string | null;
  bandwidth?: string | null;
  mode?: string | null;
  unavailableReason?: string | null;
}

export interface SpeedSample {
  timestampMillis: number;
  downloadBytesPerSec: number;
  uploadBytesPerSec: number;
}

export interface DailyTrafficEntry {
  dateLabel: string;
  downloadBytes: number;
  uploadBytes: number;
}

export interface TrafficStatsInfo {
  available: boolean;
  currentDownloadRateBytesPerSec?: number | null;
  currentUploadRateBytesPerSec?: number | null;
  currentDownloadBytes?: number | null;
  currentUploadBytes?: number | null;
  totalDownloadBytes?: number | null;
  totalUploadBytes?: number | null;
  currentConnectSeconds?: number | null;
  totalConnectSeconds?: number | null;
  monthDownloadBytes?: number | null;
  monthUploadBytes?: number | null;
  dayUsedBytes?: number | null;
  monthStartDate?: string | null;
  dataLimitBytes?: number | null;
  monthThresholdBytes?: number | null;
  turnOffDataSwitch?: boolean | null;
  dailyHistory: DailyTrafficEntry[];
  mobileConnectionState?: string | null;
  unavailableReason?: string | null;
}

export interface ConnectedClientInfo {
  hostName?: string | null;
  ipAddress?: string | null;
  macAddress?: string | null;
  connectionType?: string | null;
  status?: string | null;
  associatedTimeSeconds?: number | null;
}

export interface WifiInfo {
  available: boolean;
  wifiEnabled?: boolean | null;
  ssid?: string | null;
  frequencyBand?: string | null;
  channel?: string | null;
  channelWidth?: string | null;
  securityMode?: string | null;
  connectedClientsCount?: number | null;
  totalWifiUserCapacity?: number | null;
  clients: ConnectedClientInfo[];
  clientsApiStatus: ApiAvailabilityStatus;
  guestWifiEnabled?: boolean | null;
  guestWifiSsid?: string | null;
  guestWifiDurationMinutes?: number | null;
  wpsEnabled?: boolean | null;
  macFilterMode?: string | null;
  macFilterList: string[];
  unavailableReason?: string | null;
}

export interface WebUiAuthProfile {
  family: AuthFamily;
  protocolKind: AuthProtocolKind;
  provenance: ProvenanceTag;
  tokenEndpoint?: string | null;
  loginStateEndpoint?: string | null;
  loginEndpoint?: string | null;
  logoutEndpoint?: string | null;
  detectedPasswordType?: number | null;
  externPasswordType?: number | null;
  firstLogin?: number | null;
  rsaPaddingType?: number | null;
  detectedUserName?: string | null;
  csrfTokenSource?: string | null;
  cookieBasedSession: boolean;
  usernameRequired: boolean;
  sesTokInfoStatusCode?: number | null;
  sesTokInfoRedirectLocation?: string | null;
  lowercaseSesTokInfoResult?: string | null;
  inspectedScripts: string[];
  notes: string[];
}

export function createDefaultAuthProfile(): WebUiAuthProfile {
  return {
    family: AuthFamily.UNKNOWN,
    protocolKind: AuthProtocolKind.UNKNOWN,
    provenance: ProvenanceTag.NOT_ESTABLISHED,
    cookieBasedSession: false,
    usernameRequired: false,
    inspectedScripts: [],
    notes: [],
  };
}

export interface SessionInfo {
  state: AuthSessionState;
  activeBaseUrl?: string | null;
  username: string;
  authProfile: WebUiAuthProfile;
  hasSessionCookie: boolean;
  hasCsrfToken: boolean;
  rsaKeyVerified: boolean;
  lastError?: string | null;
  errorCode?: string | null;
  errorDetail?: string | null;
  remainingAttempts?: number | null;
  waitTimeSeconds?: number | null;
  lockoutUntilMillis?: number | null;
  lastAuthenticatedAtMillis?: number | null;
  rememberCredentialsEnabled: boolean;
  authTraceLogs: string[];
}

export function createDefaultSessionInfo(): SessionInfo {
  return {
    state: AuthSessionState.GUEST_READ_ONLY,
    username: 'admin',
    authProfile: createDefaultAuthProfile(),
    hasSessionCookie: false,
    hasCsrfToken: false,
    rsaKeyVerified: false,
    rememberCredentialsEnabled: false,
    authTraceLogs: [],
  };
}

export interface DiagnosticStepResult {
  stepNumber: number;
  title: string;
  status: DiagnosticStepStatus;
  category: DiagnosticFailureCategory;
  httpCode?: number | null;
  redirectLocation?: string | null;
  detail: string;
  provenance: ProvenanceTag;
}

export enum CapabilityStatus {
  CONFIRMED_SUPPORTED = 'CONFIRMED_SUPPORTED',
  AUTH_REQUIRED = 'AUTH_REQUIRED',
  NOT_SUPPORTED = 'NOT_SUPPORTED',
  ERROR_DURING_CHECK = 'ERROR_DURING_CHECK',
  NOT_CHECKED = 'NOT_CHECKED',
}

export const CapabilityStatusLabels: Record<CapabilityStatus, string> = {
  [CapabilityStatus.CONFIRMED_SUPPORTED]: 'Поддерживается',
  [CapabilityStatus.AUTH_REQUIRED]: 'Требуется вход',
  [CapabilityStatus.NOT_SUPPORTED]: 'Не поддерживается',
  [CapabilityStatus.ERROR_DURING_CHECK]: 'Ошибка проверки',
  [CapabilityStatus.NOT_CHECKED]: 'Не проверялось',
};

export interface CapabilityEntry {
  name: string;
  category: string;
  endpointPath: string;
  status: CapabilityStatus;
  provenance: ProvenanceTag;
  details: string;
}

export interface DiscoveredApiEndpoint {
  path: string;
  category: string;
  status: ApiAvailabilityStatus;
  httpCode?: number | null;
  format: string;
  latencyMs?: number | null;
  note: string;
}

export interface DiagnosticErrorEntry {
  source: string;
  title: string;
  explanation: string;
  technicalDetail?: string | null;
}

export interface HttpHeaderEntry {
  name: string;
  value: string;
}

export interface ProtocolProbeResult {
  scheme: string;
  url: string;
  reachable: boolean;
  statusCode?: number | null;
  finalUrl?: string | null;
  redirectLocation?: string | null;
  redirectDiagnosis?: string | null;
  latencyMs: number;
  headers: HttpHeaderEntry[];
  serverHeader?: string | null;
  contentType?: string | null;
  tlsProtocol?: string | null;
  tlsCipherSuite?: string | null;
  certificateSubject?: string | null;
  certificateIssuer?: string | null;
  certificateSelfSigned?: boolean | null;
  webUiAccessible: boolean;
  errorType?: string | null;
  errorMessage?: string | null;
}

export interface HtmlInspectionSummary {
  sourceUrl: string;
  title?: string | null;
  serverHeader?: string | null;
  isHuaweiWebUi: boolean;
  metaTags: Array<{ name: string; content: string }>;
  scriptSrcs: string[];
  linkRefs: string[];
  inlineApiHints: string[];
  firmwareVersionHints: string[];
  rawHtmlPreview?: string | null;
}

export interface WebUiEndpointCheck {
  path: string;
  url: string;
  accessible: boolean;
  statusCode?: number | null;
  redirectLocation?: string | null;
  contentType?: string | null;
  contentLengthBytes?: number | null;
  titleOrSummary?: string | null;
  errorMessage?: string | null;
}

export interface DiagnosticSnapshot {
  targetHost: string;
  protocolMode: ProtocolScheme;
  connectionState: ConnectionState;
  timestampMillis?: number | null;
  wifiConnected?: boolean | null;
  detectedGatewayIp?: string | null;
  autoGatewayTrackingEnabled: boolean;
  activeProtocolUsed?: string | null;
  httpProbe?: ProtocolProbeResult | null;
  httpsProbe?: ProtocolProbeResult | null;
  htmlInspection?: HtmlInspectionSummary | null;
  webUiEndpoints: WebUiEndpointCheck[];
  sessionInfo: SessionInfo;
  deviceInfo: DeviceIdentityInfo;
  monitoringStatus: MonitoringStatusInfo;
  mobileNetwork: MobileNetworkInfo;
  radioSignal: RadioSignalInfo;
  trafficStats: TrafficStatsInfo;
  speedHistory: SpeedSample[];
  wifiInfo: WifiInfo;
  diagnosticSteps: DiagnosticStepResult[];
  capabilityMatrix: CapabilityEntry[];
  discoveredApis: DiscoveredApiEndpoint[];
  diagnosticErrors: DiagnosticErrorEntry[];
  summaryMessage: string;
}

export function createInitialSnapshot(): DiagnosticSnapshot {
  return {
    targetHost: '192.168.8.1',
    protocolMode: ProtocolScheme.AUTO,
    connectionState: ConnectionState.IDLE,
    wifiConnected: true,
    detectedGatewayIp: null,
    autoGatewayTrackingEnabled: true,
    webUiEndpoints: [],
    sessionInfo: createDefaultSessionInfo(),
    deviceInfo: createEmptyDeviceIdentityInfo(),
    monitoringStatus: { available: false },
    mobileNetwork: { available: false, sourceNotes: [], apnProfiles: [], accessList: [] },
    radioSignal: { available: false },
    trafficStats: { available: false, dailyHistory: [] },
    speedHistory: [],
    wifiInfo: { available: false, clients: [], clientsApiStatus: ApiAvailabilityStatus.NOT_CHECKED, macFilterList: [] },
    diagnosticSteps: [],
    capabilityMatrix: [],
    discoveredApis: [],
    diagnosticErrors: [],
    summaryMessage: 'Готово к подключению к маршрутизатору',
  };
}
