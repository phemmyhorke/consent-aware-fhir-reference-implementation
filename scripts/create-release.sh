#!/usr/bin/env bash

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -P)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd -P)"
PACKAGE_NAME="consent-aware-fhir-exchange-prototype-v1.0.0"
DEFAULT_OUTPUT="$PROJECT_ROOT/${PACKAGE_NAME}.tgz"

usage() {
  cat <<EOF
Usage: $(basename "$0") [OUTPUT.tgz|OUTPUT.tar.gz]

Create a clean, source-only Consent-Aware FHIR Exchange Prototype archive.
Default output:
  $DEFAULT_OUTPUT

The archive is assembled from an explicit allowlist. Local environments,
database files, dependencies, build output, credentials, archives, logs, and
temporary files are never copied into the staging area.
EOF
}

if [[ "${1:-}" == "-h" || "${1:-}" == "--help" ]]; then
  usage
  exit 0
fi
if (( $# > 1 )); then
  usage >&2
  exit 2
fi

for command_name in cp dirname find mkdir mktemp mv node od tar tr wc; do
  command -v "$command_name" >/dev/null 2>&1 || {
    printf 'Required command not found: %s
' "$command_name" >&2
    exit 1
  }
done

OUTPUT_INPUT="${1:-$DEFAULT_OUTPUT}"
case "$OUTPUT_INPUT" in
  *.tgz|*.tar.gz) ;;
  *)
    printf 'Output must end in .tgz or .tar.gz: %s
' "$OUTPUT_INPUT" >&2
    exit 2
    ;;
esac

OUTPUT_PARENT="$(dirname "$OUTPUT_INPUT")"
mkdir -p "$OUTPUT_PARENT"
OUTPUT_PARENT="$(cd "$OUTPUT_PARENT" && pwd -P)"
OUTPUT="$OUTPUT_PARENT/$(basename "$OUTPUT_INPUT")"
STAGING_ROOT="$(mktemp -d "${TMPDIR:-/tmp}/${PACKAGE_NAME}-staging.XXXXXX")"
PAYLOAD_ROOT="$STAGING_ROOT/$PACKAGE_NAME"
ARCHIVE_TMP="$OUTPUT_PARENT/.$(basename "$OUTPUT").tmp.$$"
SKIPPED_COUNT=0

cleanup() {
  local status=$?
  trap - EXIT INT TERM
  [[ -d "${STAGING_ROOT:-}" ]] && rm -rf -- "$STAGING_ROOT"
  [[ -f "${ARCHIVE_TMP:-}" ]] && rm -f -- "$ARCHIVE_TMP"
  exit "$status"
}
trap cleanup EXIT INT TERM
mkdir -p "$PAYLOAD_ROOT"

VALIDATION_ARTIFACT_ROOT="$PROJECT_ROOT/artifacts/validation-evidence"   node "$PROJECT_ROOT/scripts/validation-evidence-manifest.mjs" --verify

