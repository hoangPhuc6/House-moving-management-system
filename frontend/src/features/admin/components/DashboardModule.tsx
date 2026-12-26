import { type ReactNode, useMemo } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowDownRight,
  ArrowUpRight,
  BarChart3,
  CheckCircle2,
  CircleDollarSign,
  Clock,
  FileWarning,
  Hourglass,
  Loader2,
  RefreshCw,
  Star,
  Wallet,
} from 'lucide-react';
import {
  Alert,
  Button,
  Card,
  CardHeader,
  cx,
  EmptyState,
  PageHeader,
  Stat,
} from '@/components/ui';
import { AdminPeriodPicker } from '@/features/admin/components/PeriodPicker';
import { useAdminPeriod } from '@/features/admin/hooks';
import { bucketOf, chartBuckets, periodKey } from '@/features/admin/period';
import { dashboardApi } from '@/features/admin/services/dashboardApi';
import type { DashboardResponse } from '@/features/admin/services/types';
import { managementPaymentApi } from '@/features/coordinator/services/coordinatorApi';
import { BOOKING_STATUS, formatDateTime } from '@/features/customer/bookings/status';
import type { BookingStatus } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';

const RECENT_FEEDBACKS = 8;
const TOP_SERVICES = 6;
const STATUS_ROWS = Object.keys(BOOKING_STATUS) as BookingStatus[];

/**
 * Mức thay đổi so với kỳ trước. invert: tăng là xấu (hủy, khiếu nại).
 * points: so theo hiệu số điểm (điểm đánh giá) thay vì phần trăm.
 */
const Delta = ({ cur, prev, invert = false, points = false }: { cur: number | null; prev: number | null; invert?: boolean; points?: boolean }) => {
  if (cur === null || prev === null) return <span className="text-slate-400">Kỳ trước chưa có dữ liệu</span>;
  if (!points && prev === 0) return <span className="text-slate-400">{cur === 0 ? 'Không đổi' : 'Kỳ trước chưa có'}</span>;
  const value = points ? cur - prev : ((cur - prev) / prev) * 100;
  if (Math.abs(value) < (points ? 0.05 : 0.5)) return <span className="text-slate-400">Không đổi</span>;
  const up = value > 0;
  const Icon = up ? ArrowUpRight : ArrowDownRight;
  return (
    <span className={cx('inline-flex items-center gap-0.5 font-semibold', up !== invert ? 'text-emerald-600' : 'text-rose-600')}>
      <Icon className="size-3.5" />
      {up ? '+' : ''}
      {points ? `${value.toFixed(1)} điểm` : `${value.toFixed(0)}%`}
    </span>
  );
};

const withNote = (delta: ReactNode, note?: string) => (
  <span className="inline-flex flex-wrap items-center gap-x-1.5">
    {delta}
    {note && <span className="text-slate-400">· {note}</span>}
  </span>
);

const cancelledOf = (d: DashboardResponse) => (d.bookings.createdByStatus.CANCELLED ?? 0) + (d.bookings.createdByStatus.EXPIRED ?? 0);

/**
 * Dashboard Admin: mọi con số lấy từ GET /api/v1/admin/dashboard cho kỳ đang chọn và kỳ so sánh.
 * Doanh thu tính theo ngày tiền về (phiếu thu thành công), không theo ngày đặt đơn.
 */
