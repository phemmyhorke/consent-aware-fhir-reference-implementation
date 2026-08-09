import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { BlockedAccess } from './BlockedAccess';

describe('BlockedAccess enforcement reasons', () => {
  it('keeps revocation and wrong-organization denials visibly distinct', () => {
    const { rerender } = render(<BlockedAccess message={{ code: 'CONSENT_REVOKED', title: 'Access blocked after patient consent revocation', message: 'Consent is revoked.' }} />);
    expect(screen.getByRole('alert')).toHaveTextContent('Access blocked after patient consent revocation');
    expect(screen.getByRole('alert')).toHaveAttribute('data-reason', 'CONSENT_REVOKED');

    rerender(<BlockedAccess message={{ code: 'RECIPIENT_ORGANIZATION_MISMATCH', title: 'Access blocked because the authenticated organization is not the authorized recipient', message: 'Organization mismatch.' }} />);
    expect(screen.getByRole('alert')).toHaveTextContent('Access blocked because the authenticated organization is not the authorized recipient');
    expect(screen.getByRole('alert')).toHaveAttribute('data-reason', 'RECIPIENT_ORGANIZATION_MISMATCH');
  });
});
