import { LivePaymentsModule } from '@/features/admin/components/LivePaymentsModule';
import { PaymentsModule } from '@/features/admin/components/PaymentsModule';
import { useAdminQuery } from '@/features/admin/hooks';
import { bridgeRole } from '@/services/store/apiBridge';

/** /admin/payments — thanh toán & công nợ. Đăng nhập thật: phiếu & công nợ từ backend; không thì dữ liệu demo. */
export const AdminPaymentsPage = () => {
  const query = useAdminQuery();
  return bridgeRole() === 'MANAGE' ? <LivePaymentsModule query={query} /> : <PaymentsModule query={query} />;
};
