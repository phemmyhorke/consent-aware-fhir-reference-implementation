import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { OverviewWorkspace } from './OverviewWorkspace';

describe('OverviewWorkspace', () => {
  it('derives actual metrics, pending actions, distributions, lifecycle, and sorted recent activity', async () => {
    const user = userEvent.setup();
    const onNavigate = vi.fn();
    const transfers = [
      { id: 'older', patientName: 'Older Patient', senderOrganizationId: 'org-a', recipientOrganizationId: 'org-b', purpose: 'TREATMENT', status: 'APPROVED', updatedAt: '2026-07-10T12:00:00Z' },
      { id: 'newer', patientName: 'Newer Patient', senderOrganizationId: 'org-b', recipientOrganizationId: 'org-a', purpose: 'CARE_COORDINATION', status: 'DELIVERED', updatedAt: '2026-07-16T12:00:00Z' },
      { id: 'blocked', patientName: 'Blocked Patient', senderOrganizationId: 'org-a', recipientOrganizationId: 'org-b', purpose: 'PAYMENT', status: 'DENIED', updatedAt: '2026-07-12T12:00:00Z' },
    ];
    const consents = [{ id: 'pending', status: 'PENDING' }, { id: 'approved', status: 'APPROVED' }];
    render(<OverviewWorkspace user={{ role: 'FACILITY_USER', organizationId: 'org-a' }} transfers={transfers} consents={consents} chain={{ valid: true }} onNavigate={onNavigate} />);

    expect(screen.getByRole('heading', { name: 'Other actions' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Consent distribution' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Lifecycle summary' })).toBeInTheDocument();
    expect(screen.getAllByText(/1 approved request is ready for validation/i)).toHaveLength(1);
    expect(screen.getAllByRole('rowheader')[0]).toHaveTextContent('Newer Patient');
    await user.click(screen.getByRole('button', { name: 'Open FHIR validation' }));
    expect(onNavigate).toHaveBeenCalledWith('validation');
  });

  it('renders genuinely different patient and auditor overview structures', () => {
    const onNavigate = vi.fn();
    const consents = [{
      id: 'consent-one',
      requesterOrganizationName: 'Synthetic Facility A',
      recipientOrganizationName: 'Synthetic Facility B',
      purpose: 'TREATMENT',
      status: 'PENDING',
      createdAt: '2026-07-17T12:00:00Z',
    }];
    const { rerender } = render(<OverviewWorkspace user={{ role: 'PATIENT' }} transfers={[]} consents={consents} chain={{ valid: true }} onNavigate={onNavigate} />);

    expect(screen.getByRole('heading', { name: 'What your decision controls' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Review consent requests' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Lifecycle summary' })).not.toBeInTheDocument();

    rerender(<OverviewWorkspace user={{ role: 'SYSTEM_AUDITOR' }} transfers={[]} consents={[]} audits={[{ id: 'audit-one', eventType: 'CONSENT_APPROVED', outcome: 'SUCCESS', recordedAt: '2026-07-17T12:00:00Z' }]} chain={{ valid: true }} onNavigate={onNavigate} />);
    expect(screen.getByText('Read-only system assurance')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Latest recorded events' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Create|Approve|Revoke|Deliver|Modify/i })).not.toBeInTheDocument();
  });
});
