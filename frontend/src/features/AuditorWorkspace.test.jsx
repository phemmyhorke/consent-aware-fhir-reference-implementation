import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { AuditorWorkspace } from './AuditorWorkspace';

describe('AuditorWorkspace flattened audit contract', () => {
  it('renders flattened actor and organization fields and reveals the FHIR AuditEvent JSON', async () => {
    const user = userEvent.setup();
    render(
      <AuditorWorkspace
        organizations={[{ id: 'org-a', name: 'Synthetic General Hospital A' }]}
        transfers={[{ id: 'transfer-one', consentId: 'consent-one', correlationId: 'correlation-full-reference' }]}
        chain={{ valid: true }}
        audits={[{
          id: 10,
          eventType: 'TRANSFER_REQUESTED',
          actorEmail: 'facility.a@synthetic.example',
          actorRole: 'FACILITY_USER',
          actorOrganizationId: 'org-a',
          outcome: 'SUCCESS',
          description: 'Synthetic transfer request recorded.',
          detail: 'Technical exchange detail.',
          targetId: 'transfer-one',
          targetType: 'TRANSFER',
          purposeOfUse: 'CARE_COORDINATION',
          correlationId: 'correlation-full-reference',
          previousHash: 'previous-hash-evidence',
          currentHash: 'current-hash-evidence',
          recordedAt: '2026-07-17T12:00:00Z',
          fhirAuditEventJson: JSON.stringify({ resourceType: 'AuditEvent', id: 'audit-10', action: 'C' }),
        }, {
          id: 11,
          eventType: 'CONSENT_DENIED',
          actorEmail: 'patient@synthetic.example',
          actorRole: 'PATIENT',
          outcome: 'DENIED',
          description: 'Synthetic consent denied.',
          targetId: 'consent-two',
          targetType: 'CONSENT',
          correlationId: 'correlation-two',
          recordedAt: '2026-07-17T13:00:00Z',
        }]}
      />,
    );

    expect(screen.getByText('facility.a@synthetic.example')).toBeInTheDocument();
    expect(screen.getAllByText('Synthetic General Hospital A').length).toBeGreaterThan(0);
    expect(screen.getByText('Create')).toBeInTheDocument();
    expect(screen.getByLabelText('Event type')).toHaveValue('');
    await user.selectOptions(screen.getByLabelText('Event type'), 'TRANSFER_REQUESTED');
    expect(screen.getAllByText('Transfer requested').length).toBeGreaterThan(0);
    expect(within(screen.getByRole('region', { name: 'Audit records' })).getAllByRole('row')).toHaveLength(2);
    await user.type(screen.getByLabelText('Actor'), 'no matching actor');
    expect(screen.getByRole('heading', { name: 'No matching audit events' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Clear' }));
    await user.selectOptions(screen.getByLabelText('Event type'), 'TRANSFER_REQUESTED');
    await user.click(screen.getByRole('button', { name: 'Details' }));
    expect(screen.getByRole('dialog', { name: 'Transfer requested' })).toBeInTheDocument();
    expect(screen.getAllByText('correlation-full-reference').length).toBeGreaterThan(0);
    expect(screen.getByText('consent-one')).toBeInTheDocument();
    expect(screen.getByText('Technical exchange detail.')).toBeInTheDocument();
    expect(screen.getByText('HL7 v3 ActReason: COC')).toBeInTheDocument();
    expect(screen.getByText('previous-hash-evidence')).toBeInTheDocument();
    expect(screen.getByText('current-hash-evidence')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'View JSON' }));
    expect(screen.getByText(/audit-10/)).toBeInTheDocument();
  });

  it('limits the initial evidence table and exposes no mutation actions', () => {
    const audits = Array.from({ length: 20 }, (_, index) => ({
      id: `audit-${index}`,
      eventType: 'PACKAGE_ACCESSED',
      actorEmail: 'auditor@synthetic.example',
      actorRole: 'SYSTEM_AUDITOR',
      outcome: 'SUCCESS',
      recordedAt: `2026-07-${String((index % 20) + 1).padStart(2, '0')}T12:00:00Z`,
    }));
    render(<AuditorWorkspace audits={audits} chain={{ valid: true }} />);

    expect(screen.getByText('Showing 12 of 20 matching audit records')).toBeInTheDocument();
    expect(screen.getAllByRole('rowheader')).toHaveLength(12);
    expect(screen.getByText('Read-only')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Create|Approve|Revoke|Deliver|Modify/i })).not.toBeInTheDocument();
  });

  it('explains a wrong-organization denial in plain language while retaining the technical code', async () => {
    const user = userEvent.setup();
    render(<AuditorWorkspace audits={[{
      id: 'wrong-org',
      eventType: 'AUTHORIZATION_DENIED',
      actorEmail: 'facility.a@synthetic.example',
      actorRole: 'FACILITY_USER',
      outcome: 'DENIED',
      detail: 'ACCESS_ORGANIZATION_MISMATCH',
      recordedAt: '2026-07-17T12:00:00Z',
    }]} chain={{ valid: true }} />);

    await user.click(screen.getByRole('button', { name: 'Details' }));
    expect(screen.getByRole('heading', { name: 'Access blocked because the authenticated organization is not the authorized recipient' })).toBeInTheDocument();
    expect(screen.getAllByText('ACCESS_ORGANIZATION_MISMATCH').length).toBeGreaterThan(0);
  });
});
