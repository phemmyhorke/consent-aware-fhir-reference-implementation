import { TERMINAL_STATUSES } from '../constants';
import { statusLabel } from '../utils';
import { Icon } from './Icon';

const OUTCOME_PRESENTATION = {
  SUCCESS: { tone: 'success', icon: 'check' },
  FAILURE: { tone: 'danger', icon: 'x' },
  TAMPERED: { tone: 'danger', icon: 'alert-circle' },
};

export function StatusPill({ status }) {
  const normalized = status || 'UNKNOWN';
  const outcomePresentation = OUTCOME_PRESENTATION[normalized];
  const tone = outcomePresentation?.tone || (TERMINAL_STATUSES.includes(normalized)
    ? 'danger'
    : ['APPROVED', 'DELIVERED', 'ACCESSED', 'FHIR_VALIDATED'].includes(normalized)
      ? 'success'
      : normalized === 'CONSENT_PENDING'
        ? 'warning'
        : 'info');
  return (
    <span className={`status-badge status-badge--${tone}`}>
      {outcomePresentation && <Icon className="status-badge__marker" name={outcomePresentation.icon} size={13} strokeWidth={2.4} />}
      {statusLabel(normalized)}
    </span>
  );
}
