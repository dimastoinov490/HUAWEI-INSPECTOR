import { type HiLinkHttpResponse, isSuccessfulPayload } from '../hilink/HuaweiHiLinkClient';
import { HuaweiPayloadParser } from '../hilink/HuaweiPayloadParser';
import {
  ConfidenceStatus,
  type DeviceIdentityInfo,
  ProvenanceTag,
  type VerifiedField,
} from '../models/diagnosticModels';

function pickFirst(
  candidates: Array<[string, Record<string, string>]>
): [string, string] | null {
  for (const [key, map] of candidates) {
    const lowerKey = key.toLowerCase();
    for (const [k, v] of Object.entries(map)) {
      if (k.toLowerCase() === lowerKey && v.trim()) {
        return [k, v];
      }
    }
  }
  return null;
}

export const DeviceInformationRepository = {
  parseDeviceInformation(
    responses: Record<string, HiLinkHttpResponse>,
    fallbackInfo: DeviceIdentityInfo,
    isAuthenticated: boolean
  ): DeviceIdentityInfo {
    const getBody = (path: string) =>
      isSuccessfulPayload(responses[path]) ? responses[path].body : null;

    const basicMap = HuaweiPayloadParser.parseFlatFields(getBody('/api/device/basic_information'));
    const fullMap = HuaweiPayloadParser.parseFlatFields(getBody('/api/device/information'));
    const sysDevMap = HuaweiPayloadParser.parseFlatFields(getBody('/api/system/deviceinfo'));
    const featureMap = HuaweiPayloadParser.parseFlatFields(getBody('/api/device/feature-switch'));
    const moduleMap = HuaweiPayloadParser.parseFlatFields(getBody('/api/global/module-switch'));
    const configMap = HuaweiPayloadParser.parseFlatFields(getBody('/config/device/config.xml'));

    const authNote = !isAuthenticated
      ? 'Требуется вход администратора'
      : 'Не предоставляется прошивкой';

    const unavail = (label: string, note = authNote): VerifiedField => ({
      label,
      value: null,
      source: note,
      confidence: ConfidenceStatus.UNAVAILABLE,
      provenance: ProvenanceTag.NOT_ESTABLISHED,
    });

    const modelMatch = pickFirst([
      ['DeviceName', fullMap],
      ['deviceName', fullMap],
      ['devicename', basicMap],
      ['DeviceName', sysDevMap],
      ['model', configMap],
      ['devicename', configMap],
    ]);
    const model: VerifiedField = modelMatch
      ? {
          label: 'Модель роутера',
          value: modelMatch[1],
          source: `HiLink API (${modelMatch[0]})`,
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : fallbackInfo.model;

    const mfgMatch = pickFirst([
      ['Manufacturer', fullMap],
      ['manufacturer', basicMap],
      ['VendorName', fullMap],
      ['Manufacturer', sysDevMap],
    ]);
    const hasDeviceApi =
      Object.keys(basicMap).length > 0 ||
      Object.keys(fullMap).length > 0 ||
      Object.keys(sysDevMap).length > 0;
    const manufacturer: VerifiedField = mfgMatch
      ? {
          label: 'Производитель',
          value: mfgMatch[1],
          source: `HiLink API (${mfgMatch[0]})`,
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : hasDeviceApi
        ? {
            label: 'Производитель',
            value: 'Huawei',
            source: 'Подтверждённый HiLink API',
            confidence: ConfidenceStatus.CONFIRMED,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : fallbackInfo.manufacturer;

    const hwMatch = pickFirst([
      ['HardwareVersion', fullMap],
      ['hardWareVersion', fullMap],
      ['HardwareVersion', basicMap],
      ['HardwareVersion', sysDevMap],
      ['hwversion', configMap],
    ]);
    const hardwareVersion: VerifiedField = hwMatch
      ? {
          label: 'Аппаратная ревизия',
          value: hwMatch[1],
          source: `HiLink API (${hwMatch[0]})`,
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : fallbackInfo.hardwareVersion;

    const fwMatch = pickFirst([
      ['SoftwareVersion', fullMap],
      ['softWareVersion', fullMap],
      ['SoftwareVersion', basicMap],
      ['SoftwareVersion', sysDevMap],
      ['softwareversion', configMap],
    ]);
    const firmwareVersion: VerifiedField = fwMatch
      ? {
          label: 'Версия прошивки',
          value: fwMatch[1],
          source: `HiLink API (${fwMatch[0]})`,
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : fallbackInfo.firmwareVersion;

    const webUiMatch = pickFirst([
      ['WebUIVersion', fullMap],
      ['webUIVersion', fullMap],
      ['WebUIVersion', basicMap],
      ['WebUIVersion', sysDevMap],
      ['webui', configMap],
    ]);
    const webUiVersion: VerifiedField = webUiMatch
      ? {
          label: 'Версия WebUI',
          value: webUiMatch[1],
          source: `HiLink API (${webUiMatch[0]})`,
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : fallbackInfo.webUiVersion;

    const imeiValue = pickFirst([
      ['Imei', fullMap],
      ['IMEI', fullMap],
      ['imei', fullMap],
      ['imei', basicMap],
      ['Imei', sysDevMap],
    ])?.[1];
    const imei = imeiValue
      ? {
          label: 'IMEI',
          value: imeiValue,
          source: 'HiLink Device API',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : unavail('IMEI');

    const imsiValue = pickFirst([
      ['Imsi', fullMap],
      ['imsi', fullMap],
      ['IMSI', fullMap],
      ['Imsi', basicMap],
      ['Imsi', sysDevMap],
    ])?.[1];
    const imsi = imsiValue
      ? {
          label: 'IMSI',
          value: imsiValue,
          source: 'HiLink Device API',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : unavail('IMSI');

    const iccidValue = pickFirst([
      ['Iccid', fullMap],
      ['iccid', fullMap],
      ['ICCID', fullMap],
      ['Iccid', basicMap],
      ['Iccid', sysDevMap],
    ])?.[1];
    const iccid = iccidValue
      ? {
          label: 'ICCID',
          value: iccidValue,
          source: 'HiLink Device API',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : unavail('ICCID');

    const tempValue = pickFirst([
      ['Temperature', fullMap],
      ['temperature', fullMap],
      ['DeviceTemperature', fullMap],
      ['devicetemperature', fullMap],
      ['Temperature', basicMap],
      ['Temperature', sysDevMap],
      ['Temp', fullMap],
    ])?.[1];
    const temperature = tempValue
      ? {
          label: 'Температура',
          value: tempValue,
          source: 'HiLink Device API',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : unavail('Температура');

    const serialValue = pickFirst([
      ['SerialNumber', fullMap],
      ['serialNumber', fullMap],
      ['sn', fullMap],
      ['Serial', basicMap],
      ['SerialNumber', sysDevMap],
    ])?.[1];
    const serialNumber = serialValue
      ? {
          label: 'Серийный номер',
          value: serialValue,
          source: 'HiLink Device API',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : unavail('Серийный номер');

    const idParts = [
      pickFirst([
        ['ProductFamily', basicMap],
        ['ProductFamily', fullMap],
      ])?.[1]
        ? `Family: ${pickFirst([
            ['ProductFamily', basicMap],
            ['ProductFamily', fullMap],
          ])![1]}`
        : null,
      pickFirst([
        ['classify', basicMap],
        ['Classify', fullMap],
      ])?.[1]
        ? `Class: ${pickFirst([
            ['classify', basicMap],
            ['Classify', fullMap],
          ])![1]}`
        : null,
      pickFirst([
        ['workmode', basicMap],
        ['WorkMode', fullMap],
      ])?.[1]
        ? `Mode: ${pickFirst([
            ['workmode', basicMap],
            ['WorkMode', fullMap],
          ])![1]}`
        : null,
    ].filter(Boolean) as string[];

    const deviceIdentifiers: VerifiedField =
      idParts.length > 0
        ? {
            label: 'Идентификаторы устройства',
            value: idParts.join(' • '),
            source: 'HiLink Device API',
            confidence: ConfidenceStatus.CONFIRMED,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : fallbackInfo.deviceIdentifiers;

    const platformParts = Array.from(
      new Set(
        [
          pickFirst([
            ['SpreadName', fullMap],
            ['SpreadName', sysDevMap],
          ])?.[1],
          pickFirst([
            ['MacAddress1', fullMap],
            ['macAddress1', fullMap],
          ])?.[1]
            ? `MAC: ${pickFirst([
                ['MacAddress1', fullMap],
                ['macAddress1', fullMap],
              ])![1]}`
            : null,
          pickFirst([
            ['DeviceType', fullMap],
            ['DeviceType', sysDevMap],
          ])?.[1]
            ? `Type: ${pickFirst([
                ['DeviceType', fullMap],
                ['DeviceType', sysDevMap],
              ])![1]}`
            : null,
          fallbackInfo.platformInfo.value,
        ].filter(Boolean) as string[]
      )
    );
    const hasPlatformApi = Object.keys(fullMap).length > 0 || Object.keys(sysDevMap).length > 0;
    const platformInfo: VerifiedField =
      platformParts.length > 0
        ? {
            label: 'Аппаратная платформа',
            value: platformParts.join(' • '),
            source: hasPlatformApi ? 'HiLink Device API' : fallbackInfo.platformInfo.source,
            confidence: hasPlatformApi ? ConfidenceStatus.CONFIRMED : fallbackInfo.platformInfo.confidence,
            provenance: hasPlatformApi
              ? ProvenanceTag.CONFIRMED_ON_ROUTER
              : fallbackInfo.platformInfo.provenance,
          }
        : fallbackInfo.platformInfo;

    const combinedSwitches = { ...featureMap, ...moduleMap };
    const enabledFeatures = Object.entries(combinedSwitches)
      .filter(([, v]) => v === '1' || v.toLowerCase() === 'true')
      .map(([k]) => k);
    const featureSummary: VerifiedField =
      Object.keys(combinedSwitches).length > 0
        ? {
            label: 'Поддерживаемые функции',
            value:
              enabledFeatures.length > 0
                ? enabledFeatures.slice(0, 12).join(', ')
                : `Параметров: ${Object.keys(combinedSwitches).length}`,
            source: 'HiLink feature/module switch API',
            confidence: ConfidenceStatus.CONFIRMED,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : unavail('Поддерживаемые функции');

    const extraAttributes: Record<string, string> = {};
    for (const key of [
      'Imsi',
      'Iccid',
      'Msisdn',
      'Temperature',
      'MacAddress1',
      'MacAddress2',
      'supportmode',
      'supportMode',
      'ProductFamily',
      'workmode',
      'upTime',
      'uptime',
    ]) {
      const found = pickFirst([
        [key, fullMap],
        [key, basicMap],
        [key, sysDevMap],
      ]);
      if (found && !(key in extraAttributes)) {
        extraAttributes[key] = found[1];
      }
    }

    const timeRebootMap = HuaweiPayloadParser.parseFlatFields(getBody('/api/diagnosis/time_reboot'));
    if (Object.keys(timeRebootMap).length > 0) {
      extraAttributes['Автоперезагрузка'] = Object.entries(timeRebootMap)
        .map(([k, v]) => `${k}=${v}`)
        .join(', ');
    }
    const smsMap = HuaweiPayloadParser.parseFlatFields(getBody('/api/sms/sms-count'));
    const smsUnread = Object.entries(smsMap).find(([k]) => k.toLowerCase() === 'localunread')?.[1];
    const smsInbox = Object.entries(smsMap).find(([k]) => k.toLowerCase() === 'localinbox')?.[1];
    if (smsUnread || smsInbox) {
      extraAttributes['SMS'] = `Непрочитанных: ${smsUnread ?? '—'} / Входящих: ${smsInbox ?? '—'}`;
    }

    const overallDetectionStatus =
      model.confidence === ConfidenceStatus.CONFIRMED &&
      firmwareVersion.confidence === ConfidenceStatus.CONFIRMED
        ? `Подтверждено: ${model.value} (${firmwareVersion.value})`
        : model.value
          ? `Устройство: ${model.value}`
          : fallbackInfo.overallDetectionStatus;

    return {
      model,
      hardwareVersion,
      firmwareVersion,
      webUiVersion,
      manufacturer,
      imei,
      imsi,
      iccid,
      temperature,
      serialNumber,
      deviceIdentifiers,
      platformInfo,
      featureSummary,
      extraAttributes,
      overallDetectionStatus,
    };
  },
};
