import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { LoginPage } from './LoginPage';

describe('LoginPage', () => {
  it('uses the patient shortcut and submits the shared demo password', async () => {
    const user = userEvent.setup();
    const onLogin = vi.fn().mockResolvedValue({ role: 'PATIENT' });
    render(<LoginPage onLogin={onLogin} sessionNotice="" />);

    expect(screen.getByLabelText('Consent-Aware FHIR Exchange Prototype')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Synthetic Prototype — No Real Patient Data');
    const patientShortcut = screen.getByRole('button', { name: /Patient/i });
    expect(patientShortcut).toHaveAttribute('aria-pressed', 'false');
    await user.click(patientShortcut);
    expect(patientShortcut).toHaveAttribute('aria-pressed', 'true');
    expect(patientShortcut.querySelector('.lucide-check')).toBeInTheDocument();
    expect(patientShortcut.querySelector('.lucide-chevron-right')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Email')).toHaveValue('patient@synthetic.example');
    await user.click(screen.getByRole('button', { name: /Enter synthetic exchange/i }));

    expect(onLogin).toHaveBeenCalledWith('patient@synthetic.example', 'demo-password');
  });

  it('offers the seeded system auditor shortcut', async () => {
    const user = userEvent.setup();
    render(<LoginPage onLogin={vi.fn()} sessionNotice="" />);
    await user.click(screen.getByRole('button', { name: /System auditor/i }));
    expect(screen.getByLabelText('Email')).toHaveValue('auditor@synthetic.example');
  });

  it('prevents duplicate sign-in submission while the request is pending', async () => {
    const user = userEvent.setup();
    let resolveLogin;
    const onLogin = vi.fn(() => new Promise((resolve) => { resolveLogin = resolve; }));
    render(<LoginPage onLogin={onLogin} sessionNotice="" />);
    const submit = screen.getByRole('button', { name: /Enter synthetic exchange/i });
    await user.click(submit);
    expect(submit).toBeDisabled();
    await user.click(submit);
    expect(onLogin).toHaveBeenCalledTimes(1);
    await act(async () => resolveLogin({ role: 'FACILITY_USER' }));
  });
});
