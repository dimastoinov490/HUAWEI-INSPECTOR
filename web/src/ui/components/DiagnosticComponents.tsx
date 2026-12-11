import React from 'react';
import { AlertCircle, Check, Minus, X } from 'lucide-react';
import {
  ApiAvailabilityLabels,
  ApiAvailabilityStatus,
  AuthSessionState,
  AuthSessionStateLabels,
  ConfidenceStatus,
  ConfidenceStatusLabels,
  ConnectionState,
  DiagnosticStepStatus,
  DiagnosticStepStatusLabels,
  FailureCategoryLabels,
  DiagnosticFailureCategory,
  ProvenanceLabels,
  ProvenanceTag,
  type DiagnosticStepResult,
} from '../../core/models/diagnosticModels';
import { BrandColors, type ThemePalette } from '../theme/palette';
import { StatusPill, useThemeClass } from './InspectorUI';

export type CheckIndicatorState = 'PASS' | 'WARN' | 'FAIL' | 'NEUTRAL';

const CONNECTION_LABELS: Record<ConnectionState, string> = {
  [ConnectionState.CONNECTED]: 'Подключено',
  [ConnectionState.PROBING]: 'Опрос…',
  [ConnectionState.PARTIAL]: 'Частично',
  [ConnectionState.UNREACHABLE]: 'Недоступен',
  [ConnectionState.IDLE]: 'Ожидание',
};

export const ConnectionStatusBadge: React.FC<{ state: ConnectionState }> = ({ state }) => {
  const map: Record<ConnectionState, { color: string; bg: string }> = {
    [ConnectionState.CONNECTED]: { color: BrandColors.success, bg: BrandColors.successContainer },
    [ConnectionState.PROBING]: { color: BrandColors.cyan, bg: BrandColors.cyanMuted },
    [ConnectionState.PARTIAL]: { color: BrandColors.warning, bg: BrandColors.warningContainer },
    [ConnectionState.UNREACHABLE]: { color: BrandColors.error, bg: BrandColors.errorContainer },
    [ConnectionState.IDLE]: { color: BrandColors.textSecondary, bg: '#1A254D' },
  };
  const { color, bg } = map[state];
  return (
    <StatusPill
      text={CONNECTION_LABELS[state]}
      color={color}
      containerColor={bg}
      leadingCheck={state === ConnectionState.CONNECTED}
    />
  );
};

export const AuthStatusBadge: React.FC<{ state: AuthSessionState }> = ({ state }) => {
  const map: Record<AuthSessionState, { color: string; bg: string }> = {
    [AuthSessionState.AUTHENTICATED]: { color: BrandColors.success, bg: BrandColors.successContainer },
    [AuthSessionState.AUTHENTICATING]: { color: BrandColors.cyan, bg: BrandColors.cyanMuted },
    [AuthSessionState.SESSION_EXPIRED]: { color: BrandColors.warning, bg: BrandColors.warningContainer },
    [AuthSessionState.ERROR]: { color: BrandColors.error, bg: BrandColors.errorContainer },
    [AuthSessionState.GUEST_READ_ONLY]: { color: BrandColors.textSecondary, bg: '#1A254D' },
  };
  const { color, bg } = map[state];
  return (
    <StatusPill
      text={AuthSessionStateLabels[state]}
      color={color}
      containerColor={bg}
      leadingCheck={state === AuthSessionState.AUTHENTICATED}
    />
  );
};

export const ApiStatusBadge: React.FC<{ status: ApiAvailabilityStatus }> = ({ status }) => {
  const map: Record<ApiAvailabilityStatus, { color: string; bg: string }> = {
    [ApiAvailabilityStatus.AVAILABLE]: { color: BrandColors.success, bg: BrandColors.successContainer },
    [ApiAvailabilityStatus.AUTH_REQUIRED]: { color: BrandColors.warning, bg: BrandColors.warningContainer },
    [ApiAvailabilityStatus.REDIRECT_307]: { color: BrandColors.warning, bg: BrandColors.warningContainer },
    [ApiAvailabilityStatus.NOT_FOUND]: { color: BrandColors.textTertiary, bg: '#1A254D' },
    [ApiAvailabilityStatus.FORBIDDEN]: { color: BrandColors.error, bg: BrandColors.errorContainer },
    [ApiAvailabilityStatus.ERROR]: { color: BrandColors.error, bg: BrandColors.errorContainer },
    [ApiAvailabilityStatus.NOT_CHECKED]: { color: BrandColors.textSecondary, bg: BrandColors.blueMuted },
  };
  const { color, bg } = map[status];
  return (
    <span
      className="inline-block rounded-lg px-2 py-0.5 text-[11px] font-medium border whitespace-nowrap"
      style={{ backgroundColor: bg, color, borderColor: `${color}4D` }}
    >
      {ApiAvailabilityLabels[status]}
    </span>
  );
};

export const ProvenanceBadge: React.FC<{ provenance: ProvenanceTag }> = ({ provenance }) => {
  const map: Record<ProvenanceTag, { color: string; bg: string }> = {
    [ProvenanceTag.CONFIRMED_IN_DEX]: { color: BrandColors.cyan, bg: BrandColors.cyanMuted },
    [ProvenanceTag.CONFIRMED_ON_ROUTER]: { color: BrandColors.success, bg: BrandColors.successContainer },
    [ProvenanceTag.HYPOTHESIS]: { color: BrandColors.warning, bg: BrandColors.warningContainer },
    [ProvenanceTag.NOT_ESTABLISHED]: { color: BrandColors.textTertiary, bg: '#1A254D' },
  };
  const { color, bg } = map[provenance];
  return (
    <span
      className="inline-block rounded-md px-1.5 py-0.5 text-[10px] font-mono-code font-medium border whitespace-nowrap"
      style={{ backgroundColor: bg, color, borderColor: `${color}45` }}
    >
      {ProvenanceLabels[provenance]}
    </span>
  );
};

