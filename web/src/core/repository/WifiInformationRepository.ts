import { type HiLinkHttpResponse, isSuccessfulPayload } from '../hilink/HuaweiHiLinkClient';
import { HuaweiPayloadParser } from '../hilink/HuaweiPayloadParser';
import {
  ApiAvailabilityStatus,
  type ConnectedClientInfo,
  type WifiInfo,
} from '../models/diagnosticModels';

function parseMultiSsids(body?: string | null): Array<Record<string, string>> {
  if (!body || !body.trim()) return [];
  const xmlList = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'Ssid');
  if (xmlList.length > 0) return xmlList;
  return HuaweiPayloadParser.parseJsonObjectArray(body, ['Ssids', 'Ssid', 'ssids']);
}

function parseClients(...bodies: Array<string | null | undefined>): ConnectedClientInfo[] {
  const rawHosts: Array<Record<string, string>> = [];
  for (const body of bodies) {
    if (!body || !body.trim()) continue;
    const xmlHosts = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'Host');
    const xmlStations = HuaweiPayloadParser.parseXmlRepeatedBlocks(body, 'Station');
    const jsonHosts = HuaweiPayloadParser.parseJsonObjectArray(body, [
      'Hosts', 'Host', 'hosts', 'HostInfo', 'Stations', 'lan_host',
    ]);
    rawHosts.push(...xmlHosts, ...xmlStations, ...jsonHosts);
    if (rawHosts.length > 0) break;
  }

  return rawHosts.map((map) => {
    const iface = map['InterfaceType'] || map['ActualName'] || map['AccessType'] || '';
    const connectionType =
      iface.toLowerCase() === 'wireless' || /wifi/i.test(iface)
        ? 'Wi-Fi'
        : iface.toLowerCase() === 'ethernet' || /lan/i.test(iface)
          ? 'LAN / USB'
          : iface || 'Wi-Fi';
    const activeCode = map['Active'] || map['Status'];
    const status =
      activeCode === '1' || activeCode === 'true' || activeCode === 'Active'
        ? 'Подключено'
        : activeCode === '0' || activeCode === 'false' || activeCode === 'Inactive'
          ? 'Неактивно'
          : activeCode || null;
    const assocSec = map['AssociatedTime'] ? Number(map['AssociatedTime']) : NaN;
    return {
      hostName: map['HostName']?.trim() || map['DeviceName']?.trim() || null,
      ipAddress: map['IpAddress']?.trim() || map['IPAddress']?.trim() || null,
      macAddress: map['MacAddress']?.trim() || map['MACAddress']?.trim() || null,
      connectionType,
      status,
      associatedTimeSeconds: Number.isFinite(assocSec) ? assocSec : null,
    };
  });
}

function parseMacFilterList(body: string | null | undefined, flat: Record<string, string>): string[] {
  const collected = new Set<string>();
  for (const tag of ['Mac', 'Host', 'Item', 'Address', 'MacAddress']) {
    for (const block of HuaweiPayloadParser.parseXmlRepeatedBlocks(body, tag)) {
      const mac = Object.entries(block).find(
        ([k]) => /mac|address/i.test(k)
      )?.[1];
      if (mac?.trim()) collected.add(mac.trim());
    }
  }
  const macRegex = /^[0-9A-Fa-f]{2}([:-][0-9A-Fa-f]{2}){5}$/;
  for (const [k, v] of Object.entries(flat)) {
    if (/mac|list/i.test(k)) {
      v.split(/[,;\s]+/)
        .map((s) => s.trim())
        .filter((s) => macRegex.test(s))
        .forEach((s) => collected.add(s));
    }
  }
  return Array.from(collected);
}

