import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { api, ApiError } from '../api/client';
import { DEFAULT_SECTION_BY_ROLE, FHIR_RESOURCE_CATALOG, NAVIGATION_ITEMS } from '../constants';
import { RoleWorkspace } from '../features/RoleWorkspace';
import { asArray } from '../utils';
import { AppShell } from './AppShell';
import { ConfirmDialog } from './ConfirmDialog';
import { InlineNotice } from './InlineNotice';
import { SkeletonTable } from './SkeletonTable';
import { useToast } from './ToastProvider';

const EMPTY_DATA = {
  organizations: [],
  patients: [],
  transfers: [],
  consents: [],
  readiness: {},
  chain: {},
  resourceCatalog: FHIR_RESOURCE_CATALOG,
};

const SYNTHETIC_SELECTABLE_TYPES = new Set(['Patient', 'Encounter', 'Observation', 'Condition']);

function blockedAccessFrom(error) {
  const message = error?.message || 'This package is not available to the signed-in organization.';
  const code = String(error?.payload?.code || error?.payload?.errorCode || error?.payload?.details?.code || '').toUpperCase();
  const evidence = `${code} ${message}`.toUpperCase();
  if (evidence.includes('REVOK')) {
    return { code: code || 'CONSENT_REVOKED', title: 'Access blocked after patient consent revocation', message };
  }
  if (evidence.includes('EXPIRED')) {
    return { code: code || 'CONSENT_EXPIRED', title: 'Access blocked because patient consent has expired', message };
  }
  if (evidence.includes('ORGANIZATION') || evidence.includes('RECIPIENT') || evidence.includes('WRONG_ORG')) {
    return {
      code: code || 'RECIPIENT_ORGANIZATION_MISMATCH',
      title: 'Access blocked because the authenticated organization is not the authorized recipient',
      message,
    };
  }
  if (evidence.includes('DENIED')) {
    return { code: code || 'CONSENT_DENIED', title: 'Access blocked because patient consent was denied', message };
  }
  return { code: code || 'ACCESS_DENIED', title: 'Access blocked and audited', message };
}

function requestsForRole(role) {
  const common = {
    transfers: api.transfers(),
    consents: api.consents(),
    readiness: api.readiness(),
    chain: api.auditChain(),
  };
  if (role === 'FACILITY_USER') {
    return {
      ...common,
      organizations: api.organizations(),
      patients: api.patients(),
      resourceTypes: api.resourceTypes(),
      resourceTypeCatalog: api.resourceTypeCatalog(),
    };
  }
  if (role === 'SYSTEM_AUDITOR') return { ...common, organizations: api.organizations() };
  if (role === 'PATIENT') return { ...common, organizations: api.organizations() };
  return {};
}

function normalizeResourceCatalog(catalogResponse, typeResponse) {
  const remoteCatalog = asArray(catalogResponse);
  const remoteTypes = new Set(asArray(typeResponse).filter((value) => typeof value === 'string'));
  return FHIR_RESOURCE_CATALOG.map((local) => {
    const remote = remoteCatalog.find((item) => (item.type || item.resourceType) === local.type);
    const explicitlyActive = remote
      ? (remote.availability || remote.status || '').toLowerCase() === 'active' || remote.selectable === true
      : remoteTypes.has(local.type);
    const active = SYNTHETIC_SELECTABLE_TYPES.has(local.type) && explicitlyActive;
    return {
      ...local,
      ...remote,
      type: local.type,
      label: remote?.label || local.label,
      description: remote?.description || local.description,
      availability: active ? 'active' : 'planned',
    };
  });
}

