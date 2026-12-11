import React from 'react';
import { AlertTriangle, Check, ChevronRight, X } from 'lucide-react';
import { BrandColors, type ThemePalette } from '../theme/palette';

export function useThemeClass(palette: ThemePalette) {
  const isAmoled = palette.id === 'AMOLED_DARK';
  return {
    isAmoled,
    cardBg: isAmoled
      ? 'bg-gradient-to-b from-[#101528]/90 to-[#06070D]/90'
      : 'bg-gradient-to-br from-[#1A2654]/80 to-[#0B112B]/90',
    cardHighlightedBg: isAmoled
      ? 'bg-gradient-to-b from-[#1A2138]/95 to-[#06070D]/90'
      : 'bg-gradient-to-br from-[#1F2D5C]/90 to-[#0E1532]/90',
    cardPremiumBg: 'bg-gradient-to-br from-[#212E6B]/95 to-[#3A1F6C]/90',
    secondarySurfaceBg: isAmoled ? 'bg-[#131829]/85' : 'bg-[#1A254D]/75',
    borderSubtle: isAmoled ? 'border-[#232C47]' : 'border-[#283768]',
    navBg: isAmoled ? 'bg-[#05060A]/95' : 'bg-[#080D24]/95',
    modalBg: isAmoled ? 'bg-[#0B0E1A]' : 'bg-[#151E42]',
  };
}

interface InspectorCardProps {
  children: React.ReactNode;
  className?: string;
  highlighted?: boolean;
  premiumSheen?: boolean;
  onClick?: () => void;
  palette: ThemePalette;
}

export const InspectorCard: React.FC<InspectorCardProps> = ({
  children,
  className = '',
  highlighted = false,
  premiumSheen = false,
  onClick,
  palette,
}) => {
  const themeCls = useThemeClass(palette);
  const bgCls = premiumSheen
    ? themeCls.cardPremiumBg
    : highlighted
      ? themeCls.cardHighlightedBg
      : themeCls.cardBg;
  const borderCls =
    highlighted || premiumSheen
      ? 'border-[#4C7DFF]/55 shadow-[0_8px_28px_rgba(124,58,237,0.22)]'
      : 'border-[#60A5FA]/28 shadow-[0_6px_20px_rgba(37,99,235,0.14)]';

  const baseCls = `relative w-full rounded-[20px] border backdrop-blur-md p-4 transition-colors ${bgCls} ${borderCls} ${className}`;

  if (onClick) {
    return (
      <button
        type="button"
        onClick={onClick}
        className={`${baseCls} text-left hover:border-[#22D3EE]/55 active:scale-[0.995] transition`}
      >
        {children}
      </button>
    );
  }

  return <div className={baseCls}>{children}</div>;
};

interface NextGenIconBadgeProps {
  icon: React.ReactNode;
  accentColor?: string;
  size?: 'sm' | 'md' | 'lg';
  className?: string;
}

export const NextGenIconBadge: React.FC<NextGenIconBadgeProps> = ({
  icon,
  accentColor = BrandColors.cyan,
  size = 'md',
  className = '',
}) => {
  const dims =
    size === 'sm' ? 'w-8 h-8 rounded-[10px]' : size === 'lg' ? 'w-11 h-11 rounded-[14px]' : 'w-9 h-9 rounded-[12px]';
  return (
    <div
      className={`shrink-0 flex items-center justify-center border ${dims} ${className}`}
      style={{
        background: `radial-gradient(circle, ${accentColor}38 0%, ${accentColor}12 100%)`,
        borderColor: `${accentColor}66`,
        color: accentColor,
        boxShadow: `0 4px 12px ${accentColor}30`,
      }}
    >
      {icon}
    </div>
  );
};

interface SectionHeaderProps {
  title: string;
  subtitle?: string | null;
  icon: React.ReactNode;
  accentColor?: string;
  rightSlot?: React.ReactNode;
}

export const SectionHeader: React.FC<SectionHeaderProps> = ({
  title,
  subtitle,
  icon,
  accentColor = BrandColors.cyan,
  rightSlot,
}) => (
  <div className="flex items-center justify-between gap-3 mb-3">
    <div className="flex items-center gap-3 min-w-0">
      <NextGenIconBadge icon={icon} accentColor={accentColor} />
      <div className="min-w-0">
        <h3 className="font-display text-base font-bold text-white leading-tight truncate">{title}</h3>
        {subtitle && <p className="text-xs text-[#98ACD0] mt-0.5 line-clamp-2">{subtitle}</p>}
      </div>
    </div>
    {rightSlot && <div className="shrink-0">{rightSlot}</div>}
  </div>
);