export const DashboardModule = () => {
  const { period, windows } = useAdminPeriod();
  const { current, previous } = windows;

  const report = useApiQuery(
    async (signal) => {
      const [cur, prev] = await Promise.all([
        dashboardApi.get({ from: current.start, to: current.end, top: TOP_SERVICES }, signal),
        dashboardApi.get({ from: previous.start, to: previous.end, top: 1 }, signal),
      ]);
      return { key: periodKey(period), cur, prev };
    },
    [current.start, current.end, previous.start, previous.end],
  );
  // Số tại thời điểm hiện tại, không theo kỳ.
  const pending = useApiQuery((s) => managementPaymentApi.search({ status: 'PENDING', size: 100 }, s), []);
  const feedback = useApiQuery((s) => dashboardApi.recentFeedback(RECENT_FEEDBACKS, s), []);
  const reload = () => {
    report.reload();
    pending.reload();
    feedback.reload();
  };

  const data = report.data?.key === periodKey(period) ? report.data : null;
  const series = useMemo(() => {
    const sums = new Map<string, number>();
    data?.cur.revenue.daily.forEach((d) => {
      const k = bucketOf(d.date, period.kind);
      sums.set(k, (sums.get(k) ?? 0) + Number(d.collected));
    });
    return chartBuckets(period, current).map((b) => ({ ...b, value: sums.get(b.key) ?? 0 }));
  }, [data, period, current]);

  const maxRev = Math.max(1, ...series.map((b) => b.value));
  const cur = data?.cur;
  const prev = data?.prev;
  const statusCount = STATUS_ROWS.map((s) => ({ status: s, count: cur?.bookings.createdByStatus[s] ?? 0 }));
  const maxStatus = Math.max(1, ...statusCount.map((s) => s.count));
  const topServices = cur?.topServices ?? [];
  const maxSvc = Math.max(1, ...topServices.map((s) => s.bookingCount));
  const pendingItems = pending.data?.items ?? [];
  const pendingTotal = pending.data?.totalElements ?? pendingItems.length;

  return (
    <>
      <PageHeader
        eyebrow="Báo cáo"
        title="Dashboard & thống kê"
        actions={
          <>
            <AdminPeriodPicker />
            <Button variant="secondary" icon={RefreshCw} onClick={reload} disabled={report.loading} aria-label="Làm mới số liệu">
              <span className="hidden sm:inline">Làm mới</span>
            </Button>
          </>
        }
      />

      {report.error != null && !data ? (
        <Alert tone="danger" title="Không tải được số liệu thống kê" action={<Button size="sm" variant="secondary" icon={RefreshCw} onClick={reload}>Thử lại</Button>}>
          {errorMessage(report.error)}
        </Alert>
      ) : !cur || !prev ? (
        <Card className="flex items-center justify-center gap-3 py-24 text-sm text-slate-500" aria-busy="true">
          <Loader2 className="size-5 animate-spin text-brand" /> Đang tải số liệu thống kê…
        </Card>
      ) : (
        <div className="space-y-4">
          {pendingTotal > 0 && (
            <Alert
              tone="warning"
              title={`${pendingTotal} giao dịch đang chờ xác nhận`}
              action={<Link to={ROUTES.admin.payments} className="text-sm font-semibold underline underline-offset-2">Mở trang Thanh toán</Link>}
            >
              Các giao dịch này chưa được tính vào số tiền đã thu.
            </Alert>
          )}
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Stat label="Đã thu trong kỳ" value={formatVND(Number(cur.revenue.collected))} icon={Wallet} tone="info" hint={withNote(<Delta cur={Number(cur.revenue.collected)} prev={Number(prev.revenue.collected)} />, 'cọc + thanh toán cuối')} />
            <Stat
              label="Doanh thu ròng"
              value={formatVND(Number(cur.revenue.net))}
              icon={CircleDollarSign}
              tone="success"
              hint={withNote(<Delta cur={Number(cur.revenue.net)} prev={Number(prev.revenue.net)} />, `đã trừ hoàn ${formatVND(Number(cur.revenue.refunded))}, bồi thường ${formatVND(Number(cur.revenue.compensated))}`)}
            />
            <Stat
              label="Còn phải thu"
              value={formatVND(Number(cur.receivables.totalOutstanding))}
              icon={Hourglass}
              tone="warning"
              hint={`Hiện tại · ${cur.receivables.bookingCount} đơn đã bàn giao${cur.receivables.awaitingHandoverConfirm > 0 ? `, ${cur.receivables.awaitingHandoverConfirm} đơn chờ khách xác nhận` : ''}`}
            />
            <Stat label="Giao dịch chờ xác nhận" value={pendingTotal} icon={Clock} tone="brand" hint={`Hiện tại · ${formatVND(pendingItems.reduce((s, p) => s + Number(p.amount), 0))}`} />
            <Stat label="Đơn đặt trong kỳ" value={cur.bookings.createdInRange} icon={CheckCircle2} tone="success" hint={withNote(<Delta cur={cur.bookings.createdInRange} prev={prev.bookings.createdInRange} />, `${cur.bookings.createdByStatus.COMPLETED ?? 0} đơn đã hoàn tất`)} />
            <Stat label="Đã hủy / hết hạn" value={cancelledOf(cur)} icon={FileWarning} tone="danger" hint={withNote(<Delta cur={cancelledOf(cur)} prev={cancelledOf(prev)} invert />)} />
            <Stat
              label="Điểm đánh giá TB"
              value={cur.feedback.averageRating == null ? '—' : `${Number(cur.feedback.averageRating).toFixed(1)} / 5`}
              icon={Star}
              tone="warning"
              hint={withNote(<Delta cur={cur.feedback.averageRating} prev={prev.feedback.averageRating} points />, `${cur.feedback.total} lượt`)}
            />
            <Stat label="Khiếu nại" value={cur.claims.total} icon={FileWarning} tone="danger" hint={withNote(<Delta cur={cur.claims.total} prev={prev.claims.total} invert />, `${cur.claims.unresolved} chưa xử lý xong`)} />
          </div>

          <Card>
            <CardHeader
              title="Tiền thu theo thời gian"
              icon={BarChart3}
              subtitle={`${period.kind === 'month' ? 'Theo ngày' : 'Theo tháng'} · ${windows.label} · tổng ${formatVND(Number(cur.revenue.collected))}`}
            />
            {Number(cur.revenue.collected) === 0 ? (
              <EmptyState icon={BarChart3} title="Chưa thu khoản nào trong kỳ">Chọn tháng hoặc năm khác để xem.</EmptyState>
            ) : (
              <div className="flex h-56 items-end gap-0.5 sm:gap-1.5" role="img" aria-label={`Biểu đồ cột tiền thu ${windows.label}`}>
                {series.map((b) => {
                  // Tháng ~30 cột: chỉ ghi nhãn ngày 1, 5, 10… để không chồng chữ; năm 12 cột: ghi đủ kèm giá trị.
                  const day = Number(b.label);
                  const showLabel = period.kind === 'year' || day === 1 || day % 5 === 0;
                  return (
                    <div key={b.key} className="flex h-full min-w-0 flex-1 flex-col items-center justify-end gap-1.5" title={`${b.title}: ${formatVND(b.value)}`}>
                      {period.kind === 'year' && <span className="text-[10px] font-semibold text-slate-500 tabular-nums">{(b.value / 1_000_000).toFixed(1).replace('.', ',')}tr</span>}
                      <div
                        className={cx('w-full max-w-14 rounded-t-md transition-all', b.value > 0 ? 'bg-brand/85 hover:bg-brand' : 'bg-slate-200')}
                        style={{ height: b.value > 0 ? `${Math.max(3, (b.value / maxRev) * 100)}%` : '2px' }}
                      />
                      <span className={cx('text-[10px] whitespace-nowrap text-slate-500 tabular-nums', !showLabel && 'invisible')}>{b.label}</span>
                    </div>
                  );
                })}
              </div>
            )}
          </Card>

          <div className="grid gap-4 lg:grid-cols-2">
            <Card>
              <CardHeader title="Đơn hàng theo trạng thái" icon={BarChart3} subtitle="Đơn đặt trong kỳ, theo trạng thái hiện tại" />
              <ul className="space-y-2.5">
                {statusCount.map(({ status, count }) => (
                  <li key={status} className="flex items-center gap-3 text-sm">
                    <span className="w-44 shrink-0 truncate text-slate-600">{BOOKING_STATUS[status].label}</span>
                    <div className="h-2.5 flex-1 overflow-hidden rounded-full bg-slate-100">
                      <div
                        className={cx('h-full rounded-full', status === 'CANCELLED' || status === 'EXPIRED' ? 'bg-rose-400' : status === 'COMPLETED' ? 'bg-emerald-500' : 'bg-slate-800')}
                        style={{ width: `${(count / maxStatus) * 100}%` }}
                      />
                    </div>
                    <span className="w-6 text-right font-semibold tabular-nums">{count}</span>
                  </li>
                ))}
              </ul>
            </Card>
            <Card>
              <CardHeader title="Dịch vụ được dùng nhiều" icon={Star} subtitle="Theo số đơn đặt trong kỳ" />
              {topServices.length === 0 ? (
                <EmptyState icon={Star} title="Chưa có dữ liệu dịch vụ" />
              ) : (
                <ul className="space-y-2.5">
                  {topServices.map((s) => (
                    <li key={s.serviceId} className="flex items-center gap-3 text-sm">
                      <span className="w-44 shrink-0 truncate text-slate-600" title={s.serviceName}>{s.serviceName}</span>
                      <div className="h-2.5 flex-1 overflow-hidden rounded-full bg-slate-100">
                        <div className="h-full rounded-full bg-brand" style={{ width: `${(s.bookingCount / maxSvc) * 100}%` }} />
                      </div>
                      <span className="w-6 text-right font-semibold tabular-nums">{s.bookingCount}</span>
                    </li>
                  ))}
                </ul>
              )}
            </Card>
          </div>

          <Card padded={false}>
            <div className="p-6 pb-4">
              <CardHeader title="Đánh giá gần đây" icon={Star} subtitle={`${RECENT_FEEDBACKS} đánh giá mới nhất, không theo kỳ đang chọn`} />
            </div>
            <ul className="divide-y divide-slate-100 border-t border-slate-100">
              {feedback.error != null && <li className="p-6 text-sm text-rose-600">{errorMessage(feedback.error)}</li>}
              {feedback.data?.items.length === 0 && <li className="p-6"><EmptyState icon={Star} title="Chưa có đánh giá" /></li>}
              {feedback.data?.items.map((f) => (
                <li key={f.id} className="flex flex-wrap items-start gap-3 px-6 py-3.5 text-sm">
                  <div className="flex gap-0.5">{[1, 2, 3, 4, 5].map((n) => <Star key={n} className={cx('size-4', n <= f.rating ? 'fill-amber-400 text-amber-400' : 'text-slate-300')} />)}</div>
                  <div className="min-w-0 flex-1">
                    <p className="font-medium text-slate-800">
                      {f.customerName ?? 'Khách hàng'} <span className="font-normal text-slate-400 tabular-nums">· #{f.bookingCode} · {formatDateTime(f.createdAt)}</span>
                    </p>
                    <p className="text-slate-500">{f.comment || 'Không có nhận xét'}</p>
                  </div>
                </li>
              ))}
            </ul>
          </Card>
        </div>
      )}
    </>
  );
};