export const ConfidenceBadge: React.FC<{ confidence: ConfidenceStatus }> = ({ confidence }) => {
  const map: Record<ConfidenceStatus, { color: string; bg: string }> = {
    [ConfidenceStatus.CONFIRMED]: { color: BrandColors.success, bg: BrandColors.successContainer },
    [ConfidenceStatus.HEURISTIC]: { color: BrandColors.cyan, bg: BrandColors.cyanMuted },
    [ConfidenceStatus.UNAVAILABLE]: { color: BrandColors.warning, bg: BrandColors.warningContainer },
  };
  const { color, bg } = map[confidence];
  return (
    <span
      className="inline-block rounded-md px-2 py-0.5 text-[11px] font-medium border whitespace-nowrap"
      style={{ backgroundColor: bg, color, borderColor: `${color}45` }}
    >
      {ConfidenceStatusLabels[confidence]}
    </span>
  );
};

interface DiagnosticCheckRowProps {
  label: string;
  resultText: string;
  state: CheckIndicatorState;
}

export const DiagnosticCheckRow: React.FC<DiagnosticCheckRowProps> = ({ label, resultText, state }) => {
  const icon =
    state === 'PASS' ? (
      <span className="w-5 h-5 rounded-full bg-[#29D386] text-[#06150E] flex items-center justify-center shrink-0">
        <Check className="w-3.5 h-3.5 stroke-[3]" />
      </span>
    ) : state === 'WARN' ? (
      <span className="w-5 h-5 rounded-full bg-[#F5B749] text-[#1F1403] flex items-center justify-center shrink-0">
        <AlertCircle className="w-3.5 h-3.5 stroke-[2.5]" />
      </span>
    ) : state === 'FAIL' ? (
      <span className="w-5 h-5 rounded-full bg-[#FF5F77] text-[#1E050A] flex items-center justify-center shrink-0">
        <X className="w-3.5 h-3.5 stroke-[3]" />
      </span>
    ) : (
      <span className="w-5 h-5 rounded-full bg-[#1A254D] text-[#98ACD0] flex items-center justify-center shrink-0">
        <Minus className="w-3.5 h-3.5" />
      </span>
    );

  const valueColor =
    state === 'PASS'
      ? '#FFFFFF'
      : state === 'WARN'
        ? BrandColors.warning
        : state === 'FAIL'
          ? BrandColors.error
          : BrandColors.textSecondary;

  return (
    <div className="flex items-center justify-between gap-2 py-1.5">
      <div className="flex items-center gap-2.5 min-w-0">
        {icon}
        <span className="text-sm text-white truncate">{label}</span>
      </div>
      <span className="font-mono-code text-xs sm:text-sm font-semibold shrink-0" style={{ color: valueColor }}>
        {resultText}
      </span>
    </div>
  );
};

export const DiagnosticStepRow: React.FC<{ step: DiagnosticStepResult; palette: ThemePalette }> = ({
  step,
  palette,
}) => {
  const cls = useThemeClass(palette);
  const map: Record<DiagnosticStepStatus, { color: string; bg: string }> = {
    [DiagnosticStepStatus.PASS]: { color: BrandColors.success, bg: BrandColors.successContainer },
    [DiagnosticStepStatus.WARN]: { color: BrandColors.warning, bg: BrandColors.warningContainer },
    [DiagnosticStepStatus.FAIL]: { color: BrandColors.error, bg: BrandColors.errorContainer },
    [DiagnosticStepStatus.SKIPPED]: { color: BrandColors.textTertiary, bg: '#1A254D' },
  };
  const { color, bg } = map[step.status];

  return (
    <div
      className={`rounded-2xl border ${cls.secondarySurfaceBg} p-3 space-y-1.5`}
      style={{ borderColor: `${color}40` }}
    >
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-2 min-w-0">
          <span
            className="w-6 h-6 rounded-full flex items-center justify-center font-mono-code text-xs font-bold shrink-0"
            style={{ backgroundColor: bg, color }}
          >
            {step.stepNumber}
          </span>
          <span className="text-sm font-semibold text-white truncate">{step.title}</span>
        </div>
        <span
          className="px-2 py-0.5 rounded-lg text-[11px] font-medium border shrink-0"
          style={{ backgroundColor: bg, color, borderColor: `${color}45` }}
        >
          {DiagnosticStepStatusLabels[step.status]}
          {step.httpCode != null ? ` • ${step.httpCode}` : ''}
        </span>
      </div>
      {step.category !== DiagnosticFailureCategory.NONE && (
        <div className="text-xs font-medium" style={{ color }}>
          Категория: {FailureCategoryLabels[step.category]}
        </div>
      )}
      <p className="text-xs text-[#98ACD0] break-words">{step.detail}</p>
      {step.redirectLocation && (
        <p className="text-xs font-mono-code text-[#F5B749] break-all">Location: {step.redirectLocation}</p>
      )}
      {step.provenance && <ProvenanceBadge provenance={step.provenance} />}
    </div>
  );
};
