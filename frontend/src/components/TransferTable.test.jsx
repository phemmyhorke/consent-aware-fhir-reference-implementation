import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { TransferTable } from './TransferTable';

const transfers = [
  {
    id: 'transfer-one',
    consentId: 'consent-one',
    patientName: 'Alex Morgan (Synthetic)',
    senderOrganizationId: 'org-a',
    senderOrganizationName: 'Synthetic General Hospital A',
    recipientOrganizationId: 'org-b',
    recipientOrganizationName: 'Synthetic Specialty Hospital B',
    purpose: 'TREATMENT',
    resourceTypes: ['Patient', 'Observation', 'Consent', 'Practitioner', 'PractitionerRole', 'Provenance'],
    status: 'APPROVED',
    createdAt: '2026-07-10T12:00:00Z',
  },
  {
    id: 'transfer-two',
    consentId: 'consent-two',
    patientName: 'Jordan Lee (Synthetic)',
    senderOrganizationId: 'org-a',
    senderOrganizationName: 'Synthetic General Hospital A',
    recipientOrganizationId: 'org-c',
    recipientOrganizationName: 'Synthetic Community Clinic',
    purpose: 'PAYMENT',
    resourceTypes: ['Patient'],
    status: 'DENIED',
    createdAt: '2026-07-15T12:00:00Z',
  },
];

const consents = [
  { id: 'consent-one', transferId: 'transfer-one', status: 'APPROVED' },
  { id: 'consent-two', transferId: 'transfer-two', status: 'DENIED' },
];

