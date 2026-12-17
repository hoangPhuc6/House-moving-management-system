import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ArrowRight, CalendarRange, ClipboardCheck, Clock, FileWarning, Loader2, type LucideIcon, RefreshCw, Siren, Truck, UserPlus, Wallet } from 'lucide-react';
import { Alert, Badge, Button, Card, cx, PageHeader } from '@/components/ui';
import { KIND_LABEL } from '@/features/coordinator/components/IncidentModule';
import { slotText } from '@/features/coordinator/components/SurveyAssignModule';
import { incidentApi, managementBookingApi, managementClaimApi, managementSurveyApi } from '@/features/coordinator/services/coordinatorApi';
import { formatDateTime, SURVEY_METHOD_LABEL } from '@/features/customer/bookings/status';
import type { BookingStatus } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';

const SIZE = 30;

/** Một dòng việc: luôn dẫn về chi tiết đơn, mở đúng mục. */
interface Row {
  key: string;
  bookingId: number;
  code: string;
  who: string;
  when: string | null;
  detail: string;
  tab: string;
}

interface Bucket {
  id: string;
  label: string;
  /** Việc nằm ở Điều phối; còn lại đang chờ người khác (khách, người khảo sát, đội xe). */
  mine: boolean;
  icon: LucideIcon;
  action: string;
  total: number | null;
  rows: Row[] | null;
  error: unknown;
  reload: () => void;
}

const isToday = (iso: string | null) => iso != null && iso.slice(0, 10) === new Date().toLocaleDateString('sv-SE');

const useBookingBucket = (statuses: BookingStatus[], tab: string, detail: (status: BookingStatus) => string) => {
  // Mỗi nhóm có 1–2 trạng thái cố định nên số hook không đổi giữa các lần render.
  const qs = statuses.map((status) => useApiQuery((s) => managementBookingApi.list({ status, size: SIZE }, s), [status])); // eslint-disable-line react-hooks/rules-of-hooks
  const ready = qs.every((q) => q.data);
  return {
    total: ready ? qs.reduce((n, q) => n + (q.data?.totalElements ?? 0), 0) : null,
    rows: ready
      ? qs
          .flatMap((q) => q.data?.items ?? [])
          .sort((a, b) => a.desiredStartAt.localeCompare(b.desiredStartAt))
          .map((b) => ({ key: `b${b.id}`, bookingId: b.id, code: b.bookingCode, who: b.contactName, when: b.desiredStartAt, detail: detail(b.status), tab }))
      : null,
    error: qs.find((q) => q.error)?.error ?? null,
    reload: () => qs.forEach((q) => q.reload()),
  };
};

/**
 * Việc cần làm của Điều phối theo đúng luồng: phân khảo sát → duyệt đơn thuê xe → (khách cọc) → xếp xe → thực hiện →
 * thanh toán; sự cố xe luôn đứng đầu. Mỗi nhóm ghi rõ việc của bạn hay đang chờ người khác.
 */
