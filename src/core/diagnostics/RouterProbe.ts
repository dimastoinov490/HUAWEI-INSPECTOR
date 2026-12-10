import { HuaweiHiLinkClient, type HiLinkHttpResponse } from '../hilink/HuaweiHiLinkClient';
import {
  ConnectionState,
  createEmptyDeviceIdentityInfo,
  type DiagnosticSnapshot,
  type ProtocolProbeResult,
  ProtocolScheme,
  type WebUiEndpointCheck,
  createInitialSnapshot,
} from '../models/diagnosticModels';
import { HtmlMetadataParser } from './HtmlMetadataParser';

function toProtocolProbeResult(
  scheme: string,
  url: string,
  resp: HiLinkHttpResponse
): ProtocolProbeResult {
  const serverHeader =
    resp.headers.find((h) => h.name.toLowerCase() === 'server')?.value ?? null;
  const contentType =
    resp.headers.find((h) => h.name.toLowerCase() === 'content-type')?.value ?? null;
  const body = resp.body || '';
  const isHuaweiHtml = /huawei|hilink|mobile wifi|\/html\/home\.html/i.test(body);
  const webUiAccessible =
    resp.reachable &&
    resp.statusCode !== null &&
    resp.statusCode !== undefined &&
    resp.statusCode >= 200 &&
    resp.statusCode < 400 &&
    (isHuaweiHtml || Boolean(resp.redirectLocation?.includes('home.html')));

  return {
    scheme,
    url,
    reachable: resp.reachable,
    statusCode: resp.statusCode ?? null,
    finalUrl: resp.finalUrl ?? resp.redirectLocation ?? resp.url,
    redirectLocation: resp.redirectLocation ?? null,
    redirectDiagnosis: resp.redirectDiagnosis ?? null,
    latencyMs: resp.latencyMs,
    headers: resp.headers,
    serverHeader,
    contentType,
    webUiAccessible,
    errorType: resp.errorType ?? null,
    errorMessage: resp.errorMessage ?? null,
  };
}

function buildEndpointCheck(
  path: string,
  url: string,
  resp: HiLinkHttpResponse,
  defaultSummary: string
): WebUiEndpointCheck {
  const xmlErr = HtmlMetadataParser.extractHiLinkErrorCode(resp.body);
  let titleOrSummary = defaultSummary;
  if (!resp.reachable) {
    titleOrSummary = resp.errorMessage || 'Нет ответа';
  } else if (xmlErr) {
    titleOrSummary = `Ответ XML с кодом ограничения ${xmlErr}`;
  } else if (resp.statusCode && resp.statusCode >= 300 && resp.statusCode < 400) {
    titleOrSummary = resp.redirectDiagnosis || `HTTP ${resp.statusCode} -> ${resp.redirectLocation || '—'}`;
  } else if (resp.statusCode !== 200) {
    titleOrSummary = `HTTP ${resp.statusCode ?? '?'}`;
  }

  return {
    path,
    url,
    accessible:
      resp.reachable &&
      resp.statusCode !== null &&
      resp.statusCode !== undefined &&
      resp.statusCode >= 200 &&
      resp.statusCode < 300 &&
      !xmlErr,
    statusCode: resp.statusCode ?? null,
    redirectLocation: resp.redirectLocation ?? null,
    contentType:
      resp.headers.find((h) => h.name.toLowerCase() === 'content-type')?.value ?? null,
    contentLengthBytes: resp.contentLength ?? resp.bytesRead ?? null,
    titleOrSummary,
    errorMessage: resp.errorMessage ?? null,
  };
}

export class RouterProbe {
  private readonly client: HuaweiHiLinkClient;

  constructor(client: HuaweiHiLinkClient) {
    this.client = client;
  }

