import { useEffect, useMemo, useState } from 'react';
import { BarChart3, CircleDollarSign, ClipboardList, FileWarning, Hourglass, Loader2, RefreshCw, Star, Undo2, Wallet } from 'lucide-react';
import { Alert, Button, Card, CardHeader, cx, EmptyState, PageHeader, Stat, Tabs } from '@/components/ui';
import { AdminPeriodPicker } from '@/features/admin/components/PeriodPicker';
import { useAdminPeriod } from '@/features/admin/hooks';
import type { Group } from '@/features/admin/types';
import { bucketKey, bucketLabel } from '@/features/admin/utils';
import { dashboardApi } from '@/features/admin/services/dashboardApi';
import { BOOKING_STATUS, formatDateTime } from '@/features/customer/bookings/status';
import type { BookingStatus } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';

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

/** "+12%" / "−5%" so với kỳ trước; kỳ trước bằng 0 thì không so được. */
const delta = (cur: number, prev: number | undefined): string | null => {
  if (prev == null || prev === 0) return null;
  const pct = Math.round(((cur - prev) / Math.abs(prev)) * 100);
  return `${pct > 0 ? '+' : pct < 0 ? '−' : '±'}${Math.abs(pct)}%`;
};

const millions = (v: number) => `${(v / 1_000_000).toFixed(1).replace('.', ',')}tr`;

const Bars = ({ rows, color }: { rows: { key: string; label: string; value: number }[]; color: (key: string) => string }) => {
  const max = Math.max(1, ...rows.map((r) => r.value));
  return (
    <ul className="space-y-2.5">
      {rows.map((r) => (
        <li key={r.key} className="flex items-center gap-3 text-sm">
          <span className="w-44 shrink-0 truncate text-slate-600" title={r.label}>
            {r.label}
          </span>
          <div className="h-2.5 flex-1 overflow-hidden rounded-full bg-slate-100">
            <div className={cx('h-full rounded-full', color(r.key))} style={{ width: `${(r.value / max) * 100}%` }} />
          </div>
          <span className="w-8 text-right font-semibold tabular-nums">{r.value}</span>
        </li>
      ))}
    </ul>
  );
};

