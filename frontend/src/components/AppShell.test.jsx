import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AppShell } from './AppShell';

describe('AppShell role-aware navigation', () => {
  afterEach(() => vi.unstubAllGlobals());
  it('shows exact prototype identity and only navigation permitted to the auditor', async () => {
    const user = userEvent.setup();
    const onNavigate = vi.fn();
    render(
      <AppShell
        user={{ role: 'SYSTEM_AUDITOR', displayName: 'Synthetic Auditor', email: 'auditor@synthetic.example' }}
        activeSection="audit"
        onNavigate={onNavigate}
        onLogout={vi.fn()}
        onRefresh={vi.fn()}
        refreshing={false}
      >
        <p>Audit content</p>
      </AppShell>,
    );

    expect(screen.getByLabelText('Consent-Aware FHIR Exchange Prototype')).toBeInTheDocument();
    expect(screen.getByRole('status')).toHaveTextContent('Synthetic Prototype — No Real Patient Data');
    expect(screen.getByText(/Version 1\.0 · July 2026/)).toBeInTheDocument();
    expect(screen.getByLabelText('System auditor workspace')).toHaveTextContent('Read-only assurance');
    expect(document.querySelector('.app-shell')).toHaveAttribute('data-role', 'SYSTEM_AUDITOR');
    expect(document.querySelector('.prototype-meta')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Audit records' })).toHaveAttribute('aria-current', 'page');
    expect(screen.queryByRole('button', { name: 'Transfer requests' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Consent decisions' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Received packages' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'FHIR validation' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'System readiness' }));
    expect(onNavigate).toHaveBeenCalledWith('readiness');
  });

  it('makes the collapsed compact sidebar inert until the menu is opened', async () => {
    const user = userEvent.setup();
    vi.stubGlobal('matchMedia', vi.fn().mockReturnValue({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
    render(
      <AppShell
        user={{ role: 'PATIENT', displayName: 'Synthetic Patient', email: 'patient@synthetic.example' }}
        activeSection="consents"
        onNavigate={vi.fn()}
        onLogout={vi.fn()}
        onRefresh={vi.fn()}
        refreshing={false}
      >
        <p>Consent content</p>
      </AppShell>,
    );
    const sidebar = screen.getByLabelText('Application navigation');
    expect(sidebar).toHaveAttribute('inert');
    expect(sidebar).toHaveAttribute('aria-hidden', 'true');
    await user.click(screen.getByRole('button', { name: 'Open navigation' }));
    expect(sidebar).not.toHaveAttribute('inert');
    expect(sidebar).not.toHaveAttribute('aria-hidden');
  });
});