interface StatusPillProps {
  text: string;
  color: string;
  containerColor: string;
  leadingCheck?: boolean;
  className?: string;
}

export const StatusPill: React.FC<StatusPillProps> = ({
  text,
  color,
  containerColor,
  leadingCheck = false,
  className = '',
}) => (
  <span
    className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold border whitespace-nowrap ${className}`}
    style={{
      backgroundColor: containerColor,
      borderColor: `${color}70`,
      color,
    }}
  >
    {leadingCheck ? (
      <span
        className="w-4 h-4 rounded-full flex items-center justify-center text-[#06150E]"
        style={{ backgroundColor: color }}
      >
        <Check className="w-2.5 h-2.5 stroke-[3]" />
      </span>
    ) : (
      <span className="w-2 h-2 rounded-full" style={{ backgroundColor: color }} />
    )}
    <span>{text}</span>
  </span>
);

interface HeroStatusPillProps {
  title: string;
  subtitle: string;
  color: string;
  containerColor: string;
  leadingCheck?: boolean;
}

export const HeroStatusPill: React.FC<HeroStatusPillProps> = ({
  title,
  subtitle,
  color,
  containerColor,
  leadingCheck = true,
}) => (
  <div
    className="inline-flex items-center gap-3 rounded-full border px-2 py-1.5 pr-5 max-w-full"
    style={{
      background: `linear-gradient(90deg, ${containerColor} 0%, ${containerColor}B8 100%)`,
      borderColor: `${color}8C`,
      boxShadow: `0 6px 20px ${color}40`,
    }}
  >
    <div
      className="w-8 h-8 rounded-full shrink-0 flex items-center justify-center"
      style={{ backgroundColor: color }}
    >
      {leadingCheck ? (
        <Check className="w-4 h-4 text-white stroke-[3]" />
      ) : (
        <span className="w-2.5 h-2.5 rounded-full bg-[#06150E]" />
      )}
    </div>
    <div className="min-w-0">
      <div className="text-sm sm:text-base font-bold leading-tight truncate" style={{ color }}>
        {title}
      </div>
      <div className="text-xs opacity-90 truncate" style={{ color }}>
        {subtitle}
      </div>
    </div>
  </div>
);

interface QuickTileProps {
  title: string;
  icon: React.ReactNode;
  accentColor?: string;
  onClick: () => void;
  palette: ThemePalette;
}

export const QuickTile: React.FC<QuickTileProps> = ({
  title,
  icon,
  accentColor = BrandColors.cyan,
  onClick,
  palette,
}) => {
  const cls = useThemeClass(palette);
  return (
    <button
      type="button"
      onClick={onClick}
      className={`flex flex-col items-center justify-center gap-1.5 rounded-[18px] border p-3 min-h-[82px] transition hover:border-[#22D3EE]/60 active:scale-[0.98] ${cls.secondarySurfaceBg}`}
      style={{ borderColor: `${accentColor}4D` }}
    >
      <NextGenIconBadge icon={icon} accentColor={accentColor} size="sm" />
      <span className="text-[11px] font-medium text-white text-center leading-tight line-clamp-1">{title}</span>
    </button>
  );
};

interface MetricTileProps {
  label: string;
  value: string;
  valueColor?: string;
  monospace?: boolean;
  palette: ThemePalette;
  className?: string;
}

export const MetricTile: React.FC<MetricTileProps> = ({
  label,
  value,
  valueColor = '#FFFFFF',
  monospace = false,
  palette,
  className = '',
}) => {
  const cls = useThemeClass(palette);
  return (
    <div className={`rounded-[16px] border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3.5 py-2.5 ${className}`}>
      <div className="text-xs text-[#98ACD0] truncate">{label}</div>
      <div
        className={`mt-1 text-sm font-semibold truncate ${monospace ? 'font-mono-code' : ''}`}
        style={{ color: valueColor }}
      >
        {value}
      </div>
    </div>
  );
};

interface KeyValueRowProps {
  label: string;
  value: string;
  monospace?: boolean;
  valueColor?: string;
  onCopy?: () => void;
}