export const TodoModule = () => {
  const navigate = useNavigate();

  const incidents = useApiQuery((s) => incidentApi.list({ status: 'REPORTED', size: SIZE }, s), []);
  const claims = useApiQuery((s) => managementClaimApi.list({ status: 'OPEN', size: SIZE }, s), []);
  const toAssign = useApiQuery((s) => managementSurveyApi.list({ status: 'PENDING', size: SIZE }, s), []);
  const surveying = useApiQuery((s) => managementSurveyApi.list({ status: 'ASSIGNED', size: SIZE }, s), []);
  const review = useBookingBucket(['PENDING_REVIEW'], 'quote', () => 'Kiểm xe và người còn rảnh rồi duyệt');
  const schedule = useBookingBucket(['QUOTED_PENDING_SCHEDULE'], 'dispatch', () => 'Khách đã cọc, lập chuyến và xếp đội');
  const confirm = useBookingBucket(['SURVEYED_PENDING_CONFIRM'], 'quote', () => 'Đã gửi báo giá, chờ khách chuyển cọc');
  const running = useBookingBucket(['ASSIGNED', 'IN_TRANSIT'], 'dispatch', (st) => (st === 'IN_TRANSIT' ? 'Đội đang làm chuyến' : 'Đã xếp đội, chờ tới giờ'));
  const settle = useBookingBucket(['PENDING_PAYMENT_OR_CLAIM'], 'overview', () => 'Đã bàn giao, chờ khách thanh toán phần còn lại');

  const surveyRows = (items: typeof toAssign.data, tab: string): Row[] | null =>
    items
      ? items.items.map((s) => ({
          key: `s${s.id}`,
          bookingId: s.bookingId,
          code: s.bookingCode,
          who: s.contactName,
          when: s.surveyDate ? `${s.surveyDate}T${s.timeSlot?.startTime ?? '00:00'}:00` : null,
          detail: `${SURVEY_METHOD_LABEL[s.surveyMethod]} · ${slotText(s)}${s.staff ? ` · ${s.staff.fullName}` : ''}${s.departureSoon ? ' · sắp tới giờ đi' : ''}`,
          tab,
        }))
      : null;

  const buckets: Bucket[] = [
    {
      id: 'incident',
      label: 'Sự cố xe',
      mine: true,
      icon: Siren,
      action: 'Xử lý',
      total: incidents.data?.totalElements ?? null,
      rows:
        incidents.data?.items.map((i) => ({
          key: `i${i.id}`,
          bookingId: i.bookingId,
          code: `Xe ${i.licensePlate}`,
          who: KIND_LABEL[i.kind],
          when: i.reportedAt,
          detail: i.description ?? 'Leader báo sự cố giữa chuyến',
          tab: 'incident',
        })) ?? null,
      error: incidents.error,
      reload: incidents.reload,
    },
    {
      id: 'claim',
      label: 'Khiếu nại chờ tiếp nhận',
      mine: true,
      icon: FileWarning,
      action: 'Xử lý',
      total: claims.data?.totalElements ?? null,
      rows:
        claims.data?.items.map((c) => ({
          key: `c${c.id}`,
          bookingId: c.bookingId,
          code: c.bookingCode,
          who: c.reportedByName ?? 'Khách',
          when: c.createdAt,
          detail: c.description,
          tab: 'claim',
        })) ?? null,
      error: claims.error,
      reload: claims.reload,
    },
    { id: 'assign', label: 'Cần phân người khảo sát', mine: true, icon: UserPlus, action: 'Phân người', total: toAssign.data?.totalElements ?? null, rows: surveyRows(toAssign.data, 'quote'), error: toAssign.error, reload: toAssign.reload },
    { id: 'review', label: 'Đơn thuê xe chờ duyệt', mine: true, icon: Truck, action: 'Duyệt', ...review },
    { id: 'schedule', label: 'Đã cọc · cần xếp xe', mine: true, icon: CalendarRange, action: 'Xếp xe', ...schedule },
    { id: 'surveying', label: 'Đang khảo sát', mine: false, icon: ClipboardCheck, action: 'Xem', total: surveying.data?.totalElements ?? null, rows: surveyRows(surveying.data, 'quote'), error: surveying.error, reload: surveying.reload },
    { id: 'confirm', label: 'Chờ khách cọc', mine: false, icon: Clock, action: 'Xem báo giá', ...confirm },
    { id: 'running', label: 'Đang thực hiện', mine: false, icon: Truck, action: 'Theo dõi', ...running },
    { id: 'settle', label: 'Chờ khách thanh toán', mine: false, icon: Wallet, action: 'Xem', ...settle },
  ];

  const firstMine = buckets.find((b) => b.mine && (b.total ?? 0) > 0)?.id ?? 'assign';
  const [selected, setSelected] = useState<string | null>(null);
  const active = buckets.find((b) => b.id === (selected ?? firstMine)) ?? buckets[1]!;
  const myTotal = buckets.filter((b) => b.mine).reduce((n, b) => n + (b.total ?? 0), 0);

  return (
    <div className="space-y-4">
      <PageHeader
        eyebrow="Điều phối"
        title="Việc cần làm"
        subtitle={`${myTotal} việc đang chờ bạn. Bấm vào một nhóm để xem đơn, bấm vào đơn để mở đúng mục cần xử lý.`}
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={() => buckets.forEach((b) => b.reload())}>
            Làm mới
          </Button>
        }
      />

      <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        {buckets.map((b) => {
          const sel = b.id === active.id;
          const Icon = b.icon;
          const hot = b.mine && (b.total ?? 0) > 0;
          return (
            <button
              key={b.id}
              type="button"
              aria-pressed={sel}
              onClick={() => setSelected(b.id)}
              className={cx(
                'flex items-start gap-3 rounded-2xl border p-4 text-left transition-colors',
                sel ? 'border-slate-900 bg-slate-900 text-white' : 'border-slate-200 bg-white hover:border-slate-300',
                !sel && hot && b.id === 'incident' && 'border-rose-300',
              )}
            >
              <span className={cx('grid size-9 shrink-0 place-items-center rounded-xl', sel ? 'bg-white/10' : hot ? (b.id === 'incident' ? 'bg-rose-50 text-rose-600' : 'bg-brand/10 text-brand') : 'bg-slate-100 text-slate-500')}>
                <Icon className="size-4" />
              </span>
              <span className="min-w-0 flex-1">
                <span className="block text-2xl leading-none font-bold tabular-nums">{b.total ?? '…'}</span>
                <span className={cx('mt-1 block truncate text-xs font-medium', sel ? 'text-white/70' : 'text-slate-500')}>{b.label}</span>
                <span className={cx('mt-0.5 block text-[10px] font-semibold tracking-wide uppercase', b.mine ? (sel ? 'text-brand' : 'text-brand/80') : sel ? 'text-white/40' : 'text-slate-400')}>
                  {b.mine ? 'Việc của bạn' : 'Đang chờ'}
                </span>
              </span>
            </button>
          );
        })}
      </div>

      <Card padded={false}>
        <div className="flex items-center justify-between gap-2 border-b border-slate-100 px-4 py-3">
          <p className="text-sm font-semibold text-slate-900">
            {active.label} <span className="font-medium text-slate-400 tabular-nums">· {active.total ?? '…'}</span>
          </p>
          {active.total != null && active.rows && active.total > active.rows.length && (
            <span className="text-xs text-slate-500">
              Hiện {active.rows.length}/{active.total}, xem hết ở trang Đơn hàng
            </span>
          )}
        </div>
        {active.error != null ? (
          <div className="p-4">
            <Alert tone="danger" title={errorMessage(active.error)} />
          </div>
        ) : !active.rows ? (
          <p className="flex items-center gap-2 px-4 py-6 text-sm text-slate-500">
            <Loader2 className="size-4 animate-spin" /> Đang tải…
          </p>
        ) : active.rows.length === 0 ? (
          <p className="px-4 py-10 text-center text-sm text-slate-400">Không có đơn nào ở bước này.</p>
        ) : (
          <ul className="divide-y divide-slate-100">
            {active.rows.map((r) => (
              <li key={r.key}>
                <button
                  type="button"
                  onClick={() => navigate(r.tab === 'claim' ? ROUTES.coordinator.claims : `${ROUTES.coordinator.orderDetail(r.bookingId)}?tab=${r.tab}`)}
                  className="group flex w-full flex-wrap items-center gap-x-4 gap-y-2 px-4 py-3 text-left hover:bg-slate-50"
                >
                  <div className="min-w-0 flex-1">
                    <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
                      <span className="tabular-nums">{r.code}</span>
                      <span className="truncate">· {r.who}</span>
                      {isToday(r.when) && <Badge tone="brand">Hôm nay</Badge>}
                    </p>
                    <p className="truncate text-xs text-slate-500">
                      {r.when && <span className="font-medium text-slate-700 tabular-nums">{formatDateTime(r.when)} · </span>}
                      {r.detail}
                    </p>
                  </div>
                  <span className="inline-flex items-center gap-1 text-sm font-semibold text-brand group-hover:underline">
                    {active.action} <ArrowRight className="size-4" />
                  </span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
};
