import { useMemo, useState } from 'react';
import { DetailDrawer } from '../components/DetailDrawer';
import { Icon } from '../components/Icon';
import { InlineNotice } from '../components/InlineNotice';
import { TransferDetail } from '../components/TransferDetail';
import { TransferTable } from '../components/TransferTable';
import { ValidationResults } from '../components/ValidationResults';
import { bundleFrom } from '../utils';

const SYNTHETIC_SAMPLE = {
  resourceType: 'Bundle',
  id: 'synthetic-validation-sample',
  meta: {
    tag: [{
      system: 'https://synthetic.example/fhir/tags',
      code: 'synthetic-data',
      display: 'Synthetic demonstration data',
    }],
  },
  type: 'collection',
  timestamp: '2026-07-01T12:00:00Z',
  entry: [{
    fullUrl: 'https://synthetic.example/fhir/Patient/synthetic-patient-example',
    resource: {
      resourceType: 'Patient',
      id: 'synthetic-patient-example',
      meta: {
        tag: [{
          system: 'https://synthetic.example/fhir/tags',
          code: 'synthetic-data',
          display: 'Synthetic demonstration data',
        }],
      },
      active: true,
      name: [{ use: 'official', family: 'Example', given: ['Synthetic'] }],
      gender: 'unknown',
      birthDate: '1980-01-01',
    },
  }],
};

function validationOf(payload) {
  return payload?.validation || payload?.validationResult || payload?.data?.validation || payload;
}

function readTextFile(file) {
  if (typeof file.text === 'function') return file.text();
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.addEventListener('load', () => resolve(String(reader.result || '')));
    reader.addEventListener('error', () => reject(reader.error || new Error('File read failed')));
    reader.readAsText(file);
  });
}

export function FhirValidationWorkspace({
  transfers,
  consents = [],
  user,
  validationResults = {},
  onValidate,
  onValidateFhir,
  onLoadAudit,
  auditsByTransfer = {},
  chain,
  isBusy = () => false,
}) {
  const [selectedId, setSelectedId] = useState(null);
  const [jsonText, setJsonText] = useState(JSON.stringify(SYNTHETIC_SAMPLE, null, 2));
  const [inputError, setInputError] = useState('');
  const [standaloneResult, setStandaloneResult] = useState(null);
  const selected = useMemo(() => transfers.find((item) => item.id === selectedId) || null, [selectedId, transfers]);
  const standaloneBusy = isBusy('validate-standalone');
  const open = (transfer) => { setSelectedId(transfer.id); onLoadAudit?.(transfer.id); };
  const validateButton = (transfer, compact = true) => {
    if (!['APPROVED', 'FHIR_VALIDATED'].includes(transfer.status)) return null;
    return <button className={`button button--primary ${compact ? 'button--compact' : ''}`} type="button" disabled={isBusy(`validate-${transfer.id}`)} onClick={() => onValidate(transfer.id)}>{isBusy(`validate-${transfer.id}`) && <Icon name="loader-circle" className="spin" />}{isBusy(`validate-${transfer.id}`) ? 'Validating…' : 'Validate & deliver'}</button>;
  };

  const loadSample = () => {
    setJsonText(JSON.stringify(SYNTHETIC_SAMPLE, null, 2));
    setInputError('');
    setStandaloneResult(null);
  };

  const loadFile = async (event) => {
    const file = event.target.files?.[0];
    event.target.value = '';
    if (!file) return;
    if (file.size > 1_000_000) {
      setInputError('Choose a FHIR JSON file smaller than 1 MB for this prototype.');
      return;
    }
    try {
      const content = await readTextFile(file);
      JSON.parse(content);
      setJsonText(content);
      setStandaloneResult(null);
      setInputError('');
    } catch {
      setInputError('The selected file is not valid JSON.');
    }
  };

  const validateJson = async (event) => {
    event.preventDefault();
    if (isBusy('validate-standalone')) return;
    let bundle;
    try {
      bundle = JSON.parse(jsonText);
    } catch {
      setStandaloneResult(null);
      setInputError('Fix the JSON syntax before running FHIR validation.');
      return;
    }
    if (!bundle || Array.isArray(bundle) || typeof bundle !== 'object') {
      setInputError('FHIR validation requires one JSON object with Bundle as the top-level resource.');
      return;
    }
    setInputError('');
    const result = await onValidateFhir(bundle);
    if (result) setStandaloneResult(validationOf(result));
  };

  return (
    <div className="workspace-stack">
      <section className="panel panel--operations" aria-labelledby="validation-queue-title">
        <div className="section-heading"><div><h2 id="validation-queue-title">Requests ready for validation</h2><p>Review consent state and deliver only requests that have active patient approval.</p></div></div>
        <TransferTable transfers={transfers} consents={consents} mode="sent" user={user} onSelect={open} actionFor={validateButton} />
      </section>

      <section className="panel panel--technical-workbench" aria-labelledby="standalone-validation-title">
        <div className="section-heading"><div><h2 id="standalone-validation-title">Technical Bundle validator</h2><p>Validate synthetic FHIR R4 JSON independently of the delivery queue.</p></div><span className="context-label"><Icon name="shield-check" />Synthetic JSON only</span></div>
        <form className="validation-workbench" onSubmit={validateJson} aria-busy={standaloneBusy}>
          <div className="validation-workbench__toolbar">
            <button className="button button--secondary" type="button" onClick={loadSample} disabled={standaloneBusy}><Icon name="file-json-2" />Load synthetic sample</button>
            <label className={`button button--secondary file-button ${standaloneBusy ? 'button--disabled' : ''}`} htmlFor="fhir-json-upload" aria-disabled={standaloneBusy}><Icon name="upload" />Upload JSON<input id="fhir-json-upload" className="sr-only" type="file" accept="application/fhir+json,application/json,.json" aria-describedby="json-editor-help" onChange={loadFile} disabled={standaloneBusy} /></label>
          </div>
          <label className="json-editor-label">FHIR Bundle JSON<textarea className="json-editor" value={jsonText} onChange={(event) => { setJsonText(event.target.value); setStandaloneResult(null); setInputError(''); }} spellCheck="false" aria-describedby="json-editor-help" disabled={standaloneBusy} /></label>
          <p className="field-help" id="json-editor-help">Maximum uploaded file size: 1 MB. Real patient data is prohibited.</p>
          <InlineNotice tone="danger">{inputError}</InlineNotice>
          <button className="button button--primary" type="submit" disabled={standaloneBusy}>
            {standaloneBusy && <Icon name="loader-circle" className="spin" />}{standaloneBusy ? 'Validating Bundle…' : 'Run FHIR R4 Bundle validation'}
          </button>
        </form>
        {standaloneResult && <div className="standalone-validation-result"><ValidationResults validation={standaloneResult} />{standaloneResult.resourceTypes?.length > 0 && <p className="validated-resource-types"><strong>Detected resource types:</strong> {[...standaloneResult.resourceTypes].join(', ')}</p>}</div>}
      </section>
      <DetailDrawer open={Boolean(selected)} title={selected?.patientName || selected?.patient?.displayName || 'Synthetic patient transfer'} eyebrow="FHIR validation" onClose={() => setSelectedId(null)} footer={selected && validateButton(selected, false)}>{selected && <TransferDetail transfer={selected} bundle={bundleFrom(validationResults[selected.id])} validation={validationOf(validationResults[selected.id])} audits={auditsByTransfer[selected.id] || []} chain={chain} />}</DetailDrawer>
    </div>
  );
}
