import { HuaweiHiLinkClient, type HiLinkHttpResponse, isSuccessfulPayload } from '../hilink/HuaweiHiLinkClient';
import { HuaweiPayloadParser } from '../hilink/HuaweiPayloadParser';
import { HuaweiXmlCodec } from '../hilink/HuaweiXmlCodec';
import {
  type AdvancedNetworkEntry,
  type ApnProfileEntry,
  type AutoRebootSettings,
  createInitialRouterControlState,
  type NetworkToolResult,
  type PinStatusInfo,
  type PlmnOperatorEntry,
  type RouterActionResult,
  type RouterControlState,
  type SecurityAndDhcpState,
  type SmsMessageItem,
  type TrafficLimitSettings,
  type WifiConfigDetails,
  type WifiRepeaterNetwork,
  type WifiRepeaterStatus,
} from '../models/controlModels';
import { HiLinkControlParsers } from './HiLinkControlParsers';
import { HiLinkControlXmlBuilders } from './HiLinkControlXmlBuilders';
import { SmsComposer } from './SmsComposer';
import { WifiSecurity } from './WifiSecurity';

function sleep(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function formatCurrentSmsDate(): string {
  const d = new Date();
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;
}

export type ReloginProvider = (() => Promise<boolean>) | null | undefined;

export class RouterControlRepository {
  private readonly client: HuaweiHiLinkClient;

  constructor(client: HuaweiHiLinkClient) {
    this.client = client;
  }

  private async safeFlatGet(
    baseUrl: string,
    path: string,
    reloginProvider?: ReloginProvider
  ): Promise<Record<string, string>> {
    const resp = await this.client.authorizedGet(baseUrl, path, { reloginProvider });
    return isSuccessfulPayload(resp) ? HuaweiPayloadParser.parseFlatFields(resp.body) : {};
  }

  private buildToolResult(toolName: string, resp: HiLinkHttpResponse): NetworkToolResult {
    if (!resp.reachable) {
      return {
        toolName,
        success: false,
        summary: resp.errorMessage || 'Роутер недоступен',
        fields: [],
      };
    }
    if (resp.apiError) {
      return {
        toolName,
        success: false,
        summary: `${resp.apiError.userMessage} (код ${resp.apiError.code})`,
        fields: [],
      };
    }
    if (!isSuccessfulPayload(resp)) {
      return {
        toolName,
        success: false,
        summary: `HTTP ${resp.statusCode ?? '—'}`,
        fields: [],
      };
    }
    const fieldsMap = HuaweiPayloadParser.parseFlatFields(resp.body);
    const fields = Object.entries(fieldsMap).map(([key, value]) => ({ key, value }));
    const summary =
      fields
        .slice(0, 3)
        .map((f) => `${f.key}: ${f.value}`)
        .join(' • ') || 'Выполнено';
    return {
      toolName,
      success: true,
      summary,
      fields,
      rawText: resp.body || null,
    };
  }

  async refreshControlState(
    baseUrl: string,
    isAuthenticated: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterControlState> {
    if (!isAuthenticated) return createInitialRouterControlState();

    const [
      dataSwitchFields,
      netModeFields,
      netModeListFields,
      connectModeFields,
      multiResp,
      guestTimeFields,
      securityFieldsRaw,
      secFallbackFields,
      wpsFields,
      startDateFields,
      timeRebootFields,
      ledFields,
      natFields,
      sipFields,
      httpsRemoteFields,
      secAndDhcp,
    ] = await Promise.all([
      this.safeFlatGet(baseUrl, '/api/dialup/mobile-dataswitch', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/net/net-mode', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/net/net-mode-list', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/dialup/connectmode', reloginProvider),
      this.client.authorizedGet(baseUrl, '/api/wlan/multi-basic-settings', { reloginProvider }),
      this.safeFlatGet(baseUrl, '/api/wlan/guesttime-setting', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/wlan/multi-security-settings-ex', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/wlan/security-settings', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/wlan/wps-switch', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/monitoring/start_date', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/diagnosis/time_reboot', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/led/appctrlled', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/security/nat', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/security/sip', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/security/https-remote', reloginProvider),
      this.fetchSecurityAndDhcp(baseUrl, reloginProvider),
    ]);

    const mobileDataEnabled = HiLinkControlParsers.parseFlag(dataSwitchFields['dataswitch']);
    const networkModeCode = netModeFields['NetworkMode']?.trim() || null;
    const networkBandHex = netModeFields['NetworkBand']?.trim() || null;
    const lteBandHex = netModeFields['LTEBand']?.trim() || null;
    const networkModeList = Object.entries(netModeListFields).map(([key, value]) => ({ key, value }));

    const connectModeAuto = HiLinkControlParsers.parseFlag(
      connectModeFields['AutoConnect'] ?? connectModeFields['ConnectMode'] ?? connectModeFields['auto_connect']
    );
    const idleRaw =
      connectModeFields['IdleTime'] ?? connectModeFields['IdleTimeout'] ?? connectModeFields['idle_time'];
    const connectModeIdleMinutes = idleRaw && /^\d+$/.test(idleRaw.trim()) ? Number(idleRaw.trim()) : null;

    const ssids = isSuccessfulPayload(multiResp)
      ? HuaweiPayloadParser.parseXmlRepeatedBlocks(multiResp.body, 'Ssid')
      : [];
    const primaryBlock = ssids.find((s) => (s['Index'] || '0') === '0') || ssids[0] || null;
    const wifiPrimaryHidden = primaryBlock
      ? HiLinkControlParsers.parseFlag(primaryBlock['WifiHide'] ?? primaryBlock['WifiBroadcast'])
      : null;
    const guestBlock = ssids.find((s) => s['Index'] === '1') || null;
    let guestWifiEnabled = guestBlock ? HiLinkControlParsers.parseFlag(guestBlock['WifiEnable']) : null;
    if (guestWifiEnabled === null) {
      const guestFields = await this.safeFlatGet(baseUrl, '/api/wlan/guestwifi', reloginProvider);
      guestWifiEnabled = HiLinkControlParsers.parseFlag(
        guestFields['WifiGuestEnable'] ?? guestFields['Enable']
      );
    }

    const guestHoursRaw =
      guestTimeFields['Duration'] ?? guestTimeFields['WifiGuestTime'] ?? guestTimeFields['guesttime'];
    const guestWifiDurationHours =
      guestHoursRaw && /^\d+$/.test(guestHoursRaw.trim()) ? Number(guestHoursRaw.trim()) : null;

    const securityFields =
      Object.keys(securityFieldsRaw).length > 0 ? securityFieldsRaw : secFallbackFields;
    const wpsEnabled = HiLinkControlParsers.parseFlag(wpsFields['WpsEnable'] ?? wpsFields['WPSEnable']);
    const wifiConfig: WifiConfigDetails | null =
      primaryBlock || Object.keys(securityFields).length > 0
        ? {
            ssid: primaryBlock?.['WifiSsid']?.trim() || null,
            authMode: (securityFields['WifiAuthmode'] || primaryBlock?.['WifiAuthmode'])?.trim() || null,
            encryption:
              (securityFields['WifiWpaencryptionmodes'] || primaryBlock?.['WifiWpaencryptionmodes'])?.trim() ||
              null,
            channel: securityFields['WifiChannel']?.trim() || null,
            wifiMode: securityFields['WifiMode']?.trim() || null,
            hidden: wifiPrimaryHidden,
            wpsEnabled,
          }
        : null;

    const trafficSettings: TrafficLimitSettings | null =
      Object.keys(startDateFields).length > 0
        ? {
            startDay: Number(startDateFields['StartDay']?.trim()) || 1,
            dataLimit: startDateFields['DataLimit']?.trim() || '0',
            monthThresholdPercent: Number(startDateFields['MonthThreshold']?.trim()) || 90,
            turnOffDataOnLimit: HiLinkControlParsers.parseFlag(startDateFields['turnoffdataswitch']) === true,
          }
        : null;

    const intervalRaw = timeRebootFields['Interval'] ?? timeRebootFields['Days'];
    const intervalNum = intervalRaw && /^\d+$/.test(intervalRaw.trim()) ? Number(intervalRaw.trim()) : 1;
    const autoReboot: AutoRebootSettings | null =
      Object.keys(timeRebootFields).length > 0
        ? {
            enabled:
              HiLinkControlParsers.parseFlag(
                timeRebootFields['TimeRebootSwitch'] ?? timeRebootFields['Enable']
              ) === true,
            time: (timeRebootFields['RestartTime'] || timeRebootFields['Time'] || '03:00').trim() || '03:00',
            intervalDays: Math.max(1, intervalNum),
            supported: true,
          }
        : null;

    const ledEnabled = HiLinkControlParsers.parseFlag(
      ledFields['LedEnable'] ?? ledFields['LedStatus'] ?? ledFields['Enable']
    );
    const natType = (natFields['NatType'] ?? natFields['NATType'] ?? natFields['Type'])?.trim() || null;
    const sipAlgEnabled = HiLinkControlParsers.parseFlag(
      sipFields['SipAlgEnable'] ?? sipFields['SipAlg'] ?? sipFields['Enable']
    );
    const httpsRemoteEnabled = HiLinkControlParsers.parseFlag(
      httpsRemoteFields['HttpsRemoteEnable'] ?? httpsRemoteFields['RemoteHttps'] ?? httpsRemoteFields['Enable']
    );

    return {
      ...createInitialRouterControlState(),
      mobileDataEnabled,
      networkModeCode,
      networkBandHex,
      lteBandHex,
      networkModeList,
      connectModeAuto,
      connectModeIdleMinutes,
      guestWifiEnabled,
      guestWifiDurationHours,
      wifiPrimaryHidden,
      wifiConfig,
      wpsEnabled,
      trafficSettings,
      autoReboot,
      securityAndDhcp: secAndDhcp,
      ledEnabled,
      natType,
      sipAlgEnabled,
      httpsRemoteEnabled,
    };
  }

  async setMobileDataEnabled(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const xml = HuaweiXmlCodec.buildRequestXml({ dataswitch: enabled ? '1' : '0' });
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/dialup/mobile-dataswitch', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? 'Мобильные данные включены' : 'Мобильные данные выключены'
    );
  }

  async setWifiEnabled(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const flag = enabled ? '1' : '0';
    const switchGet = await this.client.authorizedGet(baseUrl, '/api/wlan/status-switch-settings', {
      reloginProvider,
    });
    if (isSuccessfulPayload(switchGet)) {
      const radios = HuaweiPayloadParser.parseXmlRepeatedBlocks(switchGet.body, 'radio');
      let radioXml = '';
      if (radios.length > 0) {
        radioXml = '<?xml version="1.0" encoding="UTF-8"?><request><radios>';
        for (const radio of radios) {
          const id = radio['ID'] || '';
          const idx = radio['index'] || radio['Index'] || '';
          radioXml += '<radio>';
          if (id) radioXml += `<ID>${HuaweiXmlCodec.escapeXml(id)}</ID>`;
          if (idx) radioXml += `<index>${HuaweiXmlCodec.escapeXml(idx)}</index>`;
          radioXml += `<WifiEnable>${flag}</WifiEnable></radio>`;
        }
        radioXml += '</radios></request>';
      } else {
        radioXml = HuaweiXmlCodec.buildRequestXml({ WifiEnable: flag });
      }
      const postResp = await this.client.authorizedPostXml(
        baseUrl,
        '/api/wlan/status-switch-settings',
        radioXml,
        { reloginProvider }
      );
      if (HiLinkControlParsers.isWriteOk(postResp) || !postResp.apiError?.isUnsupportedApi) {
        return HiLinkControlParsers.evaluateWriteResponse(
          postResp,
          enabled ? 'Wi-Fi включён' : 'Wi-Fi выключен'
        );
      }
    }
    const existing = await this.safeFlatGet(baseUrl, '/api/wlan/basic-settings', reloginProvider);
    const fallbackXml = HuaweiXmlCodec.buildRequestXml({ ...existing, WifiEnable: flag });
    const fallbackResp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/wlan/basic-settings',
      fallbackXml,
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(
      fallbackResp,
      enabled ? 'Wi-Fi включён' : 'Wi-Fi выключен'
    );
  }

  async setNetworkMode(
    baseUrl: string,
    modeCode: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const cur = await this.safeFlatGet(baseUrl, '/api/net/net-mode', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildNetModeXml(
      modeCode,
      cur['NetworkBand']?.trim() || '3FFFFFFF',
      cur['LTEBand']?.trim() || '7fffffffffffffff'
    );
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/net/net-mode', xml, {
      reloginProvider,
    });
    const modeLabel =
      modeCode === '00' || modeCode === '030201'
        ? 'Авто (4G/3G/2G)'
        : modeCode === '03'
          ? 'Только 4G'
          : modeCode === '02'
            ? 'Только 3G'
            : modeCode === '01'
              ? 'Только 2G'
              : modeCode;
    return HiLinkControlParsers.evaluateWriteResponse(resp, `Режим сети: ${modeLabel}`);
  }

  async fetchNetworkModeList(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<Array<{ key: string; value: string }>> {
    const fields = await this.safeFlatGet(baseUrl, '/api/net/net-mode-list', reloginProvider);
    return Object.entries(fields).map(([key, value]) => ({ key, value }));
  }

  async setLteBandLock(
    baseUrl: string,
    networkMode: string,
    networkBand: string | null | undefined,
    lteBandMask: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const cur = await this.safeFlatGet(baseUrl, '/api/net/net-mode', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildNetModeXml(
      networkMode || cur['NetworkMode'] || '03',
      networkBand || cur['NetworkBand'] || '3FFFFFFF',
      lteBandMask
    );
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/net/net-mode', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(resp, `LTE-бэнды зафиксированы: ${lteBandMask}`);
  }

  async fetchConnectMode(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ autoConnect: boolean | null; idleMinutes: number | null }> {
    const f = await this.safeFlatGet(baseUrl, '/api/dialup/connectmode', reloginProvider);
    const autoConnect = HiLinkControlParsers.parseFlag(f['AutoConnect'] ?? f['ConnectMode'] ?? f['auto_connect']);
    const rawIdle = f['IdleTime'] ?? f['IdleTimeout'] ?? f['idle_time'];
    const idleMinutes = rawIdle && /^\d+$/.test(rawIdle.trim()) ? Number(rawIdle.trim()) : null;
    return { autoConnect, idleMinutes };
  }

  async setConnectMode(
    baseUrl: string,
    autoConnect: boolean,
    idleTimeoutMinutes: number | null | undefined,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/dialup/connectmode', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildConnectModeXml(autoConnect, idleTimeoutMinutes, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/dialup/connectmode', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'Режим автоподключения сохранён');
  }

  async fetchApnProfiles(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ entries: ApnProfileEntry[]; message: string | null }> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/dialup/profiles', { reloginProvider });
    if (!resp.reachable) return { entries: [], message: resp.errorMessage || 'Роутер недоступен' };
    if (resp.apiError) return { entries: [], message: resp.apiError.userMessage };
    if (!isSuccessfulPayload(resp)) {
      return { entries: [], message: `Профили APN недоступны (HTTP ${resp.statusCode ?? '—'})` };
    }
    const flat = HuaweiPayloadParser.parseFlatFields(resp.body);
    const currentId = flat['CurrentProfile']?.trim();
    let blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(resp.body, 'Profile');
    if (blocks.length === 0) {
      blocks = HuaweiPayloadParser.parseJsonObjectArray(resp.body, ['Profiles', 'Profile', 'profiles']);
    }
    const entries: ApnProfileEntry[] = blocks.map((m) => {
      const id = m['Index'] || m['index'] || m['ID'] || null;
      return {
        id,
        name: m['Name']?.trim() || `Профиль ${id || ''}`.trim(),
        apn: m['ApnName']?.trim() || '—',
        username: m['Username']?.trim() || m['UserName']?.trim() || null,
        isActive: id !== null && id === currentId,
      };
    });
    return {
      entries,
      message: entries.length === 0 ? 'Профили APN не обнаружены' : null,
    };
  }

  async setActiveApnProfile(
    baseUrl: string,
    profileId: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const xml = HiLinkControlXmlBuilders.buildSetActiveApnXml(profileId);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/dialup/profiles', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      `Активный профиль APN переключён (№${profileId})`
    );
  }

  async searchPlmnList(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ operators: PlmnOperatorEntry[]; message: string | null }> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/net/plmn-list', {
      reloginProvider,
      timeoutMs: 60000,
    });
    if (!resp.reachable) return { operators: [], message: resp.errorMessage || 'Роутер недоступен' };
    if (resp.apiError) {
      return { operators: [], message: `${resp.apiError.userMessage} (код ${resp.apiError.code})` };
    }
    if (!isSuccessfulPayload(resp)) {
      return { operators: [], message: `Поиск операторов отклонён (HTTP ${resp.statusCode ?? '—'})` };
    }
    const operators = HiLinkControlParsers.parsePlmnList(resp.body);
    return {
      operators,
      message: operators.length === 0 ? 'Операторы не найдены' : null,
    };
  }

  async registerPlmnOperator(
    baseUrl: string,
    manual: boolean,
    numeric?: string | null,
    rat?: string | null,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const xml = HiLinkControlXmlBuilders.buildRegisterPlmnXml(manual, numeric, rat);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/net/register', xml, {
      reloginProvider,
      timeoutMs: 30000,
    });
    const label = manual
      ? `Выбран оператор ${numeric || ''}`
      : 'Включён автовыбор оператора';
    return HiLinkControlParsers.evaluateWriteResponse(resp, label);
  }

  async updatePrimaryWifiSettings(
    baseUrl: string,
    params: {
      ssid: string;
      password?: string | null;
      hiddenBroadcast: boolean;
      authMode?: string | null;
      encryption?: string | null;
    },
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const { ssid, password, hiddenBroadcast, authMode, encryption } = params;
    if (!ssid.trim()) {
      return { success: false, message: 'Имя сети (SSID) не может быть пустым' };
    }
    const currentResp = await this.client.authorizedGet(baseUrl, '/api/wlan/multi-basic-settings', {
      reloginProvider,
    });
    const existingBlocks = isSuccessfulPayload(currentResp)
      ? HuaweiPayloadParser.parseXmlRepeatedBlocks(currentResp.body, 'Ssid')
      : [];
    const primaryExisting =
      existingBlocks.find((b) => b['Index'] === '0') || existingBlocks[0] || null;

    const authToWrite = WifiSecurity.normalizeAuthForWrite(authMode);
    const encryptionToWrite = WifiSecurity.normalizeEncryptionForWrite(encryption);
    const effectiveAuth = authToWrite || primaryExisting?.['WifiAuthmode'] || null;
    const pwErr = WifiSecurity.passwordError(effectiveAuth, password);
    if (pwErr) return { success: false, message: pwErr };

    const updatedBlocks: Array<Record<string, string>> =
      existingBlocks.length > 0
        ? existingBlocks.map((block, idx) => {
            const copy: Record<string, string> = { ...block };
            const blockIdx = block['Index'] || String(idx);
            if (blockIdx === '0' || idx === 0) {
              copy['WifiSsid'] = ssid.trim();
              if (password && password.length > 0) copy['WifiWpapsk'] = password;
              if (authToWrite) copy['WifiAuthmode'] = authToWrite;
              if (encryptionToWrite) copy['WifiWpaencryptionmodes'] = encryptionToWrite;
              if (!authToWrite && !copy['WifiAuthmode']) {
                copy['WifiAuthmode'] = WifiSecurity.WPA2_PSK;
              }
              copy['WifiBroadcast'] = hiddenBroadcast ? '1' : '0';
              delete copy['WifiHide'];
            }
            return copy;
          })
        : [
            (() => {
              const block: Record<string, string> = {
                Index: '0',
                WifiSsid: ssid.trim(),
              };
              if (password && password.length > 0) block['WifiWpapsk'] = password;
              block['WifiAuthmode'] = authToWrite || WifiSecurity.WPA2_PSK;
              if (WifiSecurity.supportsCipher(authToWrite)) {
                block['WifiWpaencryptionmodes'] = encryptionToWrite || WifiSecurity.AES;
              } else if (encryptionToWrite) {
                block['WifiWpaencryptionmodes'] = encryptionToWrite;
              }
              block['WifiBroadcast'] = hiddenBroadcast ? '1' : '0';
              block['WifiEnable'] = '1';
              return block;
            })(),
          ];

    const xml = HiLinkControlXmlBuilders.buildMultiBasicSettingsXml(updatedBlocks);
    const resp = await this.client.authorizedPostEncryptedXml(
      baseUrl,
      '/api/wlan/multi-basic-settings',
      xml,
      reloginProvider
    );
    return HiLinkControlParsers.evaluateWriteResponse(resp, `Настройки Wi-Fi (${ssid}) сохранены`);
  }

  async setWifiChannelAndMode(
    baseUrl: string,
    channel: string,
    wifiMode: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(
      baseUrl,
      '/api/wlan/multi-security-settings-ex',
      reloginProvider
    );
    const xml = HiLinkControlXmlBuilders.buildWifiSecuritySettingsXml(channel, wifiMode, existing);
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/wlan/multi-security-settings-ex',
      xml,
      { reloginProvider }
    );
    const channelLabel = !channel || channel === '0' ? 'Авто' : channel;
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      `Канал Wi-Fi: ${channelLabel}, режим: ${wifiMode}`
    );
  }

  async setWpsEnabled(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/wlan/wps-switch', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildWpsSwitchXml(enabled, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/wlan/wps-switch', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(resp, enabled ? 'WPS включён' : 'WPS выключен');
  }

  async triggerWpsPbc(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const xml = HuaweiXmlCodec.buildRequestXml({ WPSMode: '0' });
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/wlan/wps-pbc', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'WPS PBC активирован (~2 мин.)');
  }

  async setGuestWifiEnabled(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const flag = enabled ? '1' : '0';
    const multiResp = await this.client.authorizedGet(baseUrl, '/api/wlan/multi-basic-settings', {
      reloginProvider,
    });
    const ssids = isSuccessfulPayload(multiResp)
      ? HuaweiPayloadParser.parseXmlRepeatedBlocks(multiResp.body, 'Ssid')
      : [];

    if (ssids.some((s) => s['Index'] === '1')) {
      const updated = ssids.map((blk) =>
        blk['Index'] === '1' ? { ...blk, WifiEnable: flag } : { ...blk }
      );
      const xml = HiLinkControlXmlBuilders.buildMultiBasicSettingsXml(updated);
      const resp = await this.client.authorizedPostEncryptedXml(
        baseUrl,
        '/api/wlan/multi-basic-settings',
        xml,
        reloginProvider
      );
      return HiLinkControlParsers.evaluateWriteResponse(
        resp,
        enabled ? 'Гостевой Wi-Fi включён' : 'Гостевой Wi-Fi выключен'
      );
    }

    const existing = await this.safeFlatGet(baseUrl, '/api/wlan/guestwifi', reloginProvider);
    const guestFields = { ...existing };
    if ('Enable' in guestFields) guestFields['Enable'] = flag;
    else guestFields['WifiGuestEnable'] = flag;
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/wlan/guestwifi',
      HuaweiXmlCodec.buildRequestXml(guestFields),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? 'Гостевой Wi-Fi включён' : 'Гостевой Wi-Fi выключен'
    );
  }

  async setGuestWifiDuration(
    baseUrl: string,
    durationHours: number,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/wlan/guesttime-setting', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildGuestTimeSettingXml(durationHours, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/wlan/guesttime-setting', xml, {
      reloginProvider,
    });
    const desc = durationHours <= 0 ? 'без ограничения времени' : `${durationHours} ч.`;
    return HiLinkControlParsers.evaluateWriteResponse(resp, `Время работы гостевого Wi-Fi: ${desc}`);
  }

  async fetchRepeaterStatusAndProfiles(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{
    status: WifiRepeaterStatus | null;
    profiles: WifiRepeaterNetwork[];
    message: string | null;
  }> {
    const [statusResp, profileResp] = await Promise.all([
      this.client.authorizedGet(baseUrl, '/api/wlan/station-information', { reloginProvider }),
      this.client.authorizedGet(baseUrl, '/api/wlan/wifiprofile', { reloginProvider }),
    ]);

    let status: WifiRepeaterStatus | null = null;
    if (isSuccessfulPayload(statusResp)) {
      const f = HuaweiPayloadParser.parseFlatFields(statusResp.body);
      const ssid = (f['WifiSsid'] || f['Ssid'] || f['SSID'])?.trim() || null;
      const connected =
        HiLinkControlParsers.parseFlag(f['ConnectStatus'] || f['Status']) === true || Boolean(ssid);
      const rawSummary =
        Object.entries(f)
          .slice(0, 4)
          .map(([k, v]) => `${k}=${v}`)
          .join(' • ') || null;
      status = {
        connected,
        ssid,
        bssid: (f['WifiMac'] || f['Bssid'])?.trim() || null,
        signalQuality: (f['SignalStrength'] || f['Rssi'])?.trim() || null,
        rawSummary,
      };
    }

    const profiles = isSuccessfulPayload(profileResp)
      ? HiLinkControlParsers.parseWifiNetworks(profileResp.body)
      : [];

    let message: string | null = null;
    if (!statusResp.reachable && !profileResp.reachable) {
      message = statusResp.errorMessage || 'Роутер недоступен';
    } else if (statusResp.apiError && profileResp.apiError) {
      message = `${profileResp.apiError.userMessage} (код ${profileResp.apiError.code})`;
    }
    return { status, profiles, message };
  }

  async scanRepeaterNetworks(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ networks: WifiRepeaterNetwork[]; message: string | null }> {
    const triggerResp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/wlan/wifiscan',
      HuaweiXmlCodec.buildRequestXml({ Scan: '1' }),
      { reloginProvider, timeoutMs: 20000 }
    );
    if (!triggerResp.reachable) {
      const getResp = await this.client.authorizedGet(baseUrl, '/api/wlan/wifiscan', {
        reloginProvider,
        timeoutMs: 20000,
      });
      if (!getResp.reachable) {
        return { networks: [], message: triggerResp.errorMessage || 'Роутер недоступен' };
      }
    }
    if (triggerResp.apiError?.isUnsupportedApi) {
      return {
        networks: [],
        message: `${triggerResp.apiError.userMessage} (код ${triggerResp.apiError.code})`,
      };
    }

    await sleep(2000);
    let resultResp = await this.client.authorizedGet(baseUrl, '/api/wlan/wifiscanresult', {
      reloginProvider,
      timeoutMs: 20000,
    });
    if (
      isSuccessfulPayload(resultResp) &&
      HiLinkControlParsers.parseWifiNetworks(resultResp.body).length === 0
    ) {
      await sleep(1000);
      resultResp = await this.client.authorizedGet(baseUrl, '/api/wlan/wifiscanresult', {
        reloginProvider,
        timeoutMs: 20000,
      });
    }
    if (!resultResp.reachable) {
      return { networks: [], message: resultResp.errorMessage || 'Роутер недоступен' };
    }
    if (resultResp.apiError) {
      return {
        networks: [],
        message: `${resultResp.apiError.userMessage} (код ${resultResp.apiError.code})`,
      };
    }
    const networks = HiLinkControlParsers.parseWifiNetworks(resultResp.body);
    return {
      networks,
      message: networks.length === 0 ? 'Доступные сети Wi-Fi не найдены' : null,
    };
  }

  async connectRepeaterNetwork(
    baseUrl: string,
    params: {
      ssid: string;
      mac?: string | null;
      securityMode?: string | null;
      password?: string | null;
    },
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const encrypted =
      params.password && params.password.length > 0
        ? this.client.encryptWithVerifiedRsa(params.password) || params.password
        : params.password;
    const xml = HiLinkControlXmlBuilders.buildRepeaterConnectXml(
      params.ssid,
      params.mac,
      params.securityMode,
      encrypted
    );
    const addResp = await this.client.authorizedPostXml(baseUrl, '/api/wlan/wifiaddprofile', xml, {
      reloginProvider,
      timeoutMs: 20000,
    });
    if (addResp.apiError?.isUnsupportedApi) {
      const legacyResp = await this.client.authorizedPostXml(
        baseUrl,
        '/api/wlan/wifiprofile',
        xml,
        { reloginProvider, timeoutMs: 20000 }
      );
      return HiLinkControlParsers.evaluateWriteResponse(
        legacyResp,
        `Подключение репитера к ${params.ssid} отправлено`
      );
    }
    const dialResp = await this.client.authorizedPostXml(baseUrl, '/api/wlan/wifidial', xml, {
      reloginProvider,
      timeoutMs: 20000,
    });
    const dialResult = HiLinkControlParsers.evaluateWriteResponse(
      dialResp,
      `Подключение репитера к ${params.ssid} отправлено`
    );
    if (dialResult.success || !dialResp.apiError) return dialResult;
    return HiLinkControlParsers.evaluateWriteResponse(addResp, `Профиль ${params.ssid} добавлен`);
  }

  async fetchMacFilterFull(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ modeCode: string | null; modeLabel: string; macs: string[]; message: string | null }> {
    let resp = await this.client.authorizedGet(baseUrl, '/api/wlan/multi-macfilter-settings-ex', {
      reloginProvider,
    });
    if (!isSuccessfulPayload(resp)) {
      resp = await this.client.authorizedGet(baseUrl, '/api/wlan/multi-macfilter-settings', {
        reloginProvider,
      });
    }
    if (!isSuccessfulPayload(resp)) {
      resp = await this.client.authorizedGet(baseUrl, '/api/wlan/mac-filter', { reloginProvider });
    }
    if (!resp.reachable) {
      return {
        modeCode: null,
        modeLabel: 'Не определено',
        macs: [],
        message: resp.errorMessage || 'Роутер недоступен',
      };
    }
    if (resp.apiError) {
      return {
        modeCode: null,
        modeLabel: 'Не определено',
        macs: [],
        message: `${resp.apiError.userMessage} (код ${resp.apiError.code})`,
      };
    }
    if (!isSuccessfulPayload(resp)) {
      return {
        modeCode: null,
        modeLabel: 'Не определено',
        macs: [],
        message: `MAC-фильтр не поддерживается (HTTP ${resp.statusCode ?? '—'})`,
      };
    }
    const fields = HuaweiPayloadParser.parseFlatFields(resp.body);
    const modeCode =
      (fields['WifiMacFilterStatus'] ?? fields['MacFilterStatus'] ?? fields['FilterPolicy'])?.trim() || null;
    const macs = HiLinkControlParsers.extractMacAddresses(resp.body, fields);
    return {
      modeCode,
      modeLabel: HiLinkControlParsers.parseMacFilterModeLabel(modeCode),
      macs,
      message: null,
    };
  }

  async updateMacFilter(
    baseUrl: string,
    modeCode: string,
    macList: string[],
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const xml = HiLinkControlXmlBuilders.buildMacFilterExXml(modeCode, macList);
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/wlan/multi-macfilter-settings-ex',
      xml,
      { reloginProvider }
    );
    const label = HiLinkControlParsers.parseMacFilterModeLabel(modeCode);
    return HiLinkControlParsers.evaluateWriteResponse(resp, `MAC-фильтр обновлён: ${label}`);
  }

  async clearTrafficStats(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/monitoring/clear-traffic',
      HuaweiXmlCodec.buildRequestXml({ ClearTraffic: '1' }),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'Счётчики статистики трафика сброшены');
  }

  async updateTrafficSettings(
    baseUrl: string,
    startDay: number,
    dataLimit: string,
    monthThresholdPercent: number,
    turnOffDataOnLimit: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const xml = HiLinkControlXmlBuilders.buildTrafficStartDateXml(
      startDay,
      dataLimit,
      monthThresholdPercent,
      turnOffDataOnLimit
    );
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/monitoring/start_date', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      `Лимит трафика и день расчёта (${startDay}) сохранены`
    );
  }

  async rebootRouter(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/device/control',
      HiLinkControlXmlBuilders.buildDeviceControlXml(1),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'Команда перезагрузки отправлена роутеру');
  }

  async shutdownRouter(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/device/control',
      HiLinkControlXmlBuilders.buildDeviceControlXml(4),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'Команда выключения отправлена роутеру');
  }

  async factoryResetRouter(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/device/control',
      HiLinkControlXmlBuilders.buildDeviceControlXml(2),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      'Команда сброса до заводских настроек отправлена'
    );
  }

  async setTimeReboot(
    baseUrl: string,
    enabled: boolean,
    time: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/diagnosis/time_reboot', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildTimeRebootXml(enabled, time, undefined, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/diagnosis/time_reboot', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? `Автоперезагрузка включена (${time})` : 'Автоперезагрузка выключена'
    );
  }

  async setAutoRebootSchedule(
    baseUrl: string,
    enabled: boolean,
    intervalDays: number,
    time: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/diagnosis/time_reboot', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildTimeRebootXml(enabled, time, intervalDays, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/diagnosis/time_reboot', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled
        ? `Автоперезагрузка: каждые ${intervalDays} дн. в ${time}`
        : 'Автоперезагрузка по расписанию выключена'
    );
  }

  async fetchLedStatus(baseUrl: string, reloginProvider?: ReloginProvider): Promise<boolean | null> {
    const f = await this.safeFlatGet(baseUrl, '/api/led/appctrlled', reloginProvider);
    return HiLinkControlParsers.parseFlag(f['LedEnable'] ?? f['LedStatus'] ?? f['Enable']);
  }

  async setLedEnabled(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/led/appctrlled', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildLedXml(enabled, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/led/appctrlled', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? 'LED-индикатор включён' : 'LED-индикатор выключен'
    );
  }

  async fetchNatType(baseUrl: string, reloginProvider?: ReloginProvider): Promise<string | null> {
    const f = await this.safeFlatGet(baseUrl, '/api/security/nat', reloginProvider);
    return (f['NatType'] ?? f['NATType'] ?? f['Type'])?.trim() || null;
  }

  async setNatType(
    baseUrl: string,
    natType: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/security/nat', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildNatXml(natType, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/security/nat', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(resp, `Тип NAT изменён: ${natType}`);
  }

  async fetchSipAlg(baseUrl: string, reloginProvider?: ReloginProvider): Promise<boolean | null> {
    const f = await this.safeFlatGet(baseUrl, '/api/security/sip', reloginProvider);
    return HiLinkControlParsers.parseFlag(f['SipAlgEnable'] ?? f['SipAlg'] ?? f['Enable']);
  }

  async setSipAlg(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/security/sip', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildSipXml(enabled, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/security/sip', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? 'SIP ALG включён' : 'SIP ALG выключен'
    );
  }

  async fetchHttpsRemote(baseUrl: string, reloginProvider?: ReloginProvider): Promise<boolean | null> {
    const f = await this.safeFlatGet(baseUrl, '/api/security/https-remote', reloginProvider);
    return HiLinkControlParsers.parseFlag(
      f['HttpsRemoteEnable'] ?? f['RemoteHttps'] ?? f['Enable']
    );
  }

  async setHttpsRemote(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/security/https-remote', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildHttpsRemoteXml(enabled, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/security/https-remote', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? 'Удалённый HTTPS включён' : 'Удалённый HTTPS выключен'
    );
  }

  /**
   * Task 4: On E5576-322 `/api/online-update/check-new-version` is triggered via POST with empty body
   * (with GET fallback), followed by polling `/api/online-update/status`. On error 100002 / 100003,
   * report honestly that online updates are disabled or unsupported by firmware/carrier.
   */
  async checkForUpdates(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ result: RouterActionResult; statusSummary: string | null }> {
    let checkResp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/online-update/check-new-version',
      '',
      { reloginProvider, timeoutMs: 25000 }
    );

    if (!checkResp.reachable || checkResp.statusCode === 405) {
      checkResp = await this.client.authorizedGet(baseUrl, '/api/online-update/check-new-version', {
        reloginProvider,
        timeoutMs: 25000,
      });
    }

    if (checkResp.apiError?.code === '100002' || checkResp.apiError?.code === '100003') {
      const code = checkResp.apiError.code;
      const msg = `Онлайн-обновление отключено оператором или не поддерживается этой прошивкой (код ${code})`;
      return {
        result: { success: false, message: msg },
        statusSummary: msg,
      };
    }

    if (!checkResp.reachable) {
      return {
        result: { success: false, message: checkResp.errorMessage || 'Роутер недоступен' },
        statusSummary: checkResp.errorMessage || null,
      };
    }

    if (checkResp.apiError) {
      const msg = `${checkResp.apiError.userMessage} (код ${checkResp.apiError.code})`;
      return { result: { success: false, message: msg }, statusSummary: msg };
    }

    // Poll /api/online-update/status up to 3 times with 1.5s interval
    let lastStatus: string | null = null;
    for (let attempt = 0; attempt < 3; attempt++) {
      await sleep(attempt === 0 ? 1000 : 1500);
      lastStatus = await this.fetchOnlineUpdateStatus(baseUrl, reloginProvider);
      if (lastStatus && !/checking|10\b/i.test(lastStatus)) {
        break;
      }
    }

    return {
      result: {
        success: true,
        message: lastStatus ? `Статус обновления: ${lastStatus}` : 'Проверка обновлений выполнена',
      },
      statusSummary: lastStatus,
    };
  }

  async fetchOnlineUpdateStatus(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<string | null> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/online-update/status', {
      reloginProvider,
      timeoutMs: 20000,
    });
    if (!resp.reachable) return resp.errorMessage || 'Роутер недоступен';
    if (resp.apiError) return `${resp.apiError.userMessage} (код ${resp.apiError.code})`;
    if (!isSuccessfulPayload(resp)) {
      return `Статус обновления недоступен (HTTP ${resp.statusCode ?? '—'})`;
    }
    const fields = HuaweiPayloadParser.parseFlatFields(resp.body);
    if (Object.keys(fields).length === 0) return resp.body?.trim() || null;
    return Object.entries(fields)
      .map(([k, v]) => `${k}: ${v}`)
      .join(' • ');
  }

  async changeAdminPassword(
    baseUrl: string,
    currentPassword: string,
    newPassword: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    if (!currentPassword.trim() || !newPassword.trim()) {
      return { success: false, message: 'Укажите текущий и новый пароль' };
    }
    const xml = HiLinkControlXmlBuilders.buildAdminPasswordXml(currentPassword, newPassword);
    const resp = await this.client.authorizedPostEncryptedXml(
      baseUrl,
      '/api/user/pwd',
      xml,
      reloginProvider
    );
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'Пароль администратора изменён');
  }

  async fetchPinStatus(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<PinStatusInfo> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/pin/status', { reloginProvider });
    if (!resp.reachable) {
      return { pukRequired: false, message: resp.errorMessage || 'Роутер недоступен' };
    }
    if (!isSuccessfulPayload(resp)) {
      const reason = resp.apiError
        ? `${resp.apiError.userMessage} (код ${resp.apiError.code})`
        : `Статус PIN недоступен (HTTP ${resp.statusCode ?? '—'})`;
      return { pukRequired: false, message: reason };
    }
    const f = HuaweiPayloadParser.parseFlatFields(resp.body);
    const remRaw = f['PinRemaining'] ?? f['RemainingTimes'] ?? f['SimPinTimes'];
    return {
      pinEnabled: HiLinkControlParsers.parseFlag(f['PinEnable'] ?? f['PinOn']),
      pinVerified: HiLinkControlParsers.parseFlag(f['PinVerify'] ?? f['PinStatus']),
      simStatus: (f['SimStatus'] ?? f['SimState'])?.trim() || null,
      remainingAttempts: remRaw && /^\d+$/.test(remRaw.trim()) ? Number(remRaw.trim()) : null,
      pukRequired: HiLinkControlParsers.parseFlag(f['PukRequired'] ?? f['PukTimes']) === true,
    };
  }

  async operatePin(
    baseUrl: string,
    operateType: number,
    pin?: string | null,
    newPin?: string | null,
    puk?: string | null,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const xml = HiLinkControlXmlBuilders.buildPinOperateXml(operateType, pin, newPin, puk);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/pin/operate', xml, {
      reloginProvider,
    });
    const labels: Record<number, string> = {
      0: 'PIN-код проверен',
      1: 'PIN-код проверен и изменён',
      2: 'Запрос PIN включён',
      3: 'Запрос PIN выключен',
      4: 'SIM разблокирована по PUK',
    };
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      labels[operateType] || 'Команда PIN отправлена'
    );
  }

  async fetchApnRetry(baseUrl: string, reloginProvider?: ReloginProvider): Promise<string | null> {
    const f = await this.safeFlatGet(baseUrl, '/api/dialup/apn-retry', reloginProvider);
    const entries = Object.entries(f);
    if (entries.length === 0) return null;
    return entries
      .slice(0, 6)
      .map(([k, v]) => `${k}: ${v}`)
      .join(' • ');
  }

  async fetchAdvancedNetwork(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<AdvancedNetworkEntry[]> {
    const pages: Array<[string, string]> = [
      ['DHCP', '/api/dhcp/settings'],
      ['Static DHCP', '/api/dhcp/static-addr-info'],
      ['Firewall', '/api/security/firewall-switch'],
      ['DMZ', '/api/security/dmz'],
      ['UPnP', '/api/security/upnp'],
      ['Проброс портов', '/api/security/virtual-servers'],
      ['LAN IP-фильтр', '/api/security/lan-ip-filter'],
      ['DDNS', '/api/ddns/ddns-list'],
      ['Статический DNS', '/api/dns/static-dns'],
    ];

    return Promise.all(
      pages.map(async ([title, path]): Promise<AdvancedNetworkEntry> => {
        const resp = await this.client.authorizedGet(baseUrl, path, { reloginProvider });
        if (!resp.reachable || resp.apiError || !isSuccessfulPayload(resp)) {
          const message = !resp.reachable
            ? resp.errorMessage || 'Роутер недоступен'
            : resp.apiError
              ? resp.apiError.isUnsupportedApi
                ? 'Не поддерживается'
                : `${resp.apiError.userMessage} (код ${resp.apiError.code})`
              : `Не поддерживается (HTTP ${resp.statusCode ?? '—'})`;
          return { title, supported: false, values: [], message };
        }
        const fields = HuaweiPayloadParser.parseFlatFields(resp.body);
        return {
          title,
          supported: true,
          values: Object.entries(fields)
            .slice(0, 12)
            .map(([key, value]) => ({ key, value })),
        };
      })
    );
  }

  async fetchSmsList(
    baseUrl: string,
    boxType = 1,
    reloginProvider?: ReloginProvider
  ): Promise<{ items: SmsMessageItem[]; message: string | null }> {
    const xml = HiLinkControlXmlBuilders.buildSmsListXml(boxType);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/sms/sms-list', xml, {
      reloginProvider,
    });
    if (!resp.reachable) return { items: [], message: resp.errorMessage || 'Роутер недоступен' };
    if (resp.apiError) return { items: [], message: resp.apiError.userMessage };
    if (!isSuccessfulPayload(resp)) {
      return { items: [], message: `Список SMS недоступен (HTTP ${resp.statusCode ?? '—'})` };
    }
    const items = HiLinkControlParsers.parseSmsMessages(resp.body, boxType);
    return { items, message: items.length === 0 ? 'Сообщений нет' : null };
  }

  async markSmsRead(
    baseUrl: string,
    index: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/sms/set-read',
      HiLinkControlXmlBuilders.buildMarkSmsReadXml(index),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'Сообщение отмечено как прочитанное');
  }

  async sendSms(
    baseUrl: string,
    phone: string,
    content: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const pErr = SmsComposer.phoneError(phone);
    if (pErr) return { success: false, message: pErr };
    const mErr = SmsComposer.messageError(content);
    if (mErr) return { success: false, message: mErr };
    const xml = HiLinkControlXmlBuilders.buildSendSmsXml(phone, content, formatCurrentSmsDate());
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/sms/send-sms', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(resp, `SMS отправлено на ${phone}`);
  }

  async deleteSms(
    baseUrl: string,
    index: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/sms/delete-sms',
      HiLinkControlXmlBuilders.buildDeleteSmsXml(index),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'SMS удалено');
  }

  async runPing(
    baseUrl: string,
    host: string,
    reloginProvider?: ReloginProvider
  ): Promise<NetworkToolResult> {
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/diagnosis/diagnose_ping',
      HiLinkControlXmlBuilders.buildPingXml(host),
      { reloginProvider, timeoutMs: 30000 }
    );
    return this.buildToolResult(`Ping (${host})`, resp);
  }

  async runTraceroute(
    baseUrl: string,
    host: string,
    reloginProvider?: ReloginProvider
  ): Promise<NetworkToolResult> {
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/diagnosis/diagnose_traceroute',
      HiLinkControlXmlBuilders.buildTracerouteXml(host),
      { reloginProvider, timeoutMs: 45000 }
    );
    return this.buildToolResult(`Traceroute (${host})`, resp);
  }

  async runOneKeyDiag(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<NetworkToolResult> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/monitoring/onekey_diag', {
      reloginProvider,
      timeoutMs: 30000,
    });
    return this.buildToolResult('Диагностика в 1 клик', resp);
  }

  async fetchSecurityAndDhcp(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<SecurityAndDhcpState> {
    const [dhcp, fw, dmz, upnp] = await Promise.all([
      this.safeFlatGet(baseUrl, '/api/dhcp/settings', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/security/firewall-switch', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/security/dmz', reloginProvider),
      this.safeFlatGet(baseUrl, '/api/security/upnp', reloginProvider),
    ]);
    return {
      dhcpEnabled: HiLinkControlParsers.parseFlag(dhcp['DhcpStatus']),
      dhcpStartIp: dhcp['DhcpStartIPAddress']?.trim() || null,
      dhcpEndIp: dhcp['DhcpEndIPAddress']?.trim() || null,
      firewallEnabled: HiLinkControlParsers.parseFlag(
        fw['FirewallMainSwitch'] ?? fw['firewall_enable']
      ),
      dmzEnabled: HiLinkControlParsers.parseFlag(dmz['DmzStatus']),
      dmzIpAddress: dmz['DmzIPAddress']?.trim() || null,
      upnpEnabled: HiLinkControlParsers.parseFlag(upnp['UpnpStatus']),
    };
  }

  async setDhcpEnabled(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/dhcp/settings', reloginProvider);
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/dhcp/settings',
      HiLinkControlXmlBuilders.buildDhcpSettingsXml(enabled, existing),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? 'DHCP включён' : 'DHCP выключен'
    );
  }

  async setFirewallEnabled(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(
      baseUrl,
      '/api/security/firewall-switch',
      reloginProvider
    );
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/security/firewall-switch',
      HiLinkControlXmlBuilders.buildFirewallSwitchXml(enabled, existing),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? 'Firewall включён' : 'Firewall выключен'
    );
  }

  async setDmzSettings(
    baseUrl: string,
    enabled: boolean,
    ipAddress: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/security/dmz', reloginProvider);
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/security/dmz',
      HiLinkControlXmlBuilders.buildDmzXml(enabled, ipAddress, existing),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? `DMZ включён (${ipAddress})` : 'DMZ выключен'
    );
  }

  async setUpnpEnabled(
    baseUrl: string,
    enabled: boolean,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/security/upnp', reloginProvider);
    const resp = await this.client.authorizedPostXml(
      baseUrl,
      '/api/security/upnp',
      HiLinkControlXmlBuilders.buildUpnpXml(enabled, existing),
      { reloginProvider }
    );
    return HiLinkControlParsers.evaluateWriteResponse(
      resp,
      enabled ? 'UPnP включён' : 'UPnP выключен'
    );
  }

  // ---- Extra engineering endpoints ----
  async fetchCellInfo(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<Array<{ key: string; value: string }>> {
    const f = await this.safeFlatGet(baseUrl, '/api/net/cell-info', reloginProvider);
    return Object.entries(f).map(([key, value]) => ({ key, value }));
  }

  async fetchCspsState(baseUrl: string, reloginProvider?: ReloginProvider): Promise<string | null> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/net/csps_state', { reloginProvider });
    if (!isSuccessfulPayload(resp)) return null;
    const f = HuaweiPayloadParser.parseFlatFields(resp.body);
    if (Object.keys(f).length === 0) return resp.body?.trim() || null;
    return Object.entries(f)
      .map(([k, v]) => `${k}: ${v}`)
      .join(' • ');
  }

  async fetchWanPath(baseUrl: string, reloginProvider?: ReloginProvider): Promise<string | null> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/dialup/wanpath', { reloginProvider });
    if (!isSuccessfulPayload(resp)) return null;
    const f = HuaweiPayloadParser.parseFlatFields(resp.body);
    if (Object.keys(f).length === 0) return resp.body?.trim() || null;
    return Object.entries(f)
      .map(([k, v]) => `${k}: ${v}`)
      .join(' • ');
  }

  async fetchSimLockStatus(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ locked: boolean | null; remaining: number | null }> {
    const f = await this.safeFlatGet(baseUrl, '/api/pin/simlock', reloginProvider);
    const locked = HiLinkControlParsers.parseFlag(
      f['SimLockEnable'] ?? f['SimlockStatus'] ?? f['simlockStatus']
    );
    const remRaw = f['RemainTimes'] ?? f['RemainingTimes'] ?? f['NckRemaining'];
    const remaining = remRaw && /^\d+$/.test(remRaw.trim()) ? Number(remRaw.trim()) : null;
    return { locked, remaining };
  }

  async fetchHandoverSetting(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ enabled: boolean | null; priority: string | null }> {
    const f = await this.safeFlatGet(baseUrl, '/api/wlan/handover-setting', reloginProvider);
    return {
      enabled: HiLinkControlParsers.parseFlag(f['HandoverEnable'] ?? f['WifiOffload'] ?? f['Enable']),
      priority: (f['Priority'] ?? f['HandoverPriority'])?.trim() || null,
    };
  }

  async setHandoverSetting(
    baseUrl: string,
    enabled: boolean,
    priority?: string | null,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/wlan/handover-setting', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildHandoverSettingXml(enabled, priority, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/wlan/handover-setting', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'Настройки Wi-Fi handover сохранены');
  }

  async fetchWpsApPin(baseUrl: string, reloginProvider?: ReloginProvider): Promise<string | null> {
    const f = await this.safeFlatGet(baseUrl, '/api/wlan/wps-appin', reloginProvider);
    return (f['WpsApPin'] ?? f['ApPin'] ?? f['Pin'])?.trim() || null;
  }

  async setWpsApPin(
    baseUrl: string,
    pin: string,
    reloginProvider?: ReloginProvider
  ): Promise<RouterActionResult> {
    const existing = await this.safeFlatGet(baseUrl, '/api/wlan/wps-appin', reloginProvider);
    const xml = HiLinkControlXmlBuilders.buildWpsApPinXml(pin, existing);
    const resp = await this.client.authorizedPostXml(baseUrl, '/api/wlan/wps-appin', xml, {
      reloginProvider,
    });
    return HiLinkControlParsers.evaluateWriteResponse(resp, 'WPS AP-PIN сохранён');
  }

  async fetchSpecialApplications(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<Array<{ key: string; value: string }>> {
    const f = await this.safeFlatGet(
      baseUrl,
      '/api/security/special-applications',
      reloginProvider
    );
    return Object.entries(f).map(([key, value]) => ({ key, value }));
  }

  async fetchUpnpPortMappings(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<Array<{ key: string; value: string }>> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/ntwk/lan_upnp_portmapping', {
      reloginProvider,
    });
    if (!isSuccessfulPayload(resp)) return [];
    const blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(resp.body, 'PortMapping');
    if (blocks.length > 0) {
      return blocks.flatMap((b) => Object.entries(b).map(([key, value]) => ({ key, value })));
    }
    return Object.entries(HuaweiPayloadParser.parseFlatFields(resp.body)).map(([key, value]) => ({
      key,
      value,
    }));
  }

  async fetchWhiteLanIpFilter(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<Array<{ key: string; value: string }>> {
    const f = await this.safeFlatGet(baseUrl, '/api/security/white-lan-ip-filter', reloginProvider);
    return Object.entries(f).map(([key, value]) => ({ key, value }));
  }

  async fetchDeveloperMode(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<{ available: boolean; detail: string | null }> {
    const resp = await this.client.authorizedGet(baseUrl, '/html/developermode.html', {
      reloginProvider,
    });
    if (!resp.reachable) return { available: false, detail: resp.errorMessage || 'Роутер недоступен' };
    if (resp.statusCode === 404 || resp.apiError?.isUnsupportedApi) {
      return { available: false, detail: 'Не поддерживается прошивкой' };
    }
    if (!resp.statusCode || resp.statusCode < 200 || resp.statusCode >= 300) {
      return { available: false, detail: `HTTP ${resp.statusCode ?? '—'}` };
    }
    return { available: true, detail: resp.body?.slice(0, 4000) || null };
  }

  async fetchFactoryMac(baseUrl: string, reloginProvider?: ReloginProvider): Promise<string | null> {
    const f = await this.safeFlatGet(baseUrl, '/api/device/factory_mac', reloginProvider);
    return (
      (f['FactoryMac'] ?? f['MacAddress'] ?? Object.values(f)[0])?.trim() || null
    );
  }

  async fetchDeviceCapacity(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<Array<{ key: string; value: string }>> {
    const f = await this.safeFlatGet(baseUrl, '/api/system/devcapacity', reloginProvider);
    return Object.entries(f).map(([key, value]) => ({ key, value }));
  }

  async fetchAdminLoginHistory(
    baseUrl: string,
    reloginProvider?: ReloginProvider
  ): Promise<string[]> {
    const resp = await this.client.authorizedGet(baseUrl, '/api/user/history-login', {
      reloginProvider,
    });
    if (!isSuccessfulPayload(resp)) return [];
    let blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(resp.body, 'Login');
    if (blocks.length === 0) {
      blocks = HuaweiPayloadParser.parseXmlRepeatedBlocks(resp.body, 'History');
    }
    if (blocks.length > 0) {
      return blocks.map((b) =>
        Object.entries(b)
          .map(([k, v]) => `${k}=${v}`)
          .join(' • ')
      );
    }
    return Object.entries(HuaweiPayloadParser.parseFlatFields(resp.body)).map(
      ([k, v]) => `${k}: ${v}`
    );
  }

  async fetchSystemLog(baseUrl: string, reloginProvider?: ReloginProvider): Promise<string | null> {
    const [infoResp, exportResp] = await Promise.all([
      this.client.authorizedGet(baseUrl, '/api/log/loginfo', { reloginProvider }),
      this.client.authorizedGet(baseUrl, '/api/log/logexport', { reloginProvider }),
    ]);
    const parts: string[] = [];
    if (isSuccessfulPayload(infoResp) && infoResp.body?.trim()) parts.push(infoResp.body.trim());
    if (isSuccessfulPayload(exportResp) && exportResp.body?.trim()) {
      parts.push(exportResp.body.trim());
    }
    if (parts.length === 0) {
      const ref = !isSuccessfulPayload(infoResp) ? infoResp : exportResp;
      if (ref.apiError?.code === '100003' || ref.endpointUnsupported) {
        return 'Не поддерживается прошивкой';
      }
      return ref.errorMessage || null;
    }
    return parts.join('\n\n');
  }
}
