import { useId, useState } from 'react';
import { Icon } from './Icon';

export function FhirJsonViewer({ bundle, title = 'Synthetic FHIR R4 bundle' }) {
  const [expanded, setExpanded] = useState(false);
  const panelId = useId();
  if (!bundle) return null;

  const entries = Array.isArray(bundle?.entry) ? bundle.entry : [];
  const resourceTypes = bundle?.resourceType === 'Bundle'
    ? [...new Set(entries.map((entry) => entry?.resource?.resourceType).filter(Boolean))]
    : [bundle?.resourceType].filter(Boolean);
  const resourceCount = bundle?.resourceType === 'Bundle' ? entries.length : 1;

  return (
    <section className="fhir-viewer" aria-label={title}>
      <div className="fhir-viewer__header">
        <div>
          <p className="eyebrow">FHIR R4 · synthetic only</p>
          <h4>{title}</h4>
          <p className="muted">
            {resourceCount} {resourceCount === 1 ? 'resource' : 'resources'}{resourceTypes.length ? ` · ${resourceTypes.join(', ')}` : ''}
          </p>
        </div>
        <button
          className="button button--secondary button--compact"
          type="button"
          aria-expanded={expanded}
          aria-controls={panelId}
          onClick={() => setExpanded((value) => !value)}
        >
          <Icon name="file-json-2" />
          {expanded ? 'Hide JSON' : 'View JSON'}
        </button>
      </div>
      {expanded && <pre className="json-panel" id={panelId} tabIndex="0" aria-label="FHIR bundle JSON">{JSON.stringify(bundle, null, 2)}</pre>}
    </section>
  );
}
