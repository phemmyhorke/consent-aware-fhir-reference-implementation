import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { FhirValidationWorkspace } from './FhirValidationWorkspace';

describe('FhirValidationWorkspace', () => {
  it('validates the synthetic sample and groups issues by severity with resource and path context', async () => {
    const user = userEvent.setup();
    const onValidateFhir = vi.fn().mockResolvedValue({
      valid: false,
      resourceTypes: ['Patient'],
      issues: [
        { severity: 'error', code: 'required', location: 'Bundle.entry[0].resource.Patient.name', message: 'A patient name is required.' },
        { severity: 'warning', code: 'business-rule', location: 'Bundle.timestamp', message: 'Timestamp should be current.' },
        { severity: 'information', code: 'informational', location: 'Bundle', message: 'Profile information.' },
      ],
    });
    render(<FhirValidationWorkspace transfers={[]} consents={[]} user={{ organizationId: 'org-a' }} onValidate={vi.fn()} onValidateFhir={onValidateFhir} />);

    expect(screen.getByRole('textbox', { name: 'FHIR Bundle JSON' }).value).toContain('synthetic-validation-sample');
    await user.click(screen.getByRole('button', { name: 'Run FHIR R4 Bundle validation' }));
    expect(onValidateFhir).toHaveBeenCalledWith(expect.objectContaining({
      resourceType: 'Bundle',
      meta: expect.objectContaining({
        tag: expect.arrayContaining([expect.objectContaining({
          system: 'https://synthetic.example/fhir/tags',
          code: 'synthetic-data',
        })]),
      }),
    }));
    expect(screen.getByRole('heading', { name: /Errors 1/i })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /Warnings 1/i })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: /Information 1/i })).toBeInTheDocument();
    expect(screen.getByText(/Resource: Patient/i)).toBeInTheDocument();
    expect(screen.getByText(/Bundle.entry\[0\].resource.Patient.name/i)).toBeInTheDocument();
  });

  it('reports malformed JSON locally without calling the API', async () => {
    const user = userEvent.setup();
    const onValidateFhir = vi.fn();
    render(<FhirValidationWorkspace transfers={[]} user={{ organizationId: 'org-a' }} onValidate={vi.fn()} onValidateFhir={onValidateFhir} />);
    const editor = screen.getByRole('textbox', { name: 'FHIR Bundle JSON' });
    fireEvent.change(editor, { target: { value: '{broken' } });
    await user.click(screen.getByRole('button', { name: 'Run FHIR R4 Bundle validation' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Fix the JSON syntax');
    expect(onValidateFhir).not.toHaveBeenCalled();
  });

  it('exposes the upload control to keyboard focus', async () => {
    const user = userEvent.setup();
    render(<FhirValidationWorkspace transfers={[]} user={{ organizationId: 'org-a' }} onValidate={vi.fn()} onValidateFhir={vi.fn()} />);
    const upload = screen.getByLabelText('Upload JSON');

    await user.tab();
    await user.tab();
    expect(upload).toHaveFocus();
    expect(upload.closest('.file-button')).toBeInTheDocument();
  });

  it('locks every editor control while standalone validation is in progress', () => {
    render(
      <FhirValidationWorkspace
        transfers={[]}
        user={{ organizationId: 'org-a' }}
        onValidate={vi.fn()}
        onValidateFhir={vi.fn()}
        isBusy={(key) => key === 'validate-standalone'}
      />,
    );

    expect(screen.getByRole('button', { name: 'Load synthetic sample' })).toBeDisabled();
    expect(screen.getByLabelText('Upload JSON')).toBeDisabled();
    expect(screen.getByLabelText('Upload JSON').closest('.file-button')).toHaveAttribute('aria-disabled', 'true');
    expect(screen.getByRole('textbox', { name: 'FHIR Bundle JSON' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Validating Bundle…' })).toBeDisabled();
  });

  it('places delivery actions in the selected transfer drawer footer', async () => {
    const user = userEvent.setup();
    render(
      <FhirValidationWorkspace
        transfers={[{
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
        }]}
        user={{ organizationId: 'org-a' }}
        onValidate={vi.fn()}
        onValidateFhir={vi.fn()}
      />,
    );

    await user.click(screen.getByRole('button', { name: /Details/i }));
    const footer = screen.getByRole('group', { name: 'Available actions' });
    expect(within(footer).getByRole('button', { name: 'Validate & deliver' })).toBeEnabled();
  });
});
