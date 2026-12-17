import { Link, Navigate, useParams } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { QueryState } from '@/features/customer/bookings/BookingList';
import { BookingDetailView } from '@/features/customer/bookings/BookingDetailView';
import { isOpenBooking } from '@/features/customer/bookings/status';
import { ROUTES } from '@/routes/paths';
import { useApiQuery } from '@/hooks/useApiQuery';
import { bookingApi } from '@/features/customer/services/bookingApi';

/** /customer/orders/:orderId và /customer/history/:orderId — chi tiết một đơn (GET /api/v1/bookings/{id}). */
export const CustomerOrderDetailPage = () => {
  const { orderId = '' } = useParams();
  const id = Number(orderId);
  const valid = Number.isInteger(id) && id > 0;
  const booking = useApiQuery((s) => bookingApi.get(id, s), [id], valid);

  if (!valid) return <Navigate to={ROUTES.customer.orders} replace />;

  const open = booking.data ? isOpenBooking(booking.data.status) : true;
  const back = open ? { to: ROUTES.customer.orders, label: 'Đơn hàng' } : { to: ROUTES.customer.history, label: 'Lịch sử đặt đơn' };

  return (
    <div className="mx-auto max-w-3xl space-y-3">
      <Link to={back.to} className="-ml-1 inline-flex h-10 items-center gap-1.5 rounded-xl px-2 text-sm font-semibold text-slate-600 hover:bg-slate-100">
        <ArrowLeft className="size-4" /> {back.label}
      </Link>
      {booking.data ? <BookingDetailView key={booking.data.id} booking={booking.data} onRefresh={booking.reload} /> : <QueryState query={booking} label="đơn hàng" />}
    </div>
  );
};
