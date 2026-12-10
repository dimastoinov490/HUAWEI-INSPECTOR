export enum EvidenceLevel {
  CONFIRMED_IN_SOURCE = 'CONFIRMED IN SOURCE',
  CONFIRMED_IN_FIRMWARE_PACKAGE = 'CONFIRMED IN FIRMWARE PACKAGE',
  PARTIALLY_CONFIRMED = 'PARTIALLY CONFIRMED',
  HYPOTHESIS = 'HYPOTHESIS',
  NOT_ESTABLISHED = 'NOT ESTABLISHED',
}

export const EvidenceLevelLabels: Record<EvidenceLevel, string> = {
  [EvidenceLevel.CONFIRMED_IN_SOURCE]: 'Подтверждено в исходниках',
  [EvidenceLevel.CONFIRMED_IN_FIRMWARE_PACKAGE]: 'Подтверждено в файле прошивки',
  [EvidenceLevel.PARTIALLY_CONFIRMED]: 'Частично подтверждено',
  [EvidenceLevel.HYPOTHESIS]: 'Гипотеза',
  [EvidenceLevel.NOT_ESTABLISHED]: 'Не подтверждено',
};
