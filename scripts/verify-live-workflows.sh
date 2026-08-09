#!/usr/bin/env bash

set -Eeuo pipefail

API_BASE="${1:-${API_BASE:-http://127.0.0.1:8080/api}}"
API_BASE="${API_BASE%/}"
if [[ "$API_BASE" == */api ]]; then
  DEFAULT_OPENAPI_URL="${API_BASE%/api}/v3/api-docs"
else
  DEFAULT_OPENAPI_URL="$API_BASE/v3/api-docs"
fi
OPENAPI_URL="${OPENAPI_URL:-$DEFAULT_OPENAPI_URL}"
DEMO_PASSWORD="${DEMO_PASSWORD:-demo-password}"
PATIENT_ID="patient-synthetic-001"
RECIPIENT_ORGANIZATION_ID="org-b"
RUN_ID="$(date -u +%Y%m%dT%H%M%SZ)-$$"

ASSERTIONS=0
REQUEST_COUNT=0
CREATED_TRANSFERS=0
HTTP_STATUS=""
HTTP_BODY=""
LOGIN_TOKEN=""
LAST_TRANSFER_ID=""
LAST_CONSENT_ID=""

TEMP_DIR=""
RESPONSE_FILE=""

log() {
  printf '[live-verify] %s\n' "$*"
}

fail() {
  printf '[live-verify] ERROR: %s\n' "$*" >&2
  if [[ -n "${HTTP_BODY:-}" ]]; then
    printf '[live-verify] Response: %.1200s\n' "$HTTP_BODY" >&2
  fi
  exit 1
}

cleanup() {
  if [[ -n "${TEMP_DIR:-}" && -d "$TEMP_DIR" ]]; then
    rm -rf "$TEMP_DIR"
  fi
}

trap cleanup EXIT

for dependency in curl jq; do
  command -v "$dependency" >/dev/null 2>&1 || fail "$dependency is required"
done

TEMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/consent-aware-live.XXXXXX")"
RESPONSE_FILE="$TEMP_DIR/response.json"

iso_at() {
  local delta="$1"
  jq -nr --argjson delta "$delta" 'now + $delta | strftime("%Y-%m-%dT%H:%M:%SZ")'
}