function deriveFrequencyBand(map: Record<string, string>, channelRaw?: string | null): string | null {
  const bandCode = map['wifiband'] || map['WifiBand'] || map['band'];
  if (bandCode !== undefined) {
    switch (bandCode.trim()) {
      case '0':
        return '2.4 ГГц';
      case '1':
        return '5 ГГц';
      case '2':
        return '2.4 / 5 ГГц';
      default:
        return bandCode;
    }
  }
  const chInt = channelRaw ? parseInt(channelRaw, 10) : NaN;
  if (Number.isFinite(chInt)) {
    if (chInt >= 1 && chInt <= 14) return '2.4 ГГц';
    if (chInt >= 36) return '5 ГГц';
  }
  const mode = (map['WifiMode'] || '').toLowerCase();
  if (/a\/n|ac|ax/.test(mode)) return '5 ГГц / Dual-Band';
  if (/b\/g|g\/n/.test(mode)) return '2.4 ГГц';
  return null;
}

function mapBandwidth(raw?: string | null): string | null {
  const trimmed = raw?.trim();
  if (!trimmed) return null;
  switch (trimmed) {
    case '0':
      return 'Авто (20/40 МГц)';
    case '1':
    case '20':
      return '20 МГц';
    case '2':
    case '40':
      return '40 МГц';
    case '3':
    case '80':
      return '80 МГц';
    default:
      return `${trimmed} МГц`;
  }
}

function mapSecurityMode(map: Record<string, string>): string | null {
  const authMode = map['WifiAuthmode']?.trim();
  if (!authMode) return null;
  const wpaEnc = map['WifiWpaencryptionmodes']?.trim();
  const basicEnc = map['WifiBasicencryptionmodes']?.trim();

  let base: string;
  switch (authMode.toUpperCase()) {
    case 'OPEN':
      base = basicEnc?.toUpperCase() === 'WEP' ? 'WEP' : 'Открытая сеть';
      break;
    case 'SHARE':
      base = 'WEP (Shared)';
      break;
    case 'WPA-PSK':
      base = 'WPA-PSK';
      break;
    case 'WPA2-PSK':
      base = 'WPA2-PSK';
      break;
    case 'WPA/WPA2-PSK':
      base = 'WPA / WPA2-PSK';
      break;
    case 'WPA3-SAE':
    case 'WPA3-PSK':
      base = 'WPA3-SAE';
      break;
    case 'WPA2/WPA3-PSK':
    case 'WPA2-PSK/WPA3-SAE':
      base = 'WPA2 / WPA3';
      break;
    default:
      base = authMode;
  }

  let cipher: string | null = null;
  switch (wpaEnc?.toUpperCase()) {
    case 'AES':
      cipher = 'AES';
      break;
    case 'TKIP':
      cipher = 'TKIP';
      break;
    case 'MIX':
    case 'TKIPANDAES':
      cipher = 'TKIP + AES';
      break;
  }
  return cipher && !base.includes('Открытая') ? `${base} (${cipher})` : base;
}

