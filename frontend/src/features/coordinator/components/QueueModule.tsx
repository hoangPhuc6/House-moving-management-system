import { useNavigate } from 'react-router-dom';
import { Clock, KanbanSquare, Loader2, RefreshCw, Siren, Truck } from 'lucide-react';
import { Alert, Badge, Button, cx, PageHeader, Stat } from '@/components/ui';
import { searchFilter } from '@/features/coordinator/components/search';
import { managementBookingApi } from '@/features/coordinator/services/coordinatorApi';
import { BOOKING_STATUS, formatDateTime } from '@/features/customer/bookings/status';
import type { BookingStatus, BookingSummaryResponse } from '@/features/customer/services/types';
import { type ApiQuery, useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage, type PageResponse } from '@/services/httpClient';
import { formatVND } from '@/services/format';

const PER_STATUS = 20;

const COLUMNS: { title: string; statuses: BookingStatus[]; accent: string; closed?: boolean }[] = [
  { title: 'Chờ khảo sát', statuses: ['NEW_PENDING_SURVEY'], accent: 'bg-blue-500' },
  { title: 'Chờ duyệt xe', statuses: ['PENDING_REVIEW'], accent: 'bg-sky-500' },
  { title: 'Chờ khách cọc', statuses: ['SURVEYED_PENDING_CONFIRM'], accent: 'bg-amber-500' },
  { title: 'Chờ xếp xe', statuses: ['QUOTED_PENDING_SCHEDULE'], accent: 'bg-brand' },
  { title: 'Đang thực hiện', statuses: ['ASSIGNED', 'IN_TRANSIT'], accent: 'bg-blue-600' },
  { title: 'Chờ thanh toán', statuses: ['PENDING_PAYMENT_OR_CLAIM'], accent: 'bg-amber-600' },
  { title: 'Đã đóng', statuses: ['COMPLETED', 'CANCELLED', 'EXPIRED'], accent: 'bg-slate-400', closed: true },
];

/** Đơn đang ở bước nào thì mở đúng màn xử lý bước đó; còn lại mở trang báo giá & nhật ký. */
const targetOf = (b: BookingSummaryResponse): string => {
  switch (b.status) {
    case 'NEW_PENDING_SURVEY':
      return ROUTES.coordinator.surveys;
    case 'PENDING_REVIEW':
      return ROUTES.coordinator.truckReview;
    case 'QUOTED_PENDING_SCHEDULE':
    case 'ASSIGNED':
      return ROUTES.coordinator.dispatch;
    default:
      return `${ROUTES.coordinator.editor}?booking=${b.id}`;
  }
};

const useStatus = (status: BookingStatus, closed: boolean, search: string): ApiQuery<PageResponse<BookingSummaryResponse>> =>
  useApiQuery(
    (s) => managementBookingApi.list({ status, size: PER_STATUS, sort: closed ? 'updatedAt,desc' : 'desiredStartAt,asc', ...searchFilter(search) }, s),
    [status, closed, search],
  );

const Card = ({ b, onOpen }: { b: BookingSummaryResponse; onOpen: () => void }) => (
  <button
    type="button"
    onClick={onOpen}
    className="rounded-xl border border-slate-200 bg-white p-3 text-left shadow-[0_1px_2px_rgba(15,23,42,0.04)] transition-all hover:-translate-y-0.5 hover:shadow-md"
  >
    <div className="flex items-center justify-between gap-2">
      <span className="text-[13px] font-bold tabular-nums">{b.bookingCode}</span>
      <Badge tone={b.serviceMode === 'TRUCK_ONLY' ? 'info' : 'neutral'}>{b.serviceMode === 'TRUCK_ONLY' ? 'Thuê xe' : 'Trọn gói'}</Badge>
    </div>
    <p className="mt-1 truncate text-sm font-medium text-slate-800">{b.contactName}</p>
    <p className="truncate text-xs text-slate-500">{b.pickupAddress}</p>
    <p className="mt-1.5 flex items-center gap-1 text-xs text-slate-500">
      <Clock className="size-3" /> {formatDateTime(b.desiredStartAt)}
    </p>
    <div className="mt-2 flex flex-wrap items-center gap-1.5">
      <Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>
      {b.finalAmount != null && <span className="text-xs font-semibold text-slate-600 tabular-nums">{formatVND(Number(b.finalAmount))}</span>}
    </div>
  </button>
);

