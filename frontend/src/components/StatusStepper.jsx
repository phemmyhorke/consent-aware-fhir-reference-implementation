import { LIFECYCLE_STEPS, TERMINAL_STATUSES } from '../constants';
import { statusLabel } from '../utils';
import { Icon } from './Icon';

export function StatusStepper({ status }) {
  const currentIndex = LIFECYCLE_STEPS.indexOf(status);
  const isTerminal = TERMINAL_STATUSES.includes(status);

  return (
    <div className="status-stepper" aria-label={`Transfer status: ${statusLabel(status)}`}>
      {LIFECYCLE_STEPS.map((step, index) => {
        const complete = !isTerminal && currentIndex >= index;
        const current = !isTerminal && currentIndex === index;
        return (
          <div
            className={`status-step ${complete ? 'status-step--complete' : ''} ${current ? 'status-step--current' : ''}`}
            key={step}
          >
            <span className="status-step__dot" aria-hidden="true">
              {complete ? <Icon name="check" size={14} strokeWidth={2.5} /> : index + 1}
            </span>
            <span aria-current={current ? 'step' : undefined}>{statusLabel(step)}</span>
          </div>
        );
      })}
      {isTerminal && (
        <div className="status-step status-step--terminal">
          <span className="status-step__dot" aria-hidden="true"><Icon name="alert-circle" size={14} strokeWidth={2.5} /></span>
          <span aria-current="step">{statusLabel(status)}</span>
        </div>
      )}
    </div>
  );
}
