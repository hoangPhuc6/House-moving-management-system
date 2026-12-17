import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ChevronLeft, ChevronRight, KanbanSquare, List, Loader2, RefreshCw, Search } from 'lucide-react';
import { Alert, Badge, Button, Card, cx, EmptyState, Input, PageHeader, Select } from '@/components/ui';
import { KanbanBoard } from '@/features/coordinator/components/KanbanBoard';
import { searchFilter } from '@/features/coordinator/components/search';
import { managementBookingApi } from '@/features/coordinator/services/coordinatorApi';
import { BOOKING_STATUS, formatDateTime } from '@/features/customer/bookings/status';
import type { BookingStatus, ServiceMode } from '@/features/customer/services/types';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';

const PAGE_SIZE = 20;

/** Thứ tự theo luồng đơn: đặt → khảo sát / duyệt → báo giá → cọc → xếp xe → chạy → thanh toán → đóng. */
const STATUS_ORDER: BookingStatus[] = [
  'NEW_PENDING_SURVEY',
  'PENDING_REVIEW',
  'SURVEYED_PENDING_CONFIRM',
  'QUOTED_PENDING_SCHEDULE',
  'ASSIGNED',
  'IN_TRANSIT',
  'PENDING_PAYMENT_OR_CLAIM',
  'COMPLETED',
  'CANCELLED',
  'EXPIRED',
];

type ViewMode = 'list' | 'kanban';

