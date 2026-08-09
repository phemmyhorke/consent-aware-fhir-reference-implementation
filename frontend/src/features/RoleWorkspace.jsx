import { EmptyState } from '../components/EmptyState';
import { NAVIGATION_ITEMS } from '../constants';
import { AuditorWorkspace } from './AuditorWorkspace';
import { FacilityAWorkspace } from './FacilityAWorkspace';
import { FacilityBWorkspace } from './FacilityBWorkspace';
import { FhirValidationWorkspace } from './FhirValidationWorkspace';
import { OverviewWorkspace } from './OverviewWorkspace';
import { PatientWorkspace } from './PatientWorkspace';
import { ReadinessWorkspace } from './ReadinessWorkspace';

export function RoleWorkspace({ activeSection, experience, user = {}, ...props }) {
  const role = user.role || roleFromExperience(experience);
  const section = activeSection || sectionFromExperience(experience);
  const navigation = NAVIGATION_ITEMS.find((item) => item.id === section);

  if (!['FACILITY_USER', 'PATIENT', 'SYSTEM_AUDITOR'].includes(role)) {
    return <section className="panel"><EmptyState title="This role is not supported" description="The signed-in identity does not have a recognized application role. Sign out and use one of the synthetic demonstration accounts." icon="alert-circle" /></section>;
  }
  if (!navigation?.roles.includes(role)) {
    return <section className="panel"><EmptyState title="This workspace is not available to your role" description="Choose an available item from the navigation. No action was attempted." icon="shield-check" /></section>;
  }

  if (section === 'overview') return <OverviewWorkspace user={{ ...user, role }} {...props} />;
  if (section === 'transfers') return <FacilityAWorkspace user={{ ...user, role }} {...props} />;
  if (section === 'consents') return <PatientWorkspace user={{ ...user, role }} {...props} />;
  if (section === 'received') return <FacilityBWorkspace user={{ ...user, role }} {...props} />;
  if (section === 'audit') return <AuditorWorkspace user={{ ...user, role }} {...props} />;
  if (section === 'validation') return <FhirValidationWorkspace user={{ ...user, role }} {...props} />;
  if (section === 'readiness') return <ReadinessWorkspace user={{ ...user, role }} {...props} />;
  return <OverviewWorkspace user={{ ...user, role }} {...props} />;
}

function roleFromExperience(experience) {
  if (experience === 'PATIENT') return 'PATIENT';
  if (experience === 'AUDITOR') return 'SYSTEM_AUDITOR';
  if (['FACILITY_A', 'FACILITY_B', 'FACILITY'].includes(experience)) return 'FACILITY_USER';
  return 'UNKNOWN';
}

function sectionFromExperience(experience) {
  if (experience === 'PATIENT') return 'consents';
  if (experience === 'FACILITY_B') return 'received';
  if (experience === 'AUDITOR') return 'audit';
  return 'transfers';
}
