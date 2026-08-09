import { Icon } from './Icon';

export function BlockedAccess({ message, onDismiss }) {
  if (!message) return null;
  const detail = typeof message === 'string' ? message : message.message;
  const title = typeof message === 'string' ? 'Access blocked and audited' : message.title;
  return (
    <div className="blocked-access" role="alert" data-reason={typeof message === 'object' ? message.code : undefined}>
      <span className="blocked-access__icon"><Icon name="x-circle" size={22} /></span>
      <div>
        {title !== 'Access blocked and audited' && <span className="blocked-access__eyebrow">Access blocked and audited</span>}
        <strong>{title}</strong>
        <p>{detail}</p>
      </div>
      {onDismiss && (
        <button type="button" className="button button--secondary button--compact" onClick={onDismiss}>
          Dismiss
        </button>
      )}
    </div>
  );
}