describe('TransferTable', () => {
  it('shows the complete transfer contract and combines search, status, purpose, organization, and date filters', async () => {
    const user = userEvent.setup();
    render(<TransferTable transfers={transfers} consents={consents} mode="sent" user={{ organizationId: 'org-a' }} onSelect={vi.fn()} />);

    const region = screen.getByRole('region', { name: 'Transfer records' });
    expect(screen.getByRole('group', { name: 'Search, filter, and sort transfer records' })).toBeInTheDocument();
    expect(within(region).getByRole('table', { name: 'Transfer records' })).toBeInTheDocument();
    ['Patient', 'Recipient', 'Purpose', 'Resource scope', 'Consent', 'Transfer', 'Created', 'Actions'].forEach((heading) => expect(within(region).getByRole('columnheader', { name: heading })).toBeInTheDocument());
    expect(within(region).queryByRole('columnheader', { name: 'Requester' })).not.toBeInTheDocument();
    expect(screen.getByText('Showing 2 of 2 matching transfers')).toBeInTheDocument();
    expect(screen.getByText('2 clinical categories')).toBeInTheDocument();
    expect(screen.getAllByLabelText('System-generated exchange evidence: 4 types').length).toBeGreaterThan(0);
    expect(screen.getAllByText('Synthetic record')[0]).toHaveClass('sr-only');
    expect([...document.querySelectorAll('[data-label="Purpose"]')].some((cell) => cell.textContent.includes('Treatment · HL7 TREAT'))).toBe(true);
    expect(document.querySelectorAll('.data-table__actions--single')).toHaveLength(2);

    await user.type(screen.getByLabelText('Search'), 'Community Clinic');
    expect(screen.queryByText('Alex Morgan (Synthetic)')).not.toBeInTheDocument();
    expect(screen.getByText('Jordan Lee (Synthetic)')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Clear' }));

    await user.selectOptions(screen.getByLabelText('Transfer status'), 'DENIED');
    await user.selectOptions(screen.getByLabelText('Consent status'), 'DENIED');
    await user.selectOptions(screen.getByLabelText('Purpose'), 'PAYMENT');
    await user.selectOptions(screen.getByLabelText('Organization'), 'org-c');
    await user.type(screen.getByLabelText('From'), '2026-07-14');
    expect(screen.queryByText('Alex Morgan (Synthetic)')).not.toBeInTheDocument();
    expect(screen.getByText('Jordan Lee (Synthetic)')).toBeInTheDocument();
  });

  it('sorts explicitly and limits dense result sets with an announced count', async () => {
    const user = userEvent.setup();
    const many = Array.from({ length: 12 }, (_, index) => ({
      ...transfers[0],
      id: `transfer-${index}`,
      consentId: undefined,
      patientName: `Synthetic Patient ${String(index).padStart(2, '0')}`,
      createdAt: `2026-07-${String(index + 1).padStart(2, '0')}T12:00:00Z`,
    }));
    render(<TransferTable transfers={many} mode="sent" user={{ organizationId: 'org-a' }} onSelect={vi.fn()} />);
    expect(screen.getByText('Showing 10 of 12 matching transfers')).toBeInTheDocument();
    expect(screen.getAllByRole('rowheader')).toHaveLength(10);
    await user.selectOptions(screen.getByLabelText('Results shown'), '25');
    expect(screen.getByText('Showing 12 of 12 matching transfers')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText('Sort'), 'patient-asc');
    expect(screen.getAllByRole('rowheader')[0]).toHaveTextContent('Synthetic Patient 00');
  });

  it('treats only delivered records as received packages and shows available exchange evidence', () => {
    const delivered = {
      ...transfers[0],
      status: 'DELIVERED',
      recipientOrganizationId: 'org-b',
      deliveredAt: '2026-07-17T14:00:00Z',
      bundleHash: 'synthetic-digest',
    };
    const pending = {
      ...transfers[1],
      status: 'CONSENT_PENDING',
      recipientOrganizationId: 'org-b',
    };
    render(
      <TransferTable
        transfers={[delivered, pending]}
        consents={consents}
        evidenceByTransfer={{ 'transfer-one': { packageIntegrity: 'VERIFIED', fhirValidationState: 'VALID' } }}
        mode="received"
        user={{ organizationId: 'org-b' }}
        onSelect={vi.fn()}
      />,
    );

    expect(screen.getByText('Alex Morgan (Synthetic)')).toBeInTheDocument();
    expect(screen.queryByText('Jordan Lee (Synthetic)')).not.toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: 'Integrity' })).toBeInTheDocument();
    expect(screen.getByRole('columnheader', { name: 'FHIR validation' })).toBeInTheDocument();
    expect(screen.getByText('Verified on access')).toBeInTheDocument();
    expect(screen.getByText('Valid on access')).toBeInTheDocument();
    expect(screen.getByText('Not yet opened')).toBeInTheDocument();
  });

  it('shows a successful open as history after consent is revoked', () => {
    const revoked = {
      ...transfers[0],
      status: 'REVOKED',
      consentStatus: 'REVOKED',
      deliveredAt: '2026-07-17T14:00:00Z',
      accessedAt: '2026-07-17T14:15:00Z',
    };
    render(<TransferTable transfers={[revoked]} mode="received" user={{ organizationId: 'org-b' }} />);
    const row = screen.getByRole('row', { name: /Alex Morgan/ });
    expect(screen.getByRole('columnheader', { name: 'Access history' })).toBeInTheDocument();
    expect(within(row).getAllByText('Revoked')).toHaveLength(2);
    expect(within(row).getByText('Previously accessed')).toBeInTheDocument();
  });

  it('identifies rows with both a workflow action and details as multi-action rows', () => {
    render(
      <TransferTable
        transfers={[transfers[0]]}
        consents={consents}
        mode="sent"
        user={{ organizationId: 'org-a' }}
        onSelect={vi.fn()}
        actionFor={() => <button type="button">Validate &amp; deliver</button>}
      />,
    );

    expect(document.querySelector('.data-table__actions')).toHaveClass('data-table__actions--multi');
    expect(screen.getByRole('button', { name: 'Validate & deliver' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Details' })).toBeInTheDocument();
  });
});
