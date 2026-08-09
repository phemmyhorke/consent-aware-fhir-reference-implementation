import { describe, expect, it } from 'vitest';
import { DEMO_ACCOUNTS, FHIR_RESOURCE_CATALOG, FHIR_RESOURCE_TYPES, PURPOSE_CATALOG } from './constants';

describe('exchange catalogs', () => {
  it('maps every supported purpose to its distinct HL7 v3 ActReason code', () => {
    expect(Object.fromEntries(Object.values(PURPOSE_CATALOG).map((purpose) => [purpose.value, purpose.code]))).toEqual({
      TREATMENT: 'TREAT',
      CARE_COORDINATION: 'COC',
      PATIENT_REQUEST: 'PATRQT',
      PAYMENT: 'HPAYMT',
      HEALTHCARE_OPERATIONS: 'HOPERAT',
    });
    expect(Object.values(PURPOSE_CATALOG).every((purpose) => purpose.label && purpose.description)).toBe(true);
  });

  it('enables only factory-generated synthetic resources and labels the remainder planned', () => {
    expect(FHIR_RESOURCE_TYPES).toEqual(['Patient', 'Encounter', 'Observation', 'Condition']);
    expect(FHIR_RESOURCE_CATALOG.filter((resource) => resource.availability === 'planned').map((resource) => resource.type)).toEqual([
      'AllergyIntolerance',
      'MedicationRequest',
      'DiagnosticReport',
      'DocumentReference',
    ]);
  });

  it('offers the seeded read-only auditor demonstration account', () => {
    expect(DEMO_ACCOUNTS).toContainEqual(expect.objectContaining({
      email: 'auditor@synthetic.example',
      role: 'SYSTEM_AUDITOR',
    }));
  });
});
