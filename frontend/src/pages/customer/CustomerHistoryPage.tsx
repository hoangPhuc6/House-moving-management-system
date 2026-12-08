import { History } from 'lucide-react';
import { Card, EmptyState } from '@/components/ui';
import { BookingGrid, QueryState } from '@/features/customer/bookings/BookingList';
import { isOpenBooking } from '@/features/customer/bookings/status';
import { ROUTES } from '@/routes/paths';
import { customerApi } from '@/services/api/customer';
import { useApiQuery } from '@/services/api/useApiQuery';

/** /customer/history — các đơn đã đóng (hoàn tất / đã hủy / hết hạn). */
export const CustomerHistoryPage = () => {
  const bookings = useApiQuery((s) => customerApi.listBookings({ size: 100 }, s), []);

  if (!bookings.data) return <QueryState query={bookings} label="lịch sử đơn" />;

  const closed = bookings.data.items.filter((b) => !isOpenBooking(b.status));

  return (
    <div className="space-y-6">
      <div className="px-1">
        <h1 className="text-2xl font-bold tracking-tight">Lịch sử đặt đơn</h1>
        <p className="mt-1 text-sm text-slate-500">
          <span className="tabular-nums">{closed.length}</span> đơn đã hoàn tất, đã hủy hoặc hết hạn
        </p>
      </div>
      {closed.length === 0 ? (
        <Card className="mx-auto max-w-xl">
          <EmptyState icon={History} title="Chưa có đơn nào đã đóng" />
        </Card>
      ) : (
        <BookingGrid bookings={closed} hrefOf={(id) => ROUTES.customer.historyOrder(String(id))} />
      )}
    </div>
  );
};
