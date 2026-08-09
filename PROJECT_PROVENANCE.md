# Project Provenance and Release Boundaries

## Public-Repository Boundary

This source distribution is prepared for public release. It does not include a `.git` directory, prior repository metadata, or reconstructed historical commits.

The public repository should begin with the actual publication commit for this release. Commit dates and release tags should reflect when those repository events actually occur. No commit should be backdated.

## Academic Continuity

The project's 2024 academic origin is documented in [`ACADEMIC_ORIGIN.md`](ACADEMIC_ORIGIN.md) and the privacy-redacted proposal included in [`docs/academic-origin/`](docs/academic-origin/).

Those records establish the academic foundation, problem framing, objectives, and intended technical direction of the project. The current implementation is established by the source tree, validation records, and [`SOURCE_MANIFEST.json`](SOURCE_MANIFEST.json).

## Evidence and Privacy Boundary

The public package includes only the privacy-redacted 2024 project proposal. Committee records and faculty correspondence are retained outside the public repository because they contain personal identifiers, signatures, or third-party communications.

The academic records document continuity of the project direction. They do not establish that every source file in the August 2026 release existed in 2024, and they are not a substitute for Git commit history.

## Versioning Policy

1. Public Git history begins with the actual publication commit.
2. Release commits and tags use their actual creation dates; development history is not reconstructed or backdated.
3. Each published release receives a version tag identifying the exact repository state being distributed.
4. `SOURCE_MANIFEST.json` is regenerated whenever release contents change and inventories each distributed file other than the manifest itself.
5. A published archive is not replaced under the same version and hash. Subsequent changes are distributed through a new commit and, where appropriate, a new version or release artifact.
