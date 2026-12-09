import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { FacilityBWorkspace } from './FacilityBWorkspace';

describe('FacilityBWorkspace received package summary', () => {
  it('puts consent, integrity, validation, access, and resource evidence before raw JSON', async () => {
    const user = userEvent.setup();
    const transfer = {
      id: 'transfer-one', consentId: 'consent-one', patientName: 'Alex Morgan (Synthetic)',
      senderOrganizationId: 'org-a', senderOrganizationName: 'Synthetic General Hospital A',
      recipientOrganizationId: 'org-b', recipientOrganizationName: 'Synthetic Specialty Hospital B',
      purpose: 'TREATMENT', resourceTypes: ['Patient', 'Observation'], status: 'ACCESSED',
      bundleHash: 'synthetic-hash', deliveredAt: '2026-07-17T12:00:00Z', createdAt: '2026-07-16T12:00:00Z',
    };
    const bundle = { resourceType: 'Bundle', entry: [{ resource: { resourceType: 'Patient' } }, { resource: { resourceType: 'Observation' } }] };
    render(
      <FacilityBWorkspace
        transfers={[transfer]}
        consents={[{ id: 'consent-one', transferId: 'transfer-one', status: 'APPROVED' }]}
        user={{ organizationId: 'org-b' }}
        onAccess={vi.fn()}
        onLoadAudit={vi.fn()}
        accessResults={{
          'transfer-one': {
            transfer,
            bundle,
            consentState: 'APPROVED',
            packageIntegrity: 'VERIFIED',
            fhirValidationState: 'VALID',
            accessStatus: 'ACCESSED',
          },
        }}
        clearBlocked={vi.fn()}
      />,
    );

    await user.click(screen.getByRole('button', { name: /Details/i }));
    expect(within(screen.getByRole('group', { name: 'Available actions' })).getByRole('button', { name: 'Check access' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Received package summary' })).toBeInTheDocument();
    expect(screen.getAllByText('Previously accessed')).toHaveLength(2);
    expect(screen.getByText('Verified during authorized access')).toBeInTheDocument();
    expect(screen.getByText('FHIR R4 Bundle validation passed during access')).toBeInTheDocument();
    expect(screen.getByText('Resources in this package')).toBeInTheDocument();
    expect(screen.getAllByText('Patient demographics')).not.toHaveLength(0);
    expect(screen.getAllByText('Observations')).not.toHaveLength(0);
    await user.click(screen.getByRole('tab', { name: 'FHIR data' }));
    expect(screen.getByRole('button', { name: 'View JSON' })).toBeInTheDocument();
  });
});
