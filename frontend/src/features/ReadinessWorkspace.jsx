import { ReadinessCards } from '../components/ReadinessCards';

export function ReadinessWorkspace({ readiness }) {
  return (
    <div className="workspace-stack">
      <ReadinessCards readiness={readiness} />
      <section className="readiness-notes" aria-labelledby="readiness-notes-title">
        <div className="section-heading">
          <div><p className="eyebrow">Interpretation</p><h2 id="readiness-notes-title">How to read these indicators</h2></div>
        </div>
        <div className="readiness-notes__items">
          <p><strong>Consent and conformance.</strong> Validation success and active consent coverage use only completed or eligible records shown in each denominator.</p>
          <p><strong>Traceability and integrity.</strong> Provenance, audit completeness, and integrity verification each use a different qualifying evidence set. A missing denominator is shown as unavailable, never as zero percent.</p>
          <p><strong>Generation and validation.</strong> Generated synthetic resource types, additional validator-accepted types, and the total validator scope are reported separately. Validation support does not imply the factory generates that resource.</p>
        </div>
      </section>
    </div>
  );
}
