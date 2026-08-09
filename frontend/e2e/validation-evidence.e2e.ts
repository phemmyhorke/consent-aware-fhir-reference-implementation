import AxeBuilder from '@axe-core/playwright';
import { expect, test, type APIRequestContext, type Browser, type Page } from '@playwright/test';
import { mkdir, rm, writeFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import {
  generateValidationScreenshotManifest,
  VALIDATION_SCREENSHOT_FILENAMES,
} from '../../scripts/validation-evidence-manifest.mjs';

const FRONTEND_DIRECTORY = resolve(fileURLToPath(new URL('..', import.meta.url)));
const REPOSITORY_ROOT = resolve(FRONTEND_DIRECTORY, '..');
const ARTIFACT_ROOT = resolve(REPOSITORY_ROOT, 'artifacts', 'validation-evidence');
const HD_DIRECTORY = resolve(ARTIFACT_ROOT, 'hd');
const CAPTURE_METADATA_PATH = resolve(ARTIFACT_ROOT, '.capture-metadata.json');
const AXE_RESULTS_PATH = resolve(ARTIFACT_ROOT, 'axe-results.json');
const APPLICATION_VERSION = 'Version 1.0';
const TOKEN_KEY = 'consent-aware-fhir-demo-token';
const DEMO_PASSWORD = process.env.VALIDATION_DEMO_PASSWORD || 'demo-password';
const CAPTURE_ENABLED = process.env.VALIDATION_CAPTURE_CONFIRMED === '1';
const BLOCKING_AXE_IMPACTS = new Set(
  (process.env.VALIDATION_AXE_FAIL_IMPACTS || 'critical,serious')
    .split(',')
    .map((impact) => impact.trim())
    .filter(Boolean),
);

type Role = 'UNAUTHENTICATED' | 'FACILITY_USER' | 'PATIENT' | 'SYSTEM_AUDITOR' | 'MULTI_ROLE';
type CaptureMetadata = {
  filename: string;
  authenticatedRole: Role;
  workflowState: string;
  capturedAt: string;
  description: string;
};

type SeededTransfer = {
  id: string;
  consentId: string;
  purposeOfUse: string;
  status: string;
};

type SeededState = {
  tokens: Record<'facilityA' | 'facilityB' | 'patient' | 'auditor', string>;
  pending: SeededTransfer;
  approved: SeededTransfer;
  denied: SeededTransfer;
  revoked: SeededTransfer;
  delivered: SeededTransfer;
  accessCandidate: SeededTransfer;
  validationCandidate: SeededTransfer;
  wrongOrganization: SeededTransfer;
};

const metadata: CaptureMetadata[] = [];
const axeResults: Array<Record<string, unknown>> = [];

test.skip(!CAPTURE_ENABLED, 'Set VALIDATION_CAPTURE_CONFIRMED=1 only after frontend/backend integration is confirmed.');

test.beforeAll(async () => {
  await rm(HD_DIRECTORY, { recursive: true, force: true });
  await mkdir(HD_DIRECTORY, { recursive: true });
  await rm(CAPTURE_METADATA_PATH, { force: true });
  await rm(AXE_RESULTS_PATH, { force: true });
  await rm(resolve(ARTIFACT_ROOT, 'SCREENSHOT_MANIFEST.json'), { force: true });
  await rm(resolve(ARTIFACT_ROOT, 'compose-failure.log'), { force: true });
});

test('captures all 19 deterministic validation screenshots and role-flow axe evidence', async ({ page, request, browser }, testInfo) => {
  page.on('dialog', (dialog) => dialog.accept());
  const seeded = await test.step('seed actual synthetic workflow states through authenticated APIs', () => seedState(request));
  const roleShells: Partial<Record<'facility' | 'patient' | 'auditor', Buffer>> = {};

  await test.step('00 login', async () => {
    await page.goto('/');
    await page.evaluate((key) => sessionStorage.removeItem(key), TOKEN_KEY);
    await page.reload();
    await expect(page.getByRole('heading', { level: 1, name: 'Sign in to the exchange' })).toBeVisible();
    await expect(page.getByLabel('Consent-Aware FHIR Exchange Prototype')).toBeVisible();
    await axeScan(page, 'login', 'UNAUTHENTICATED', 'Login and demonstration-role selection');
    await capture(page, '00-login.png', 'UNAUTHENTICATED', 'LOGIN', 'Synthetic-only login and seeded role selection.');
  });

  await test.step('01 facility overview', async () => {
    await setSession(page, seeded.tokens.facilityA);
    await expect(page.getByRole('heading', { level: 1, name: 'Overview' })).toBeVisible();
    await axeScan(page, 'facility-overview', 'FACILITY_USER', 'Facility operational overview shell');
    roleShells.facility = await capture(page, '01-facility-overview.png', 'FACILITY_USER', 'FACILITY_OVERVIEW', 'Facility A operational overview with actual seeded consent and transfer activity.');
  });

  await test.step('02 scoped transfer request', async () => {
    await navigate(page, 'Transfer requests');
    const requestForm = page.locator('form.request-form');
    await requestForm.locator('select').nth(0).selectOption('patient-synthetic-001');
    await requestForm.locator('select').nth(1).selectOption('org-b');
    await requestForm.locator('select').nth(2).selectOption('CARE_COORDINATION');
    await requestForm.locator('input[type="date"]').nth(0).fill('2025-01-01');
    await requestForm.locator('input[type="date"]').nth(1).fill('2026-06-30');
    await requestForm.locator('input[type="datetime-local"]').nth(0).fill('2026-07-01T08:00');
    await requestForm.locator('input[type="datetime-local"]').nth(1).fill('2026-09-01T08:00');
    await expect(page.getByRole('heading', { name: 'Review before requesting consent' })).toBeVisible();
    await axeScan(page, 'facility-transfer-request', 'FACILITY_USER', 'Scoped transfer-request workflow');
    await capture(page, '02-scoped-transfer-request.png', 'FACILITY_USER', 'SCOPED_REQUEST_DRAFT', 'Structured transfer request showing patient, recipient, purpose, actions, resource scope, and date periods.', { fullPage: true });
  });

  await test.step('03–06 patient consent states', async () => {
    await setSession(page, seeded.tokens.patient);
    await expect(page.getByRole('heading', { level: 1, name: 'Consent decisions' })).toBeVisible();
    roleShells.patient = await stableScreenshot(page);

    await openConsent(page, 'PENDING', 'HEALTHCARE_OPERATIONS');
    await expect(page.getByRole('heading', { name: /Request from/i })).toBeVisible();
    await axeScan(page, 'patient-consent-review', 'PATIENT', 'Pending patient consent review');
    await capture(page, '03-patient-consent-review.png', 'PATIENT', 'CONSENT_PENDING_REVIEW', 'Patient review of requester, recipient, purpose, actions, scope, clinical period, and consent period.');
    await closeDetails(page);

    await openConsent(page, 'APPROVED', 'PATIENT_REQUEST');
    await expect(page.getByRole('dialog').getByText('Approved', { exact: true })).toBeVisible();
    await capture(page, '04-approved-consent-details.png', 'PATIENT', 'CONSENT_APPROVED', 'Approved patient-directed consent with the bounded exchange scope.');
    await closeDetails(page);

    await openConsent(page, 'DENIED', 'PAYMENT');
    await expect(page.getByRole('dialog').getByText('Denied', { exact: true })).toBeVisible();
    await capture(page, '05-denied-consent.png', 'PATIENT', 'CONSENT_DENIED', 'Denied consent demonstrating that validation, delivery, and access are not permitted.');
    await closeDetails(page);

    await openConsent(page, 'REVOKED', 'HEALTHCARE_OPERATIONS');
    await expect(page.getByRole('dialog').getByText('Revoked', { exact: true })).toBeVisible();
    await capture(page, '06-revoked-consent.png', 'PATIENT', 'CONSENT_REVOKED', 'Revoked consent showing that future package access is blocked and audited.');
    await closeDetails(page);
  });

  await test.step('07 zero-warning FHIR validation', async () => {
    await setSession(page, seeded.tokens.facilityA);
    await navigate(page, 'FHIR validation');
    await filterTransfers(page, 'APPROVED', 'PAYMENT');
    const candidate = transferRow(page, 'Payment', 'Approved');
    await candidate.getByRole('button', { name: 'Validate & deliver' }).click();
    await dismissNotifications(page);
    await filterTransfers(page, '', 'PAYMENT');
    await transferRow(page, 'Payment', 'Delivered').getByRole('button', { name: /Details/i }).click();
    const drawer = page.getByRole('dialog');
    await drawer.getByRole('tab', { name: 'FHIR data' }).click();
    await expect(drawer.getByRole('heading', { name: 'FHIR R4 Bundle validation passed' })).toBeVisible();
    await expect(drawer.getByLabel('Validation issue counts')).toContainText('0 Errors');
    await expect(drawer.getByLabel('Validation issue counts')).toContainText('0 Warnings');
    await axeScan(page, 'facility-fhir-validation', 'FACILITY_USER', 'Zero-warning FHIR R4 Bundle validation result');
    await capture(page, '07-fhir-validation-zero-warnings.png', 'FACILITY_USER', 'FHIR_VALID_ZERO_WARNINGS', 'Actual successful FHIR R4 Bundle validation result with zero errors and zero warnings.');
    await closeDetails(page);
  });

  await test.step('08 encrypted and signed delivery before access', async () => {
    await navigate(page, 'Transfer requests');
    await filterTransfers(page, 'DELIVERED', 'CARE_COORDINATION');
    await transferRow(page, 'Care coordination', 'Delivered').getByRole('button', { name: /Details/i }).click();
    const drawer = page.getByRole('dialog');
    await drawer.getByRole('tab', { name: 'Lifecycle' }).click();
    await expect(drawer).toContainText(/AES-256-GCM/i);
    await expect(drawer).toContainText(/RSA-OAEP/i);
    await expect(drawer).toContainText(/signature/i);
    await expect(drawer).toContainText(/Bundle (digest|hash)/i);
    await capture(page, '08-encrypted-signed-delivery.png', 'FACILITY_USER', 'DELIVERED_NOT_ACCESSED', 'Delivered package before recipient access, with FHIR validation, envelope protection, key wrapping, signature, digest, recipient, and delivery evidence.');
    await closeDetails(page);
  });

  await test.step('09–11 recipient access and revocation enforcement', async () => {
    await setSession(page, seeded.tokens.facilityB);
    await navigate(page, 'Received packages');
    await filterTransfers(page, 'DELIVERED', 'TREATMENT');
    await transferRow(page, 'Treatment', 'Delivered').getByRole('button', { name: 'Authorize & view' }).click();
    await dismissNotifications(page);
    let drawer = page.getByRole('dialog');
    await expect(drawer.getByRole('heading', { name: 'Received package summary' })).toBeVisible();
    await expect(drawer).toContainText('Verified during authorized access');
    await expect(drawer).toContainText('FHIR R4 Bundle validation passed during access');
    await axeScan(page, 'facility-recipient-access', 'FACILITY_USER', 'Authorized recipient package access');
    await capture(page, '09-authorized-recipient-access.png', 'FACILITY_USER', 'AUTHORIZED_RECIPIENT_ACCESS', 'Facility B authorized access after recipient, consent, integrity, signature, digest, and FHIR checks.');

    await drawer.getByRole('tab', { name: 'FHIR data' }).click();
    await expect(drawer.getByLabel('Synthetic FHIR R4 bundle')).toBeVisible();
    await capture(page, '10-fhir-bundle-summary.png', 'FACILITY_USER', 'FHIR_BUNDLE_SUMMARY', 'Authorized clinical-resource summary with raw FHIR JSON retained as secondary progressive disclosure.');
    await closeDetails(page);

    await filterTransfers(page, 'REVOKED', 'HEALTHCARE_OPERATIONS');
    await transferRow(page, 'Healthcare operations', 'Revoked').getByRole('button', { name: 'Check access' }).click();
    await dismissNotifications(page);
    const blocked = page.getByRole('alert').filter({ hasText: 'Access blocked after patient consent revocation' });
    await expect(blocked).toContainText('Access blocked after patient consent revocation');
    await capture(page, '11-access-blocked-after-revocation.png', 'FACILITY_USER', 'ACCESS_BLOCKED_REVOKED', 'Facility B access blocked after the patient revoked the governing consent.');
  });

  await test.step('14 correlated transfer audit timeline', async () => {
    await setSession(page, seeded.tokens.facilityA);
    await navigate(page, 'Transfer requests');
    await filterTransfers(page, 'DELIVERED', 'CARE_COORDINATION');
    await transferRow(page, 'Care coordination', 'Delivered').getByRole('button', { name: /Details/i }).click();
    const drawer = page.getByRole('dialog');
    await drawer.getByRole('tab', { name: 'Audit' }).click();
    await expect(drawer.getByRole('heading', { name: 'Transfer event timeline' })).toBeVisible();
    await expect(drawer.getByText('Hash chain verified')).toBeVisible();
    await capture(page, '14-audit-timeline.png', 'FACILITY_USER', 'CORRELATED_AUDIT_TIMELINE', 'Chronological, transfer-correlated audit timeline with verified hash-chain state.');
    await closeDetails(page);
  });

  await test.step('12–16 auditor evidence and readiness', async () => {
    await setSession(page, seeded.tokens.auditor);
    await navigate(page, 'Overview');
    await expect(page.getByRole('heading', { level: 1, name: 'Overview' })).toBeVisible();
    await axeScan(page, 'auditor-overview', 'SYSTEM_AUDITOR', 'Read-only auditor overview shell');
    roleShells.auditor = await capture(page, '13-auditor-overview.png', 'SYSTEM_AUDITOR', 'AUDITOR_OVERVIEW', 'Read-only system-auditor overview with role-specific operational context and no mutation actions.');

    await navigate(page, 'Audit records');
    await expect(page.getByText('Hash chain verified')).toBeVisible();
    await axeScan(page, 'auditor-audit-records', 'SYSTEM_AUDITOR', 'Audit records and integrity overview');

    await page.getByLabel('Event type').selectOption('AUTHORIZATION_DENIED');
    await page.getByLabel('Actor').fill('facility.a@synthetic.example');
    await page.getByLabel('Outcome').selectOption('DENIED');
    const wrongOrganizationRow = page.getByRole('table', { name: /Audit records/i }).getByRole('row').filter({ hasText: /Authorization denied/i }).first();
    await wrongOrganizationRow.getByRole('button', { name: /Details/i }).click();
    let drawer = page.getByRole('dialog');
    await expect(drawer).toContainText('Access blocked because the authenticated organization is not the authorized recipient');
    await capture(page, '12-access-blocked-wrong-organization.png', 'SYSTEM_AUDITOR', 'ACCESS_BLOCKED_WRONG_ORGANIZATION', 'Distinct authorization-denied audit evidence for an authenticated organization that was not the authorized recipient.');
    await closeDetails(page);

    await page.getByRole('button', { name: 'Clear' }).click();
    await expect(page.getByRole('table', { name: /Audit records/i })).toBeVisible();

    const detailedEventRow = page.getByRole('table', { name: /Audit records/i }).getByRole('row').filter({ hasText: /Viewed|Downloaded|Authorization granted/i }).first();
    await detailedEventRow.getByRole('button', { name: /Details/i }).click();
    drawer = page.getByRole('dialog');
    await expect(drawer).toContainText(/Previous hash/i);
    await expect(drawer).toContainText(/Current hash/i);
    await expect(drawer).toContainText(/Correlation ID/i);
    await expect(drawer.getByLabel('FHIR R4 AuditEvent')).toBeVisible();
    await drawer.getByRole('button', { name: 'View JSON' }).click();
    await expect(drawer.getByLabel(/FHIR (bundle )?JSON/i)).toBeVisible();
    await axeScan(page, 'auditor-event-details', 'SYSTEM_AUDITOR', 'Detailed FHIR AuditEvent and hash evidence');
    await capture(page, '15-audit-event-hash-details.png', 'SYSTEM_AUDITOR', 'AUDIT_EVENT_HASH_DETAILS', 'Detailed event evidence showing actor, organization, outcome, correlation, consent reference, previous hash, current hash, and FHIR AuditEvent JSON.');
    await closeDetails(page);

    await navigate(page, 'System readiness');
    await expect(page.getByRole('heading', { level: 1, name: 'System readiness' })).toBeVisible();
    await expect(page.getByText(/\d+ of \d+/).first()).toBeVisible();
    await expect(page.getByText(/Synthetic resource types generated/i)).toBeVisible();
    await expect(page.getByText(/Additional FHIR R4 resource types accepted/i)).toBeVisible();
    await axeScan(page, 'auditor-system-readiness', 'SYSTEM_AUDITOR', 'Readiness metrics with transparent evidence denominators');
    await capture(page, '16-system-readiness-with-denominators.png', 'SYSTEM_AUDITOR', 'READINESS_WITH_DENOMINATORS', 'Actual readiness metrics with numerators, denominators, generated-resource scope, and accepted validation scope separated.');
  });

  await test.step('17 mobile patient consent review', async () => {
    const mobileContext = await createMobileContext(browser, String(testInfo.project.use.baseURL));
    const mobilePage = await mobileContext.newPage();
    mobilePage.on('dialog', (dialog) => dialog.accept());
    try {
      await setSession(mobilePage, seeded.tokens.patient);
      await openConsent(mobilePage, 'PENDING', 'HEALTHCARE_OPERATIONS');
      await expect(mobilePage.getByRole('heading', { name: /Request from/i })).toBeVisible();
      await expect(mobilePage.getByText('Who is requesting and receiving the information?')).toBeVisible();
      await axeScan(mobilePage, 'patient-mobile-consent-review', 'PATIENT', 'Mobile patient consent review workflow');
      await capture(mobilePage, '17-patient-mobile-consent-review.png', 'PATIENT', 'MOBILE_CONSENT_REVIEW', 'Actual patient consent-review content at 430x932 CSS pixels and 3x device scale.');
    } finally {
      await mobileContext.close();
    }
  });

  await test.step('18 equal-scale role modes comparison', async () => {
    expect(roleShells.facility).toBeTruthy();
    expect(roleShells.patient).toBeTruthy();
    expect(roleShells.auditor).toBeTruthy();
    const comparisonContext = await browser.newContext({
      viewport: { width: 1600, height: 1000 },
      deviceScaleFactor: 2,
      colorScheme: 'light',
      reducedMotion: 'reduce',
      locale: 'en-US',
      timezoneId: 'UTC',
    });
    const comparisonPage = await comparisonContext.newPage();
    try {
      await comparisonPage.setContent(roleComparisonMarkup(roleShells as Record<'facility' | 'patient' | 'auditor', Buffer>));
      await expect(comparisonPage.getByRole('heading', { name: 'Role-aware application modes' })).toBeVisible();
      await capture(comparisonPage, '18-role-modes-comparison.png', 'MULTI_ROLE', 'ROLE_MODES_COMPARISON', 'Equal-scale comparison of the actual Facility, Patient, and System Auditor application shells.');
    } finally {
      await comparisonContext.close();
    }
  });

  await test.step('verify PNGs and generate checksummed manifest', async () => {
    const metadataByFilename = new Map(metadata.map((item) => [item.filename, item]));
    const orderedMetadata = VALIDATION_SCREENSHOT_FILENAMES.map((filename) => metadataByFilename.get(filename));
    expect(orderedMetadata.every(Boolean)).toBe(true);
    await writeFile(CAPTURE_METADATA_PATH, `${JSON.stringify({
      applicationVersion: APPLICATION_VERSION,
      screenshots: orderedMetadata,
    }, null, 2)}\n`, 'utf8');
    await writeFile(AXE_RESULTS_PATH, `${JSON.stringify({
      generatedAt: new Date().toISOString(),
      failImpacts: [...BLOCKING_AXE_IMPACTS],
      scans: axeResults,
    }, null, 2)}\n`, 'utf8');
    const { manifest } = await generateValidationScreenshotManifest({ artifactRoot: ARTIFACT_ROOT });
    expect(manifest.screenshots).toHaveLength(19);
    const blocking = axeResults.flatMap((scan) => (scan.blockingViolations as unknown[]) || []);
    expect(blocking, `Axe found ${blocking.length} blocking violations. Review ${AXE_RESULTS_PATH}.`).toEqual([]);
  });
});

async function login(request: APIRequestContext, email: string) {
  return api(request, 'post', '/api/auth/login', undefined, { email, password: DEMO_PASSWORD });
}

async function api(
  request: APIRequestContext,
  method: 'get' | 'post',
  path: string,
  token?: string,
  body?: unknown,
  expectedStatus = 200,
  extraHeaders: Record<string, string> = {},
) {
  const response = await request.fetch(path, {
    method: method.toUpperCase(),
    headers: {
      Accept: 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      ...extraHeaders,
    },
    data: body,
  });
  const responseBody = await response.text();
  expect(response.status(), `${method.toUpperCase()} ${path}: ${responseBody}`).toBe(expectedStatus);
  return responseBody ? JSON.parse(responseBody) : null;
}

async function seedState(request: APIRequestContext): Promise<SeededState> {
  const facilityA = await login(request, 'facility.a@synthetic.example');
  const facilityB = await login(request, 'facility.b@synthetic.example');
  const patient = await login(request, 'patient@synthetic.example');
  const auditor = await login(request, 'auditor@synthetic.example');
  const tokens = {
    facilityA: facilityA.token,
    facilityB: facilityB.token,
    patient: patient.token,
    auditor: auditor.token,
  };

  const create = async (purposeOfUse: string, key: string): Promise<SeededTransfer> => {
    const now = Date.now();
    return api(request, 'post', '/api/transfers', tokens.facilityA, {
      patientId: 'patient-synthetic-001',
      recipientOrganizationId: 'org-b',
      purposeOfUse,
      requestedResourceTypes: ['Patient', 'Encounter', 'Observation', 'Condition'],
      dataPeriodStart: '2025-01-01T00:00:00Z',
      dataPeriodEnd: '2026-06-30T23:59:59Z',
      effectiveAt: new Date(now - 24 * 60 * 60 * 1000).toISOString(),
      expiresAt: new Date(now + 60 * 24 * 60 * 60 * 1000).toISOString(),
      useSynthetic: true,
    }, 200, { 'X-Correlation-ID': `validation-${key}` });
  };

  const decide = (transfer: SeededTransfer, decision: 'APPROVE' | 'DENY') => api(
    request,
    'post',
    `/api/consents/${transfer.consentId}/decision`,
    tokens.patient,
    { decision },
  );
  const deliver = (transfer: SeededTransfer) => api(
    request,
    'post',
    `/api/transfers/${transfer.id}/validate-and-deliver`,
    tokens.facilityA,
    { useSynthetic: true },
  );

  const pending = await create('HEALTHCARE_OPERATIONS', 'pending');
  const approved = await create('PATIENT_REQUEST', 'approved');
  await decide(approved, 'APPROVE');
  const denied = await create('PAYMENT', 'denied');
  await decide(denied, 'DENY');
  const revoked = await create('HEALTHCARE_OPERATIONS', 'revoked');
  await decide(revoked, 'APPROVE');
  await deliver(revoked);
  await api(request, 'post', `/api/consents/${revoked.consentId}/revoke`, tokens.patient);
  const delivered = await create('CARE_COORDINATION', 'delivered');
  await decide(delivered, 'APPROVE');
  await deliver(delivered);
  const accessCandidate = await create('TREATMENT', 'access-candidate');
  await decide(accessCandidate, 'APPROVE');
  await deliver(accessCandidate);
  const validationCandidate = await create('PAYMENT', 'validation-candidate');
  await decide(validationCandidate, 'APPROVE');
  const wrongOrganization = await create('PATIENT_REQUEST', 'wrong-organization');
  await decide(wrongOrganization, 'APPROVE');
  await deliver(wrongOrganization);
  await api(request, 'post', `/api/transfers/${wrongOrganization.id}/access`, tokens.facilityA, undefined, 403);

  return { tokens, pending, approved, denied, revoked, delivered, accessCandidate, validationCandidate, wrongOrganization };
}

async function setSession(page: Page, token: string) {
  await page.goto('/');
  // Let the previous authenticated shell finish its bootstrap requests before
  // replacing sessionStorage. Otherwise the following reload can abort an
  // in-flight /auth/me request and leave the new document at the login screen.
  await page.waitForLoadState('networkidle');
  await page.evaluate(({ key, value }) => {
    sessionStorage.clear();
    sessionStorage.setItem(key, value);
  }, { key: TOKEN_KEY, value: token });
  await page.reload({ waitUntil: 'networkidle' });
  await expect(page.locator('.app-shell')).toBeVisible();
  await stabilize(page);
}

async function navigate(page: Page, label: string) {
  await page.getByRole('button', { name: label, exact: true }).click();
  await expect(page.getByRole('heading', { level: 1, name: label })).toBeVisible();
  await stabilize(page);
}

async function openConsent(page: Page, status: string, purpose: string) {
  const filters = page.locator('.filter-bar[aria-label="Filter consent records"]');
  if (!(await filters.evaluate((element) => (element as HTMLDetailsElement).open))) {
    await filters.locator('summary').click();
  }
  await filters.locator('select').nth(0).selectOption(status);
  await filters.locator('select').nth(1).selectOption(purpose);
  const row = page.getByRole('table', { name: /Consent decisions/i })
    .getByRole('row')
    .filter({ hasText: new RegExp(status === 'PENDING' ? 'Consent pending' : status, 'i') })
    .first();
  await row.getByRole('button', { name: /Review/i }).click();
  await expect(page.getByRole('dialog')).toBeVisible();
  await stabilize(page);
}

async function filterTransfers(page: Page, status: string, purpose: string) {
  const filters = page.locator('.filter-bar[aria-label="Search, filter, and sort transfer records"]');
  await filters.locator('select').nth(0).selectOption(status);
  await filters.locator('select').nth(2).selectOption(purpose);
  await expect(page.getByRole('table', { name: /Transfer records/i })).toBeVisible();
}

function transferRow(page: Page, purposeLabel: string, statusLabel: string) {
  return page.getByRole('table', { name: /Transfer records/i })
    .getByRole('row')
    .filter({ hasText: new RegExp(purposeLabel, 'i') })
    .filter({ hasText: new RegExp(statusLabel, 'i') })
    .first();
}

async function closeDetails(page: Page) {
  await page.getByRole('button', { name: 'Close details' }).click();
  await expect(page.getByRole('dialog')).toHaveCount(0);
}

async function dismissNotifications(page: Page) {
  const dismiss = page.getByRole('button', { name: 'Dismiss notification' });
  while (await dismiss.count()) await dismiss.first().click();
}

async function stabilize(page: Page) {
  await page.waitForLoadState('domcontentloaded');
  await page.waitForLoadState('networkidle', { timeout: 10_000 }).catch(() => undefined);
  await page.evaluate(async () => {
    await document.fonts?.ready;
    window.scrollTo(0, 0);
    document.querySelectorAll<HTMLElement>('.detail-drawer__body, .table-scroll, .json-panel').forEach((element) => {
      element.scrollTop = 0;
      element.scrollLeft = 0;
    });
  });
  if (!(await page.locator('style[data-validation-capture-stability]').count())) {
    await page.locator('head').evaluate((head) => {
      const style = document.createElement('style');
      style.dataset.validationCaptureStability = 'true';
      style.textContent = `
        *, *::before, *::after {
          animation: none !important;
          transition: none !important;
          scroll-behavior: auto !important;
          caret-color: transparent !important;
        }
      `;
      head.append(style);
    });
  }
  await expect(page.locator('.app-loading, .skeleton-row')).toHaveCount(0);
  const overflow = await page.evaluate(() => ({
    scrollWidth: document.documentElement.scrollWidth,
    clientWidth: document.documentElement.clientWidth,
  }));
  expect(overflow.scrollWidth, 'The document must not overflow horizontally.').toBeLessThanOrEqual(overflow.clientWidth + 1);
}

async function stableScreenshot(page: Page, options: { fullPage?: boolean } = {}) {
  await dismissNotifications(page);
  await stabilize(page);
  return page.screenshot({
    type: 'png',
    animations: 'disabled',
    caret: 'hide',
    scale: 'device',
    fullPage: options.fullPage || false,
  });
}

async function capture(
  page: Page,
  filename: string,
  authenticatedRole: Role,
  workflowState: string,
  description: string,
  options: { fullPage?: boolean } = {},
) {
  const buffer = await stableScreenshot(page, options);
  await writeFile(resolve(HD_DIRECTORY, filename), buffer);
  metadata.push({ filename, authenticatedRole, workflowState, capturedAt: new Date().toISOString(), description });
  return buffer;
}

async function axeScan(page: Page, id: string, role: Role, workflow: string) {
  await stabilize(page);
  const result = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'wcag22aa'])
    .analyze();
  const violations = result.violations.map((violation) => ({
    id: violation.id,
    impact: violation.impact,
    help: violation.help,
    helpUrl: violation.helpUrl,
    nodes: violation.nodes.map((node) => ({ target: node.target, failureSummary: node.failureSummary })),
  }));
  axeResults.push({
    id,
    authenticatedRole: role,
    workflow,
    url: page.url(),
    violations,
    blockingViolations: violations.filter((violation) => violation.impact && BLOCKING_AXE_IMPACTS.has(violation.impact)),
  });
}