request() {
  local method="$1"
  local path="$2"
  local token="${3:-}"
  local body="${4:-}"
  local correlation_id
  local url
  local -a curl_args

  REQUEST_COUNT=$((REQUEST_COUNT + 1))
  correlation_id="live-${RUN_ID}-${REQUEST_COUNT}"
  curl_args=(
    --silent
    --show-error
    --connect-timeout 5
    --max-time 30
    --request "$method"
    --header "Accept: application/json"
    --header "X-Correlation-ID: $correlation_id"
    --output "$RESPONSE_FILE"
    --write-out '%{http_code}'
  )
  if [[ -n "$token" ]]; then
    curl_args+=(--header "Authorization: Bearer $token")
  fi
  if [[ -n "$body" ]]; then
    curl_args+=(--header "Content-Type: application/json" --data "$body")
  fi

  if [[ "$path" == http://* || "$path" == https://* ]]; then
    url="$path"
  else
    url="$API_BASE$path"
  fi
  if ! HTTP_STATUS="$(curl "${curl_args[@]}" "$url")"; then
    fail "$method $url could not be reached"
  fi
  HTTP_BODY="$(<"$RESPONSE_FILE")"
  if ! jq -e . >/dev/null 2>&1 <<<"$HTTP_BODY"; then
    fail "$method $path returned a non-JSON response with HTTP $HTTP_STATUS"
  fi
}

assert_http() {
  local expected="$1"
  local description="$2"
  [[ "$HTTP_STATUS" == "$expected" ]] || fail "$description: expected HTTP $expected, got $HTTP_STATUS"
  ASSERTIONS=$((ASSERTIONS + 1))
}

assert_json() {
  local expression="$1"
  local description="$2"
  jq -e "$expression" >/dev/null 2>&1 <<<"$HTTP_BODY" \
    || fail "$description: jq assertion failed: $expression"
  ASSERTIONS=$((ASSERTIONS + 1))
}

assert_value() {
  local expression="$1"
  local expected="$2"
  local description="$3"
  local actual
  if ! actual="$(jq -er "$expression" <<<"$HTTP_BODY")"; then
    fail "$description: missing JSON value at $expression"
  fi
  [[ "$actual" == "$expected" ]] \
    || fail "$description: expected '$expected', got '$actual'"
  ASSERTIONS=$((ASSERTIONS + 1))
}

login() {
  local email="$1"
  local role="$2"
  local payload
  payload="$(jq -nc --arg email "$email" --arg password "$DEMO_PASSWORD" \
    '{email: $email, password: $password}')"

  request POST "/auth/login" "" "$payload"
  assert_http 200 "$role login"
  assert_value '.user.role' "$role" "$role identity"
  if ! LOGIN_TOKEN="$(jq -er '.token | select(length > 20)' <<<"$HTTP_BODY")"; then
    fail "$role login did not return a usable token"
  fi
  ASSERTIONS=$((ASSERTIONS + 1))
}

create_transfer() {
  local purpose="$1"
  local effective_at="$2"
  local expires_at="$3"
  local payload
  payload="$(jq -nc \
    --arg patientId "$PATIENT_ID" \
    --arg recipientOrganizationId "$RECIPIENT_ORGANIZATION_ID" \
    --arg purposeOfUse "$purpose" \
    --arg effectiveAt "$effective_at" \
    --arg expiresAt "$expires_at" \
    '{
      patientId: $patientId,
      recipientOrganizationId: $recipientOrganizationId,
      purposeOfUse: $purposeOfUse,
      requestedResourceTypes: ["Patient", "Encounter", "Observation", "Condition"],
      effectiveAt: $effectiveAt,
      expiresAt: $expiresAt,
      useSynthetic: true
    }')"

  request POST "/transfers" "$FACILITY_A_TOKEN" "$payload"
  assert_http 200 "$purpose transfer creation"
  assert_value '.status' 'CONSENT_PENDING' "$purpose initial transfer status"
  assert_value '.purposeOfUse' "$purpose" "$purpose response mapping"
  assert_value '.senderOrganizationId' 'org-a' "$purpose authenticated sender"
  assert_value '.recipientOrganizationId' 'org-b' "$purpose recipient"
  LAST_TRANSFER_ID="$(jq -er '.id' <<<"$HTTP_BODY")"
  LAST_CONSENT_ID="$(jq -er '.consentId' <<<"$HTTP_BODY")"
  [[ -n "$LAST_TRANSFER_ID" && -n "$LAST_CONSENT_ID" ]] \
    || fail "$purpose creation omitted transfer or consent identifiers"
  CREATED_TRANSFERS=$((CREATED_TRANSFERS + 1))
}

decide_consent() {
  local consent_id="$1"
  local decision="$2"
  local expected_status="$3"
  local payload
  payload="$(jq -nc --arg decision "$decision" '{decision: $decision}')"

  request POST "/consents/$consent_id/decision" "$PATIENT_TOKEN" "$payload"
  assert_http 200 "$decision consent decision"
  assert_value '.status' "$expected_status" "$decision consent state"
}

deliver_transfer() {
  local transfer_id="$1"
  request POST "/transfers/$transfer_id/validate-and-deliver" \
    "$FACILITY_A_TOKEN" '{"useSynthetic":true}'
  assert_http 200 "transfer delivery"
  assert_value '.transfer.status' 'DELIVERED' "delivered transfer state"
  assert_json '.validation.valid == true and (.validation.issues | length) == 0' \
    "zero-warning FHIR R4 delivery validation"
  assert_value '.bundle.resourceType' 'Bundle' "delivered FHIR resource"
}

expect_error() {
  local method="$1"
  local path="$2"
  local token="$3"
  local body="$4"
  local expected_http="$5"
  local expected_code="$6"
  local description="$7"

  request "$method" "$path" "$token" "$body"
  assert_http "$expected_http" "$description"
  assert_value '.code' "$expected_code" "$description error code"
}

assert_transfer_status() {
  local token="$1"
  local transfer_id="$2"
  local expected_status="$3"
  local description="$4"
  local actual

  request GET "/transfers" "$token"
  assert_http 200 "$description transfer list"
  if ! actual="$(jq -er --arg id "$transfer_id" '.[] | select(.id == $id) | .status' \
      <<<"$HTTP_BODY")"; then
    fail "$description: transfer $transfer_id was not visible"
  fi
  [[ "$actual" == "$expected_status" ]] \
    || fail "$description: expected '$expected_status', got '$actual'"
  ASSERTIONS=$((ASSERTIONS + 1))
}

ACTIVE_EFFECTIVE="$(iso_at -60)"
ACTIVE_EXPIRES="$(iso_at 604800)"
EXPIRED_EFFECTIVE="$(iso_at -7200)"
EXPIRED_EXPIRES="$(iso_at -3600)"

log "API: $API_BASE"
log "Checking live API contract before creating synthetic workflow records"
request GET "$OPENAPI_URL"
assert_http 200 "OpenAPI preflight"
assert_value '.info.title' 'Consent-Aware FHIR Exchange Prototype' "OpenAPI product title"
assert_json '
  (.components.schemas.TransferAccessResponse.properties
    | has("consentState")
      and has("packageIntegrity")
      and has("fhirValidationState")
      and has("accessStatus"))
  and (.components.schemas.ReadinessResponse.properties
    | has("validFhirBundleRate")
      and has("activeConsentCoverage")
      and has("auditEventCompleteness")
      and has("integrityVerificationRate")
      and has("blockedRequestCount")
      and has("supportedResourceTypeCount")
      and has("visibleTransferCount")
      and has("completeTransferCount")
      and has("codedTransferCount")
      and has("activeConsentCount")
      and has("eligibleConsentRequestCount")
      and has("successfulValidationCount")
      and has("completedValidationCount")
      and has("completeProvenanceCount")
      and has("eligibleProvenanceCount")
      and has("completeAuditTrailCount")
      and has("eligibleExchangeCount")
      and has("verifiedPackageCount")
      and has("syntheticGeneratedResourceTypeCount")
      and has("additionalValidatedResourceTypeCount")
      and has("validatorHandledResourceTypeCount"))' "current backend response contract"
log "Authenticating all seeded roles"
login 'facility.a@synthetic.example' 'FACILITY_USER'
FACILITY_A_TOKEN="$LOGIN_TOKEN"
login 'patient@synthetic.example' 'PATIENT'
PATIENT_TOKEN="$LOGIN_TOKEN"
login 'facility.b@synthetic.example' 'FACILITY_USER'
FACILITY_B_TOKEN="$LOGIN_TOKEN"
login 'auditor@synthetic.example' 'SYSTEM_AUDITOR'
AUDITOR_TOKEN="$LOGIN_TOKEN"

log "Creating fresh transfers for all five purposes"
create_transfer 'TREATMENT' "$ACTIVE_EFFECTIVE" "$ACTIVE_EXPIRES"
TREATMENT_TRANSFER_ID="$LAST_TRANSFER_ID"
TREATMENT_CONSENT_ID="$LAST_CONSENT_ID"
create_transfer 'CARE_COORDINATION' "$ACTIVE_EFFECTIVE" "$ACTIVE_EXPIRES"
DENIED_TRANSFER_ID="$LAST_TRANSFER_ID"
DENIED_CONSENT_ID="$LAST_CONSENT_ID"
create_transfer 'PATIENT_REQUEST' "$ACTIVE_EFFECTIVE" "$ACTIVE_EXPIRES"
REVOKED_TRANSFER_ID="$LAST_TRANSFER_ID"
REVOKED_CONSENT_ID="$LAST_CONSENT_ID"
create_transfer 'PAYMENT' "$EXPIRED_EFFECTIVE" "$EXPIRED_EXPIRES"
EXPIRED_TRANSFER_ID="$LAST_TRANSFER_ID"
EXPIRED_CONSENT_ID="$LAST_CONSENT_ID"
create_transfer 'HEALTHCARE_OPERATIONS' "$ACTIVE_EFFECTIVE" "$ACTIVE_EXPIRES"
AUDITOR_PROBE_TRANSFER_ID="$LAST_TRANSFER_ID"
AUDITOR_PROBE_CONSENT_ID="$LAST_CONSENT_ID"
[[ "$CREATED_TRANSFERS" == '5' ]] || fail "expected five fresh transfers"

log "Completing approved delivery, access, audit, and chain workflow"
decide_consent "$TREATMENT_CONSENT_ID" 'APPROVE' 'APPROVED'
expect_error POST "/transfers/$TREATMENT_TRANSFER_ID/validate-and-deliver" \
  "$FACILITY_B_TOKEN" '{"useSynthetic":true}' 403 'DELIVERY_ORGANIZATION_MISMATCH' \
  'wrong-sender delivery'
deliver_transfer "$TREATMENT_TRANSFER_ID"
expect_error POST "/transfers/$TREATMENT_TRANSFER_ID/access" \
  "$FACILITY_A_TOKEN" '' 403 'ACCESS_ORGANIZATION_MISMATCH' 'wrong-recipient access'
request POST "/transfers/$TREATMENT_TRANSFER_ID/access" "$FACILITY_B_TOKEN"
assert_http 200 "authorized Facility B access"
assert_value '.transfer.status' 'ACCESSED' "accessed transfer state"
assert_value '.consentState' 'APPROVED' "verified consent state"
assert_value '.packageIntegrity' 'VERIFIED' "verified package integrity"
assert_value '.fhirValidationState' 'VALID' "verified FHIR state"
assert_value '.accessStatus' 'ACCESSED' "explicit access status"
assert_value '.bundle.resourceType' 'Bundle' "accessed FHIR resource"

request GET "/transfers/$TREATMENT_TRANSFER_ID/audits" "$FACILITY_B_TOKEN"
assert_http 200 "transfer audit timeline"
assert_json 'map(.eventType) as $events
  | ($events | index("TRANSFER_REQUESTED")) != null
  and ($events | index("CONSENT_APPROVED")) != null
  and ($events | index("FHIR_VALIDATED")) != null
  and ($events | index("DELIVERED")) != null
  and ($events | index("DECRYPTED")) != null
  and ($events | index("VIEWED")) != null' "required audit milestones"
assert_json 'all(.[]; (.fhirAuditEventJson | fromjson? | .resourceType) == "AuditEvent")' \
  "parseable FHIR R4 AuditEvent evidence"
assert_json 'all(.[]; (.fhirAuditEventJson | contains("Transfer/") | not))' \
  "audit evidence contains no nonexistent FHIR Transfer reference"
assert_json 'any(.[];
  .eventType == "FHIR_VALIDATED"
  and ((.fhirAuditEventJson | fromjson)
    | any(.agent[].purposeOfUse[].coding[]?;
      .system == "http://terminology.hl7.org/CodeSystem/v3-ActReason"
      and .code == "TREAT")))' \
  "audit evidence carries treatment purpose of use"
