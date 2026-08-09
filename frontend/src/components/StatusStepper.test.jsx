import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { StatusStepper } from './StatusStepper';

describe('StatusStepper', () => {
  it('marks the delivered lifecycle as the current status', () => {
    render(<StatusStepper status="DELIVERED" />);
    expect(screen.getByLabelText('Transfer status: Delivered')).toBeInTheDocument();
    expect(screen.getByText('FHIR validated').closest('.status-step')).toHaveClass('status-step--complete');
    expect(screen.getByText('Delivered').closest('.status-step')).toHaveClass('status-step--current');
  });

  it('shows revoked as a terminal state', () => {
    render(<StatusStepper status="REVOKED" />);
    expect(screen.getByText('Revoked').closest('.status-step')).toHaveClass('status-step--terminal');
  });
});
