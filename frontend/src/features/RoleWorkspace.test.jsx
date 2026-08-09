import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { RoleWorkspace } from './RoleWorkspace';

const baseProps = {
  user: { organizationId: 1 },
  organizations: [],
  patients: [],
  transfers: [],
  consents: [],
  readiness: {},
  chain: {},
  audits: [],
  validationResults: {},
  accessResults: {},
  blockedMessage: '',
  busyAction: '',
  onCreate: vi.fn(),
  onDecision: vi.fn(),
  onRevoke: vi.fn(),
  onValidate: vi.fn(),
  onAccess: vi.fn(),
  onAudit: vi.fn(),
  clearBlocked: vi.fn(),
};

describe('RoleWorkspace', () => {
  it.each([
    ['FACILITY_A', /Define the appropriate data scope for this exchange/i],
    ['PATIENT', /You control this synthetic exchange/i],
    ['FACILITY_B', /Access only verified, consented packages/i],
    ['AUDITOR', /Verify exchange evidence/i],
  ])('renders the %s experience', (experience, heading) => {
    render(<RoleWorkspace {...baseProps} experience={experience} />);
    expect(screen.getByRole('heading', { name: heading })).toBeInTheDocument();
  });

  it('renders an explicit safe state for an unknown role', () => {
    render(<RoleWorkspace {...baseProps} user={{ role: 'UNKNOWN_ROLE' }} activeSection="overview" />);
    expect(screen.getByRole('heading', { name: 'This role is not supported' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Validate|Approve|Access/i })).not.toBeInTheDocument();
  });
});
