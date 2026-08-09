import { useEffect, useMemo, useState } from 'react';
import { FHIR_RESOURCE_CATALOG, PURPOSES_OF_USE } from '../constants';
import { DetailDrawer } from '../components/DetailDrawer';
import { Icon } from '../components/Icon';
import { InlineNotice } from '../components/InlineNotice';
import { TransferDetail } from '../components/TransferDetail';
import { TransferTable } from '../components/TransferTable';
import { asArray, bundleFrom, displayName, purposeMetadata } from '../utils';

const PERMITTED_ACTIONS = [
  ['DISCLOSE', 'Disclose the approved synthetic information'],
  ['ACCESS', 'Allow the receiving organization to access the delivered package'],
];

function validationOf(payload) {
  return payload?.validation || payload?.validationResult || payload?.data?.validation || payload;
}

function asInstant(value, endOfDay = false) {
  if (!value) return undefined;
  const normalized = value.length === 10
    ? `${value}T${endOfDay ? '23:59:59.999' : '00:00:00.000'}Z`
    : value;
  const date = new Date(normalized);
  return Number.isNaN(date.getTime()) ? undefined : date.toISOString();
}

function reviewDate(value, fallback) {
  if (!value) return fallback;
  const date = new Date(value.length === 10 ? `${value}T12:00:00` : value);
  return Number.isNaN(date.getTime()) ? fallback : new Intl.DateTimeFormat('en-US', { dateStyle: 'medium', timeStyle: value.length === 10 ? undefined : 'short' }).format(date);
}

