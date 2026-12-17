import { IncidentModule } from '@/features/coordinator/components/IncidentModule';
import { useCoordinatorContext } from '@/features/coordinator/hooks';

/** /coordinator/incident — xử lý sự cố xe. */
export const CoordinatorIncidentPage = () => {
  const { reloadIncidents } = useCoordinatorContext();
  return <IncidentModule onChanged={reloadIncidents} />;
};
