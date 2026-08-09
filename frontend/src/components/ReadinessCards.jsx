const RATE_METRICS = [
  {
    key: 'validFhirBundleRate',
    aliases: ['validBundleRate', 'bundleValidationRate', 'validationRate'],
    numeratorKeys: ['successfulValidationCount', 'validBundleEvidenceCount'],
    denominatorKeys: ['completedValidationCount', 'validationEvidenceCount'],
    label: 'FHIR validation success',
    subject: 'completed validations',
    description: 'Completed FHIR R4 validation attempts whose Bundle passed without validation errors.',
  },
  {
    key: 'activeConsentCoverage',
    aliases: ['consentCoverage', 'consentEligibility'],
    numeratorKeys: ['activeConsentCount'],
    denominatorKeys: ['eligibleConsentRequestCount', 'visibleTransferCount'],
    label: 'Active consent coverage',
    subject: 'eligible transfer requests',
    description: 'Visible transfer requests currently covered by approved, unexpired, and unrevoked consent.',
  },
  {
    key: 'provenanceCompleteness',
    aliases: [],
    numeratorKeys: ['completeProvenanceCount'],
    denominatorKeys: ['eligibleProvenanceCount', 'validBundleEvidenceCount'],
    label: 'Provenance completeness',
    subject: 'validated Bundles',
    description: 'Validated Bundles carrying the required generated Provenance evidence.',
  },
  {
    key: 'auditEventCompleteness',
    aliases: ['auditCompleteness'],
    numeratorKeys: ['completeAuditTrailCount'],
    denominatorKeys: ['eligibleExchangeCount', 'visibleTransferCount'],
    label: 'Audit completeness',
    subject: 'eligible exchanges',
    description: 'Visible exchanges whose persisted audit records include the required event and hash evidence.',
  },
  {
    key: 'integrityVerificationRate',
    aliases: ['integrityVerification'],
    numeratorKeys: ['verifiedPackageCount'],
    denominatorKeys: ['integrityVerificationAttemptCount'],
    label: 'Package integrity verification',
    subject: 'verification attempts',
    description: 'Recorded package checks whose signature and Bundle digest were both verified.',
  },
];

function firstValue(source, keys) {
  return keys.map((key) => source[key]).find((value) => value !== null && value !== undefined && value !== '');
}

function firstNumber(source, keys) {
  const raw = firstValue(source, keys);
  const value = Number(raw);
  return Number.isFinite(value) && value >= 0 ? value : null;
}

function normalizeRate(raw) {
  const value = Number(raw);
  if (!Number.isFinite(value)) return null;
  return Math.min(1, Math.max(0, value > 1 ? value / 100 : value));
}

function formatPercent(numerator, denominator) {
  const percentage = (numerator / denominator) * 100;
  return `${Number.isInteger(percentage) ? percentage : percentage.toFixed(1)}%`;
}

function rateEvidence(source, metric) {
  const denominator = firstNumber(source, metric.denominatorKeys);
  if (denominator === null) return { available: false, noEvidence: false };
  if (denominator === 0) return { available: false, noEvidence: true, denominator: 0 };
  let numerator = firstNumber(source, metric.numeratorKeys);
  if (numerator === null) {
    const rate = normalizeRate(firstValue(source, [metric.key, ...metric.aliases]));
    if (rate !== null) numerator = Math.round(rate * denominator);
  }
  if (numerator === null) return { available: false, noEvidence: false, denominator };
  const boundedNumerator = Math.min(denominator, Math.max(0, numerator));
  return {
    available: true,
    numerator: boundedNumerator,
    denominator,
    percentage: formatPercent(boundedNumerator, denominator),
  };
}

function typeCount(source, keys, listKeys) {
  const number = firstNumber(source, keys);
  if (number !== null) return Math.round(number);
  const list = firstValue(source, listKeys);
  return Array.isArray(list) ? list.length : null;
}

function resourceScope(source) {
  const generated = typeCount(
    source,
    ['syntheticGeneratedResourceTypeCount', 'generatedResourceTypeCount'],
    ['syntheticGeneratedResourceTypes', 'generatedResourceTypes'],
  );
  const handled = typeCount(
    source,
    ['validatorHandledResourceTypeCount', 'supportedResourceTypeCount'],
    ['validatorHandledResourceTypes', 'supportedResourceTypes'],
  );
  let additional = typeCount(
    source,
    ['additionalValidatedResourceTypeCount', 'acceptedAdditionalResourceTypeCount'],
    ['additionalValidatedResourceTypes', 'acceptedAdditionalResourceTypes'],
  );
  if (additional === null && generated !== null && handled !== null) additional = Math.max(0, handled - generated);
  return { generated, additional, handled };
}