export function FacilityAWorkspace({
  organizations,
  patients,
  transfers,
  consents = [],
  user,
  onCreate,
  onValidate,
  onLoadAudit,
  validationResults = {},
  auditsByTransfer = {},
  chain,
  resourceCatalog = FHIR_RESOURCE_CATALOG,
  isBusy = () => false,
  onDraftDirtyChange,
}) {
  const patientList = asArray(patients);
  const organizationList = asArray(organizations);
  const activeResources = resourceCatalog.filter((resource) => resource.availability === 'active');
  const [form, setForm] = useState({
    patientId: '',
    recipientOrganizationId: '',
    purposeOfUse: 'TREATMENT',
    resourceTypes: activeResources.map((resource) => resource.type),
    dataPeriodStart: '',
    dataPeriodEnd: '',
    effectiveAt: '',
    expiresAt: '',
  });
  const [notice, setNotice] = useState({ tone: 'info', message: '' });
  const [dirty, setDirty] = useState(false);
  const [selectedId, setSelectedId] = useState(null);
  const selected = useMemo(() => transfers.find((transfer) => transfer.id === selectedId) || null, [selectedId, transfers]);
  const selectedConsent = selected
    ? consents.find((consent) => String(consent.transferId) === String(selected.id) || String(consent.id) === String(selected.consentId))
    : null;

  const recipients = useMemo(
    () => organizationList.filter((organization) => String(organization.id) !== String(user?.organizationId)),
    [organizationList, user?.organizationId],
  );
  const selectedPatient = patientList.find((patient) => String(patient.id) === String(form.patientId));
  const selectedRecipient = recipients.find((organization) => String(organization.id) === String(form.recipientOrganizationId));
  const selectedPurpose = purposeMetadata(form.purposeOfUse);

  useEffect(() => {
    if (!dirty) return undefined;
    const warnBeforeLeaving = (event) => {
      event.preventDefault();
      event.returnValue = '';
    };
    window.addEventListener('beforeunload', warnBeforeLeaving);
    return () => window.removeEventListener('beforeunload', warnBeforeLeaving);
  }, [dirty]);

  useEffect(() => {
    onDraftDirtyChange?.(dirty);
    return () => {
      if (dirty) onDraftDirtyChange?.(false);
    };
  }, [dirty, onDraftDirtyChange]);

  const updateForm = (key, value) => {
    setDirty(true);
    setNotice({ tone: 'info', message: '' });
    setForm((current) => ({ ...current, [key]: value }));
  };

  const toggleResource = (resource) => {
    if (resource.availability !== 'active') return;
    setDirty(true);
    setForm((current) => ({
      ...current,
      resourceTypes: current.resourceTypes.includes(resource.type)
        ? current.resourceTypes.filter((item) => item !== resource.type)
        : [...current.resourceTypes, resource.type],
    }));
  };

  const submit = async (event) => {
    event.preventDefault();
    if (isBusy('create')) return;
    if (!form.patientId || !form.recipientOrganizationId || form.resourceTypes.length === 0) {
      setNotice({ tone: 'danger', message: 'Choose a patient, receiving organization, and at least one available FHIR resource category.' });
      return;
    }
    if (form.dataPeriodStart && form.dataPeriodEnd && form.dataPeriodEnd < form.dataPeriodStart) {
      setNotice({ tone: 'danger', message: 'The clinical data period must end on or after its start date.' });
      return;
    }
    if (form.effectiveAt && form.expiresAt && new Date(form.expiresAt) <= new Date(form.effectiveAt)) {
      setNotice({ tone: 'danger', message: 'Consent expiration must be later than the effective date and time.' });
      return;
    }
    const created = await onCreate({
      patientId: form.patientId,
      recipientOrganizationId: form.recipientOrganizationId,
      purposeOfUse: form.purposeOfUse,
      resourceTypes: form.resourceTypes,
      purpose: form.purposeOfUse,
      requestedResourceTypes: form.resourceTypes,
      dataPeriodStart: asInstant(form.dataPeriodStart),
      dataPeriodEnd: asInstant(form.dataPeriodEnd, true),
      effectiveAt: asInstant(form.effectiveAt),
      expiresAt: asInstant(form.expiresAt),
      useSynthetic: true,
    });
    if (created) {
      setDirty(false);
      setNotice({ tone: 'success', message: 'Transfer requested. The patient can now review the consent decision.' });
      setSelectedId(created.id);
    }
  };

  const openDetails = (transfer) => {
    setSelectedId(transfer.id);
    onLoadAudit?.(transfer.id);
  };
  const selectedResult = selected ? validationResults[selected.id] : null;
  const selectedValidation = selectedResult ? validationOf(selectedResult) : null;

  return (
    <div className="workspace-stack">
      <section className="panel" aria-labelledby="new-request-title">
        <div className="section-heading">
          <div><p className="eyebrow">New request</p><h2 id="new-request-title">Define the appropriate data scope for this exchange</h2><p>Request only the information needed for this exchange, then review the complete consent scope before submitting.</p></div>
          <span className="context-label"><Icon name="shield-check" />Scoped request</span>
        </div>
        <form className="request-form request-form--structured" onSubmit={submit} aria-busy={isBusy('create')}>
          <fieldset className="form-section">
            <legend><span>1</span>Patient and recipient</legend>
            <p>Identify the synthetic patient and the organization permitted to receive this request.</p>
            <div className="form-grid form-grid--two">
              <label>Synthetic patient<select value={form.patientId} onChange={(event) => updateForm('patientId', event.target.value)} disabled={isBusy('create')} required><option value="">Select a patient</option>{patientList.map((patient) => <option value={patient.id} key={patient.id}>{displayName(patient, 'Synthetic patient')}</option>)}</select></label>
              <label>Receiving organization<select value={form.recipientOrganizationId} onChange={(event) => updateForm('recipientOrganizationId', event.target.value)} disabled={isBusy('create')} required><option value="">Select an organization</option>{recipients.map((organization) => <option value={organization.id} key={organization.id}>{displayName(organization)}</option>)}</select></label>
            </div>
          </fieldset>

          <fieldset className="form-section">
            <legend><span>2</span>Purpose and permitted actions</legend>
            <p>Explain why the information is needed and show the fixed actions this prototype permits.</p>
            <div className="form-grid form-grid--two">
              <label>Purpose of use<select value={form.purposeOfUse} onChange={(event) => updateForm('purposeOfUse', event.target.value)} disabled={isBusy('create')}>{PURPOSES_OF_USE.map((purpose) => <option value={purpose.value} key={purpose.value}>{purpose.label} · {purpose.code}</option>)}</select><small>{selectedPurpose.description}</small></label>
              <div className="fixed-actions" aria-label="Permitted actions">{PERMITTED_ACTIONS.map(([code, label]) => <div key={code}><Icon name="check-circle-2" /><span><strong>{label}</strong><small>{code} · fixed by this prototype</small></span></div>)}</div>
            </div>
          </fieldset>

          <fieldset className="form-section resource-picker">
            <legend><span>3</span>FHIR resource categories</legend>
            <p>Select only what is necessary for this purpose. Planned categories cannot be requested.</p>
            <div className="resource-options">
              {resourceCatalog.map((resource) => {
                const planned = resource.availability !== 'active';
                return (
                  <label className={`resource-option ${planned ? 'resource-option--planned' : ''}`} key={resource.type}>
                    <input type="checkbox" checked={form.resourceTypes.includes(resource.type)} onChange={() => toggleResource(resource)} disabled={planned || isBusy('create')} />
                    <span><strong>{resource.label}</strong><small>{resource.description}</small><code>{resource.type}</code></span>
                    {planned && <em>Planned</em>}
                  </label>
                );
              })}
            </div>
          </fieldset>

          <fieldset className="form-section">
            <legend><span>4</span>Clinical data and consent dates</legend>
            <p>Optionally limit the clinical period and define when the patient’s permission begins and ends.</p>
            <div className="form-grid form-grid--four">
              <label>Clinical data starts<input type="date" value={form.dataPeriodStart} onChange={(event) => updateForm('dataPeriodStart', event.target.value)} /></label>
              <label>Clinical data ends<input type="date" value={form.dataPeriodEnd} onChange={(event) => updateForm('dataPeriodEnd', event.target.value)} /></label>
              <label>Consent effective<input type="datetime-local" value={form.effectiveAt} onChange={(event) => updateForm('effectiveAt', event.target.value)} /></label>
              <label>Consent expires<input type="datetime-local" value={form.expiresAt} onChange={(event) => updateForm('expiresAt', event.target.value)} /></label>
            </div>
          </fieldset>

          <section className="form-section request-review" aria-labelledby="request-review-title">
            <div><span className="form-section__number">5</span><h3 id="request-review-title">Review before requesting consent</h3></div>
            <dl className="review-grid">
              <div><dt>Patient</dt><dd>{displayName(selectedPatient, 'Not selected')}</dd></div>
              <div><dt>Recipient</dt><dd>{displayName(selectedRecipient, 'Not selected')}</dd></div>
              <div><dt>Purpose</dt><dd>{selectedPurpose.label}<span>HL7 {selectedPurpose.code}</span></dd></div>
              <div><dt>Permitted actions</dt><dd>Disclose and access</dd></div>
              <div><dt>Resource scope</dt><dd>{form.resourceTypes.length ? form.resourceTypes.join(', ') : 'None selected'}</dd></div>
              <div><dt>Clinical period</dt><dd>{reviewDate(form.dataPeriodStart, 'No start limit')}<span>through {reviewDate(form.dataPeriodEnd, 'no end limit')}</span></dd></div>
              <div><dt>Consent period</dt><dd>{reviewDate(form.effectiveAt, 'Begins when approved')}<span>through {reviewDate(form.expiresAt, 'prototype default expiration')}</span></dd></div>
            </dl>
          </section>

          {dirty && <InlineNotice>You have unsaved changes. Leaving or refreshing this page will discard them.</InlineNotice>}
          <InlineNotice tone={notice.tone}>{notice.message}</InlineNotice>
          <button className="button button--primary request-form__submit" type="submit" disabled={isBusy('create')}>
            {isBusy('create') && <Icon name="loader-circle" className="spin" />}{isBusy('create') ? 'Creating request…' : 'Request patient consent'}
          </button>
        </form>
      </section>

      <section className="panel" aria-labelledby="transfer-list-title">
        <div className="section-heading"><div><p className="eyebrow">Outgoing exchange</p><h2 id="transfer-list-title">Transfer requests</h2><p>Search the scoped record set, compare consent and transfer states, and open the next permitted action.</p></div></div>
        <TransferTable
          transfers={transfers}
          consents={consents}
          mode="sent"
          user={user}
          onSelect={openDetails}
          actionFor={(transfer) => ['APPROVED', 'FHIR_VALIDATED'].includes(transfer.status) ? (
            <button className="button button--primary button--compact" type="button" disabled={isBusy(`validate-${transfer.id}`) || !['APPROVED', 'FHIR_VALIDATED'].includes(transfer.status)} onClick={() => onValidate(transfer.id)}>
              {isBusy(`validate-${transfer.id}`) && <Icon name="loader-circle" className="spin" />}{isBusy(`validate-${transfer.id}`) ? 'Validating…' : 'Validate & deliver'}
            </button>
          ) : null}
        />
      </section>

      <DetailDrawer
        open={Boolean(selected)}
        title={selected?.patientName || selected?.patient?.displayName || 'Synthetic patient transfer'}
        eyebrow="Transfer details"
        onClose={() => setSelectedId(null)}
        footer={selected && ['APPROVED', 'FHIR_VALIDATED'].includes(selected.status) && (
          <button className="button button--primary" type="button" disabled={isBusy(`validate-${selected.id}`) || !['APPROVED', 'FHIR_VALIDATED'].includes(selected.status)} onClick={() => onValidate(selected.id)}>
            {isBusy(`validate-${selected.id}`) && <Icon name="loader-circle" className="spin" />}Validate and deliver
          </button>
        )}
      >
        {selected && <TransferDetail transfer={selected} consent={selectedConsent} bundle={bundleFrom(selectedResult)} validation={selectedValidation} audits={auditsByTransfer[selected.id] || []} chain={chain} />}
      </DetailDrawer>
    </div>
  );
}
