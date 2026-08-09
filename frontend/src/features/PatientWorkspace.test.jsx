import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { PatientWorkspace } from './PatientWorkspace';

const pendingConsent = {
  id: 'consent-one',
  transferId: 'transfer-one',
  requesterOrganizationId: 'org-a',
  requesterOrganizationName: 'Synthetic General Hospital A',
  recipientOrganizationId: 'org-b',
  recipientOrganizationName: 'Synthetic Specialty Hospital B',
  purpose: 'CARE_COORDINATION',
  resourceTypes: ['Patient', 'Encounter', 'Consent', 'Practitioner', 'PractitionerRole', 'Provenance'],
  requestedActions: ['DISCLOSE', 'ACCESS'],
  status: 'PENDING',
  effectiveAt: '2026-07-17T12:00:00Z',
  expiresAt: '2026-07-24T12:00:00Z',
  dataPeriodStart: '2026-01-01T00:00:00Z',
  dataPeriodEnd: '2026-06-30T23:59:59Z',
  createdAt: '2026-07-17T12:00:00Z',
};

describe('PatientWorkspace consent review', () => {
  it('shows the full consent scope and calls approval only after confirmation', async () => {
    const user = userEvent.setup();
    const onDecision = vi.fn().mockResolvedValue({ ...pendingConsent, status: 'APPROVED' });
    render(<PatientWorkspace consents={[pendingConsent]} onDecision={onDecision} onRevoke={vi.fn()} />);

    await user.click(screen.getByRole('button', { name: 'Review' }));
    expect(screen.getByRole('dialog', { name: /Request from Synthetic General Hospital A/i })).toBeInTheDocument();
    expect(screen.getByText('HL7 v3 ActReason: COC')).toBeInTheDocument();
    expect(screen.getByText('Disclose the approved synthetic information')).toBeInTheDocument();
    expect(screen.getByText('Clinical data period').closest('div')).toHaveTextContent(/through/i);
    expect(screen.getByText('Patient demographics')).toBeInTheDocument();
    const clinicalSection = screen.getByRole('heading', { name: 'What information categories are included?' }).closest('section');
    expect(within(clinicalSection).queryByText('Consent evidence')).not.toBeInTheDocument();
    await user.click(screen.getByText('FHIR and system evidence details'));
    const evidenceSection = screen.getByRole('heading', { name: 'What exchange evidence will the system add?' }).closest('section');
    expect(within(evidenceSection).getByText(/Consent evidence/)).toBeInTheDocument();
    expect(within(evidenceSection).getByText(/Consent decision source/)).toBeInTheDocument();
    expect(screen.getByText(/not additional clinical categories selected by the requester/i)).toBeInTheDocument();
    expect(screen.getByText(/AuditEvent records are kept separately/i)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Approve request' }));
    expect(onDecision).not.toHaveBeenCalled();
    expect(screen.getByRole('dialog', { name: 'Approve this consent request?' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Approve consent' }));
    expect(onDecision).toHaveBeenCalledTimes(1);
    expect(onDecision).toHaveBeenCalledWith('consent-one', 'APPROVE');
  });

  it('resolves requester and recipient names from the organization directory when consent payloads contain IDs only', async () => {
    const user = userEvent.setup();
    const consentWithIds = {
      ...pendingConsent,
      requesterOrganizationName: undefined,
      recipientOrganizationName: undefined,
    };
    render(
      <PatientWorkspace
        consents={[consentWithIds]}
        organizations={[
          { id: 'org-a', name: 'Directory Facility A' },
          { id: 'org-b', name: 'Directory Facility B' },
        ]}
        onDecision={vi.fn()}
        onRevoke={vi.fn()}
      />,
    );

    expect(screen.getAllByText('Directory Facility A').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Directory Facility B').length).toBeGreaterThan(0);
    await user.click(screen.getByRole('button', { name: 'Review' }));
    expect(screen.getByRole('dialog', { name: 'Request from Directory Facility A' })).toBeInTheDocument();
    expect(screen.getAllByText('Directory Facility B').length).toBeGreaterThan(0);
  });

  it('requires confirmation before denial and revocation', async () => {
    const user = userEvent.setup();
    const onDecision = vi.fn().mockResolvedValue({ status: 'DENIED' });
    const onRevoke = vi.fn().mockResolvedValue({ status: 'REVOKED' });
    const { rerender } = render(<PatientWorkspace consents={[pendingConsent]} onDecision={onDecision} onRevoke={onRevoke} />);
    await user.click(screen.getByRole('button', { name: 'Review' }));
    await user.click(screen.getByRole('button', { name: 'Deny request' }));
    expect(onDecision).not.toHaveBeenCalled();
    await user.click(screen.getByRole('button', { name: 'Deny request' }));
    expect(onDecision).toHaveBeenCalledWith('consent-one', 'DENY');

    rerender(<PatientWorkspace consents={[{ ...pendingConsent, status: 'APPROVED' }]} onDecision={onDecision} onRevoke={onRevoke} />);
    await user.click(screen.getByRole('button', { name: 'Review' }));
    await user.click(screen.getByRole('button', { name: 'Revoke consent' }));
    expect(onRevoke).not.toHaveBeenCalled();
    await user.click(screen.getByRole('button', { name: 'Revoke consent' }));
    expect(onRevoke).toHaveBeenCalledTimes(1);
  });
});
