import { ThemeStyleOption } from '../../core/models/diagnosticModels';

export interface ThemePalette {
  id: ThemeStyleOption;
  label: string;
  backdropTop: string;
  background: string;
  backdropBottom: string;
  navSurface: string;
  cardSurface: string;
  secondarySurface: string;
  elevatedSurface: string;
  borderSubtle: string;
  glassTop: string;
  glassBottom: string;
  glassBorderStart: string;
  glassBorderEnd: string;
}

export const DeepTechNavyPalette: ThemePalette = {
  id: ThemeStyleOption.DEEP_TECH_NAVY,
  label: 'Deep Tech Navy',
  backdropTop: '#060A1F',
  background: '#0C1438',
  backdropBottom: '#050816',
  navSurface: '#080D24',
  cardSurface: '#151E42',
  secondarySurface: '#1A254D',
  elevatedSurface: '#1F2D5C',
  borderSubtle: '#283768',
  glassTop: 'rgba(21, 30, 66, 0.85)',
  glassBottom: 'rgba(14, 21, 50, 0.80)',
  glassBorderStart: 'rgba(59, 130, 246, 0.35)',
  glassBorderEnd: 'rgba(99, 102, 241, 0.35)',
};

export const AmoledDarkPalette: ThemePalette = {
  id: ThemeStyleOption.AMOLED_DARK,
  label: 'AMOLED Dark',
  backdropTop: '#050812',
  background: '#000000',
  backdropBottom: '#000000',
  navSurface: '#05060A',
  cardSurface: '#0B0E1A',
  secondarySurface: '#131829',
  elevatedSurface: '#1A2138',
  borderSubtle: '#232C47',
  glassTop: 'rgba(16, 21, 40, 0.85)',
  glassBottom: 'rgba(6, 7, 13, 0.80)',
  glassBorderStart: 'rgba(59, 130, 246, 0.35)',
  glassBorderEnd: 'rgba(124, 58, 237, 0.35)',
};

export const BrandColors = {
  cyan: '#22D3EE',
  cyanMuted: '#10354A',
  blue: '#3B82F6',
  blueMuted: '#172C57',
  purple: '#7C3AED',
  purpleMuted: '#281A4B',
  redEmblem: '#E53935',
  coralEmblem: '#FF6B57',
  textPrimary: '#FFFFFF',
  textSecondary: '#98ACD0',
  textTertiary: '#6278A0',
  success: '#29D386',
  successContainer: '#0E3328',
  warning: '#F5B749',
  warningContainer: '#362811',
  error: '#FF5F77',
  errorContainer: '#3B1824',
};

export function getPalette(style: ThemeStyleOption): ThemePalette {
  return style === ThemeStyleOption.AMOLED_DARK ? AmoledDarkPalette : DeepTechNavyPalette;
}
