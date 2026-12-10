import { type FirmwareSignatureHit } from './FirmwareModels';

interface SignatureDef {
  name: string;
  magic: number[];
  note: string;
}

function magicStr(text: string): number[] {
  return Array.from(text).map((ch) => ch.charCodeAt(0));
}

const KNOWN_SIGNATURES: SignatureDef[] = [
  { name: 'Balong раздел', magic: [0x55, 0xaa, 0x5a, 0xa5], note: 'Заголовок раздела Balong (0xA55AAA55, little-endian).' },
  { name: 'ELF', magic: [0x7f, 0x45, 0x4c, 0x46], note: 'Исполняемый образ ELF.' },
  { name: 'Gzip', magic: [0x1f, 0x8b], note: 'Сжатие gzip.' },
  { name: 'Zlib', magic: [0x78, 0xda], note: 'Сжатие zlib (лучшее сжатие).' },
  { name: 'Zlib', magic: [0x78, 0x9c], note: 'Сжатие zlib (по умолчанию).' },
  { name: 'LZMA', magic: [0x5d, 0x00, 0x00], note: 'Заголовок LZMA. Проверяется вместе с полем размера.' },
  { name: 'XZ', magic: [0xfd, 0x37, 0x7a, 0x58, 0x5a, 0x00], note: 'Сжатие xz.' },
  { name: 'U-Boot uImage', magic: [0x27, 0x05, 0x19, 0x56], note: 'Заголовок uImage U-Boot.' },
  { name: 'Android boot', magic: magicStr('ANDROID!'), note: 'Заголовок Android boot image.' },
  { name: 'Squashfs', magic: magicStr('hsqs'), note: 'Файловая система SquashFS (little-endian).' },
  { name: 'Squashfs', magic: magicStr('sqsh'), note: 'Файловая система SquashFS (big-endian).' },
  { name: 'CramFS', magic: [0x45, 0x3d, 0xcd, 0x28], note: 'Файловая система CramFS.' },
  { name: 'JFFS2', magic: [0x85, 0x19], note: 'Файловая система JFFS2.' },
  { name: 'UBI', magic: magicStr('UBI#'), note: 'Образ UBI.' },
  { name: 'UBIFS', magic: [0x31, 0x18, 0x10, 0x06], note: 'Узел UBIFS.' },
  { name: 'ext2/3/4', magic: [0x53, 0xef], note: 'Суперблок ext2/ext3/ext4.' },
  { name: 'FAT', magic: magicStr('FAT'), note: 'Загрузочный сектор FAT.' },
  { name: 'ZIP', magic: [0x50, 0x4b, 0x03, 0x04], note: 'Архив ZIP. Часто внутри лежит WebUI.' },
  { name: 'tar', magic: magicStr('ustar'), note: 'Заголовок tar.' },
  { name: 'Android sparse', magic: [0x3a, 0xff, 0x26, 0xed], note: 'Разреженный образ Android.' },
  { name: 'Device tree', magic: [0xd0, 0x0d, 0xfe, 0xed], note: 'Блоб дерева устройств (DTB).' },
];

const MAX_HITS_PER_SIGNATURE = 8;
const MAX_TOTAL_HITS = 60;

function matches(bytes: Uint8Array, index: number, sig: SignatureDef): boolean {
  if (index < 0 || index + sig.magic.length > bytes.byteLength) return false;
  for (let i = 0; i < sig.magic.length; i++) {
    if (bytes[index + i] !== sig.magic[i]) return false;
  }
  return true;
}

export const FirmwareSignatures = {
  KNOWN: KNOWN_SIGNATURES,
  maxMagicLength: Math.max(...KNOWN_SIGNATURES.map((s) => s.magic.length)),

  scan(bytes: Uint8Array, fromOffset = 0, limit = bytes.byteLength): FirmwareSignatureHit[] {
    const hits: FirmwareSignatureHit[] = [];
    const counts = new Map<string, number>();
    const end = Math.min(limit, bytes.byteLength);

    for (const sig of KNOWN_SIGNATURES) {
      for (let idx = 0; idx <= end - sig.magic.length; idx++) {
        if (matches(bytes, idx, sig)) {
          const count = counts.get(sig.name) ?? 0;
          if (count < MAX_HITS_PER_SIGNATURE) {
            hits.push({
              name: sig.name,
              offset: fromOffset + idx,
              note: sig.note,
            });
            counts.set(sig.name, count + 1);
          }
          if (hits.length >= MAX_TOTAL_HITS) {
            return hits.sort((a, b) => a.offset - b.offset);
          }
        }
      }
    }
    return hits.sort((a, b) => a.offset - b.offset);
  },
};
