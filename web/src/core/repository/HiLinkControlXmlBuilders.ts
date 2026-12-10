import { HuaweiXmlCodec } from '../hilink/HuaweiXmlCodec';

export const HiLinkControlXmlBuilders = {
  buildSetActiveApnXml(profileId: string): string {
    return HuaweiXmlCodec.buildRequestXml({
      SetDefault: profileId,
      Delete: '0',
      Modify: '0',
      CurrentProfile: profileId,
    });
  },

  buildRegisterPlmnXml(modeManual: boolean, numeric?: string | null, rat?: string | null): string {
    return HuaweiXmlCodec.buildRequestXml({
      Mode: modeManual ? '1' : '0',
      Plmn: modeManual ? (numeric || '').trim() : '',
      Rat: modeManual ? (rat || '').trim() || '7' : '',
    });
  },

  buildMultiBasicSettingsXml(ssids: Array<Record<string, string>>): string {
    let xml = '<?xml version="1.0" encoding="UTF-8"?><request><Ssids>';
    for (const block of ssids) {
      xml += '<Ssid>';
      for (const [k, v] of Object.entries(block)) {
        if (k.trim()) {
          const safe = HuaweiXmlCodec.sanitizeTagName(k);
          xml += `<${safe}>${HuaweiXmlCodec.escapeXml(v)}</${safe}>`;
        }
      }
      xml += '</Ssid>';
    }
    xml += '</Ssids><WifiRestart>1</WifiRestart></request>';
    return xml;
  },

  buildGuestTimeSettingXml(durationHours: number, existingFields: Record<string, string> = {}): string {
    const fields: Record<string, string> = { ...existingFields };
    if ('WifiGuestTime' in fields) {
      fields['WifiGuestTime'] = String(durationHours);
    } else if ('guesttime' in fields) {
      fields['guesttime'] = String(durationHours);
    } else {
      fields['Duration'] = String(durationHours);
    }
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildRepeaterConnectXml(
    ssid: string,
    mac?: string | null,
    securityMode?: string | null,
    password?: string | null
  ): string {
    let xml = '<?xml version="1.0" encoding="UTF-8"?><request><AP>';
    xml += `<WifiSsid>${HuaweiXmlCodec.escapeXml(ssid)}</WifiSsid>`;
    if (mac && mac.trim()) {
      xml += `<WifiMac>${HuaweiXmlCodec.escapeXml(mac.trim())}</WifiMac>`;
    }
    const auth = securityMode?.trim() ? securityMode.trim() : !password ? 'NONE' : 'WPA2PSK';
    xml += `<WifiAuthmode>${HuaweiXmlCodec.escapeXml(auth)}</WifiAuthmode>`;
    if (password && password.length > 0) {
      xml += `<WifiWpapsk>${HuaweiXmlCodec.escapeXml(password)}</WifiWpapsk>`;
    }
    xml += '<WifiStatus>1</WifiStatus></AP></request>';
    return xml;
  },

  buildMacFilterExXml(modeCode: string, macList: string[]): string {
    const cleanMacs = Array.from(
      new Set(macList.map((m) => m.trim().toUpperCase()).filter(Boolean))
    ).slice(0, 16);
    let xml = '<?xml version="1.0" encoding="UTF-8"?><request><Ssids><Ssid>';
    xml += '<Index>0</Index>';
    xml += `<WifiMacFilterStatus>${HuaweiXmlCodec.escapeXml(modeCode)}</WifiMacFilterStatus>`;
    cleanMacs.forEach((mac, idx) => {
      xml += `<WifiMacFilterMac${idx}>${HuaweiXmlCodec.escapeXml(mac)}</WifiMacFilterMac${idx}>`;
    });
    xml += '</Ssid></Ssids></request>';
    return xml;
  },

  buildTrafficStartDateXml(
    startDay: number,
    dataLimit: string,
    monthThresholdPercent: number,
    turnOffDataOnLimit: boolean
  ): string {
    const day = Math.min(31, Math.max(1, Math.round(startDay)));
    const thresh = Math.min(100, Math.max(1, Math.round(monthThresholdPercent)));
    return HuaweiXmlCodec.buildRequestXml({
      StartDay: String(day),
      DataLimit: dataLimit.trim() || '0',
      MonthThreshold: String(thresh),
      turnoffdataswitch: turnOffDataOnLimit ? '1' : '0',
    });
  },

  buildDeviceControlXml(controlCode: number): string {
    return HuaweiXmlCodec.buildRequestXml({ Control: String(controlCode) });
  },

  buildTimeRebootXml(
    enabled: boolean,
    time: string,
    intervalDays?: number,
    existingFields: Record<string, string> = {}
  ): string {
    const fields: Record<string, string> = { ...existingFields };
    const flag = enabled ? '1' : '0';
    if ('Enable' in fields) fields['Enable'] = flag;
    else fields['TimeRebootSwitch'] = flag;

    if ('Time' in fields) fields['Time'] = time;
    else fields['RestartTime'] = time;

    if (intervalDays !== undefined) {
      if ('Interval' in fields) fields['Interval'] = String(intervalDays);
      else if ('Days' in fields) fields['Days'] = String(intervalDays);
      else fields['Interval'] = String(intervalDays);
    }
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildSmsListXml(boxType: number, pageIndex = 1, readCount = 20): string {
    return HuaweiXmlCodec.buildRequestXml({
      PageIndex: String(pageIndex),
      ReadCount: String(readCount),
      BoxType: String(boxType),
      SortType: '0',
      Ascending: '0',
      UnreadPreferred: '0',
    });
  },

  buildMarkSmsReadXml(index: string): string {
    return HuaweiXmlCodec.buildRequestXml({ Index: index.trim() });
  },

  buildDeleteSmsXml(index: string): string {
    return HuaweiXmlCodec.buildRequestXml({ Index: index.trim() });
  },

  buildSendSmsXml(phone: string, content: string, dateFormatted: string): string {
    return (
      '<?xml version="1.0" encoding="UTF-8"?><request>' +
      '<Index>-1</Index>' +
      `<Phones><Phone>${HuaweiXmlCodec.escapeXml(phone.trim())}</Phone></Phones>` +
      '<Sca></Sca>' +
      `<Content>${HuaweiXmlCodec.escapeXml(content)}</Content>` +
      `<Length>${content.length}</Length>` +
      '<Reserved>1</Reserved>' +
      `<Date>${HuaweiXmlCodec.escapeXml(dateFormatted)}</Date>` +
      '</request>'
    );
  },

  buildPingXml(host: string, count = 4, timeoutMs = 4000, packetSize = 56): string {
    return HuaweiXmlCodec.buildRequestXml({
      Host: host.trim(),
      Timeout: String(timeoutMs),
      PacketSize: String(packetSize),
      Count: String(count),
    });
  },

  buildTracerouteXml(host: string, maxHops = 30, timeoutMs = 4000): string {
    return HuaweiXmlCodec.buildRequestXml({
      Host: host.trim(),
      MaxHopCount: String(maxHops),
      Timeout: String(timeoutMs),
    });
  },

  buildDhcpSettingsXml(enabled: boolean, existingFields: Record<string, string> = {}): string {
    return HuaweiXmlCodec.buildRequestXml({
      ...existingFields,
      DhcpStatus: enabled ? '1' : '0',
    });
  },

  buildFirewallSwitchXml(enabled: boolean, existingFields: Record<string, string> = {}): string {
    const flag = enabled ? '1' : '0';
    const fields: Record<string, string> = { ...existingFields };
    if ('firewall_enable' in fields) fields['firewall_enable'] = flag;
    else fields['FirewallMainSwitch'] = flag;
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildDmzXml(enabled: boolean, ipAddress: string, existingFields: Record<string, string> = {}): string {
    return HuaweiXmlCodec.buildRequestXml({
      ...existingFields,
      DmzStatus: enabled ? '1' : '0',
      DmzIPAddress: ipAddress.trim(),
    });
  },

  buildUpnpXml(enabled: boolean, existingFields: Record<string, string> = {}): string {
    return HuaweiXmlCodec.buildRequestXml({
      ...existingFields,
      UpnpStatus: enabled ? '1' : '0',
    });
  },

  buildWifiSecuritySettingsXml(
    channel: string,
    wifiMode: string,
    existingFields: Record<string, string> = {}
  ): string {
    return HuaweiXmlCodec.buildRequestXml({
      ...existingFields,
      WifiChannel: channel.trim() || '0',
      WifiMode: wifiMode.trim() || '802.11b/g/n',
    });
  },

  buildWpsSwitchXml(enabled: boolean, existingFields: Record<string, string> = {}): string {
    const flag = enabled ? '1' : '0';
    const fields: Record<string, string> = { ...existingFields };
    if ('WPSEnable' in fields) fields['WPSEnable'] = flag;
    else fields['WpsEnable'] = flag;
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildAdminPasswordXml(currentPassword: string, newPassword: string): string {
    return HuaweiXmlCodec.buildRequestXml({
      CurrentPassword: currentPassword,
      NewPassword: newPassword,
    });
  },

  buildPinOperateXml(
    operateType: number,
    currentPin?: string | null,
    newPin?: string | null,
    puk?: string | null
  ): string {
    return HuaweiXmlCodec.buildRequestXml({
      OperateType: String(operateType),
      CurrentPin: (currentPin || '').trim(),
      NewPin: (newPin || '').trim(),
      Puk: (puk || '').trim(),
    });
  },

  buildNetModeXml(networkMode: string, networkBand?: string | null, lteBand = '7fffffffffffffff'): string {
    return HuaweiXmlCodec.buildRequestXml({
      NetworkMode: networkMode,
      NetworkBand: networkBand?.trim() || '3FFFFFFF',
      LTEBand: lteBand,
    });
  },

  buildConnectModeXml(
    autoConnect: boolean,
    idleTimeoutMinutes: number | null | undefined,
    existingFields: Record<string, string> = {}
  ): string {
    const fields: Record<string, string> = { ...existingFields };
    const flag = autoConnect ? '1' : '0';
    if ('ConnectMode' in fields && !('AutoConnect' in fields)) {
      fields['ConnectMode'] = flag;
    } else {
      fields['AutoConnect'] = flag;
    }
    if (idleTimeoutMinutes !== null && idleTimeoutMinutes !== undefined) {
      if ('IdleTimeout' in fields && !('IdleTime' in fields)) {
        fields['IdleTimeout'] = String(idleTimeoutMinutes);
      } else {
        fields['IdleTime'] = String(idleTimeoutMinutes);
      }
    }
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildHandoverSettingXml(
    enabled: boolean,
    priority?: string | null,
    existingFields: Record<string, string> = {}
  ): string {
    const fields: Record<string, string> = {
      ...existingFields,
      HandoverEnable: enabled ? '1' : '0',
    };
    if (priority && priority.trim()) fields['Priority'] = priority.trim();
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildWpsApPinXml(pin: string, existingFields: Record<string, string> = {}): string {
    return HuaweiXmlCodec.buildRequestXml({
      ...existingFields,
      WpsApPin: pin.trim(),
    });
  },

  buildNatXml(natType: string, existingFields: Record<string, string> = {}): string {
    const fields: Record<string, string> = { ...existingFields };
    if ('NATType' in fields && !('NatType' in fields)) fields['NATType'] = natType.trim();
    else fields['NatType'] = natType.trim();
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildSipXml(enabled: boolean, existingFields: Record<string, string> = {}): string {
    const flag = enabled ? '1' : '0';
    const fields: Record<string, string> = { ...existingFields };
    if ('SipAlg' in fields && !('SipAlgEnable' in fields)) fields['SipAlg'] = flag;
    else fields['SipAlgEnable'] = flag;
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildHttpsRemoteXml(enabled: boolean, existingFields: Record<string, string> = {}): string {
    const flag = enabled ? '1' : '0';
    const fields: Record<string, string> = { ...existingFields };
    if ('RemoteHttps' in fields && !('HttpsRemoteEnable' in fields)) fields['RemoteHttps'] = flag;
    else fields['HttpsRemoteEnable'] = flag;
    return HuaweiXmlCodec.buildRequestXml(fields);
  },

  buildLedXml(enabled: boolean, existingFields: Record<string, string> = {}): string {
    const flag = enabled ? '1' : '0';
    const fields: Record<string, string> = { ...existingFields };
    if ('LedStatus' in fields && !('LedEnable' in fields)) fields['LedStatus'] = flag;
    else fields['LedEnable'] = flag;
    return HuaweiXmlCodec.buildRequestXml(fields);
  },
};