export const WifiInformationRepository = {
  parseWifiInfo(
    responses: Record<string, HiLinkHttpResponse>,
    clientsApiStatus: ApiAvailabilityStatus,
    isAuthenticated: boolean
  ): WifiInfo {
    const okBody = (p: string) => (isSuccessfulPayload(responses[p]) ? responses[p].body : null);

    const basicBody = okBody('/api/wlan/basic-settings');
    const multiBody = okBody('/api/wlan/multi-basic-settings');
    const secBody = okBody('/api/wlan/security-settings') || okBody('/api/wlan/multi-security-settings-ex');
    const switchBody = okBody('/api/wlan/status-switch-settings');
    const hostListBody = okBody('/api/wlan/host-list');
    const stationBody = okBody('/api/wlan/station-information');
    const lanHostBody = okBody('/api/lan/HostInfo');
    const ntwkLanBody = okBody('/api/ntwk/lan_host');
    const statusBody = okBody('/api/monitoring/status');
    const guestTimeBody = okBody('/api/wlan/guesttime-setting');
    const wpsBody = okBody('/api/wlan/wps-switch');
    const macFilterBody = okBody('/api/wlan/multi-macfilter-settings-ex');

    const statusMap = HuaweiPayloadParser.parseFlatFields(statusBody);
    const statusWifiRaw = statusMap['CurrentWifiUser'] || statusMap['currentWifiUser'];
    const statusWifiCount = statusWifiRaw && /^\d+$/.test(statusWifiRaw) ? Number(statusWifiRaw) : null;
    const totalWifiRaw = statusMap['TotalWifiUser'] || statusMap['totalWifiUser'];
    const totalWifiCap = totalWifiRaw && /^\d+$/.test(totalWifiRaw) ? Number(totalWifiRaw) : null;

    if (
      !basicBody &&
      !multiBody &&
      !secBody &&
      !switchBody &&
      !hostListBody &&
      !stationBody &&
      !lanHostBody &&
      !ntwkLanBody &&
      statusWifiCount === null
    ) {
      return {
        available: false,
        clients: [],
        clientsApiStatus,
        macFilterList: [],
        unavailableReason: !isAuthenticated
          ? 'Выполните вход для просмотра параметров Wi-Fi и списка клиентов'
          : 'Интерфейсы Wi-Fi не поддерживаются или недоступны',
      };
    }

    const basicMap = HuaweiPayloadParser.parseFlatFields(basicBody);
    const multiSsidList = parseMultiSsids(multiBody);
    const primaryMulti =
      multiSsidList.find((s) => s['WifiEnable'] === '1') || multiSsidList[0] || {};
    const secMap = HuaweiPayloadParser.parseFlatFields(secBody);
    const switchMap = HuaweiPayloadParser.parseFlatFields(switchBody);
    const guestTimeMap = HuaweiPayloadParser.parseFlatFields(guestTimeBody);
    const wpsMap = HuaweiPayloadParser.parseFlatFields(wpsBody);
    const macFilterMap = HuaweiPayloadParser.parseFlatFields(macFilterBody);

    const merged = { ...basicMap, ...primaryMulti, ...secMap, ...switchMap };
    const wifiEnRaw = merged['WifiEnable'] || switchMap['WifiEnable'] || statusMap['WifiStatus'];
    const wifiEnabled =
      wifiEnRaw === '1' || wifiEnRaw === 'true'
        ? true
        : wifiEnRaw === '0' || wifiEnRaw === 'false'
          ? false
          : null;

    const ssid = merged['WifiSsid']?.trim() || merged['ssid']?.trim() || null;
    const channelRaw = merged['WifiChannel']?.trim() || merged['channel']?.trim() || null;
    const channel = channelRaw === '0' ? 'Авто' : channelRaw;

    const clients = parseClients(hostListBody, stationBody, lanHostBody, ntwkLanBody);
    const connectedClientsCount = clients.length > 0 ? clients.length : statusWifiCount;

    const guestEnRaw = multiSsidList[1]?.['WifiEnable'] || guestTimeMap['Enable'];
    const guestWifiEnabled =
      guestEnRaw !== undefined ? guestEnRaw === '1' || guestEnRaw.toLowerCase() === 'true' : null;
    const guestDurRaw = guestTimeMap['Time'] || guestTimeMap['Duration'] || guestTimeMap['ValidTime'];
    const guestDurNum = guestDurRaw ? Number(guestDurRaw) : NaN;
    const wpsRaw = wpsMap['WpsEnable'] || wpsMap['wpsSwitch'] || wpsMap['WpsSwitch'];

    return {
      available: true,
      wifiEnabled,
      ssid,
      frequencyBand: deriveFrequencyBand(merged, channelRaw),
      channel,
      channelWidth: mapBandwidth(merged['WifiBandWidth'] || merged['wifibwd'] || merged['wifi24gbwd']),
      securityMode: mapSecurityMode(merged),
      connectedClientsCount,
      totalWifiUserCapacity: totalWifiCap,
      clients,
      clientsApiStatus,
      guestWifiEnabled,
      guestWifiSsid: multiSsidList[1]?.['WifiSsid']?.trim() || null,
      guestWifiDurationMinutes: Number.isFinite(guestDurNum) ? guestDurNum : null,
      wpsEnabled: wpsRaw !== undefined ? wpsRaw === '1' || wpsRaw.toLowerCase() === 'true' : null,
      macFilterMode: macFilterMap['Mode'] || macFilterMap['FilterMode'] || macFilterMap['macFilterMode'] || null,
      macFilterList: parseMacFilterList(macFilterBody, macFilterMap),
    };
  },
};
