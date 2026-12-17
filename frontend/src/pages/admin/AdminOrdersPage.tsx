import { OrdersModule } from '@/features/admin/components/OrdersModule';
import { useAdminQuery } from '@/features/admin/hooks';

/** /admin/orders — tra cứu đơn hàng (chỉ xem). */
export const AdminOrdersPage = () => {
  const query = useAdminQuery();
  return <OrdersModule query={query} />;
};
