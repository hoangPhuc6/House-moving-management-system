import { Navigate, useParams } from 'react-router-dom';
import { OrderDetail } from '@/features/coordinator/components/OrderDetail';
import { useCoordinatorContext } from '@/features/coordinator/hooks';
import { ROUTES } from '@/routes/paths';

/** /coordinator/orders/:bookingId?tab=… — chi tiết một đơn. */
export const CoordinatorOrderDetailPage = () => {
  const { bookingId } = useParams();
  const { reloadIncidents } = useCoordinatorContext();
  const id = Number(bookingId);
  if (!Number.isInteger(id) || id <= 0) return <Navigate to={ROUTES.coordinator.orders} replace />;
  return <OrderDetail key={id} id={id} onIncidentsChanged={reloadIncidents} />;
};