export const KeyValueRow: React.FC<KeyValueRowProps> = ({
  label,
  value,
  monospace = false,
  valueColor = '#FFFFFF',
  onCopy,
}) => (
  <div className="flex items-center justify-between gap-2 py-1.5">
    <span className="text-xs sm:text-sm text-[#98ACD0] shrink-0 max-w-[46%]">{label}</span>
    <div className="flex items-center gap-1.5 min-w-0 justify-end">
      <span
        className={`text-xs sm:text-sm font-medium text-right break-all ${monospace ? 'font-mono-code' : ''}`}
        style={{ color: valueColor }}
      >
        {value}
      </span>
      {onCopy && (
        <button
          type="button"
          onClick={onCopy}
          title={`Копировать ${label}`}
          className="p-1.5 rounded-lg text-[#98ACD0] hover:text-[#22D3EE] hover:bg-white/5 transition"
        >
          <svg className="w-3.5 h-3.5" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
            <rect x="9" y="9" width="13" height="13" rx="2" ry="2" />
            <path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1" />
          </svg>
        </button>
      )}
    </div>
  </div>
);

interface CompactMetricPairRowProps {
  leftLabel: string;
  leftValue: string;
  rightLabel: string;
  rightValue: string;
  leftColor?: string;
  rightColor?: string;
  palette: ThemePalette;
}

export const CompactMetricPairRow: React.FC<CompactMetricPairRowProps> = ({
  leftLabel,
  leftValue,
  rightLabel,
  rightValue,
  leftColor = '#FFFFFF',
  rightColor = '#FFFFFF',
  palette,
}) => (
  <div className="grid grid-cols-2 gap-2.5">
    <MetricTile label={leftLabel} value={leftValue} valueColor={leftColor} monospace palette={palette} />
    <MetricTile label={rightLabel} value={rightValue} valueColor={rightColor} monospace palette={palette} />
  </div>
);

interface SettingsRowProps {
  title: string;
  subtitle?: string | null;
  icon: React.ReactNode;
  accentColor?: string;
  onClick: () => void;
  palette: ThemePalette;
  badgeCount?: number;
  rightText?: string;
}

export const SettingsRow: React.FC<SettingsRowProps> = ({
  title,
  subtitle,
  icon,
  accentColor = BrandColors.cyan,
  onClick,
  palette,
  badgeCount,
  rightText,
}) => {
  const cls = useThemeClass(palette);
  return (
    <button
      type="button"
      onClick={onClick}
      className={`w-full flex items-center justify-between gap-3 rounded-[16px] border ${cls.borderSubtle} ${cls.secondarySurfaceBg} px-3.5 py-3 min-h-[58px] text-left hover:border-[#22D3EE]/50 transition`}
    >
      <div className="flex items-center gap-3 min-w-0">
        <NextGenIconBadge icon={icon} accentColor={accentColor} size="md" />
        <div className="min-w-0">
          <div className="text-sm font-semibold text-white truncate">{title}</div>
          {subtitle && <div className="text-xs text-[#98ACD0] truncate mt-0.5">{subtitle}</div>}
        </div>
      </div>
      <div className="flex items-center gap-2 shrink-0">
        {rightText && <span className="text-xs font-mono-code text-[#22D3EE]">{rightText}</span>}
        {badgeCount != null && badgeCount > 0 && (
          <span className="px-2 py-0.5 rounded-full text-xs font-bold bg-[#3B1824] text-[#FF5F77] border border-[#FF5F77]/40">
            {badgeCount}
          </span>
        )}
        <ChevronRight className="w-4 h-4 text-[#6278A0]" />
      </div>
    </button>
  );
};

interface SwitchToggleProps {
  checked: boolean;
  onChange: (next: boolean) => void;
  disabled?: boolean;
  label?: string;
  subtitle?: string;
}

