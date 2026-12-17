import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ChevronLeft, ChevronRight, CircleDollarSign, FileSearch, Loader2, RefreshCw, RotateCcw } from 'lucide-react';
import { Alert, Badge, Button, Card, cx, EmptyState, Field, Input, PageHeader, Select, Stat } from '@/components/ui';
import { OrderLookupDrawer, SERVICE_MODE_LABEL } from '@/features/admin/components/OrderLookupDrawer';
import { searchFilter } from '@/features/coordinator/components/search';
import { managementBookingApi } from '@/features/coordinator/services/coordinatorApi';
import { BOOKING_STATUS, formatDateTime } from '@/features/customer/bookings/status';
import type { BookingStatus, ServiceMode } from '@/features/customer/services/types';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';

const PAGE_SIZE = 20;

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

const readStatus = (raw: string | null): BookingStatus | '' => (STATUS_ORDER.includes(raw as BookingStatus) ? (raw as BookingStatus) : '');

/** Tra cứu đơn hàng cho Admin: mọi trạng thái, lọc theo gói và khoảng ngày chuyển, mở chi tiết + nhật ký. Chỉ xem. */
export const OrdersModule = ({ query }: { query: string }) => {
  const [params, setParams] = useSearchParams();
  const [status, setStatusState] = useState<BookingStatus | ''>(() => readStatus(params.get('status')));
  const [mode, setMode] = useState<ServiceMode | ''>('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [local, setLocal] = useState('');
  const [page, setPage] = useState(0);
  const [openId, setOpenId] = useState<number | null>(null);
  const search = useDebounced(local || query, 400);

  const list = useApiQuery(
    (s) =>
      managementBookingApi.list(
        {
          status: status || undefined,
          serviceMode: mode || undefined,
          startFrom: from ? `${from}T00:00:00` : undefined,
          startTo: to ? `${to}T23:59:59` : undefined,
          page,
          size: PAGE_SIZE,
          sort: 'createdAt,desc',
          ...searchFilter(search),
        },
        s,
      ),
    [status, mode, from, to, page, search],
  );
  // Đếm nhanh theo nhóm, cùng bộ lọc gói / ngày / tìm kiếm (size 1 chỉ lấy totalElements)
  const base = { serviceMode: mode || undefined, startFrom: from ? `${from}T00:00:00` : undefined, startTo: to ? `${to}T23:59:59` : undefined, size: 1, ...searchFilter(search) };
  const debt = useApiQuery((s) => managementBookingApi.list({ ...base, status: 'PENDING_PAYMENT_OR_CLAIM' }, s), [mode, from, to, search]);
  const done = useApiQuery((s) => managementBookingApi.list({ ...base, status: 'COMPLETED' }, s), [mode, from, to, search]);

  const data = list.data;
  const filtered = !!status || !!mode || !!from || !!to || !!local;

  const changeStatus = (v: BookingStatus | '') => {
    setStatusState(v);
    setPage(0);
    setParams(v ? { status: v } : {}, { replace: true });
  };
  const reset = () => {
    changeStatus('');
    setMode('');
    setFrom('');
    setTo('');
    setLocal('');
  };
  // Tổng giá chốt trong trang đang xem (backend không trả tổng theo bộ lọc)
  const pageValue = (data?.items ?? []).filter((b) => b.status !== 'CANCELLED' && b.status !== 'EXPIRED').reduce((s, b) => s + Number(b.finalAmount ?? 0), 0);

  return (
    <>
      <PageHeader
        eyebrow="Vận hành"
        title="Tra cứu đơn hàng"
        subtitle="Mọi đơn trong hệ thống, chỉ xem. Bấm vào đơn để xem tài chính, báo giá, khiếu nại và nhật ký."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={list.reload} disabled={list.loading}>
            Làm mới
          </Button>
        }
      />

      <div className="mb-4 grid grid-cols-2 gap-4 xl:grid-cols-4">
        <Stat label="Đơn khớp bộ lọc" value={data?.totalElements ?? '—'} icon={FileSearch} />
        <Stat label="Giá chốt trong trang" value={formatVND(pageValue)} icon={CircleDollarSign} tone="success" hint="Không tính đơn đã hủy / hết hạn" />
        <Stat
          label="Chờ thanh toán / khiếu nại"
          value={debt.data?.totalElements ?? '—'}
          tone="warning"
          hint={
            <button type="button" className="font-semibold text-brand hover:underline" onClick={() => changeStatus('PENDING_PAYMENT_OR_CLAIM')}>
              Lọc nhóm này
            </button>
          }
        />
        <Stat label="Đã hoàn tất" value={done.data?.totalElements ?? '—'} tone="brand" />
      </div>

      <Card className="mb-4">
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-5">
          <Field label="Tìm kiếm">
            <Input
              value={local}
              onChange={(e) => {
                setLocal(e.target.value);
                setPage(0);
              }}
              placeholder="BK-…, tên hoặc SĐT"
            />
          </Field>
          <Field label="Trạng thái">
            <Select value={status} onChange={(e) => changeStatus(e.target.value as BookingStatus | '')}>
              <option value="">Tất cả trạng thái</option>
              {STATUS_ORDER.map((s) => (
                <option key={s} value={s}>
                  {BOOKING_STATUS[s].label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Gói dịch vụ">
            <Select
              value={mode}
              onChange={(e) => {
                setMode(e.target.value as ServiceMode | '');
                setPage(0);
              }}
            >
              <option value="">Tất cả gói</option>
              <option value="FULL_PACKAGE">{SERVICE_MODE_LABEL.FULL_PACKAGE}</option>
              <option value="TRUCK_ONLY">{SERVICE_MODE_LABEL.TRUCK_ONLY}</option>
            </Select>
          </Field>
          <Field label="Chuyển từ ngày">
            <Input
              type="date"
              value={from}
              max={to || undefined}
              onChange={(e) => {
                setFrom(e.target.value);
                setPage(0);
              }}
            />
          </Field>
          <Field label="Đến ngày">
            <Input
              type="date"
              value={to}
              min={from || undefined}
              onChange={(e) => {
                setTo(e.target.value);
                setPage(0);
              }}
            />
          </Field>
        </div>
        {filtered && (
          <div className="mt-3 flex justify-end">
            <Button variant="ghost" size="sm" icon={RotateCcw} onClick={reset}>
              Xóa bộ lọc
            </Button>
          </div>
        )}
      </Card>

      {list.error ? (
        <Alert tone="danger" title="Không tải được danh sách">{errorMessage(list.error)}</Alert>
      ) : !data ? (
        <Card className="flex items-center gap-2 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tải…
        </Card>
      ) : data.items.length === 0 ? (
        <Card>
          <EmptyState icon={FileSearch} title="Không tìm thấy đơn phù hợp">Thử nới bộ lọc hoặc đổi từ khóa tìm kiếm.</EmptyState>
        </Card>
      ) : (
        <Card padded={false}>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[920px] text-sm">
              <thead>
                <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <th className="px-6 py-3">Đơn hàng</th>
                  <th className="px-3 py-3">Người liên hệ</th>
                  <th className="px-3 py-3">Giờ xe bắt đầu</th>
                  <th className="px-3 py-3">Gói</th>
                  <th className="px-3 py-3">Trạng thái</th>
                  <th className="px-6 py-3 text-right">Giá chốt</th>
                </tr>
              </thead>
              <tbody className={cx('divide-y divide-slate-100', list.loading && 'opacity-60')}>
                {data.items.map((b) => (
                  <tr
                    key={b.id}
                    tabIndex={0}
                    onClick={() => setOpenId(b.id)}
                    onKeyDown={(e) => {
                      if (e.key === 'Enter' || e.key === ' ') {
                        e.preventDefault();
                        setOpenId(b.id);
                      }
                    }}
                    className="cursor-pointer hover:bg-slate-50 focus-visible:bg-slate-50 focus-visible:outline-none"
                  >
                    <td className="px-6 py-3.5 font-semibold whitespace-nowrap tabular-nums">{b.bookingCode}</td>
                    <td className="px-3 py-3.5">
                      <p className="font-medium text-slate-800">{b.contactName}</p>
                      <p className="text-xs text-slate-500 tabular-nums">{b.contactPhone}</p>
                    </td>
                    <td className="px-3 py-3.5 whitespace-nowrap tabular-nums">{formatDateTime(b.desiredStartAt)}</td>
                    <td className="px-3 py-3.5 whitespace-nowrap">{SERVICE_MODE_LABEL[b.serviceMode]}</td>
                    <td className="px-3 py-3.5">
                      <Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>
                    </td>
                    <td className="px-6 py-3.5 text-right font-semibold whitespace-nowrap tabular-nums">
                      {b.finalAmount != null ? formatVND(Number(b.finalAmount)) : <span className="font-normal text-slate-400">Chưa báo giá</span>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-6 py-3 text-sm text-slate-500">
            <span className="tabular-nums">
              {data.totalElements} đơn · trang {data.pageNo}/{Math.max(1, data.totalPages)}
            </span>
            <div className="flex items-center gap-2">
              <Button size="sm" variant="secondary" icon={ChevronLeft} disabled={page === 0} onClick={() => setPage((p) => p - 1)} aria-label="Trang trước" />
              <Button size="sm" variant="secondary" icon={ChevronRight} disabled={data.last} onClick={() => setPage((p) => p + 1)} aria-label="Trang sau" />
            </div>
          </div>
        </Card>
      )}

      {openId != null && <OrderLookupDrawer bookingId={openId} onClose={() => setOpenId(null)} />}
    </>
  );
};
