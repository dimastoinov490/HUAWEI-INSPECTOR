export interface RouterActionResult {
  success: boolean;
  message: string;
}

export interface ApnProfileEntry {
  id?: string | null;
  name: string;
  apn: string;
  username?: string | null;
  isActive: boolean;
}

export interface PlmnOperatorEntry {
  index?: string | null;
  stateCode: string;
  stateLabel: string;
  fullName: string;
  shortName: string;
  numeric: string;
  ratCode: string;
  ratLabel: string;
}

export interface WifiRepeaterNetwork {
  ssid: string;
  mac?: string | null;
  securityMode?: string | null;
  signalStrength?: string | null;
  channel?: string | null;
  isConnected: boolean;
}

export interface WifiRepeaterStatus {
  connected: boolean;
  ssid?: string | null;
  bssid?: string | null;
  signalQuality?: string | null;
  rawSummary?: string | null;
}

export interface SmsMessageItem {
  index: string;
  phone: string;
  content: string;
  date: string;
  unread: boolean;
  boxType: number;
}

export interface NetworkToolResult {
  toolName: string;
  success: boolean;
  summary: string;
  fields: Array<{ key: string; value: string }>;
  rawText?: string | null;
}

export interface SecurityAndDhcpState {
  dhcpEnabled?: boolean | null;
  dhcpStartIp?: string | null;
  dhcpEndIp?: string | null;
  firewallEnabled?: boolean | null;
  dmzEnabled?: boolean | null;
  dmzIpAddress?: string | null;
  upnpEnabled?: boolean | null;
}

export interface AutoRebootSettings {
  enabled: boolean;
  time: string;
  intervalDays: number;
  supported: boolean;
}

export interface TrafficLimitSettings {
  startDay: number;
  dataLimit: string;
  monthThresholdPercent: number;
  turnOffDataOnLimit: boolean;
}

export interface PinStatusInfo {
  pinEnabled?: boolean | null;
  pinVerified?: boolean | null;
  simStatus?: string | null;
  remainingAttempts?: number | null;
  pukRequired: boolean;
  message?: string | null;
}

export interface WifiConfigDetails {
  ssid?: string | null;
  authMode?: string | null;
  encryption?: string | null;
  channel?: string | null;
  wifiMode?: string | null;
  hidden?: boolean | null;
  wpsEnabled?: boolean | null;
}

export interface AdvancedNetworkEntry {
  title: string;
  supported: boolean;
  values: Array<{ key: string; value: string }>;
  message?: string | null;
}

export interface RouterControlState {
  isBusy: boolean;
  lastActionMessage?: string | null;
  mobileDataEnabled?: boolean | null;
  networkModeCode?: string | null;
  networkBandHex?: string | null;
  lteBandHex?: string | null;
  networkModeList: Array<{ key: string; value: string }>;
  connectModeAuto?: boolean | null;
  connectModeIdleMinutes?: number | null;
  apnProfiles: ApnProfileEntry[];
  plmnOperators: PlmnOperatorEntry[];
  isSearchingPlmn: boolean;
  guestWifiEnabled?: boolean | null;
  guestWifiDurationHours?: number | null;
  wifiPrimaryHidden?: boolean | null;
  wifiConfig?: WifiConfigDetails | null;
  wpsEnabled?: boolean | null;
  macFilterModeCode?: string | null;
  macFilterModeLabel?: string | null;
  macFilterList: string[];
  repeaterStatus?: WifiRepeaterStatus | null;
  repeaterScanList: WifiRepeaterNetwork[];
  repeaterProfiles: WifiRepeaterNetwork[];
  isScanningRepeater: boolean;
  smsInbox: SmsMessageItem[];
  smsSent: SmsMessageItem[];
  smsStatusMessage?: string | null;
  toolResult?: NetworkToolResult | null;
  isRunningTool: boolean;
  securityAndDhcp: SecurityAndDhcpState;
  trafficSettings?: TrafficLimitSettings | null;
  autoReboot?: AutoRebootSettings | null;
  pinStatus?: PinStatusInfo | null;
  apnRetryInfo?: string | null;
  onlineUpdateStatus?: string | null;
  advancedNetworkEntries: AdvancedNetworkEntry[];
  cellInfo: Array<{ key: string; value: string }>;
  cspsState?: string | null;
  wanPath?: string | null;
  simLockStatus?: { locked: boolean | null; remaining: number | null } | null;
  handoverSetting?: { enabled: boolean | null; priority: string | null } | null;
  wpsApPin?: string | null;
  natType?: string | null;
  sipAlgEnabled?: boolean | null;
  specialApplications: Array<{ key: string; value: string }>;
  upnpPortMappings: Array<{ key: string; value: string }>;
  whiteLanIpFilter: Array<{ key: string; value: string }>;
  httpsRemoteEnabled?: boolean | null;
  developerModeInfo?: { available: boolean; detail: string | null } | null;
  factoryMac?: string | null;
  deviceCapacity: Array<{ key: string; value: string }>;
  adminLoginHistory: string[];
  ledEnabled?: boolean | null;
  systemLogContent?: string | null;
}

export function createInitialRouterControlState(): RouterControlState {
  return {
    isBusy: false,
    networkModeList: [],
    apnProfiles: [],
    plmnOperators: [],
    isSearchingPlmn: false,
    macFilterList: [],
    repeaterScanList: [],
    repeaterProfiles: [],
    isScanningRepeater: false,
    smsInbox: [],
    smsSent: [],
    isRunningTool: false,
    securityAndDhcp: {},
    advancedNetworkEntries: [],
    cellInfo: [],
    specialApplications: [],
    upnpPortMappings: [],
    whiteLanIpFilter: [],
    deviceCapacity: [],
    adminLoginHistory: [],
  };
}