  async inspect(
    host: string,
    protocolScheme: ProtocolScheme,
    detectedGatewayIp: string | null
  ): Promise<DiagnosticSnapshot> {
    const httpBase = `http://${host}`;
    const httpsBase = `https://${host}`;

    const [httpResp, httpsResp] = await Promise.all([
      protocolScheme === ProtocolScheme.AUTO || protocolScheme === ProtocolScheme.HTTP_ONLY
        ? this.client.rawGet(httpBase, '/')
        : Promise.resolve(null),
      protocolScheme === ProtocolScheme.AUTO || protocolScheme === ProtocolScheme.HTTPS_ONLY
        ? this.client.rawGet(httpsBase, '/')
        : Promise.resolve(null),
    ]);

    const httpProbe = httpResp ? toProtocolProbeResult('http', `${httpBase}/`, httpResp) : null;
    const httpsProbe = httpsResp ? toProtocolProbeResult('https', `${httpsBase}/`, httpsResp) : null;

    const candidates = [
      httpProbe && httpResp ? { probe: httpProbe, resp: httpResp } : null,
      httpsProbe && httpsResp ? { probe: httpsProbe, resp: httpsResp } : null,
    ].filter((c): c is { probe: ProtocolProbeResult; resp: HiLinkHttpResponse } => Boolean(c));

    const primary =
      candidates.find((c) => c.probe.reachable && c.probe.statusCode && c.probe.statusCode >= 200 && c.probe.statusCode < 400) ||
      candidates.find((c) => c.probe.reachable) ||
      candidates[0] ||
      null;

    const nowMillis = Date.now();
    const baseSnapshot = createInitialSnapshot();

    if (!primary || !primary.probe.reachable) {
      const errParts = [
        httpProbe?.errorMessage ? `HTTP: ${httpProbe.errorMessage}` : null,
        httpsProbe?.errorMessage ? `HTTPS: ${httpsProbe.errorMessage}` : null,
      ].filter(Boolean);
      return {
        ...baseSnapshot,
        targetHost: host,
        protocolMode: protocolScheme,
        connectionState: ConnectionState.UNREACHABLE,
        timestampMillis: nowMillis,
        detectedGatewayIp,
        activeProtocolUsed: null,
        httpProbe,
        httpsProbe,
        deviceInfo: {
          ...createEmptyDeviceIdentityInfo(),
          overallDetectionStatus: `Устройство недоступно (${host})`,
        },
        summaryMessage: errParts.join(' | ') || `Узел ${host} не отвечает по HTTP/HTTPS`,
      };
    }

    const activeScheme = primary.probe.scheme;
    const activeBase = `${activeScheme}://${host}`;

    const [homeResp, indexResp, basicInfoResp, configXmlResp] = await Promise.all([
      this.client.rawGet(activeBase, '/html/home.html'),
      this.client.rawGet(activeBase, '/html/index.html'),
      this.client.rawGet(activeBase, '/api/device/basic_information'),
      this.client.rawGet(activeBase, '/config/device/config.xml'),
    ]);

    const webUiEndpoints: WebUiEndpointCheck[] = [
      buildEndpointCheck('/', `${activeBase}/`, primary.resp, 'Корневая страница роутера'),
      buildEndpointCheck(
        '/html/home.html',
        `${activeBase}/html/home.html`,
        homeResp,
        'Главная страница Huawei HiLink WebUI'
      ),
      buildEndpointCheck(
        '/html/index.html',
        `${activeBase}/html/index.html`,
        indexResp,
        'Альтернативная точка входа WebUI'
      ),
      buildEndpointCheck(
        '/api/device/basic_information',
        `${activeBase}/api/device/basic_information`,
        basicInfoResp,
        'Публичный XML-интерфейс базовых сведений'
      ),
      buildEndpointCheck(
        '/config/device/config.xml',
        `${activeBase}/config/device/config.xml`,
        configXmlResp,
        'Статический XML-файл конфигурации WebUI'
      ),
    ];

    const bestHtmlBody =
      homeResp.reachable && homeResp.statusCode === 200 && homeResp.body?.trim()
        ? homeResp.body
        : indexResp.reachable && indexResp.statusCode === 200 && indexResp.body?.trim()
          ? indexResp.body
          : primary.resp.body || null;

    const htmlInspection = HtmlMetadataParser.parseHtml(
      bestHtmlBody,
      primary.probe.finalUrl || `${activeBase}/`,
      primary.probe.headers
    );

    const basicXmlBody = basicInfoResp.statusCode === 200 ? basicInfoResp.body || null : null;
    const basicErrCode = HtmlMetadataParser.extractHiLinkErrorCode(basicXmlBody);
    const basicInfoBlockedReason = basicErrCode
      ? `HiLink API вернул код ${basicErrCode} (требуется сессия/авторизация)`
      : basicInfoResp.statusCode === 401 || basicInfoResp.statusCode === 403
        ? `HTTP ${basicInfoResp.statusCode} (требуется авторизация)`
        : basicInfoResp.statusCode === 404
          ? 'Эндпоинт /api/device/basic_information отсутствует (404)'
          : null;

    const configXmlBody = configXmlResp.statusCode === 200 ? configXmlResp.body || null : null;

    const deviceInfo = HtmlMetadataParser.buildDeviceIdentityInfo({
      html: bestHtmlBody,
      htmlResult: htmlInspection,
      headers: primary.probe.headers,
      finalUrl: primary.probe.finalUrl,
      basicInfoXml: basicXmlBody,
      configXml: configXmlBody,
      basicInfoBlockedReason,
    });

    const connectionState =
      primary.probe.statusCode && primary.probe.statusCode >= 200 && primary.probe.statusCode < 400
        ? ConnectionState.CONNECTED
        : ConnectionState.PARTIAL;

    const summaryParts = [
      `${activeScheme.toUpperCase()} ${primary.probe.statusCode ?? '—'} за ${primary.probe.latencyMs} мс`,
      htmlInspection.isHuaweiWebUi ? 'Обнаружен Huawei WebUI' : null,
      deviceInfo.model.value ? `Модель: ${deviceInfo.model.value}` : null,
      deviceInfo.firmwareVersion.value ? `Прошивка: ${deviceInfo.firmwareVersion.value}` : null,
    ].filter(Boolean);

    return {
      ...baseSnapshot,
      targetHost: host,
      protocolMode: protocolScheme,
      connectionState,
      timestampMillis: nowMillis,
      detectedGatewayIp,
      activeProtocolUsed: activeScheme.toUpperCase(),
      httpProbe,
      httpsProbe,
      webUiEndpoints,
      htmlInspection,
      deviceInfo,
      summaryMessage: summaryParts.join(' • '),
    };
  }
}