/** Dashboard Admin (F-05, T-07): số liệu từ GET /api/v1/admin/dashboard. */
export const DashboardModule = () => {
  const { period, windows } = useAdminPeriod();
  const { start: from, end: to } = windows.current;
  const prevW = windows.previous;
  // Kỳ tháng xem theo ngày, kỳ năm xem theo tháng; vẫn đổi được bằng tab
  const [group, setGroup] = useState<Group>(period.kind === 'year' ? 'month' : 'day');
  useEffect(() => setGroup(period.kind === 'year' ? 'month' : 'day'), [period.kind]);
  const dash = useApiQuery((s) => dashboardApi.get({ from, to, top: 6 }, s), [from, to]);
  // Kỳ so sánh — chỉ dùng tổng, top=1 cho nhẹ
  const prev = useApiQuery((s) => dashboardApi.get({ from: prevW.start, to: prevW.end, top: 1 }, s), [prevW.start, prevW.end]);
  const feedback = useApiQuery((s) => dashboardApi.recentFeedback(5, s), []);
  const d = dash.data;
  const p = prev.data;

  const reload = () => {
    dash.reload();
    prev.reload();
    feedback.reload();
  };
  const vs = (cur: number, before: number | undefined) => {
    const x = delta(cur, before);
    return x ? `${x} ${windows.compareLabel}` : null;
  };

  const series = useMemo(() => {
    const buckets = new Map<string, { collected: number; net: number }>();
    d?.revenue.daily.forEach((r) => {
      const k = bucketKey(r.date, group);
      const b = buckets.get(k) ?? { collected: 0, net: 0 };
      buckets.set(k, { collected: b.collected + r.collected, net: b.net + r.net });
    });
    return [...buckets.entries()].sort(([a], [b]) => a.localeCompare(b));
  }, [d, group]);
  const maxRev = Math.max(1, ...series.map(([, v]) => v.net));
  const hasRevenue = series.some(([, v]) => v.collected > 0);

  return (
    <>
      <PageHeader
        eyebrow="Báo cáo"
        title="Dashboard & thống kê"
        subtitle="Doanh thu tính theo các khoản thu đã xác nhận (cọc, thanh toán cuối) trừ tiền hoàn; không gồm khoản đang chờ xác nhận."
        actions={
          <>
            <AdminPeriodPicker />
            <Button variant="secondary" icon={RefreshCw} onClick={reload} disabled={dash.loading}>
              Làm mới
            </Button>
          </>
        }
      />

      {dash.error ? (
        <Alert tone="danger" title="Không tải được số liệu" action={<Button size="sm" variant="secondary" onClick={dash.reload}>Thử lại</Button>}>
          {errorMessage(dash.error)}
        </Alert>
      ) : !d ? (
        <Card className="flex items-center justify-center gap-3 py-24 text-sm text-slate-500" aria-busy="true">
          <Loader2 className="size-5 animate-spin text-brand" /> Đang tải số liệu thống kê…
        </Card>
      ) : (
        <div className={cx('space-y-4 transition-opacity', dash.loading && 'opacity-60')}>
          <p className="text-xs text-slate-500">
            <b className="font-semibold text-slate-700">{windows.label}</b> · từ {d.from.split('-').reverse().join('/')} đến {d.to.split('-').reverse().join('/')}
            {p && <> · {windows.compareLabel}</>}
          </p>
          <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
            <Stat label="Doanh thu thực thu" value={formatVND(d.revenue.net)} icon={CircleDollarSign} tone="success" hint={[vs(d.revenue.net, p?.revenue.net), `Đã thu ${formatVND(d.revenue.collected)}`].filter(Boolean).join(' · ')} />
            <Stat
              label="Cọc / thanh toán cuối"
              value={formatVND(d.revenue.depositCollected)}
              icon={Wallet}
              tone="info"
              hint={`Thanh toán cuối ${formatVND(d.revenue.finalCollected)}`}
            />
            <Stat
              label="Công nợ"
              value={formatVND(d.receivables.totalOutstanding)}
              icon={Hourglass}
              tone="warning"
              hint={`${d.receivables.bookingCount} đơn còn nợ • ${d.receivables.awaitingHandoverConfirm} chờ khách xác nhận quyết toán`}
            />
            <Stat label="Đã hoàn tiền" value={formatVND(d.revenue.refunded)} icon={Undo2} tone="danger" />
            <Stat
              label="Đơn tạo trong kỳ"
              value={d.bookings.createdInRange}
              icon={ClipboardList}
              tone="brand"
              hint={[
                vs(d.bookings.createdInRange, p?.bookings.createdInRange),
                `${d.bookings.createdByStatus.COMPLETED ?? 0} đã hoàn tất • ${(d.bookings.createdByStatus.CANCELLED ?? 0) + (d.bookings.createdByStatus.EXPIRED ?? 0)} hủy / hết hạn`,
              ]
                .filter(Boolean)
                .join(' · ')}
            />
            <Stat
              label="Điểm đánh giá TB"
              value={d.feedback.averageRating == null ? '—' : `${String(Number(d.feedback.averageRating).toFixed(1)).replace('.', ',')} / 5`}
              icon={Star}
              tone="warning"
              hint={`${d.feedback.total} lượt trong kỳ${d.feedback.hidden ? ` • ${d.feedback.hidden} đang ẩn` : ''}`}
            />
            <Stat label="Khiếu nại" value={d.claims.total} icon={FileWarning} tone="danger" hint={`${d.claims.unresolved} chưa xử lý xong`} />
            <Stat label="Đã duyệt đền" value={formatVND(d.claims.approvedAmount)} icon={FileWarning} tone="neutral" hint="Tổng mức đền khiếu nại đã chấp nhận" />
          </div>

          <Card>
            <CardHeader
              title="Doanh thu theo thời gian"
              icon={BarChart3}
              action={
                <Tabs<Group>
                  value={group}
                  onChange={setGroup}
                  tabs={[
                    { id: 'day', label: 'Ngày' },
                    { id: 'week', label: 'Tuần' },
                    { id: 'month', label: 'Tháng' },
                  ]}
                />
              }
            />
            {!hasRevenue ? (
              <EmptyState icon={BarChart3} title="Chưa có khoản thu trong kỳ" />
            ) : (
              <div className="flex h-56 items-end gap-2 overflow-x-auto pb-1" role="img" aria-label="Biểu đồ cột doanh thu thực thu">
                {series.map(([k, v]) => (
                  <div key={k} className="flex h-full min-w-12 flex-1 flex-col items-center justify-end gap-1.5">
                    <span className="text-[10px] font-semibold text-slate-500 tabular-nums">{v.net > 0 ? millions(v.net) : ''}</span>
                    <div
                      className="w-full max-w-14 rounded-t-lg bg-brand/85 transition-all"
                      style={{ height: `${v.net > 0 ? Math.max(4, (v.net / maxRev) * 100) : 0}%` }}
                      title={`${bucketLabel(k, group)}: thực thu ${formatVND(v.net)} (đã thu ${formatVND(v.collected)})`}
                    />
                    <span className="text-[10px] whitespace-nowrap text-slate-500">{bucketLabel(k, group)}</span>
                  </div>
                ))}
              </div>
            )}
          </Card>

          <div className="grid gap-4 lg:grid-cols-2">
            <Card>
              <CardHeader title="Đơn theo trạng thái" icon={BarChart3} subtitle="Mọi đơn, theo trạng thái hiện tại" />
              <Bars
                rows={STATUS_ORDER.map((s) => ({ key: s, label: BOOKING_STATUS[s].label, value: d.bookings.currentByStatus[s] ?? 0 }))}
                color={(s) => (s === 'CANCELLED' || s === 'EXPIRED' ? 'bg-rose-400' : s === 'COMPLETED' ? 'bg-emerald-500' : 'bg-slate-800')}
              />
            </Card>
            <Card>
              <CardHeader title="Dịch vụ được dùng nhiều" icon={Star} subtitle="Số đơn tạo trong kỳ có dùng dịch vụ" />
              {d.topServices.length === 0 ? (
                <EmptyState icon={Star} title="Chưa có dữ liệu dịch vụ" />
              ) : (
                <Bars rows={d.topServices.map((s) => ({ key: String(s.serviceId), label: s.serviceName, value: s.bookingCount }))} color={() => 'bg-brand'} />
              )}
            </Card>
          </div>

          <div className="grid gap-4 lg:grid-cols-[1fr_2fr]">
            <Card>
              <CardHeader title="Phân bố điểm" icon={Star} subtitle="Đánh giá trong kỳ" />
              <Bars rows={[5, 4, 3, 2, 1].map((n) => ({ key: String(n), label: `${n} sao`, value: d.feedback.byRating[String(n)] ?? 0 }))} color={() => 'bg-amber-400'} />
            </Card>
            <Card padded={false}>
              <div className="p-6 pb-4">
                <CardHeader title="Đánh giá gần đây" icon={Star} subtitle="Mỗi đơn chỉ có một đánh giá" />
              </div>
              <ul className="divide-y divide-slate-100 border-t border-slate-100">
                {feedback.error != null && (
                  <li className="p-6">
                    <Alert tone="danger" title="Không tải được đánh giá">{errorMessage(feedback.error)}</Alert>
                  </li>
                )}
                {feedback.data?.items.length === 0 && (
                  <li className="p-6">
                    <EmptyState icon={Star} title="Chưa có đánh giá" />
                  </li>
                )}
                {feedback.data?.items.map((f) => (
                  <li key={f.id} className="flex flex-wrap items-start gap-3 px-6 py-3.5 text-sm">
                    <div className="flex gap-0.5" aria-label={`${f.rating} sao`}>
                      {[1, 2, 3, 4, 5].map((n) => (
                        <Star key={n} className={cx('size-4', n <= f.rating ? 'fill-amber-400 text-amber-400' : 'text-slate-300')} />
                      ))}
                    </div>
                    <div className="min-w-0 flex-1">
                      <p className="font-medium text-slate-800">
                        {f.customerName ?? f.customerDisplayName} <span className="font-normal text-slate-400 tabular-nums">· {f.bookingCode} · {formatDateTime(f.createdAt)}</span>
                        {f.status === 'HIDDEN' && <span className="ml-2 text-xs font-semibold text-slate-400">(đang ẩn)</span>}
                      </p>
                      <p className="text-slate-500">{f.comment || 'Không có nhận xét'}</p>
                    </div>
                  </li>
                ))}
              </ul>
            </Card>
          </div>
        </div>
      )}
    </>
  );
};
