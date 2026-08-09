import { createHash } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { readFile, readdir, stat, writeFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

export const VALIDATION_SCREENSHOT_FILENAMES = Object.freeze([
  '00-login.png',
  '01-facility-overview.png',
  '02-scoped-transfer-request.png',
  '03-patient-consent-review.png',
  '04-approved-consent-details.png',
  '05-denied-consent.png',
  '06-revoked-consent.png',
  '07-fhir-validation-zero-warnings.png',
  '08-encrypted-signed-delivery.png',
  '09-authorized-recipient-access.png',
  '10-fhir-bundle-summary.png',
  '11-access-blocked-after-revocation.png',
  '12-access-blocked-wrong-organization.png',
  '13-auditor-overview.png',
  '14-audit-timeline.png',
  '15-audit-event-hash-details.png',
  '16-system-readiness-with-denominators.png',
  '17-patient-mobile-consent-review.png',
  '18-role-modes-comparison.png',
]);

const SCRIPT_DIR = dirname(fileURLToPath(import.meta.url));
const REPOSITORY_ROOT = resolve(SCRIPT_DIR, '..');
const DEFAULT_ARTIFACT_ROOT = resolve(REPOSITORY_ROOT, 'artifacts/validation-evidence');
const PNG_SIGNATURE = Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]);
const CRC_TABLE = Array.from({ length: 256 }, (_, index) => {
  let value = index;
  for (let bit = 0; bit < 8; bit += 1) value = (value & 1) ? (0xedb88320 ^ (value >>> 1)) : value >>> 1;
  return value >>> 0;
});

function crc32(buffer) {
  let crc = 0xffffffff;
  for (const byte of buffer) crc = CRC_TABLE[(crc ^ byte) & 0xff] ^ (crc >>> 8);
  return (crc ^ 0xffffffff) >>> 0;
}

function pngDimensions(buffer, filename) {
  if (buffer.length < 45 || !buffer.subarray(0, 8).equals(PNG_SIGNATURE)) {
    throw new Error(`${filename} is not a valid PNG file.`);
  }
  let offset = 8;
  let width;
  let height;
  let chunkIndex = 0;
  let sawImageData = false;
  let sawEnd = false;
  while (offset < buffer.length) {
    if (offset + 12 > buffer.length) throw new Error(`${filename} has a truncated PNG chunk header.`);
    const length = buffer.readUInt32BE(offset);
    const typeStart = offset + 4;
    const dataStart = offset + 8;
    const crcOffset = dataStart + length;
    const nextOffset = crcOffset + 4;
    if (nextOffset > buffer.length) throw new Error(`${filename} has a truncated PNG chunk payload.`);
    const type = buffer.subarray(typeStart, dataStart).toString('ascii');
    const expectedCrc = buffer.readUInt32BE(crcOffset);
    const actualCrc = crc32(buffer.subarray(typeStart, crcOffset));
    if (actualCrc !== expectedCrc) throw new Error(`${filename} has an invalid CRC in its ${type} chunk.`);
    if (chunkIndex === 0 && (type !== 'IHDR' || length !== 13)) {
      throw new Error(`${filename} does not begin with a valid PNG IHDR chunk.`);
    }
    if (type === 'IHDR') {
      width = buffer.readUInt32BE(dataStart);
      height = buffer.readUInt32BE(dataStart + 4);
    }
    if (type === 'IDAT') sawImageData = true;
    if (type === 'IEND') {
      if (length !== 0 || nextOffset !== buffer.length) throw new Error(`${filename} has an invalid PNG IEND chunk.`);
      sawEnd = true;
    }
    offset = nextOffset;
    chunkIndex += 1;
  }
  if (!width || !height || !sawImageData || !sawEnd) {
    throw new Error(`${filename} is missing required PNG image chunks.`);
  }
  return { width, height };
}

function gitCommit() {
  if (process.env.VALIDATION_GIT_COMMIT) return process.env.VALIDATION_GIT_COMMIT;
  try {
    return execFileSync('git', ['-C', REPOSITORY_ROOT, 'rev-parse', 'HEAD'], {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore'],
    }).trim();
  } catch {
    return 'NOT_RECORDED_AT_CAPTURE';
  }
}

function sameMembers(left, right) {
  return left.length === right.length && left.every((value, index) => value === right[index]);
}