is_forbidden() {
  local relative_path="${1#./}"
  local basename_value="${relative_path##*/}"
  local surrounded="/$relative_path/"
  case "$surrounded" in
    */.git/*|*/.idea/*|*/.vscode/*|*/.postgres/*|*/postgres-data/*|*/encryptedFiles/*|*/node_modules/*|*/target/*|*/dist/*|*/build/*|*/coverage/*|*/.vite/*|*/playwright-report/*|*/test-results/*|*/logs/*|*/tmp/*|*/temp/*)
      return 0 ;;
    */artifacts/validation-evidence/playwright-results/*)
      return 0 ;;
  esac
  [[ "$basename_value" == ".env.example" ]] && return 1
  case "$basename_value" in
    .env|.env.*|.DS_Store|Thumbs.db|*.iml|*.ipr|*.iws|*.log|*.tmp|*.swp|*.swo|.capture-metadata.json|playwright-report.json)
      return 0 ;;
    application-local.properties|application-local.yml|application-local.yaml)
      return 0 ;;
    *.zip|*.7z|*.tar|*.tgz|*.tar.gz|*.pem|*.key|*.p12|*.pfx|*.jks|*.keystore|*.der|*.dat|*.enc|*.cipher|*.ciphertext|*.db|*.sqlite|*.sqlite3|*.sql.gz|*.dump|*.bak)
      return 0 ;;
  esac
  return 1
}

copy_path() {
  local relative_path="$1"
  local source_path="$PROJECT_ROOT/$relative_path"
  [[ -e "$source_path" ]] || {
    printf 'Required release path is missing: %s
' "$relative_path" >&2
    exit 1
  }
  [[ ! -L "$source_path" ]] || {
    printf 'Symlinks are not allowed: %s
' "$relative_path" >&2
    exit 1
  }
  if [[ -f "$source_path" ]]; then
    if is_forbidden "$relative_path"; then
      SKIPPED_COUNT=$((SKIPPED_COUNT + 1))
      return 0
    fi
    mkdir -p "$PAYLOAD_ROOT/$(dirname "$relative_path")"
    cp -p "$source_path" "$PAYLOAD_ROOT/$relative_path"
    return 0
  fi
  while IFS= read -r -d '' item; do
    local item_relative="${item#"$PROJECT_ROOT/"}"
    [[ ! -L "$item" ]] || {
      printf 'Symlinks are not allowed: %s
' "$item_relative" >&2
      exit 1
    }
    if is_forbidden "$item_relative"; then
      SKIPPED_COUNT=$((SKIPPED_COUNT + 1))
      continue
    fi
    mkdir -p "$PAYLOAD_ROOT/$(dirname "$item_relative")"
    cp -p "$item" "$PAYLOAD_ROOT/$item_relative"
  done < <(find "$source_path" \( -type f -o -type l \) -print0)
}

REQUIRED_PATHS=(
  ".env.example" ".gitignore" "ACADEMIC_ORIGIN.md" "AI_ASSISTED_DEVELOPMENT.md" "AUTHORS.md"
  "CHANGELOG.md" "CONTRIBUTING.md" "IMPLEMENTATION_PLAN.md"
  "IMPLEMENTATION_REPORT.md" "LICENSE" "NOTICE" "PROJECT_DESIGN_AND_AUTHORSHIP.md" "PROJECT_PROVENANCE.md"
  "README.md" "RELEASE_IMPLEMENTATION_PLAN.md" "RELEASE_NOTES.md"
  "SECURITY.md" "SOURCE_MANIFEST.json" "DOCUMENTATION_INDEX.md" "TEST_REPORT.md"
  "UI_IMPLEMENTATION_PLAN.md" "UI_POLISH_AUDIT.md" "UI_REDESIGN_REPORT.md"
  "VALIDATION_SCREENSHOT_INDEX.md" "design-qa.md" "docker-compose.yml"
  "docs/academic-origin"
  "backend/.dockerignore" "backend/.gitignore" "backend/.mvn" "backend/Dockerfile"
  "backend/mvnw" "backend/mvnw.cmd" "backend/pom.xml" "backend/src"
  "frontend/.dockerignore" "frontend/.env.example" "frontend/.gitignore"
  "frontend/Dockerfile" "frontend/UI_DEMONSTRATION.md" "frontend/e2e"
  "frontend/eslint.config.js" "frontend/index.html" "frontend/nginx.conf"
  "frontend/package-lock.json" "frontend/package.json"
  "frontend/playwright.validation.config.ts" "frontend/src" "frontend/vite.config.js"
  "scripts/capture-validation-evidence.sh" "scripts/create-release.sh"
  "scripts/validation-evidence-manifest.mjs" "scripts/verify-live-workflows.sh"
  "artifacts/validation-evidence/SCREENSHOT_MANIFEST.json"
  "artifacts/validation-evidence/axe-results.json"
  "artifacts/validation-evidence/execution/README.md"
  "artifacts/validation-evidence/hd"
)

for relative_path in "${REQUIRED_PATHS[@]}"; do
  copy_path "$relative_path"
done

SCREENSHOT_DIRECTORY="$PAYLOAD_ROOT/artifacts/validation-evidence/hd"
SCREENSHOT_COUNT=0
while IFS= read -r -d '' screenshot; do
  case "$screenshot" in
    *.png)
      signature="$(od -An -t x1 -N 8 "$screenshot" | tr -d '[:space:]')"
      [[ "$signature" == "89504e470d0a1a0a" ]] || {
        printf 'Invalid PNG signature: %s
' "$screenshot" >&2
        exit 1
      }
      SCREENSHOT_COUNT=$((SCREENSHOT_COUNT + 1))
      ;;
    *)
      printf 'Validation screenshot directory may contain only PNG files: %s
' "$screenshot" >&2
      exit 1
      ;;
  esac
done < <(find "$SCREENSHOT_DIRECTORY" -type f -print0)

(( SCREENSHOT_COUNT == 19 )) || {
  printf 'Expected exactly 19 validation screenshots; found %d.
' "$SCREENSHOT_COUNT" >&2
  exit 1
}

node - "$PAYLOAD_ROOT" <<'NODE'
const { createHash } = require('node:crypto');
const { readFileSync, readdirSync, statSync } = require('node:fs');
const { join, posix } = require('node:path');

const payloadRoot = process.argv[2];
const manifestName = 'SOURCE_MANIFEST.json';
const manifest = JSON.parse(readFileSync(join(payloadRoot, manifestName), 'utf8'));

function fail(message) {
  process.stderr.write(`SOURCE_MANIFEST verification failed: ${message}\n`);
  process.exit(1);
}

if (!Array.isArray(manifest.files)) {
  fail('files must be an array');
}
if (manifest.fileCountExcludingManifest !== manifest.files.length) {
  fail(`declared count ${manifest.fileCountExcludingManifest} does not match ${manifest.files.length} records`);
}

const records = new Map();
for (const record of manifest.files) {
  if (!record || typeof record.path !== 'string') {
    fail('every record must have a string path');
  }
  if (
    record.path === manifestName
    || posix.isAbsolute(record.path)
    || posix.normalize(record.path) !== record.path
    || record.path.startsWith('../')
  ) {
    fail(`invalid release-relative path: ${record.path}`);
  }
  if (records.has(record.path)) {
    fail(`duplicate path: ${record.path}`);
  }
  records.set(record.path, record);
}

function listFiles(directory, prefix = '') {
  const paths = [];
  for (const entry of readdirSync(directory, { withFileTypes: true }).sort((a, b) => a.name.localeCompare(b.name))) {
    const relativePath = prefix ? `${prefix}/${entry.name}` : entry.name;
    if (entry.isDirectory()) {
      paths.push(...listFiles(join(directory, entry.name), relativePath));
    } else if (entry.isFile() && relativePath !== manifestName) {
      paths.push(relativePath);
    }
  }
  return paths;
}

const actualPaths = listFiles(payloadRoot).sort();
const manifestPaths = [...records.keys()].sort();
const missing = manifestPaths.filter((path) => !actualPaths.includes(path));
const unexpected = actualPaths.filter((path) => !records.has(path));
if (missing.length || unexpected.length) {
  fail(`inventory mismatch; missing=[${missing.join(', ')}], unexpected=[${unexpected.join(', ')}]`);
}

for (const path of manifestPaths) {
  const record = records.get(path);
  const bytes = readFileSync(join(payloadRoot, path));
  const sizeBytes = statSync(join(payloadRoot, path)).size;
  const sha256 = createHash('sha256').update(bytes).digest('hex');
  if (record.sizeBytes !== sizeBytes) {
    fail(`${path}: size ${sizeBytes}, manifest ${record.sizeBytes}`);
  }
  if (record.sha256 !== sha256) {
    fail(`${path}: SHA-256 ${sha256}, manifest ${record.sha256}`);
  }
}

process.stdout.write(`SOURCE_MANIFEST verified: ${manifestPaths.length} listed files.\n`);
NODE

FILE_COUNT="$(find "$PAYLOAD_ROOT" -type f | wc -l | tr -d '[:space:]')"
tar -czf "$ARCHIVE_TMP" -C "$STAGING_ROOT" "$PACKAGE_NAME"
tar -tzf "$ARCHIVE_TMP" >/dev/null
mv -f "$ARCHIVE_TMP" "$OUTPUT"

printf 'Clean source release created successfully.
'
printf 'Archive: %s
' "$OUTPUT"
printf 'Files: %s
' "$FILE_COUNT"
printf 'Validation screenshots: %d PNG files
' "$SCREENSHOT_COUNT"
printf 'Skipped forbidden files: %d
' "$SKIPPED_COUNT"
if command -v sha256sum >/dev/null 2>&1; then
  sha256sum "$OUTPUT"
elif command -v shasum >/dev/null 2>&1; then
  shasum -a 256 "$OUTPUT"
fi