export const SwitchToggle: React.FC<SwitchToggleProps> = ({
  checked,
  onChange,
  disabled = false,
  label,
  subtitle,
}) => {
  const toggleBtn = (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-7 w-12 shrink-0 items-center rounded-full border transition-colors ${
        checked
          ? 'bg-[#22D3EE] border-[#22D3EE]/80'
          : 'bg-[#1A254D] border-[#283768]'
      } ${disabled ? 'opacity-45 cursor-not-allowed' : 'cursor-pointer'}`}
    >
      <span
        className={`inline-block h-5 w-5 transform rounded-full transition-transform ${
          checked ? 'translate-x-6 bg-[#060A1F]' : 'translate-x-1 bg-[#98ACD0]'
        }`}
      />
    </button>
  );

  if (!label) return toggleBtn;

  return (
    <div className="flex items-center justify-between gap-3 py-1">
      <div className="min-w-0">
        <div className="text-sm font-medium text-white">{label}</div>
        {subtitle && <div className="text-xs text-[#98ACD0] mt-0.5">{subtitle}</div>}
      </div>
      {toggleBtn}
    </div>
  );
};

interface FilterChipProps {
  selected: boolean;
  label: string;
  onClick: () => void;
  accent?: string;
}

export const FilterChip: React.FC<FilterChipProps> = ({
  selected,
  label,
  onClick,
  accent = BrandColors.cyan,
}) => (
  <button
    type="button"
    onClick={onClick}
    className={`px-3 py-1.5 rounded-xl text-xs font-medium border transition ${
      selected
        ? 'bg-[#172C57] text-[#22D3EE] border-[#22D3EE]/60 font-semibold'
        : 'bg-[#1A254D]/75 text-[#98ACD0] border-[#283768] hover:border-[#60A5FA]/40 hover:text-white'
    }`}
    style={selected && accent !== BrandColors.cyan ? { color: accent, borderColor: `${accent}88` } : undefined}
  >
    {label}
  </button>
);

interface ModalDialogProps {
  open: boolean;
  onClose: () => void;
  title: string;
  children: React.ReactNode;
  footer?: React.ReactNode;
  palette: ThemePalette;
  maxWidthClass?: string;
}

export const ModalDialog: React.FC<ModalDialogProps> = ({
  open,
  onClose,
  title,
  children,
  footer,
  palette,
  maxWidthClass = 'max-w-lg',
}) => {
  if (!open) return null;
  const cls = useThemeClass(palette);
  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm"
      onClick={onClose}
    >
      <div
        className={`w-full ${maxWidthClass} rounded-2xl border border-[#60A5FA]/35 ${cls.modalBg} shadow-2xl overflow-hidden flex flex-col max-h-[88vh]`}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between px-5 py-4 border-b border-[#283768]">
          <h2 className="font-display text-lg font-bold text-white">{title}</h2>
          <button
            type="button"
            onClick={onClose}
            className="p-1.5 rounded-lg text-[#98ACD0] hover:text-white hover:bg-white/10 transition"
          >
            <X className="w-5 h-5" />
          </button>
        </div>
        <div className="p-5 overflow-y-auto space-y-3 text-sm text-[#98ACD0]">{children}</div>
        {footer && <div className="px-5 py-3.5 border-t border-[#283768] flex justify-end gap-2">{footer}</div>}
      </div>
    </div>
  );
};

interface WifiDisableWarningDialogProps {
  open: boolean;
  onCancel: () => void;
  onConfirm: () => void;
  palette: ThemePalette;
}

export const WifiDisableWarningDialog: React.FC<WifiDisableWarningDialogProps> = ({
  open,
  onCancel,
  onConfirm,
  palette,
}) => (
  <ModalDialog
    open={open}
    onClose={onCancel}
    title="Отключить Wi-Fi на роутере?"
    palette={palette}
    footer={
      <>
        <button
          type="button"
          onClick={onCancel}
          className="px-4 py-2 rounded-xl text-sm font-medium text-[#98ACD0] hover:text-white hover:bg-white/5"
        >
          Отмена
        </button>
        <button
          type="button"
          onClick={onConfirm}
          className="px-4 py-2 rounded-xl text-sm font-semibold bg-[#FF5F77] text-[#1E050A] hover:opacity-90"
        >
          Отключить Wi-Fi
        </button>
      </>
    }
  >
    <div className="flex items-start gap-3">
      <div className="w-10 h-10 rounded-xl bg-[#3B1824] text-[#FF5F77] flex items-center justify-center shrink-0">
        <AlertTriangle className="w-5 h-5" />
      </div>
      <div className="space-y-1.5 text-[#98ACD0]">
        <p className="text-white font-medium">
          Беспроводная сеть будет выключена.
        </p>
        <p>
          Если вы управляете роутером по Wi-Fi, соединение с WebUI оборвётся сразу после отправки команды. Для повторного включения понадобится USB-подключение или кнопка Wi-Fi на корпусе роутера.
        </p>
      </div>
    </div>
  </ModalDialog>
);
