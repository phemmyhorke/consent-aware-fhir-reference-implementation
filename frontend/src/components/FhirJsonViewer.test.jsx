import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { FhirJsonViewer } from './FhirJsonViewer';

describe('FhirJsonViewer', () => {
  it('summarizes and reveals a synthetic bundle', async () => {
    const user = userEvent.setup();
    render(
      <FhirJsonViewer
        bundle={{ resourceType: 'Bundle', entry: [{ resource: { resourceType: 'Patient', id: 'synthetic-1' } }] }}
      />,
    );
    expect(screen.getByText(/1 resource · Patient/i)).toBeInTheDocument();
    const toggle = screen.getByRole('button', { name: 'View JSON' });
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
    await user.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
    expect(toggle).toHaveAttribute('aria-controls');
    expect(screen.getByText(/synthetic-1/)).toBeInTheDocument();
  });
});
