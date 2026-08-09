import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { StatusPill } from './StatusPill';

describe('StatusPill audit outcomes', () => {
  it.each([
    ['SUCCESS', 'Success', 'success'],
    ['FAILURE', 'Failure', 'danger'],
    ['TAMPERED', 'Tampered', 'danger'],
  ])('renders %s with an explicit label, tone, and non-color marker', (status, label, tone) => {
    render(<StatusPill status={status} />);

    const badge = screen.getByText(label).closest('.status-badge');
    expect(badge).toHaveClass(`status-badge--${tone}`);
    expect(badge).toHaveTextContent(label);
    expect(badge.querySelector('svg[aria-hidden="true"]')).toBeInTheDocument();
  });
});
