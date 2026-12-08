import { useNavigate } from 'react-router-dom';
import { History, Package, Plus } from 'lucide-react';
import { Button, Card, EmptyState } from '@/components/ui';
import { BookingGrid, QueryState } from '@/features/customer/bookings/BookingList';
import { isOpenBooking } from '@/features/customer/bookings/status';
import { ROUTES } from '@/routes/paths';
import { customerApi } from '@/services/api/customer';
import { useApiQuery } from '@/services/api/useApiQuery';

/** /customer/orders — các đơn đang mở của khách (GET /api/v1/bookings). */
export const CustomerOrdersPage = () => {
  const navigate = useNavigate();
  const bookings = useApiQuery((s) => customerApi.listBookings({ size: 100 }, s), []);

  if (!bookings.data) return <QueryState query={bookings} label="đơn hàng" />;

  const all = bookings.data.items;
  const open = all.filter((b) => isOpenBooking(b.status));

  if (open.length === 0) {
    return (
      <Card className="mx-auto max-w-xl">
        <EmptyState icon={Package} title="Bạn chưa có đơn hàng nào đang thực hiện">
          Đặt lịch chuyển nhà: thuê xe thấy giá ngay, trọn gói nhận báo giá chi tiết sau khảo sát miễn phí.
        </EmptyState>
        <div className="mt-4 flex flex-col gap-2 sm:flex-row sm:justify-center">
          <Button size="lg" icon={Plus} onClick={() => navigate(ROUTES.customer.create)}>
            Đặt lịch chuyển nhà
          </Button>
          {all.length > 0 && (
            <Button size="lg" variant="secondary" icon={History} onClick={() => navigate(ROUTES.customer.history)}>
              Xem lịch sử
            </Button>
          )}
        </div>
      </Card>
    );
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3 px-1">
        <div>
          <h1 className="text-2xl font-bold tracking-tight">Đơn hàng</h1>
          <p className="mt-1 text-sm text-slate-500">
            <span className="tabular-nums">{open.length}</span> đơn đang mở
          </p>
        </div>
        <Button icon={Plus} onClick={() => navigate(ROUTES.customer.create)}>
          Đặt mới
        </Button>
      </div>
      <BookingGrid bookings={open} hrefOf={(id) => ROUTES.customer.order(String(id))} />
    </div>
  );
};