assert_json 'any(.[];
  (.fhirAuditEventJson | fromjson)
  | any(.entity[].what.identifier?;
    .system == "https://synthetic.example/identifiers/transfer"))' \
  "audit transfer correlation uses the stable application identifier"
assert_json 'any(.[];
  ((.fhirAuditEventJson | fromjson).entity // [])
  | any(.[];
      .what.identifier.system? == "https://synthetic.example/identifiers/consent"
      and (.what.identifier.value? // "") != ""))' \
  "audit evidence uses the stable consent identifier"
request GET "/audits/chain" "$FACILITY_B_TOKEN"
assert_http 200 "audit chain verification"
assert_json '.valid == true and .chainValid == true and .recordsChecked > 0' \
  "valid persisted audit chain"

log "Verifying denied, revoked, and expired consent blocks"
decide_consent "$DENIED_CONSENT_ID" 'DENY' 'DENIED'
expect_error POST "/transfers/$DENIED_TRANSFER_ID/validate-and-deliver" \
  "$FACILITY_A_TOKEN" '{"useSynthetic":true}' 403 'CONSENT_DENIED' 'denied delivery'
expect_error POST "/transfers/$DENIED_TRANSFER_ID/access" \
  "$FACILITY_B_TOKEN" '' 403 'CONSENT_DENIED' 'denied access'
assert_transfer_status "$FACILITY_A_TOKEN" "$DENIED_TRANSFER_ID" 'DENIED' \
  'persisted denied workflow'

decide_consent "$REVOKED_CONSENT_ID" 'APPROVE' 'APPROVED'
deliver_transfer "$REVOKED_TRANSFER_ID"
request POST "/consents/$REVOKED_CONSENT_ID/revoke" "$PATIENT_TOKEN"
assert_http 200 "consent revocation"
assert_value '.status' 'REVOKED' "revoked consent state"
expect_error POST "/transfers/$REVOKED_TRANSFER_ID/access" \
  "$FACILITY_B_TOKEN" '' 403 'CONSENT_REVOKED' 'revoked access'
assert_transfer_status "$FACILITY_B_TOKEN" "$REVOKED_TRANSFER_ID" 'REVOKED' \
  'persisted revoked workflow'

decide_consent "$EXPIRED_CONSENT_ID" 'APPROVE' 'APPROVED'
expect_error POST "/transfers/$EXPIRED_TRANSFER_ID/validate-and-deliver" \
  "$FACILITY_A_TOKEN" '{"useSynthetic":true}' 403 'CONSENT_EXPIRED' 'expired delivery'
assert_transfer_status "$FACILITY_A_TOKEN" "$EXPIRED_TRANSFER_ID" 'EXPIRED' \
  'persisted expired workflow'

log "Validating standalone valid and invalid synthetic FHIR R4 Bundles"
VALID_BUNDLE="$(jq -nc --arg run "$RUN_ID" '{
  resourceType: "Bundle",
  id: ("live-valid-bundle-" + $run),
  meta: {tag: [{
    system: "https://synthetic.example/fhir/tags",
    code: "synthetic-data",
    display: "Synthetic demonstration data"
  }]},
  type: "collection",
  entry: [{
    fullUrl: "https://synthetic.example/fhir/Patient/synthetic-patient-001",
    resource: {
      resourceType: "Patient",
      id: "synthetic-patient-001",
      meta: {tag: [{
        system: "https://synthetic.example/fhir/tags",
        code: "synthetic-data",
        display: "Synthetic demonstration data"
      }]},
      active: true,
      name: [{text: "Alex Morgan (Synthetic)"}]
    }
  }]
}')"
request POST "/fhir/validate" "$FACILITY_A_TOKEN" "$VALID_BUNDLE"
assert_http 200 "valid standalone FHIR Bundle"
assert_json '.valid == true and (.resourceTypes | index("Patient")) != null' \
  "valid standalone FHIR result"

INVALID_BUNDLE="$(jq -nc --arg run "$RUN_ID" '{
  resourceType: "Bundle",
  id: ("live-invalid-bundle-" + $run),
  meta: {tag: [{
    system: "https://synthetic.example/fhir/tags",
    code: "synthetic-data"
  }]},
  type: "collection",
  entry: [{resource: {
    resourceType: "Observation",
    id: ("live-observation-without-status-" + $run),
    meta: {tag: [{
      system: "https://synthetic.example/fhir/tags",
      code: "synthetic-data"
    }]},
    code: {text: "Synthetic observation missing required status"}
  }}]
}')"
request POST "/fhir/validate" "$FACILITY_A_TOKEN" "$INVALID_BUNDLE"
assert_http 200 "invalid standalone FHIR Bundle"
assert_json '.valid == false and (.issues | length) > 0' "invalid standalone FHIR result"

log "Confirming auditor read-only views and mutation denials"
AUDITOR_CREATE_PAYLOAD="$(jq -nc \
  --arg patientId "$PATIENT_ID" \
  --arg recipientOrganizationId "$RECIPIENT_ORGANIZATION_ID" \
  --arg effectiveAt "$ACTIVE_EFFECTIVE" \
  --arg expiresAt "$ACTIVE_EXPIRES" \
  '{
    patientId: $patientId,
    recipientOrganizationId: $recipientOrganizationId,
    purposeOfUse: "TREATMENT",
    requestedResourceTypes: ["Patient"],
    effectiveAt: $effectiveAt,
    expiresAt: $expiresAt,
    useSynthetic: true
  }')"
