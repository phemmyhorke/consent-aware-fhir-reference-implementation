import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ConsentTable } from './ConsentTable';

describe('ConsentTable patient density', () => {
  it('shows a bounded decision queue before progressively revealing more history', async () => {
    const user = userEvent.setup();
    const consents = Array.from({ length: 10 }, (_, index) => ({
      id: `consent-${index}`,
      requesterOrganizationName: 'Synthetic Facility A',
      recipientOrganizationName: 'Synthetic Facility B',
      purpose: 'TREATMENT',
      status: index < 3 ? 'PENDING' : 'APPROVED',
      createdAt: `2026-07-${String(index + 1).padStart(2, '0')}T12:00:00Z`,
      expiresAt: '2026-08-01T12:00:00Z',
    }));
    render(<ConsentTable consents={consents} onSelect={vi.fn()} />);

    expect(screen.getByRole('group', { name: 'Filter consent records' })).toBeInTheDocument();
    expect(document.querySelector('.consent-queue-summary')).toHaveTextContent('3 requests need a decision');
    expect(screen.getByText('Showing 8 of 10 matching consent requests')).toBeInTheDocument();
    expect(screen.getAllByText('Requesting organization')[0]).toHaveClass('sr-only');
    expect([...document.querySelectorAll('[data-label="Purpose"]')].every((cell) => cell.textContent.includes('Treatment · HL7 TREAT'))).toBe(true);
    expect(screen.getAllByText('Aug 1, 2026').length).toBeGreaterThan(0);
    expect(document.querySelectorAll('.data-table__actions--single')).toHaveLength(8);
    expect(screen.getAllByRole('rowheader')).toHaveLength(8);
    await user.selectOptions(screen.getByLabelText('Results shown'), '16');
    expect(screen.getAllByRole('rowheader')).toHaveLength(10);
  });
});