function RateRow({ metric, source }) {
  const evidence = rateEvidence(source, metric);
  const ariaLabel = evidence.available
    ? `${metric.label}: ${evidence.numerator} of ${evidence.denominator} ${metric.subject} — ${evidence.percentage}`
    : `${metric.label}: unavailable`;
  return (
    <article className={`readiness-register__row ${evidence.available ? '' : 'readiness-register__row--unavailable'}`}>
      <div className="readiness-register__measure">
        <h3>{metric.label}</h3>
        <p>{evidence.available ? metric.description : evidence.noEvidence ? 'No qualifying evidence yet for the current role-scoped view.' : 'The backend did not provide the qualifying numerator and denominator for this view.'}</p>
      </div>
      <div className="readiness-register__evidence">
        <div className="readiness-register__numbers">
          <strong className="readiness-register__value">{evidence.available ? `${evidence.numerator} of ${evidence.denominator}` : '—'}</strong>
          {evidence.available && <span className="readiness-register__percentage">{evidence.percentage}</span>}
        </div>
        <div
          className="meter readiness-register__meter"
          role={evidence.available ? 'progressbar' : 'group'}
          aria-label={ariaLabel}
          aria-valuemin={evidence.available ? 0 : undefined}
          aria-valuemax={evidence.available ? evidence.denominator : undefined}
          aria-valuenow={evidence.available ? evidence.numerator : undefined}
          aria-valuetext={evidence.available ? `${evidence.numerator} of ${evidence.denominator}, ${evidence.percentage}` : undefined}
        >
          <span style={{ width: evidence.available ? evidence.percentage : '0%' }} />
        </div>
      </div>
    </article>
  );
}

function TypeRow({ value, label, description }) {
  const available = value !== null;
  return (
    <article className={`readiness-register__row readiness-register__row--scope ${available ? '' : 'readiness-register__row--unavailable'}`}>
      <div className="readiness-register__measure">
        <h3>{label}</h3>
        <p>{available ? description : 'Resource-type scope is not available for the current view.'}</p>
      </div>
      <div className="readiness-register__evidence readiness-register__evidence--count">
        <strong className="readiness-register__value">{available ? value : '—'}</strong>
        <span>Resource types</span>
      </div>
    </article>
  );
}

export function ReadinessCards({ readiness = {} }) {
  const source = readiness && typeof readiness === 'object' ? readiness : {};
  const types = resourceScope(source);
  const blocked = firstNumber(source, ['blockedRequestCount', 'blockedRequests']);

  return (
    <div className="readiness-sections readiness-registers">
      <section className="panel readiness-register" aria-labelledby="readiness-title">
        <div className="section-heading">
          <div><p className="eyebrow">Operational readiness</p><h2 id="readiness-title">Evidence-based exchange readiness</h2><p>Every percentage is paired with the actual role-scoped numerator and denominator used to calculate it.</p></div>
          <span className="context-label">Current backend evidence</span>
        </div>
        <div className="readiness-register__list">
          {RATE_METRICS.map((metric) => <RateRow metric={metric} source={source} key={metric.key} />)}
          <article className={`readiness-register__row readiness-register__row--blocked ${blocked === null ? 'readiness-register__row--unavailable' : ''}`}>
            <div className="readiness-register__measure">
              <h3>Blocked access outcomes</h3>
              <p>{blocked === null ? 'Blocked outcome evidence is not available for the current view.' : 'Persisted authorization-denied audit outcomes visible to this role. This is a count, not a failure percentage.'}</p>
            </div>
            <div className="readiness-register__evidence readiness-register__evidence--count">
              <strong className="readiness-register__value">{blocked === null ? '—' : Math.round(blocked)}</strong>
              <span>Recorded outcomes</span>
            </div>
          </article>
        </div>
      </section>

      <section className="panel readiness-register readiness-register--scope" aria-labelledby="resource-scope-title">
        <div className="section-heading"><div><p className="eyebrow">FHIR R4 processing scope</p><h2 id="resource-scope-title">Generated and validator-accepted resource types</h2><p>Generation and validation are different capabilities. These counts come from the backend resource catalog and validator configuration.</p></div></div>
        <div className="readiness-register__list">
          <TypeRow value={types.generated} label="Synthetic resource types generated" description="Distinct FHIR R4 types the synthetic factory or audit workflow can create." />
          <TypeRow value={types.additional} label="Additional FHIR R4 resource types accepted" description="Additional FHIR R4 resource types the validator can process but the synthetic factory does not generate." />
          <TypeRow value={types.handled} label="Total validator resource types handled" description="All configured FHIR R4 resource types accepted by the validator, including generated types." />
        </div>
      </section>
    </div>
  );
}