expect_error POST "/transfers" "$AUDITOR_TOKEN" "$AUDITOR_CREATE_PAYLOAD" \
  403 'ACCESS_DENIED' 'auditor transfer creation'
expect_error POST "/consents/$AUDITOR_PROBE_CONSENT_ID/decision" "$AUDITOR_TOKEN" \
  '{"decision":"APPROVE"}' 403 'ACCESS_DENIED' 'auditor consent decision'
expect_error POST "/consents/$TREATMENT_CONSENT_ID/revoke" "$AUDITOR_TOKEN" '' \
  403 'ACCESS_DENIED' 'auditor consent revocation'
expect_error POST "/transfers/$AUDITOR_PROBE_TRANSFER_ID/validate-and-deliver" \
  "$AUDITOR_TOKEN" '{"useSynthetic":true}' 403 'ACCESS_DENIED' 'auditor delivery'
expect_error POST "/transfers/$TREATMENT_TRANSFER_ID/access" "$AUDITOR_TOKEN" '' \
  403 'ACCESS_DENIED' 'auditor access'
expect_error POST "/fhir/validate" "$AUDITOR_TOKEN" "$VALID_BUNDLE" \
  403 'ACCESS_DENIED' 'auditor FHIR validation'
expect_error GET "/fhir/synthetic/$PATIENT_ID" "$AUDITOR_TOKEN" '' \
  403 'ACCESS_DENIED' 'auditor FHIR generation'

