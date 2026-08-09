import { asArray, formatDate } from '../utils';
import { Icon } from './Icon';

export function AuditTimeline({ audits, chain }) {
  const events = asArray(audits).filter(Boolean);
  const chainValid = chain?.valid ?? chain?.chainValid ?? chain?.verified;
  const chainState = chainValid === true
    ? { label: 'Hash chain verified', tone: 'valid' }
    : chainValid === false
      ? { label: 'Chain verification failed', tone: 'invalid' }
      : { label: 'Chain status unavailable', tone: 'unknown' };

  return (
    <section className="panel" aria-labelledby="audit-title">
      <div className="section-heading">
        <div>
          <p className="eyebrow">Tamper-evident audit</p>
          <h2 id="audit-title">Transfer event timeline</h2>
        </div>
        <span className={`chain-state chain-state--${chainState.tone}`}>
          <Icon name={chainState.tone === 'valid' ? 'check-circle-2' : chainState.tone === 'invalid' ? 'alert-circle' : 'info'} size={16} />
          {chainState.label}
        </span>
      </div>
      {events.length === 0 ? (
        <div className="empty-state empty-state--compact">No audit events are available for the current view.</div>
      ) : (
        <ol className="timeline">
          {events.map((event, index) => {
            const actor = typeof event.actor === 'string'
              ? event.actor
              : event.actor?.email || event.actor?.displayName || event.actor?.userId || event.actorEmail;
            const description = event.description
              || event.detail
              || (typeof event.outcome === 'string' ? event.outcome : null)
              || 'Recorded in the synthetic exchange audit chain.';
            return (
              <li key={event.id || event.sequence || `${event.eventType || 'audit'}-${index}`}>
                <span className="timeline__marker" aria-hidden="true" />
                <div>
                  <div className="timeline__topline">
                    <strong>{event.eventType || event.type || event.action || 'Audit event'}</strong>
                    <time>{formatDate(event.recordedAt || event.timestamp || event.createdAt)}</time>
                  </div>
                  <p>{description}</p>
                  {(event.correlationId || actor) && (
                    <small>
                      {actor ? `Actor: ${actor}` : ''}
                      {actor && event.correlationId ? ' · ' : ''}
                      {event.correlationId ? `Correlation: ${event.correlationId}` : ''}
                    </small>
                  )}
                </div>
              </li>
            );
          })}
        </ol>
      )}
    </section>
  );
}
