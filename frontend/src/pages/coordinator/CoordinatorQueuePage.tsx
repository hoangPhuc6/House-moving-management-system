import { QueueModule } from '@/features/coordinator/components/QueueModule';
import { useCoordinatorContext } from '@/features/coordinator/hooks';

/** /coordinator/queue — hàng đợi & Kanban. */
export const CoordinatorQueuePage = () => {
  const { query, openIncidents } = useCoordinatorContext();
  return <QueueModule query={query} openIncidents={openIncidents} />;
};