const Column = ({ col, queries, onOpen }: { col: (typeof COLUMNS)[number]; queries: ApiQuery<PageResponse<BookingSummaryResponse>>[]; onOpen: (b: BookingSummaryResponse) => void }) => {
  const total = queries.reduce((n, q) => n + (q.data?.totalElements ?? 0), 0);
  const items = queries.flatMap((q) => q.data?.items ?? []);
  const loading = queries.some((q) => !q.data && q.loading);
  const error = queries.find((q) => q.error)?.error;
  const shown = items.length;
  return (
    <div className="flex flex-col rounded-2xl border border-slate-200/80 bg-slate-100/50 p-2">
      <div className="flex items-center justify-between px-2 pt-1 pb-3">
        <span className="flex items-center gap-2 text-[13px] font-semibold text-slate-700">
          <span className={cx('size-2 rounded-full', col.accent)} /> {col.title}
        </span>
        <span className="text-xs font-semibold text-slate-400 tabular-nums">{total}</span>
      </div>
      <div className="flex flex-col gap-2">
        {error != null ? (
          <p className="px-2 py-4 text-xs text-rose-600">{errorMessage(error)}</p>
        ) : loading ? (
          <p className="flex justify-center py-6 text-slate-400">
            <Loader2 className="size-4 animate-spin" />
          </p>
        ) : (
          <>
            {items.map((b) => (
              <Card key={b.id} b={b} onOpen={() => onOpen(b)} />
            ))}
            {shown === 0 && <p className="px-2 py-6 text-center text-xs text-slate-400">Trống</p>}
            {total > shown && <p className="px-2 py-1 text-center text-[11px] text-slate-400">Hiện {shown}/{total} đơn. Tìm theo mã để thu hẹp.</p>}
          </>
        )}
      </div>
    </div>
  );
};

/** Hàng đợi Điều phối: mọi đơn chia cột theo trạng thái, bấm vào đơn để mở đúng màn xử lý. */
export const QueueModule = ({ query, openIncidents }: { query: string; openIncidents: number }) => {
  const navigate = useNavigate();
  const search = useDebounced(query, 400);
  // Số cột và trạng thái cố định nên gọi hook theo vòng lặp vẫn giữ đúng thứ tự.
  const columns = COLUMNS.map((col) => ({ col, queries: col.statuses.map((st) => ({ st, q: useStatus(st, !!col.closed, search) })) })); // eslint-disable-line react-hooks/rules-of-hooks
  const all = columns.flatMap((c) => c.queries);
  const reloadAll = () => all.forEach(({ q }) => q.reload());
  const count = (st: BookingStatus) => all.find((x) => x.st === st)?.q.data?.totalElements ?? 0;
  const open = COLUMNS.filter((c) => !c.closed).flatMap((c) => c.statuses).reduce((n, st) => n + count(st), 0);

  return (
    <>
      <PageHeader
        eyebrow="Điều phối"
        title="Hàng đợi đơn hàng"
        subtitle="Mọi đơn theo trạng thái. Bấm vào đơn để mở màn xử lý bước đó."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={reloadAll} disabled={all.some(({ q }) => q.loading)}>
            Làm mới
          </Button>
        }
      />
      {search.trim() && (
        <Alert tone="info" className="mb-4" title={`Đang lọc theo "${search.trim()}"`}>
          Mã bắt đầu bằng BK tìm theo mã đơn, toàn chữ số tìm theo số điện thoại, còn lại tìm theo tên người liên hệ.
        </Alert>
      )}
      <div className="mb-4 grid grid-cols-2 gap-4 xl:grid-cols-4">
        <Stat label="Đơn đang mở" value={open} icon={KanbanSquare} tone="info" hint="Chưa hoàn tất, chưa hủy" />
        <Stat label="Cần duyệt / phân khảo sát" value={count('PENDING_REVIEW') + count('NEW_PENDING_SURVEY')} icon={Truck} tone="warning" hint="Đơn thuê xe chờ duyệt và đơn chờ khảo sát" />
        <Stat label="Chờ xếp xe" value={count('QUOTED_PENDING_SCHEDULE')} icon={Clock} tone="success" hint="Khách đã cọc" />
        <Stat label="Sự cố xe" value={openIncidents} icon={Siren} tone={openIncidents > 0 ? 'danger' : 'neutral'} hint="Đang chờ xử lý" />
      </div>
      <div className="scrollbar-none -mx-2 overflow-x-auto px-2 pb-2">
        <div className="grid min-w-[1260px] grid-cols-7 gap-3">
          {columns.map(({ col, queries }) => (
            <Column key={col.title} col={col} queries={queries.map((x) => x.q)} onOpen={(b) => navigate(targetOf(b))} />
          ))}
        </div>
      </div>
    </>
  );
};