export function Dashboard({ user, onLogout }) {
  const [data, setData] = useState(EMPTY_DATA);
  const [initialLoading, setInitialLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [sourceFailures, setSourceFailures] = useState([]);
  const [pendingActions, setPendingActions] = useState(new Set());
  const pendingRef = useRef(new Set());
  const [validationResults, setValidationResults] = useState({});
  const [accessResults, setAccessResults] = useState({});
  const [blockedMessage, setBlockedMessage] = useState('');
  const [auditsByTransfer, setAuditsByTransfer] = useState({});
  const [activeSection, setActiveSection] = useState(DEFAULT_SECTION_BY_ROLE[user.role] || 'overview');
  const [transferDraftDirty, setTransferDraftDirty] = useState(false);
  const [pendingNavigation, setPendingNavigation] = useState(null);
  const { showToast } = useToast();

  const refresh = useCallback(async ({ quiet = false } = {}) => {
    if (!quiet) setRefreshing(true);
    const requestMap = requestsForRole(user.role);
    const entries = Object.entries(requestMap);
    const results = await Promise.allSettled(entries.map(([, request]) => request));
    const failures = [];
    const next = {};
    entries.forEach(([key], index) => {
      const result = results[index];
      if (result.status === 'fulfilled') next[key] = result.value;
      else if (key !== 'resourceTypeCatalog') failures.push(key);
    });
    setData((current) => ({
      ...current,
      organizations: next.organizations === undefined ? current.organizations : asArray(next.organizations),
      patients: next.patients === undefined ? current.patients : asArray(next.patients),
      transfers: next.transfers === undefined ? current.transfers : asArray(next.transfers),
      consents: next.consents === undefined ? current.consents : asArray(next.consents),
      readiness: next.readiness === undefined ? current.readiness : next.readiness || {},
      chain: next.chain === undefined ? current.chain : next.chain || {},
      resourceCatalog: next.resourceTypes === undefined
        ? current.resourceCatalog
        : normalizeResourceCatalog(next.resourceTypeCatalog, next.resourceTypes),
    }));
    setSourceFailures(failures);
    setInitialLoading(false);
    setRefreshing(false);
  }, [user.role]);

  useEffect(() => {
    refresh({ quiet: true });
  }, [refresh]);

  useEffect(() => {
    const defaultSection = DEFAULT_SECTION_BY_ROLE[user.role] || 'overview';
    setActiveSection(defaultSection);
    setTransferDraftDirty(false);
    setPendingNavigation(null);
  }, [user.role]);

  const isBusy = useCallback((key) => pendingActions.has(key), [pendingActions]);

  const runAction = useCallback(async (key, action, { successMessage, onSuccess, onError } = {}) => {
    if (pendingRef.current.has(key)) return null;
    pendingRef.current.add(key);
    setPendingActions(new Set(pendingRef.current));
    try {
      const result = await action();
      onSuccess?.(result);
      if (successMessage) showToast(successMessage, 'success');
      await refresh({ quiet: true });
      return result;
    } catch (error) {
      onError?.(error);
      showToast(error.message || 'The requested action could not be completed.', 'danger');
      return null;
    } finally {
      pendingRef.current.delete(key);
      setPendingActions(new Set(pendingRef.current));
    }
  }, [refresh, showToast]);

  const createTransfer = useCallback((payload) => runAction('create', () => api.createTransfer(payload), {
    successMessage: 'Transfer request created. The patient can now review consent.',
  }), [runAction]);

  const decideConsent = useCallback((id, decision) => runAction(`consent-${id}`, () => api.decideConsent(id, decision), {
    successMessage: decision === 'APPROVE' ? 'Consent approved.' : 'Consent denied. Transfer access remains blocked.',
  }), [runAction]);

  const revokeConsent = useCallback((id) => runAction(`revoke-${id}`, () => api.revokeConsent(id), {
    successMessage: 'Consent revoked. Future access is blocked.',
  }), [runAction]);

  const validateTransfer = useCallback((id) => runAction(`validate-${id}`, () => api.validateAndDeliver(id), {
    successMessage: 'FHIR Bundle validated and delivered to the receiving organization.',
    onSuccess: (result) => setValidationResults((current) => ({ ...current, [id]: result })),
    onError: (error) => {
      if (error instanceof ApiError && error.status === 422) {
        const issues = asArray(error.payload?.details?.issues);
        setValidationResults((current) => ({
          ...current,
          [id]: { validation: { valid: false, issues: issues.length ? issues : [{ message: error.message }] } },
        }));
      }
    },
  }), [runAction]);

  const accessTransfer = useCallback((id) => {
    setBlockedMessage('');
    return runAction(`access-${id}`, () => api.accessTransfer(id), {
      successMessage: 'Package access authorized and recorded in the audit timeline.',
      onSuccess: (result) => setAccessResults((current) => ({ ...current, [id]: result })),
      onError: (error) => {
        const blocked = blockedAccessFrom(error);
        if (error instanceof ApiError && error.status === 403) blocked.message = `Authorization denied. ${blocked.message}`;
        setBlockedMessage(blocked);
      },
    });
  }, [runAction]);

  const validateFhir = useCallback((bundle) => runAction(
    'validate-standalone',
    () => api.validateFhir(bundle),
    { successMessage: 'FHIR R4 validation completed.' },
  ), [runAction]);

  const loadTransferAudit = useCallback(async (id) => {
    const key = `audit-${id}`;
    if (pendingRef.current.has(key)) return null;
    pendingRef.current.add(key);
    setPendingActions(new Set(pendingRef.current));
    try {
      const records = asArray(await api.transferAudits(id));
      setAuditsByTransfer((current) => ({ ...current, [id]: records }));
      return records;
    } catch (error) {
      showToast(error.message || 'Audit events could not be loaded.', 'danger');
      return null;
    } finally {
      pendingRef.current.delete(key);
      setPendingActions(new Set(pendingRef.current));
    }
  }, [showToast]);

  const navigate = useCallback((section) => {
    const item = NAVIGATION_ITEMS.find((entry) => entry.id === section);
    if (!item?.roles.includes(user.role) || section === activeSection) return;
    if (activeSection === 'transfers' && transferDraftDirty) {
      setPendingNavigation(section);
      return;
    }
    setActiveSection(section);
  }, [activeSection, transferDraftDirty, user.role]);

  const discardDraftAndNavigate = useCallback(() => {
    if (!pendingNavigation) return;
    setTransferDraftDirty(false);
    setActiveSection(pendingNavigation);
    setPendingNavigation(null);
  }, [pendingNavigation]);

  const globalAudits = useMemo(() => asArray(data.chain?.events || data.chain?.audits), [data.chain]);

  return (
    <AppShell user={user} activeSection={activeSection} onNavigate={navigate} onLogout={onLogout} onRefresh={() => refresh()} refreshing={refreshing}>
      {sourceFailures.length > 0 && <InlineNotice tone="warning">Some role-appropriate sources could not be loaded: {sourceFailures.join(', ')}. Available data remains visible.</InlineNotice>}
      {initialLoading ? <section className="panel"><SkeletonTable rows={6} /></section> : (
        <RoleWorkspace
          activeSection={activeSection}
          user={user}
          organizations={data.organizations}
          patients={data.patients}
          transfers={data.transfers}
          consents={data.consents}
          readiness={data.readiness}
          chain={data.chain}
          audits={globalAudits}
          resourceCatalog={data.resourceCatalog}
          onDraftDirtyChange={setTransferDraftDirty}
          onNavigate={navigate}
          onCreate={createTransfer}
          onDecision={decideConsent}
          onRevoke={revokeConsent}
          onValidate={validateTransfer}
          onValidateFhir={validateFhir}
          onAccess={accessTransfer}
          onLoadAudit={loadTransferAudit}
          validationResults={validationResults}
          accessResults={accessResults}
          auditsByTransfer={auditsByTransfer}
          blockedMessage={blockedMessage}
          clearBlocked={() => setBlockedMessage('')}
          isBusy={isBusy}
        />
      )}
      <ConfirmDialog
        open={Boolean(pendingNavigation)}
        title="Discard this transfer draft?"
        description="The patient, recipient, purpose, resource scope, and date changes in this draft have not been submitted. Leaving now will discard them."
        confirmLabel="Discard draft and leave"
        tone="danger"
        onConfirm={discardDraftAndNavigate}
        onCancel={() => setPendingNavigation(null)}
      />
    </AppShell>
  );
}
