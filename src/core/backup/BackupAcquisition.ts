import { EvidenceLevel } from '../hilink/EvidenceLevel';
import { type ContainerProfileMatch } from './BackupModels';

export interface AcquisitionStep {
  number: number;
  title: string;
  detail: string;
  level: EvidenceLevel;
}

export interface ContainerProfile {
  name: string;
  detail: string;
}

function beInt(bytes: Uint8Array, offset: number): number {
  return (
    ((bytes[offset] << 24) |
      (bytes[offset + 1] << 16) |
      (bytes[offset + 2] << 8) |
      bytes[offset + 3]) >>>
    0
  );
}

const containerProfiles: ContainerProfile[] = [
  {
    name: 'Balong-раздел A5 5A AA 55',
    detail: 'Магия раздела прошивки Balong. Конфигурация в таком виде не описана.',
  },
  {
    name: 'AES-контейнер ONT 01 00 00 00',
    detail:
      'Контейнер оптических терминалов Huawei: соль, AES-CBC поверх GZIP, HMAC. ' +
      'Другое семейство устройств; для E5576-322 не подтверждён.',
  },
  {
    name: 'TLV: тип BE, длина BE',
    detail:
      'Первые два 32-битных поля читаются как тип 1..8 и правдоподобная длина. ' +
      'Такое строение описано у других CPE Huawei, у E5576-322 не проверено.',
  },
  {
    name: 'HiLink nvram.bak без магии',
    detail:
      'У файла этого имени в WebUI нет описанной магии: содержимое начинается ' +
      'с данных, а не с подписи. Поэтому распознавание идёт по обёртке и энтропии.',
  },
];

export const BackupAcquisition = {
  steps: [
    {
      number: 1,
      title: 'Запуск копии в WebUI',
      detail:
        'WebUI отправляет POST /api/device/control с телом <Control>3</Control>. ' +
        'Публичные клиенты HiLink описывают значение 3 как «резервная копия конфигурации». ' +
        'Значение 2 в том же перечислении — сброс настроек, его нельзя путать с копией.',
      level: EvidenceLevel.PARTIALLY_CONFIRMED,
    },
    {
      number: 2,
      title: 'Скачивание файла',
      detail:
        'После запуска файл доступен по адресу http://192.168.8.1/nvram.bak. ' +
        'Загрузка требует активной сессии администратора. Имя файла и адрес описаны в тех же ' +
        'открытых клиентах; ответ E5576-322 не снят.',
      level: EvidenceLevel.PARTIALLY_CONFIRMED,
    },
    {
      number: 3,
      title: 'Содержимое файла',
      detail:
        'Те же клиенты называют файл NVRAM-дампом в base64. Ни один открытый проект ' +
        'не разбирает и не расшифровывает его, поэтому алгоритм и ключ остаются неизвестными. ' +
        'Приложение проверяет обёртку base64 локально и разбирает байты после декодирования.',
      level: EvidenceLevel.PARTIALLY_CONFIRMED,
    },
    {
      number: 4,
      title: 'Импорт в приложение',
      detail:
        'Сохранённый файл выбирается на экране «Резервные копии». Копия остаётся локально ' +
        'в браузере, разбор идёт в памяти, секреты маскируются, ничего не отправляется в сеть.',
      level: EvidenceLevel.CONFIRMED_IN_SOURCE,
    },
  ] as AcquisitionStep[],

  NO_AUTOMATIC_DOWNLOAD:
    'Приложение не запускает копию само: POST /api/device/control — это изменяющий запрос, ' +
    'а его ответ на E5576-322 не снят. Кнопка скачивания без запуска вернула бы ошибку.',

  containerProfiles,

  matchProfiles(head: Uint8Array, sizeBytes: number): ContainerProfileMatch[] {
    if (head.byteLength === 0) return [];
    const result: ContainerProfileMatch[] = [];

    if (head.byteLength >= 4 && head[0] === 0xa5 && head[1] === 0x5a && head[2] === 0xaa && head[3] === 0x55) {
      result.push({
        name: containerProfiles[0].name,
        level: EvidenceLevel.HYPOTHESIS,
        detail: containerProfiles[0].detail,
      });
    }
    if (head.byteLength >= 4 && head[0] === 0x01 && head[1] === 0 && head[2] === 0 && head[3] === 0) {
      result.push({
        name: containerProfiles[1].name,
        level: EvidenceLevel.HYPOTHESIS,
        detail: containerProfiles[1].detail,
      });
    }
    if (head.byteLength >= 8) {
      const type = beInt(head, 0);
      const length = beInt(head, 4);
      if (type >= 1 && type <= 8 && length >= 8 && length < Math.max(sizeBytes, 9)) {
        result.push({
          name: containerProfiles[2].name,
          level: EvidenceLevel.HYPOTHESIS,
          detail: `${containerProfiles[2].detail} Тип=${type}, длина=${length}.`,
        });
      }
    }
    if (result.length === 0) {
      result.push({
        name: containerProfiles[3].name,
        level: EvidenceLevel.NOT_ESTABLISHED,
        detail: containerProfiles[3].detail,
      });
    }
    return result;
  },
};
