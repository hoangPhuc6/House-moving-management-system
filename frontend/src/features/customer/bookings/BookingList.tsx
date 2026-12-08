import { Link, useNavigate } from 'react-router-dom';
import { ChevronRight, Loader2, Package, Truck } from 'lucide-react';
import { Alert, Badge, Button, Card, cx } from '@/components/ui';
import { ROUTES } from '@/routes/paths';
import { ApiError, errorMessage } from '@/services/httpClient';
import type { BookingSummaryResponse } from '@/features/customer/services/types';
import type { ApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { BOOKING_STATUS, formatDateTime } from './status';

/** Thẻ một đơn: trạng thái, mã đơn, lộ trình rút gọn, giờ chuyển; đơn thuê xe kèm giá. */
export const BookingCard = ({ booking, to }: { booking: BookingSummaryResponse; to: string }) => {
  const status = BOOKING_STATUS[booking.status];
  const Icon = booking.serviceMode === 'TRUCK_ONLY' ? Truck : Package;
  return (
    <Link
      to={to}
      className="group block min-w-0 rounded-2xl border border-slate-200 bg-white p-4 transition-colors hover:border-slate-300 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand/40"
    >
      <div className="flex items-center justify-between gap-2">
        <Badge tone={status.tone} className="min-w-0 truncate">
          {status.label}
        </Badge>
        <span className="shrink-0 text-xs font-medium text-slate-500 tabular-nums">{formatDateTime(booking.desiredStartAt)}</span>
      </div>
      <p className="mt-2 flex items-center gap-2 text-[15px] font-semibold text-slate-900">
        <Icon className="size-4 shrink-0 text-slate-400" />
        <span className="truncate">
          {booking.pickupAddress} → {booking.dropoffAddress}
        </span>
      </p>
      <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-400">
        <span className="tabular-nums">{booking.bookingCode}</span>
        <span className="inline-flex items-center gap-1">
          {booking.finalAmount != null && <b className="text-slate-700 tabular-nums">{formatVND(booking.finalAmount)}</b>}
          <ChevronRight className="size-4 transition-transform group-hover:translate-x-0.5" />
        </span>
      </div>
    </Link>
  );
};

/** Khung chung cho trạng thái đang tải / lỗi của trang đọc API. */
export const QueryState = ({ query, label }: { query: Pick<ApiQuery<unknown>, 'loading' | 'error' | 'reload'>; label: string }) => {
  const navigate = useNavigate();
  if (query.loading) {
    return (
      <Card className="flex items-center gap-3 text-sm text-slate-500">
        <Loader2 className="size-5 animate-spin" /> Đang tải {label}…
      </Card>
    );
  }
  if (query.error) {
    return (
      <Alert
        tone="danger"
        title={`Không tải được ${label}`}
        action={
          query.error instanceof ApiError && query.error.unauthorized ? (
            <Button size="sm" variant="secondary" onClick={() => navigate(ROUTES.login)}>
              Đăng nhập
            </Button>
          ) : (
            <Button size="sm" variant="secondary" onClick={query.reload}>
              Thử lại
            </Button>
          )
        }
      >
        {errorMessage(query.error)}
      </Alert>
    );
  }
  return null;
};

export const BookingGrid = ({ bookings, hrefOf, className }: { bookings: BookingSummaryResponse[]; hrefOf: (id: number) => string; className?: string }) => (
  <div className={cx('grid gap-3 sm:grid-cols-2', className)}>
    {bookings.map((b) => (
      <BookingCard key={b.id} booking={b} to={hrefOf(b.id)} />
    ))}
  </div>
);
