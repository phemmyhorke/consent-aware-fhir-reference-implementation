import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { TransferDetail } from './TransferDetail';

describe('TransferDetail delivery evidence', () => {
  it('distinguishes delivered-before-access evidence and names the applied package controls', async () => {
    const user = userEvent.setup();
    render(<TransferDetail transfer={{
      id: 'transfer-delivered',
      patientName: 'Alex Morgan (Synthetic)',
      senderOrganizationName: 'Synthetic Facility A',
      recipientOrganizationName: 'Synthetic Facility B',
      purpose: 'TREATMENT',
      resourceTypes: ['Patient'],
      status: 'DELIVERED',
      bundleHash: 'sha256-synthetic-bundle-digest',
      correlationId: 'correlation-delivered',
      deliveredAt: '2026-07-17T12:00:00Z',
    }} consent={{ status: 'APPROVED' }} />);

    await user.click(screen.getByRole('tab', { name: 'Lifecycle' }));
    expect(screen.getByText('Completed before delivery')).toBeInTheDocument();
    expect(screen.getByText('AES-256-GCM')).toBeInTheDocument();
    expect(screen.getByText('RSA-OAEP-256')).toBeInTheDocument();
    expect(screen.getByText('SHA-256 with RSA')).toBeInTheDocument();
    expect(screen.getByText('Signature recorded; verification occurs on access')).toBeInTheDocument();
    expect(screen.getByText('sha256-synthetic-bundle-digest')).toBeInTheDocument();
    expect(screen.getByText('Synthetic Facility B')).toBeInTheDocument();
    expect(screen.getAllByText('Approved').length).toBeGreaterThan(0);
  });
});
