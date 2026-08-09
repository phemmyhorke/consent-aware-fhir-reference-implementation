import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { AuditTimeline } from './AuditTimeline';

describe('AuditTimeline', () => {
  it('does not claim an unavailable chain result is verified', () => {
    render(<AuditTimeline audits={[]} chain={{}} />);

    expect(screen.getByText('Chain status unavailable')).toBeInTheDocument();
    expect(screen.queryByText('Hash chain verified')).not.toBeInTheDocument();
    expect(screen.getByText('No audit events are available for the current view.')).toBeInTheDocument();
  });

  it('renders backend-compatible audit fallbacks without leaking object values into JSX', () => {
    render(
      <AuditTimeline
        chain={{ chainValid: false }}
        audits={[
          null,
          {
            id: 'audit-1',
            eventType: 'TRANSFER_REQUESTED',
            actor: { displayName: 'Synthetic Clinician' },
            detail: 'Synthetic transfer request recorded.',
            correlationId: 'correlation-1',
          },
        ]}
      />,
    );

    expect(screen.getByText('Chain verification failed')).toBeInTheDocument();
    expect(screen.getByText('Synthetic transfer request recorded.')).toBeInTheDocument();
    expect(screen.getByText('Actor: Synthetic Clinician · Correlation: correlation-1')).toBeInTheDocument();
  });
});
