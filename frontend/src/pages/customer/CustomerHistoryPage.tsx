import { PageLoading } from '@/components/PageLoading';
import { HistoryTab } from '@/features/customer/components/HistoryTab';
import { useMyOrders } from '@/features/customer/useMyOrders';
import { isOpenOrder } from '@/features/customer/utils';

/** /customer/history — các đơn đã đóng (hoàn tất / đã hủy). */
export const CustomerHistoryPage = () => {
  const { orders: mine, loading } = useMyOrders();
  if (loading) return <PageLoading label="lịch sử đơn" />;
  const closed = mine.filter((o) => !isOpenOrder(o));
  return <HistoryTab orders={closed} openCount={mine.length - closed.length} />;
};
