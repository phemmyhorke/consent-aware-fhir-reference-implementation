import { useId } from 'react';
import { asArray } from '../utils';
import { Icon } from './Icon';

function normalizeIssue(issue) {
  if (typeof issue === 'string') return { severity: 'error', message: issue, code: 'validation', location: 'Bundle' };
  return {
    severity: String(issue?.severity || 'information').toLowerCase(),
    message: issue?.message || issue?.diagnostics || 'Validation information was returned without a message.',
    code: issue?.code || 'validation',
    location: issue?.location || issue?.path || 'Bundle',
    resource: issue?.resourceType || issue?.resource || '',
  };
}

function groupName(severity) {
  if (['fatal', 'error'].includes(severity)) return 'errors';
  if (severity === 'warning') return 'warnings';
  return 'information';
}

function inferredResource(issue) {
  if (issue.resource) return issue.resource;
  const matches = [...String(issue.location).matchAll(/\b(Bundle|Patient|Encounter|Observation|Condition|Consent|Provenance|PractitionerRole|Practitioner|AuditEvent|Organization)\b/g)];
  return matches.at(-1)?.[1] || 'Bundle';
}

export function ValidationResults({ validation }) {
  const titleId = useId();
  if (!validation) return null;
  const issues = asArray(validation.issues).map(normalizeIssue);
  const groups = {
    errors: issues.filter((issue) => groupName(issue.severity) === 'errors'),
    warnings: issues.filter((issue) => groupName(issue.severity) === 'warnings'),
    information: issues.filter((issue) => groupName(issue.severity) === 'information'),
  };
  const valid = validation.valid !== false && groups.errors.length === 0;

  return (
    <section className={`validation-results ${valid ? 'validation-results--valid' : 'validation-results--invalid'}`} aria-live="polite" aria-labelledby={`${titleId}-title`}>
      <div className="validation-results__heading">
        <Icon name={valid ? 'check-circle-2' : 'alert-circle'} size={22} />
        <div><h4 id={`${titleId}-title`}>{valid ? 'FHIR R4 Bundle validation passed' : 'FHIR R4 Bundle validation needs attention'}</h4><p>{issues.length ? `${issues.length} ${issues.length === 1 ? 'issue' : 'issues'} grouped by severity.` : 'No validation issues were returned.'}</p></div>
      </div>
      <div className="validation-counts" aria-label="Validation issue counts">
        <span><strong>{groups.errors.length}</strong> Errors</span>
        <span><strong>{groups.warnings.length}</strong> Warnings</span>
        <span><strong>{groups.information.length}</strong> Information</span>
      </div>
      {Object.entries(groups).map(([name, items]) => items.length > 0 && (
        <section className={`validation-group validation-group--${name}`} aria-labelledby={`${titleId}-${name}`} key={name}>
          <h5 id={`${titleId}-${name}`}>{name === 'information' ? 'Information' : name[0].toUpperCase() + name.slice(1)} <span>{items.length}</span></h5>
          <ul>{items.map((issue, index) => <li key={`${issue.code}-${issue.location}-${index}`}><div><strong>{issue.message}</strong><span><code>{issue.code}</code> · Resource: {inferredResource(issue)}</span><span>Path: <code>{issue.location}</code></span></div></li>)}</ul>
        </section>
      ))}
    </section>
  );
}
