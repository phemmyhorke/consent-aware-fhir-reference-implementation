import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { FacilityAWorkspace } from './FacilityAWorkspace';

describe('FacilityAWorkspace request controls', () => {
  it('explains all purposes and disables planned synthetic resources', () => {
    render(
      <FacilityAWorkspace
        organizations={[{ id: 'org-b', name: 'Synthetic Specialty Hospital B' }]}
        patients={[{ id: 'patient-one', displayName: 'Alex Morgan (Synthetic)' }]}
        transfers={[]}
        user={{ organizationId: 'org-a' }}
        onCreate={vi.fn()}
        onValidate={vi.fn()}
      />,
    );

    expect(screen.getByRole('option', { name: /Treatment · TREAT/i })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: /Care coordination · COC/i })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: /Patient-directed request · PATRQT/i })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: /Payment · HPAYMT/i })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: /Healthcare operations · HOPERAT/i })).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: /Patient demographics/i })).toBeEnabled();
    expect(screen.getByRole('checkbox', { name: /Allergies and intolerances/i })).toBeDisabled();
    expect(screen.getAllByText('Planned').length).toBeGreaterThan(0);
    expect(screen.getByLabelText('Permitted actions')).toHaveTextContent('Disclose the approved synthetic information');
    expect(screen.getByRole('heading', { name: 'Review before requesting consent' })).toBeInTheDocument();
  });

  it('submits clinical and consent dates and warns while the request is unsaved', async () => {
    const user = userEvent.setup();
    const onCreate = vi.fn().mockResolvedValue({ id: 'transfer-created' });
    const onDraftDirtyChange = vi.fn();
    render(
      <FacilityAWorkspace
        organizations={[{ id: 'org-b', name: 'Synthetic Specialty Hospital B' }]}
        patients={[{ id: 'patient-one', displayName: 'Alex Morgan (Synthetic)' }]}
        transfers={[]}
        user={{ organizationId: 'org-a' }}
        onCreate={onCreate}
        onValidate={vi.fn()}
        onDraftDirtyChange={onDraftDirtyChange}
      />,
    );

    await user.selectOptions(screen.getByLabelText('Synthetic patient'), 'patient-one');
    await user.selectOptions(screen.getByLabelText('Receiving organization'), 'org-b');
    fireEvent.change(screen.getByLabelText('Clinical data starts'), { target: { value: '2026-01-01' } });
    fireEvent.change(screen.getByLabelText('Clinical data ends'), { target: { value: '2026-06-30' } });
    fireEvent.change(screen.getByLabelText('Consent effective'), { target: { value: '2026-07-17T09:00' } });
    fireEvent.change(screen.getByLabelText('Consent expires'), { target: { value: '2026-07-24T09:00' } });
    expect(screen.getByText(/You have unsaved changes/i)).toBeInTheDocument();
    expect(onDraftDirtyChange).toHaveBeenCalledWith(true);
    await user.click(screen.getByRole('button', { name: 'Request patient consent' }));

    expect(onCreate).toHaveBeenCalledWith(expect.objectContaining({
      patientId: 'patient-one',
      recipientOrganizationId: 'org-b',
      dataPeriodStart: expect.stringContaining('2026-01-01'),
      dataPeriodEnd: expect.stringContaining('2026-06-30'),
      effectiveAt: expect.any(String),
      expiresAt: expect.any(String),
    }));
    expect(onDraftDirtyChange).toHaveBeenLastCalledWith(false);
  });

  it('keeps the selected transfer action in the persistent drawer footer', async () => {
    const user = userEvent.setup();
    const transfer = {
      id: 'transfer-approved',
      patientName: 'Alex Morgan (Synthetic)',
      senderOrganizationId: 'org-a',
      senderOrganizationName: 'Synthetic General Hospital A',
      recipientOrganizationId: 'org-b',
      recipientOrganizationName: 'Synthetic Specialty Hospital B',
      purpose: 'TREATMENT',
      resourceTypes: ['Patient'],
      status: 'APPROVED',
      createdAt: '2026-07-17T12:00:00Z',
    };
    render(
      <FacilityAWorkspace
        organizations={[{ id: 'org-b', name: 'Synthetic Specialty Hospital B' }]}
        patients={[{ id: 'patient-one', displayName: 'Alex Morgan (Synthetic)' }]}
        transfers={[transfer]}
        user={{ organizationId: 'org-a' }}
        onCreate={vi.fn()}
        onValidate={vi.fn()}
      />,
    );

    await user.click(screen.getByRole('button', { name: /Details/i }));
    const footer = screen.getByRole('group', { name: 'Available actions' });
    expect(within(footer).getByRole('button', { name: 'Validate and deliver' })).toBeEnabled();
    expect(within(screen.getByRole('dialog')).getAllByRole('button', { name: 'Validate and deliver' })).toHaveLength(1);
  });
});
