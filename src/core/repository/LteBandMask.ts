const BAND_BITS: ReadonlyArray<{ id: string; label: string; freq: string; bit: bigint }> = [
  { id: 'B1', label: 'B1 (2100 МГц)', freq: '2100 MHz FDD', bit: 0x1n },
  { id: 'B3', label: 'B3 (1800 МГц)', freq: '1800 MHz FDD', bit: 0x4n },
  { id: 'B7', label: 'B7 (2600 МГц)', freq: '2600 MHz FDD', bit: 0x40n },
  { id: 'B8', label: 'B8 (900 МГц)', freq: '900 MHz FDD', bit: 0x80n },
  { id: 'B20', label: 'B20 (800 МГц)', freq: '800 MHz FDD', bit: 0x80000n },
  { id: 'B38', label: 'B38 (2600 TDD)', freq: '2600 MHz TDD', bit: 0x2000000000n },
  { id: 'B40', label: 'B40 (2300 TDD)', freq: '2300 MHz TDD', bit: 0x8000000000n },
];

const ALL_MASK = 0x7fffffffffffffffn;

export const LteBandMask = {
  SUPPORTED_BANDS: BAND_BITS,
  ALL_BANDS_HEX: '7fffffffffffffff',

  valueForBand(band: string): bigint | null {
    const norm = band.trim().toUpperCase();
    if (norm === 'ALL' || norm === 'ALL_BANDS') return ALL_MASK;
    const key = norm.startsWith('B') ? norm : `B${norm}`;
    return BAND_BITS.find((b) => b.id === key)?.bit ?? null;
  },

  calculate(bands: string[]): string {
    let mask = 0n;
    for (const band of bands) {
      const bit = this.valueForBand(band);
      if (bit !== null) mask |= bit;
    }
    if (mask === 0n && bands.some((b) => /all/i.test(b))) {
      mask = ALL_MASK;
    }
    if (mask === 0n) return '7fffffffffffffff';
    return mask.toString(16);
  },

  decodeSelectedBands(hexMask: string | null | undefined): string[] {
    if (!hexMask || !hexMask.trim()) return [];
    const clean = hexMask.trim().replace(/^0x/i, '');
    if (!/^[0-9a-fA-F]+$/.test(clean)) return [];
    try {
      const value = BigInt(`0x${clean}`);
      if ((value & ALL_MASK) === ALL_MASK) {
        return ['ALL'];
      }
      return BAND_BITS.filter((b) => (value & b.bit) === b.bit).map((b) => b.id);
    } catch {
      return [];
    }
  },

  formatBandMaskSummary(hexMask: string | null | undefined): string {
    const decoded = this.decodeSelectedBands(hexMask);
    if (decoded.length === 0) return hexMask?.trim() || 'Авто';
    if (decoded.includes('ALL')) return 'Все диапазоны (Авто)';
    return decoded.join(', ');
  },
};
