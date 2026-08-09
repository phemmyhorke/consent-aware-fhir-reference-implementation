import { render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ReadinessCards } from './ReadinessCards';

function rowFor(heading) {
  return screen.getByRole('heading', { name: heading }).closest('article');
}

describe('ReadinessCards', () => {
  it('marks all missing evidence unavailable instead of inventing zero values', () => {
    render(<ReadinessCards readiness={null} />);

    expect(screen.getAllByText('—')).toHaveLength(9);
    expect(screen.queryByText(/\d+%/)).not.toBeInTheDocument();
    expect(screen.getByLabelText('FHIR validation success: unavailable')).toBeInTheDocument();
    expect(screen.getByLabelText('Package integrity verification: unavailable')).toBeInTheDocument();
    expect(within(rowFor('Blocked access outcomes')).getByText(/not available/i)).toBeInTheDocument();
    expect(document.querySelector('.metric-grid')).not.toBeInTheDocument();
    expect(document.querySelector('.metric-card')).not.toBeInTheDocument();
  });

  it('shows every percentage with its actual numerator and denominator', () => {
    render(
      <ReadinessCards
        readiness={{
          successfulValidationCount: 8,
          completedValidationCount: 8,
          activeConsentCount: 7,
          eligibleConsentRequestCount: 8,
          completeProvenanceCount: 8,
          eligibleProvenanceCount: 8,
          completeAuditTrailCount: 15,
          eligibleExchangeCount: 16,
          verifiedPackageCount: 5,
          integrityVerificationAttemptCount: 5,
          blockedRequestCount: 3,
          syntheticGeneratedResourceTypeCount: 11,
          additionalValidatedResourceTypeCount: 8,
          validatorHandledResourceTypeCount: 19,
        }}
      />,
    );

    expect(screen.getByLabelText('FHIR validation success: 8 of 8 completed validations — 100%')).toBeInTheDocument();
    expect(screen.getByLabelText('Active consent coverage: 7 of 8 eligible transfer requests — 87.5%')).toBeInTheDocument();
    expect(screen.getByLabelText('Audit completeness: 15 of 16 eligible exchanges — 93.8%')).toBeInTheDocument();
    expect(within(rowFor('Blocked access outcomes')).getByText('3')).toBeInTheDocument();
    expect(within(rowFor('Blocked access outcomes')).queryByRole('progressbar')).not.toBeInTheDocument();
    expect(within(rowFor('Synthetic resource types generated')).getByText('11')).toBeInTheDocument();
    expect(within(rowFor('Additional FHIR R4 resource types accepted')).getByText('8')).toBeInTheDocument();
    expect(within(rowFor('Total validator resource types handled')).getByText('19')).toBeInTheDocument();

    const validationProgress = screen.getByRole('progressbar', { name: 'FHIR validation success: 8 of 8 completed validations — 100%' });
    expect(validationProgress).toHaveAttribute('aria-valuemin', '0');
    expect(validationProgress).toHaveAttribute('aria-valuemax', '8');
    expect(validationProgress).toHaveAttribute('aria-valuenow', '8');
    expect(validationProgress).toHaveAttribute('aria-valuetext', '8 of 8, 100%');
    expect(document.querySelectorAll('.readiness-register')).toHaveLength(2);
    expect(document.querySelectorAll('.readiness-register__row')).toHaveLength(9);
  });

  it('derives legacy rate aliases only when a qualifying denominator is present', () => {
    render(<ReadinessCards readiness={{ validationRate: 0.5, validationEvidenceCount: 4, consentEligibility: 0.25, visibleTransferCount: 8 }} />);
    expect(screen.getByLabelText('FHIR validation success: 2 of 4 completed validations — 50%')).toBeInTheDocument();
    expect(screen.getByLabelText('Active consent coverage: 2 of 8 eligible transfer requests — 25%')).toBeInTheDocument();
  });

  it('distinguishes a measured zero from a metric with no qualifying evidence', () => {
    const { rerender } = render(
      <ReadinessCards readiness={{ validFhirBundleRate: 0, validationEvidenceCount: 0 }} />,
    );
    expect(screen.getByLabelText('FHIR validation success: unavailable')).toBeInTheDocument();
    expect(within(rowFor('FHIR validation success')).getByText(/No qualifying evidence yet/i)).toBeInTheDocument();

    rerender(<ReadinessCards readiness={{ validFhirBundleRate: 0, validationEvidenceCount: 2 }} />);
    expect(screen.getByLabelText('FHIR validation success: 0 of 2 completed validations — 0%')).toBeInTheDocument();
  });
});
