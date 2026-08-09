import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ReadinessWorkspace } from './ReadinessWorkspace';

describe('ReadinessWorkspace', () => {
  it('presents interpretation as concise notes after the evidence registers', () => {
    render(<ReadinessWorkspace readiness={{}} />);

    expect(screen.getByRole('heading', { name: 'Evidence-based exchange readiness' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Generated and validator-accepted resource types' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'How to read these indicators' })).toBeInTheDocument();
    expect(screen.getByText('Consent and conformance.')).toBeInTheDocument();
    expect(screen.getByText('Traceability and integrity.')).toBeInTheDocument();
    expect(screen.getByText('Generation and validation.')).toBeInTheDocument();
    expect(document.querySelector('.readiness-notes')).toBeInTheDocument();
    expect(document.querySelector('.guidance-grid')).not.toBeInTheDocument();
  });
});