request GET "/organizations" "$AUDITOR_TOKEN"
assert_http 200 "auditor organizations view"
assert_json 'type == "array" and length >= 2' "auditor organizations content"
request GET "/patients" "$AUDITOR_TOKEN"
assert_http 200 "auditor patients view"
assert_json 'type == "array" and length >= 1' "auditor patients content"
request GET "/transfers" "$AUDITOR_TOKEN"
assert_http 200 "auditor transfers view"
assert_json 'type == "array" and length >= 5' "auditor transfers content"
request GET "/consents" "$AUDITOR_TOKEN"
assert_http 200 "auditor consents view"
assert_json 'type == "array" and length >= 5' "auditor consents content"
request GET "/transfers/$TREATMENT_TRANSFER_ID/audits" "$AUDITOR_TOKEN"
assert_http 200 "auditor transfer-audit view"
assert_json 'type == "array" and length > 0' "auditor transfer-audit content"
request GET "/audits/chain" "$AUDITOR_TOKEN"
assert_http 200 "auditor audit-chain view"
assert_json '.valid == true and .chainValid == true' "auditor audit-chain content"
request GET "/dashboard/readiness" "$AUDITOR_TOKEN"
assert_http 200 "auditor readiness view"
assert_json '
  (.validFhirBundleRate | type) == "number"
  and (.activeConsentCoverage | type) == "number"
  and (.provenanceCompleteness | type) == "number"
  and (.auditEventCompleteness | type) == "number"
  and (.integrityVerificationRate | type) == "number"
  and (.blockedRequestCount | type) == "number"
  and (.supportedResourceTypeCount | type) == "number"
  and (.visibleTransferCount | type) == "number"
  and (.completeTransferCount | type) == "number"
  and (.codedTransferCount | type) == "number"
  and (.activeConsentCount | type) == "number"
  and (.eligibleConsentRequestCount | type) == "number"
  and (.successfulValidationCount | type) == "number"
  and (.completedValidationCount | type) == "number"
  and (.completeProvenanceCount | type) == "number"
  and (.eligibleProvenanceCount | type) == "number"
  and (.completeAuditTrailCount | type) == "number"
  and (.eligibleExchangeCount | type) == "number"
  and (.verifiedPackageCount | type) == "number"
  and (.integrityVerificationAttemptCount | type) == "number"
  and .eligibleConsentRequestCount > 0
  and .completedValidationCount > 0
  and .eligibleExchangeCount > 0
  and .integrityVerificationAttemptCount > 0
  and .activeConsentCount <= .eligibleConsentRequestCount
  and .completeTransferCount <= .visibleTransferCount
  and .codedTransferCount <= .visibleTransferCount
  and .blockedRequestCount <= .visibleTransferCount
  and (.visibleTransferCount == 0
    or .completeness == (.completeTransferCount / .visibleTransferCount))
  and (.visibleTransferCount == 0
    or .codingCoverage == (.codedTransferCount / .visibleTransferCount))
  and .successfulValidationCount <= .completedValidationCount
  and .completeProvenanceCount <= .eligibleProvenanceCount
  and .completeAuditTrailCount <= .eligibleExchangeCount
  and .verifiedPackageCount <= .integrityVerificationAttemptCount
  and .syntheticGeneratedResourceTypeCount == 11
  and .additionalValidatedResourceTypeCount == 8
  and .validatorHandledResourceTypeCount == 19
  and (.syntheticGeneratedResourceTypeCount + .additionalValidatedResourceTypeCount)
    == .validatorHandledResourceTypeCount' "auditor readiness content"
request GET "/fhir/resource-types" "$AUDITOR_TOKEN"
assert_http 200 "auditor resource-types view"
assert_json '
  length == 4
  and (index("Patient") != null)
  and (index("Encounter") != null)
  and (index("Observation") != null)
  and (index("Condition") != null)' "auditor selectable resource types"
request GET "/fhir/resource-type-catalog" "$AUDITOR_TOKEN"
assert_http 200 "auditor resource catalog view"
assert_json '
  any(.[]; .resourceType == "Patient" and .selectable == true)
  and any(.[]; .resourceType == "Consent" and .status == "SYSTEM_GENERATED")
  and any(.[]; .resourceType == "Bundle" and .status == "CONTAINER")' \
  "auditor resource catalog content"

log "PASS: 4 role logins, $CREATED_TRANSFERS fresh purpose transfers, $ASSERTIONS assertions"
log "Modified-package rejection is intentionally not exercised here; integration tests cover it without live database tampering."