async function createMobileContext(browser: Browser, baseURL: string) {
  return browser.newContext({
    baseURL,
    viewport: { width: 430, height: 932 },
    deviceScaleFactor: 3,
    isMobile: true,
    hasTouch: true,
    colorScheme: 'light',
    reducedMotion: 'reduce',
    locale: 'en-US',
    timezoneId: 'UTC',
  });
}

function roleComparisonMarkup(shells: Record<'facility' | 'patient' | 'auditor', Buffer>) {
  const cards = [
    ['Facility user', 'Operational exchange', shells.facility],
    ['Patient', 'Consent decisions', shells.patient],
    ['System auditor', 'Read-only evidence', shells.auditor],
  ];
  return `<!doctype html>
    <html lang="en"><head><meta charset="utf-8"><title>Role-aware application modes</title><style>
      * { box-sizing: border-box; }
      html, body { width: 100%; height: 100%; margin: 0; }
      body { padding: 56px; color: #172b31; background: #eef2f2; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif; }
      header { display: flex; align-items: end; justify-content: space-between; margin-bottom: 32px; }
      h1 { margin: 0 0 8px; font-size: 34px; line-height: 1.15; }
      header p { margin: 0; color: #52676c; font-size: 17px; }
      .tag { border: 1px solid #657b7f; border-radius: 8px; padding: 8px 12px; background: white; font-size: 14px; font-weight: 700; }
      main { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 24px; }
      article { overflow: hidden; border: 1px solid #b8c9c8; border-radius: 10px; background: white; box-shadow: 0 8px 24px rgba(16, 42, 46, .08); }
      article div { padding: 18px 20px 16px; border-bottom: 1px solid #d4dfdf; }
      h2 { margin: 0 0 4px; font-size: 20px; }
      article p { margin: 0; color: #52676c; font-size: 14px; }
      img { display: block; width: 100%; aspect-ratio: 16 / 10; object-fit: contain; object-position: top left; background: #f3f6f6; }
    </style></head><body>
      <header><div><h1>Role-aware application modes</h1><p>One product foundation with distinct, task-appropriate role experiences.</p></div><span class="tag">Synthetic Prototype · Version 1.0</span></header>
      <main>${cards.map(([title, subtitle, buffer]) => `<article><div><h2>${title}</h2><p>${subtitle}</p></div><img alt="${title} application shell" src="data:image/png;base64,${(buffer as Buffer).toString('base64')}"></article>`).join('')}</main>
    </body></html>`;
}
