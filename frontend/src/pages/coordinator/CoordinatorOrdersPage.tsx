import { OrdersModule } from '@/features/coordinator/components/OrdersModule';
import { useCoordinatorContext } from '@/features/coordinator/hooks';

/** /coordinator/orders — danh sách và Kanban mọi đơn. */
export const CoordinatorOrdersPage = () => {
  const { query } = useCoordinatorContext();
  return <OrdersModule query={query} />;
};
