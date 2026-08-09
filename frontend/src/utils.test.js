import { describe, expect, it } from 'vitest';
import { getExperience, purposeMetadata } from './utils';

describe('role and purpose presentation', () => {
  it('routes only explicit backend roles and never infers a workspace from email', () => {
    expect(getExperience({ role: 'FACILITY_USER', email: 'someone@example.test' })).toBe('FACILITY');
    expect(getExperience({ role: 'PATIENT' })).toBe('PATIENT');
    expect(getExperience({ role: 'SYSTEM_AUDITOR' })).toBe('AUDITOR');
    expect(getExperience({ email: 'facility.a@synthetic.example' })).toBe('UNKNOWN');
    expect(getExperience({ role: 'ADMIN' })).toBe('UNKNOWN');
  });

  it('provides plain-language purpose metadata without collapsing codes', () => {
    expect(purposeMetadata('CARE_COORDINATION')).toMatchObject({ label: 'Care coordination', code: 'COC' });
    expect(purposeMetadata('PATIENT_REQUEST')).toMatchObject({ label: 'Patient-directed request', code: 'PATRQT' });
    expect(purposeMetadata('PAYMENT')).toMatchObject({ label: 'Payment', code: 'HPAYMT' });
  });
});
