import {
  ConfidenceStatus,
  type DeviceIdentityInfo,
  type HtmlInspectionSummary,
  type HttpHeaderEntry,
  ProvenanceTag,
  type VerifiedField,
} from '../models/diagnosticModels';

const TITLE_REGEX = /<title[^>]*>([\s\S]*?)<\/title>/i;
const META_REGEX = /<meta\s+([^>]+)>/gi;
const SCRIPT_SRC_REGEX = /<script[^>]+src=["']([^"']+)["']/gi;
const LINK_HREF_REGEX = /<link[^>]+href=["']([^"']+)["']/gi;
const ATTR_NAME_REGEX = /name=["']([^"']+)["']/i;
const ATTR_PROP_REGEX = /property=["']([^"']+)["']/i;
const ATTR_CONTENT_REGEX = /content=["']([^"']*)["']/i;

const HUAWEI_MODEL_REGEX = /\b(E\d{4}[a-zA-Z0-9-]*|B\d{3}[a-zA-Z0-9-]*|H\d{3}[a-zA-Z0-9-]*|HG\d{3,4}[a-zA-Z0-9-]*)\b/g;
const FIRMWARE_HINT_REGEX = /(?:SoftwareVersion|firmware[_\s-]?version|ver|swver)["'\s:=<>]{1,6}([0-9]{2}\.[0-9]{3}\.[0-9]{2}\.[0-9]{2}\.[0-9]{2,4})/i;
const WEBUI_HINT_REGEX = /(?:WebUIVersion|webui[_\s-]?version|uiver)["'\s:=<>]{1,6}([0-9]{2}\.[0-9]{3}\.[0-9]{2}\.[0-9]{2}\.[0-9]{2,4})/i;
const API_HINT_REGEX = /\/api\/[a-zA-Z0-9_\-/]+/g;

function isHuaweiByHeadersOrUrl(headers: HttpHeaderEntry[], finalUrl?: string | null): boolean {
  const urlMatch =
    Boolean(finalUrl && (/\/html\/home\.html/i.test(finalUrl) || /\/html\/index\.html/i.test(finalUrl)));
  const headerMatch = headers.some(
    (h) => /huawei|hilink/i.test(h.value)
  );
  return urlMatch || headerMatch;
}

export const HtmlMetadataParser = {
  parseHtml(
    html: string | null | undefined,
    sourceUrl: string,
    headers: HttpHeaderEntry[] = []
  ): HtmlInspectionSummary {
    const serverHeader =
      headers.find((h) => h.name.toLowerCase() === 'server')?.value ?? null;

    if (!html || !html.trim()) {
      return {
        sourceUrl,
        title: null,
        serverHeader,
        isHuaweiWebUi: isHuaweiByHeadersOrUrl(headers, sourceUrl),
        metaTags: [],
        scriptSrcs: [],
        linkRefs: [],
        inlineApiHints: [],
        firmwareVersionHints: [],
        rawHtmlPreview: null,
      };
    }

    const titleMatch = TITLE_REGEX.exec(html);
    const title = titleMatch?.[1]?.replace(/\s+/g, ' ').trim() || null;

    const metaTags: Array<{ name: string; content: string }> = [];
    let metaMatch: RegExpExecArray | null;
    META_REGEX.lastIndex = 0;
    while ((metaMatch = META_REGEX.exec(html)) !== null) {
      const attrs = metaMatch[1];
      const key =
        ATTR_NAME_REGEX.exec(attrs)?.[1] || ATTR_PROP_REGEX.exec(attrs)?.[1];
      const content = ATTR_CONTENT_REGEX.exec(attrs)?.[1];
      if (key && content !== undefined) {
        metaTags.push({ name: key.trim(), content: content.trim() });
      }
    }

    const scriptsSet = new Set<string>();
    let scriptMatch: RegExpExecArray | null;
    SCRIPT_SRC_REGEX.lastIndex = 0;
    while ((scriptMatch = SCRIPT_SRC_REGEX.exec(html)) !== null) {
      const src = scriptMatch[1]?.trim();
      if (src) scriptsSet.add(src);
      if (scriptsSet.size >= 20) break;
    }

    const linkSet = new Set<string>();
    let linkMatch: RegExpExecArray | null;
    LINK_HREF_REGEX.lastIndex = 0;
    while ((linkMatch = LINK_HREF_REGEX.exec(html)) !== null) {
      const href = linkMatch[1]?.trim();
      if (href) linkSet.add(href);
      if (linkSet.size >= 15) break;
    }

    const apiHintsSet = new Set<string>();
    let apiMatch: RegExpExecArray | null;
    API_HINT_REGEX.lastIndex = 0;
    while ((apiMatch = API_HINT_REGEX.exec(html)) !== null) {
      apiHintsSet.add(apiMatch[0]);
      if (apiHintsSet.size >= 20) break;
    }

    const fwHints: string[] = [];
    const fwM = FIRMWARE_HINT_REGEX.exec(html);
    if (fwM?.[1]) fwHints.push(fwM[1]);
    const uiM = WEBUI_HINT_REGEX.exec(html);
    if (uiM?.[1]) fwHints.push(`WebUI ${uiM[1]}`);

    const lowerHtml = html.toLowerCase();
    const isHuawei =
      isHuaweiByHeadersOrUrl(headers, sourceUrl) ||
      ['huawei', 'mobile wifi', 'hilink', '/html/home.html', '/api/webserver/', 'csrf_token', 'balong', 'emui'].some(
        (m) => lowerHtml.includes(m)
      );

    const preview = html.trim().replace(/\r\n/g, '\n').slice(0, 1400) || null;

    return {
      sourceUrl,
      title,
      serverHeader,
      isHuaweiWebUi: isHuawei,
      metaTags,
      scriptSrcs: Array.from(scriptsSet),
      linkRefs: Array.from(linkSet),
      inlineApiHints: Array.from(apiHintsSet),
      firmwareVersionHints: fwHints,
      rawHtmlPreview: preview,
    };
  },

  parseXmlTag(xml: string | null | undefined, tagName: string): string | null {
    if (!xml || !xml.trim()) return null;
    const regex = new RegExp(`<${tagName}>\\s*([^<]+?)\\s*</${tagName}>`, 'i');
    const match = regex.exec(xml);
    return match?.[1]?.trim() || null;
  },

  hasHiLinkXmlError(xml: string | null | undefined): boolean {
    if (!xml || !xml.trim()) return false;
    return /<error>/i.test(xml) && /<code>/i.test(xml);
  },

  extractHiLinkErrorCode(xml: string | null | undefined): string | null {
    if (!this.hasHiLinkXmlError(xml)) return null;
    return this.parseXmlTag(xml, 'code');
  },

  buildDeviceIdentityInfo(params: {
    html?: string | null;
    htmlResult?: HtmlInspectionSummary | null;
    headers: HttpHeaderEntry[];
    finalUrl?: string | null;
    basicInfoXml?: string | null;
    configXml?: string | null;
    basicInfoBlockedReason?: string | null;
  }): DeviceIdentityInfo {
    const { html, htmlResult, headers, finalUrl, basicInfoXml, configXml, basicInfoBlockedReason } = params;
    const xmlValid = Boolean(basicInfoXml && !this.hasHiLinkXmlError(basicInfoXml));
    const cfgValid = Boolean(configXml && !this.hasHiLinkXmlError(configXml));

    const xmlModel = xmlValid ? this.parseXmlTag(basicInfoXml, 'devicename') : null;
    const cfgModel = cfgValid
      ? this.parseXmlTag(configXml, 'devicename') || this.parseXmlTag(configXml, 'model')
      : null;
    const titleModelMatch = htmlResult?.title ? new RegExp(HUAWEI_MODEL_REGEX.source).exec(htmlResult.title)?.[1] : null;
    const htmlModelMatch = html ? new RegExp(HUAWEI_MODEL_REGEX.source).exec(html)?.[1] : null;
    const htmlModel = titleModelMatch || htmlModelMatch;

    const unavailable = (label: string, source = 'Не получено'): VerifiedField => ({
      label,
      value: null,
      source,
      confidence: ConfidenceStatus.UNAVAILABLE,
      provenance: ProvenanceTag.NOT_ESTABLISHED,
    });

    const model: VerifiedField = xmlModel
      ? {
          label: 'Модель роутера',
          value: xmlModel,
          source: 'GET /api/device/basic_information (<devicename>)',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : cfgModel
        ? {
            label: 'Модель роутера',
            value: cfgModel,
            source: 'GET /config/device/config.xml',
            confidence: ConfidenceStatus.CONFIRMED,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : htmlModel
          ? {
              label: 'Модель роутера',
              value: htmlModel,
              source: 'HTML/Title WebUI',
              confidence: ConfidenceStatus.HEURISTIC,
              provenance: ProvenanceTag.HYPOTHESIS,
            }
          : basicInfoBlockedReason
            ? unavailable('Модель роутера', basicInfoBlockedReason)
            : unavailable('Модель роутера', 'Не найдена в публичном HTML и заголовках');

    const xmlHw = xmlValid ? this.parseXmlTag(basicInfoXml, 'HardwareVersion') : null;
    const cfgHw = cfgValid
      ? this.parseXmlTag(configXml, 'HardwareVersion') || this.parseXmlTag(configXml, 'hwversion')
      : null;
    const hardwareVersion: VerifiedField = xmlHw
      ? {
          label: 'Аппаратная ревизия',
          value: xmlHw,
          source: 'GET /api/device/basic_information (<HardwareVersion>)',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : cfgHw
        ? {
            label: 'Аппаратная ревизия',
            value: cfgHw,
            source: 'GET /config/device/config.xml',
            confidence: ConfidenceStatus.CONFIRMED,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : basicInfoBlockedReason
          ? unavailable('Аппаратная ревизия', basicInfoBlockedReason)
          : unavailable('Аппаратная ревизия', 'Не публикуется на главной странице');

    const xmlFw = xmlValid ? this.parseXmlTag(basicInfoXml, 'SoftwareVersion') : null;
    const cfgFw = cfgValid
      ? this.parseXmlTag(configXml, 'SoftwareVersion') || this.parseXmlTag(configXml, 'softwareversion')
      : null;
    const htmlFw = html ? FIRMWARE_HINT_REGEX.exec(html)?.[1] || null : null;
    const firmwareVersion: VerifiedField = xmlFw
      ? {
          label: 'Версия прошивки',
          value: xmlFw,
          source: 'GET /api/device/basic_information (<SoftwareVersion>)',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : cfgFw
        ? {
            label: 'Версия прошивки',
            value: cfgFw,
            source: 'GET /config/device/config.xml',
            confidence: ConfidenceStatus.CONFIRMED,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : htmlFw
          ? {
              label: 'Версия прошивки',
              value: htmlFw,
              source: 'HTML/JS WebUI',
              confidence: ConfidenceStatus.HEURISTIC,
              provenance: ProvenanceTag.HYPOTHESIS,
            }
          : basicInfoBlockedReason
            ? unavailable('Версия прошивки', basicInfoBlockedReason)
            : unavailable('Версия прошивки', 'Не найдена без авторизованного API');

    const xmlWebUi = xmlValid ? this.parseXmlTag(basicInfoXml, 'WebUIVersion') : null;
    const cfgWebUi = cfgValid
      ? this.parseXmlTag(configXml, 'WebUIVersion') || this.parseXmlTag(configXml, 'webui')
      : null;
    const htmlWebUi = html ? WEBUI_HINT_REGEX.exec(html)?.[1] || null : null;
    const webUiVersion: VerifiedField = xmlWebUi
      ? {
          label: 'Версия WebUI',
          value: xmlWebUi,
          source: 'GET /api/device/basic_information (<WebUIVersion>)',
          confidence: ConfidenceStatus.CONFIRMED,
          provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
        }
      : cfgWebUi
        ? {
            label: 'Версия WebUI',
            value: cfgWebUi,
            source: 'GET /config/device/config.xml',
            confidence: ConfidenceStatus.CONFIRMED,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : htmlWebUi
          ? {
              label: 'Версия WebUI',
              value: htmlWebUi,
              source: 'HTML/JS WebUI',
              confidence: ConfidenceStatus.HEURISTIC,
              provenance: ProvenanceTag.HYPOTHESIS,
            }
          : htmlResult?.isHuaweiWebUi
            ? {
                label: 'Версия WebUI',
                value: 'Huawei HiLink WebUI (версия не раскрыта)',
                source: finalUrl || 'HTML WebUI',
                confidence: ConfidenceStatus.HEURISTIC,
                provenance: ProvenanceTag.HYPOTHESIS,
              }
            : unavailable('Версия WebUI');

    const serverHeader = headers.find((h) => h.name.toLowerCase() === 'server')?.value || null;
    const manufacturer: VerifiedField =
      xmlValid || htmlResult?.isHuaweiWebUi
        ? {
            label: 'Производитель',
            value: 'Huawei',
            source: xmlValid ? 'HiLink XML API' : 'Сигнатуры WebUI / заголовки',
            confidence: xmlValid ? ConfidenceStatus.CONFIRMED : ConfidenceStatus.HEURISTIC,
            provenance: xmlValid ? ProvenanceTag.CONFIRMED_ON_ROUTER : ProvenanceTag.HYPOTHESIS,
          }
        : serverHeader
          ? {
              label: 'Производитель',
              value: `Не подтверждён (Server: ${serverHeader})`,
              source: 'HTTP Header: Server',
              confidence: ConfidenceStatus.HEURISTIC,
              provenance: ProvenanceTag.HYPOTHESIS,
            }
          : unavailable('Производитель');

    const productFamily = xmlValid ? this.parseXmlTag(basicInfoXml, 'ProductFamily') : null;
    const classify = xmlValid ? this.parseXmlTag(basicInfoXml, 'classify') : null;
    const workMode = xmlValid ? this.parseXmlTag(basicInfoXml, 'workmode') : null;
    const idParts = [
      productFamily ? `Family: ${productFamily}` : null,
      classify ? `Class: ${classify}` : null,
      workMode ? `Mode: ${workMode}` : null,
    ].filter(Boolean) as string[];

    const deviceIdentifiers: VerifiedField =
      idParts.length > 0
        ? {
            label: 'Идентификаторы устройства',
            value: idParts.join(' • '),
            source: 'GET /api/device/basic_information',
            confidence: ConfidenceStatus.CONFIRMED,
            provenance: ProvenanceTag.CONFIRMED_ON_ROUTER,
          }
        : basicInfoBlockedReason
          ? unavailable('Идентификаторы устройства', basicInfoBlockedReason)
          : unavailable('Идентификаторы устройства', 'IMEI/Serial требуют авторизованный доступ');

    const platformHints: string[] = [];
    if (serverHeader) platformHints.push(`HTTP Server: ${serverHeader}`);
    if (finalUrl && /\/html\/home\.html/i.test(finalUrl)) platformHints.push('HiLink WebUI');
    if (html && /balong/i.test(html)) platformHints.push('Упоминание Balong');
    const platformInfo: VerifiedField =
      platformHints.length > 0
        ? {
            label: 'Сведения о платформе',
            value: platformHints.join(' • '),
            source: 'HTTP Headers + WebUI',
            confidence: ConfidenceStatus.HEURISTIC,
            provenance: ProvenanceTag.HYPOTHESIS,
          }
        : unavailable('Сведения о платформе');

    const overallDetectionStatus =
      model.confidence === ConfidenceStatus.CONFIRMED &&
      firmwareVersion.confidence === ConfidenceStatus.CONFIRMED
        ? `Подтверждено устройство Huawei (${model.value})`
        : htmlResult?.isHuaweiWebUi
          ? 'Обнаружен интерфейс Huawei WebUI (требуется доп. API или авторизация для полных данных)'
          : serverHeader
            ? `Обнаружен HTTP-сервер (${serverHeader}), подтверждённых признаков Huawei нет`
            : 'Устройство не распознано';

    return {
      model,
      hardwareVersion,
      firmwareVersion,
      webUiVersion,
      manufacturer,
      imei: unavailable('IMEI', 'Требуется авторизованный API'),
      imsi: unavailable('IMSI', 'Требуется авторизованный API'),
      iccid: unavailable('ICCID', 'Требуется авторизованный API'),
      temperature: unavailable('Температура', 'Требуется авторизованный API'),
      serialNumber: unavailable('Серийный номер', 'Требуется авторизованный API'),
      deviceIdentifiers,
      platformInfo,
      featureSummary: unavailable('Поддерживаемые функции', 'Требуется авторизованный API'),
      extraAttributes: {},
      overallDetectionStatus,
    };
  },
};