/** Danh sách tất cả đơn: tìm, lọc theo trạng thái và gói, mở chi tiết; có dạng Kanban để nhìn tổng thể. */
export const OrdersModule = ({ query }: { query: string }) => {
  const navigate = useNavigate();
  const [mode, setMode] = useState<ViewMode>('list');
  const [status, setStatus] = useState<BookingStatus | ''>('');
  const [serviceMode, setServiceMode] = useState<ServiceMode | ''>('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [local, setLocal] = useState('');
  const [page, setPage] = useState(0);
  const search = useDebounced(local || query, 400);
  const list = useApiQuery(
    (s) =>
      managementBookingApi.list(
        {
          status: status || undefined,
          serviceMode: serviceMode || undefined,
          startFrom: from ? `${from}T00:00:00` : undefined,
          startTo: to ? `${to}T23:59:59` : undefined,
          page,
          size: PAGE_SIZE,
          sort: 'createdAt,desc',
          ...searchFilter(search),
        },
        s,
      ),
    [status, serviceMode, from, to, page, search],
    mode === 'list',
  );
  const open = (id: number) => navigate(ROUTES.coordinator.orderDetail(id));
  const data = list.data;

  return (
    <>
      <PageHeader
        eyebrow="Điều phối"
        title="Đơn hàng"
        subtitle="Mọi đơn trong hệ thống. Bấm vào đơn để xem chi tiết, báo giá, xếp xe, sự cố và nhật ký."
        actions={
          <div className="flex gap-2">
            <div className="inline-flex rounded-xl border border-slate-200 bg-white p-1">
              {(
                [
                  { id: 'list', label: 'Danh sách', icon: List },
                  { id: 'kanban', label: 'Kanban', icon: KanbanSquare },
                ] as const
              ).map((m) => (
                <button
                  key={m.id}
                  type="button"
                  aria-pressed={mode === m.id}
                  onClick={() => setMode(m.id)}
                  className={cx('inline-flex h-8 items-center gap-1.5 rounded-lg px-3 text-sm font-semibold', mode === m.id ? 'bg-slate-900 text-white' : 'text-slate-600 hover:text-slate-900')}
                >
                  <m.icon className="size-4" /> {m.label}
                </button>
              ))}
            </div>
            {mode === 'list' && (
              <Button variant="secondary" icon={RefreshCw} onClick={list.reload} disabled={list.loading}>
                Làm mới
              </Button>
            )}
          </div>
        }
      />

      <Card className="mb-4 flex flex-wrap items-center gap-3">
        <div className="relative w-full sm:w-72">
          <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-slate-400" />
          <Input
            value={local}
            onChange={(e) => {
              setLocal(e.target.value);
              setPage(0);
            }}
            placeholder="Mã đơn (BK-…), tên hoặc SĐT người liên hệ"
            className="pl-9"
          />
        </div>
        <Select
          value={serviceMode}
          onChange={(e) => {
            setServiceMode(e.target.value as ServiceMode | '');
            setPage(0);
          }}
          className="w-full sm:w-44"
        >
          <option value="">Mọi gói</option>
          <option value="FULL_PACKAGE">Trọn gói</option>
          <option value="TRUCK_ONLY">Chỉ thuê xe</option>
        </Select>
        {mode === 'list' && (
          <div className="flex items-center gap-2 text-sm text-slate-500">
            <span className="shrink-0">Giờ đi từ</span>
            <Input
              type="date"
              value={from}
              max={to || undefined}
              onChange={(e) => {
                setFrom(e.target.value);
                setPage(0);
              }}
              className="w-40"
              aria-label="Giờ đi từ ngày"
            />
            <span>đến</span>
            <Input
              type="date"
              value={to}
              min={from || undefined}
              onChange={(e) => {
                setTo(e.target.value);
                setPage(0);
              }}
              className="w-40"
              aria-label="Giờ đi đến ngày"
            />
            {(from || to) && (
              <Button
                size="sm"
                variant="ghost"
                onClick={() => {
                  setFrom('');
                  setTo('');
                  setPage(0);
                }}
              >
                Bỏ ngày
              </Button>
            )}
          </div>
        )}
        {mode === 'list' && (
          <div className="scrollbar-none -mx-1 flex w-full gap-1.5 overflow-x-auto px-1">
            {[{ id: '' as const, label: 'Tất cả' }, ...STATUS_ORDER.map((s) => ({ id: s, label: BOOKING_STATUS[s].label }))].map((f) => (
              <button
                key={f.id || 'all'}
                type="button"
                aria-pressed={status === f.id}
                onClick={() => {
                  setStatus(f.id);
                  setPage(0);
                }}
                className={cx(
                  'inline-flex h-8 shrink-0 items-center rounded-full border px-3 text-xs font-semibold transition-colors',
                  status === f.id ? 'border-slate-900 bg-slate-900 text-white' : 'border-slate-200 text-slate-600 hover:border-slate-300',
                )}
              >
                {f.label}
              </button>
            ))}
          </div>
        )}
      </Card>

      {mode === 'kanban' ? (
        <KanbanBoard search={search} onOpen={(b) => open(b.id)} />
      ) : list.error ? (
        <Alert tone="danger" title="Không tải được danh sách">{errorMessage(list.error)}</Alert>
      ) : !data ? (
        <Card className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải…
        </Card>
      ) : data.items.length === 0 ? (
        <Card>
          <EmptyState icon={List} title="Không có đơn nào khớp bộ lọc" />
        </Card>
      ) : (
        <Card padded={false}>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[860px] text-sm">
              <thead>
                <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <th className="px-4 py-3">Mã đơn</th>
                  <th className="px-4 py-3">Người liên hệ</th>
                  <th className="px-4 py-3">Lộ trình</th>
                  <th className="px-4 py-3">Giờ đi</th>
                  <th className="px-4 py-3">Trạng thái</th>
                  <th className="px-4 py-3 text-right">Giá chốt</th>
                </tr>
              </thead>
              <tbody className={cx('divide-y divide-slate-100', list.loading && 'opacity-60')}>
                {data.items.map((b) => (
                  <tr key={b.id} onClick={() => open(b.id)} className="cursor-pointer hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <p className="font-semibold text-slate-900 tabular-nums">{b.bookingCode}</p>
                      <p className="text-xs text-slate-500">{b.serviceMode === 'TRUCK_ONLY' ? 'Chỉ thuê xe' : 'Trọn gói'}</p>
                    </td>
                    <td className="px-4 py-3">
                      <p className="text-slate-800">{b.contactName}</p>
                      <p className="text-xs text-slate-500 tabular-nums">{b.contactPhone}</p>
                    </td>
                    <td className="max-w-[280px] px-4 py-3">
                      <p className="truncate text-slate-700">{b.pickupAddress}</p>
                      <p className="truncate text-xs text-slate-500">→ {b.dropoffAddress}</p>
                    </td>
                    <td className="px-4 py-3 whitespace-nowrap tabular-nums">{formatDateTime(b.desiredStartAt)}</td>
                    <td className="px-4 py-3">
                      <Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>
                    </td>
                    <td className="px-4 py-3 text-right font-semibold tabular-nums">{b.finalAmount != null ? formatVND(Number(b.finalAmount)) : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="flex items-center justify-between border-t border-slate-100 px-4 py-3 text-sm text-slate-500">
            <span>
              {data.totalElements} đơn · trang {data.pageNo}/{Math.max(1, data.totalPages)}
            </span>
            <div className="flex gap-2">
              <Button size="sm" variant="secondary" icon={ChevronLeft} disabled={page === 0} onClick={() => setPage((p) => p - 1)}>
                Trước
              </Button>
              <Button size="sm" variant="secondary" icon={ChevronRight} disabled={data.last} onClick={() => setPage((p) => p + 1)}>
                Sau
              </Button>
            </div>
          </div>
        </Card>
      )}
    </>
  );
};