async function inspectScreenshotDirectory(artifactRoot) {
  const resolvedArtifactRoot = resolve(artifactRoot);
  const hdDirectory = resolve(resolvedArtifactRoot, 'hd');
  const actualPngFiles = (await readdir(hdDirectory))
    .filter((filename) => filename.toLowerCase().endsWith('.png'))
    .sort();
  const expectedPngFiles = [...VALIDATION_SCREENSHOT_FILENAMES].sort();
  if (!sameMembers(actualPngFiles, expectedPngFiles)) {
    throw new Error(`Expected exactly 19 curated PNG files. Expected ${expectedPngFiles.join(', ')}; found ${actualPngFiles.join(', ')}.`);
  }

  const inspected = new Map();
  for (const filename of VALIDATION_SCREENSHOT_FILENAMES) {
    const path = resolve(hdDirectory, filename);
    const buffer = await readFile(path);
    const fileStats = await stat(path);
    const { width, height } = pngDimensions(buffer, filename);
    const mobile = filename === '17-patient-mobile-consent-review.png';
    if (mobile) {
      if (width !== 1290 || height !== 2796) {
        throw new Error(`${filename} must be 1290x2796 physical pixels (430x932 at 3x); found ${width}x${height}.`);
      }
    } else if (width !== 3200 || height < 2000) {
      throw new Error(`${filename} must be 3200 pixels wide and at least 2000 pixels high; found ${width}x${height}.`);
    }
    inspected.set(filename, {
      filename,
      format: 'PNG',
      lossless: true,
      pixelWidth: width,
      pixelHeight: height,
      fileSizeBytes: fileStats.size,
      sha256: createHash('sha256').update(buffer).digest('hex'),
    });
  }
  return { resolvedArtifactRoot, inspected };
}

export async function generateValidationScreenshotManifest({
  artifactRoot = process.env.VALIDATION_ARTIFACT_ROOT || DEFAULT_ARTIFACT_ROOT,
  metadataPath,
} = {}) {
  const { resolvedArtifactRoot, inspected } = await inspectScreenshotDirectory(artifactRoot);
  const captureMetadataPath = resolve(metadataPath || resolve(resolvedArtifactRoot, '.capture-metadata.json'));
  const manifestPath = resolve(resolvedArtifactRoot, 'SCREENSHOT_MANIFEST.json');
  const metadata = JSON.parse(await readFile(captureMetadataPath, 'utf8'));
  const metadataByFilename = new Map(metadata.screenshots.map((item) => [item.filename, item]));
  const commit = gitCommit();
  const screenshots = VALIDATION_SCREENSHOT_FILENAMES.map((filename) => {
    const capture = metadataByFilename.get(filename);
    if (!capture) throw new Error(`Capture metadata is missing for ${filename}.`);
    return {
      ...inspected.get(filename),
      authenticatedRole: capture.authenticatedRole,
      workflowState: capture.workflowState,
      applicationVersion: metadata.applicationVersion,
      gitCommit: commit,
      capturedAt: capture.capturedAt,
      description: capture.description,
    };
  });

  const manifest = {
    schemaVersion: 2,
    generatedAt: new Date().toISOString(),
    application: 'Consent-Aware FHIR Exchange Prototype',
    applicationVersion: metadata.applicationVersion,
    gitCommit: commit,
    captureConfiguration: {
      browser: 'Chromium',
      desktop: { viewportCssPixels: '1600x1000', deviceScaleFactor: 2 },
      mobile: { viewportCssPixels: '430x932', deviceScaleFactor: 3 },
      locale: 'en-US',
      timezone: 'UTC',
      colorScheme: 'light',
      reducedMotion: 'reduce',
      screenshotFormat: 'PNG',
      screenshotScale: 'device',
    },
    screenshots,
  };
  await writeFile(manifestPath, `${JSON.stringify(manifest, null, 2)}
`, 'utf8');
  return { manifest, manifestPath };
}

export async function verifyValidationScreenshotManifest({
  artifactRoot = process.env.VALIDATION_ARTIFACT_ROOT || DEFAULT_ARTIFACT_ROOT,
} = {}) {
  const { resolvedArtifactRoot, inspected } = await inspectScreenshotDirectory(artifactRoot);
  const manifestPath = resolve(resolvedArtifactRoot, 'SCREENSHOT_MANIFEST.json');
  const manifest = JSON.parse(await readFile(manifestPath, 'utf8'));
  if (!Array.isArray(manifest.screenshots) || manifest.screenshots.length !== 19) {
    throw new Error('SCREENSHOT_MANIFEST.json must contain exactly 19 screenshots.');
  }
  const recorded = new Map(manifest.screenshots.map((item) => [item.filename, item]));
  for (const filename of VALIDATION_SCREENSHOT_FILENAMES) {
    const expected = recorded.get(filename);
    const actual = inspected.get(filename);
    if (!expected) throw new Error(`Manifest entry is missing for ${filename}.`);
    for (const field of ['pixelWidth', 'pixelHeight', 'fileSizeBytes', 'sha256']) {
      if (expected[field] !== actual[field]) {
        throw new Error(`${filename} manifest mismatch for ${field}: expected ${expected[field]}, found ${actual[field]}.`);
      }
    }
  }
  return { manifest, manifestPath };
}

async function main() {
  const verifyOnly = process.argv.includes('--verify');
  const result = verifyOnly
    ? await verifyValidationScreenshotManifest()
    : await generateValidationScreenshotManifest();
  process.stdout.write(`Verified ${result.manifest.screenshots.length} lossless PNG screenshots.
`);
  process.stdout.write(`Manifest: ${result.manifestPath}
`);
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  main().catch((error) => {
    process.stderr.write(`[validation-manifest] ${error.message}
`);
    process.exitCode = 1;
  });
}
