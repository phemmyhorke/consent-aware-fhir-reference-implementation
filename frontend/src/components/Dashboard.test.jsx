import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ToastProvider } from './ToastProvider';
import { api } from '../api/client';
import { Dashboard } from './Dashboard';

vi.mock('../api/client', () => ({
  ApiError: class ApiError extends Error {},
  api: {
    transfers: vi.fn().mockResolvedValue([]),
    consents: vi.fn().mockResolvedValue([]),
    readiness: vi.fn().mockResolvedValue({}),
    auditChain: vi.fn().mockResolvedValue({ events: [] }),
    organizations: vi.fn().mockResolvedValue([
      { id: 'org-a', name: 'Synthetic General Hospital A' },
      { id: 'org-b', name: 'Synthetic Specialty Hospital B' },
    ]),
    patients: vi.fn().mockResolvedValue([{ id: 'patient-one', displayName: 'Alex Morgan (Synthetic)' }]),
    resourceTypes: vi.fn().mockResolvedValue(['Patient', 'Encounter', 'Observation', 'Condition']),
    resourceTypeCatalog: vi.fn().mockResolvedValue([]),
  },
}));

describe('Dashboard transfer draft navigation guard', () => {
  it('requires explicit confirmation before sidebar navigation discards a dirty transfer draft', async () => {
    const user = userEvent.setup();
    render(
      <ToastProvider>
        <Dashboard
          user={{
            role: 'FACILITY_USER',
            organizationId: 'org-a',
            organizationName: 'Synthetic General Hospital A',
            displayName: 'Facility A clinician',
            email: 'facility.a@synthetic.example',
          }}
          onLogout={vi.fn()}
        />
      </ToastProvider>,
    );

    await screen.findByRole('heading', { level: 1, name: 'Overview' });
    await user.click(screen.getByRole('button', { name: 'Transfer requests' }));
    await screen.findByRole('heading', { level: 1, name: 'Transfer requests' });
    await user.selectOptions(screen.getByLabelText('Synthetic patient'), 'patient-one');

    await user.click(screen.getByRole('button', { name: 'Overview' }));
    expect(screen.getByRole('dialog', { name: 'Discard this transfer draft?' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Transfer requests' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(screen.queryByRole('dialog', { name: 'Discard this transfer draft?' })).not.toBeInTheDocument();
    expect(screen.getByRole('heading', { level: 1, name: 'Transfer requests' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Overview' }));
    await user.click(screen.getByRole('button', { name: 'Discard draft and leave' }));
    await waitFor(() => expect(screen.getByRole('heading', { level: 1, name: 'Overview' })).toBeInTheDocument());
  });

  it('loads the organization directory for the patient workspace', async () => {
    api.consents.mockResolvedValueOnce([{
      id: 'consent-patient',
      transferId: 'transfer-patient',
      requesterOrganizationId: 'org-a',
      recipientOrganizationId: 'org-b',
      purpose: 'TREATMENT',
      resourceTypes: ['Patient'],
      status: 'PENDING',
      expiresAt: '2026-07-24T12:00:00Z',
    }]);
    render(
      <ToastProvider>
        <Dashboard
          user={{
            role: 'PATIENT',
            displayName: 'Alex Morgan (Synthetic)',
            email: 'patient@synthetic.example',
          }}
          onLogout={vi.fn()}
        />
      </ToastProvider>,
    );

    await screen.findByRole('heading', { level: 1, name: 'Consent decisions' });
    expect((await screen.findAllByText('Synthetic General Hospital A')).length).toBeGreaterThan(0);
    expect(screen.getAllByText('Synthetic Specialty Hospital B').length).toBeGreaterThan(0);
    expect(api.organizations).toHaveBeenCalled();
  });
});
