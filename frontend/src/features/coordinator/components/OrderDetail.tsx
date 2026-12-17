import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ArrowLeft, Ban, CalendarClock, ClipboardCheck, Loader2, MapPin, Phone, ReceiptText, Siren, UserPlus } from 'lucide-react';
import { Alert, Badge, Button, Card, CardHeader, cx, EmptyState, KeyValue } from '@/components/ui';
import { AuditLog, CANCELLABLE, CancelModal, QuoteCard } from '@/features/coordinator/components/BookingPanels';
import { IncidentDetail, KIND_LABEL } from '@/features/coordinator/components/IncidentModule';
import { SchedulePanel } from '@/features/coordinator/components/ScheduleModule';
import { AssignModal, slotText } from '@/features/coordinator/components/SurveyAssignModule';
import { TruckReviewDetail } from '@/features/coordinator/components/TruckReviewModule';
import { incidentApi, managementBookingApi, managementSurveyApi, scheduleApi } from '@/features/coordinator/services/coordinatorApi';
import type { SurveySummary } from '@/features/coordinator/services/types';
import { BOOKING_STATUS, CANCEL_MODE_LABEL, formatDateTime, SURVEY_METHOD_LABEL, SURVEY_STATUS } from '@/features/customer/bookings/status';
import type { BookingDetailResponse, BookingStatus } from '@/features/customer/services/types';
import { QuoteForm } from '@/features/staff/components/QuoteBuilder';
import { useApiQuery } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';

type Section = 'overview' | 'quote' | 'dispatch' | 'incident' | 'log';

/** Đơn đã cọc trở đi mới có chuyến. */
const SCHEDULED: BookingStatus[] = ['QUOTED_PENDING_SCHEDULE', 'ASSIGNED', 'IN_TRANSIT', 'PENDING_PAYMENT_OR_CLAIM', 'COMPLETED'];

/** Mục mở mặc định: đúng việc của bước hiện tại. */
const defaultSection = (b: BookingDetailResponse, openIncidents: number): Section => {
  if (openIncidents > 0) return 'incident';
  if (['NEW_PENDING_SURVEY', 'PENDING_REVIEW', 'SURVEYED_PENDING_CONFIRM'].includes(b.status)) return 'quote';
  if (b.status === 'QUOTED_PENDING_SCHEDULE' || b.status === 'ASSIGNED') return 'dispatch';
  return 'overview';
};

const Overview = ({ b, onCancel }: { b: BookingDetailResponse; onCancel: () => void }) => {
  const r = b.route;
  return (
    <div className="grid gap-4 lg:grid-cols-2">
      <Card>
        <CardHeader title="Thông tin đơn" icon={ReceiptText} />
        <div className="space-y-1.5 text-sm">
          <KeyValue label="Gói dịch vụ" value={b.serviceMode === 'TRUCK_ONLY' ? 'Chỉ thuê xe' : 'Trọn gói'} />
          <KeyValue label="Giờ đi mong muốn" value={formatDateTime(b.desiredStartAt)} />
          <KeyValue label="Đặt lúc" value={formatDateTime(b.createdAt)} />
          {b.customerName && <KeyValue label="Chủ tài khoản" value={b.customerName} />}
          <KeyValue label="Người liên hệ" value={`${b.contactName} · ${b.contactPhone}`} />
          {b.rentalHours != null && <KeyValue label="Số giờ thuê" value={`${String(b.rentalHours).replace('.', ',')} giờ`} />}
          {b.vehicles.length > 0 && <KeyValue label="Xe khách chọn" value={b.vehicles.map((v) => `${v.quantity} × ${v.vehicleTypeName ?? `loại #${v.vehicleTypeId}`}`).join(', ')} />}
          <KeyValue label="Giá chốt" value={b.finalAmount != null ? formatVND(Number(b.finalAmount)) : 'Chưa chốt'} strong />
        </div>
        {b.note && <p className="mt-3 rounded-lg bg-slate-50 p-3 text-sm text-slate-600">Ghi chú của khách: {b.note}</p>}
        {b.status === 'CANCELLED' && (
          <Alert tone="danger" className="mt-3" title={`Đã hủy ${formatDateTime(b.cancelledAt)}${b.cancelMode ? ` · ${CANCEL_MODE_LABEL[b.cancelMode]}` : ''}`}>
            {b.cancelReason}
          </Alert>
        )}
        {CANCELLABLE.includes(b.status) && (
          <div className="mt-4">
            <Button variant="danger" icon={Ban} onClick={onCancel}>
              Hủy đơn
            </Button>
          </div>
        )}
      </Card>
      <Card>
        <CardHeader title="Lộ trình" icon={MapPin} />
        {r ? (
          <div className="space-y-3 text-sm">
            <div>
              <p className="text-xs font-semibold tracking-wider text-emerald-600 uppercase">Điểm đi</p>
              <p className="text-slate-800">{r.pickupAddress}</p>
              <p className="text-xs text-slate-500">
                Tầng {r.pickupFloor}
                {r.pickupNote && <> · {r.pickupNote}</>}
              </p>
            </div>
            <div>
              <p className="text-xs font-semibold tracking-wider text-rose-600 uppercase">Điểm đến</p>
              <p className="text-slate-800">{r.dropoffAddress}</p>
              <p className="text-xs text-slate-500">
                Tầng {r.dropoffFloor}
                {r.dropoffNote && <> · {r.dropoffNote}</>}
              </p>
            </div>
            <div className="space-y-1 border-t border-slate-100 pt-3">
              {r.estimatedDistanceKm != null && <KeyValue label="Quãng đường" value={`${String(r.estimatedDistanceKm).replace('.', ',')} km`} />}
              {r.depotToPickupKm != null && <KeyValue label="Kho → điểm đi" value={`${String(r.depotToPickupKm).replace('.', ',')} km`} />}
              {r.outOfServiceArea && <Alert tone="warning" title="Ngoài vùng phục vụ, có phụ phí" />}
            </div>
          </div>
        ) : (
          <p className="text-sm text-slate-400">Chưa có lộ trình.</p>
        )}
      </Card>
    </div>
  );
};

const SurveyCard = ({ s, onAssign }: { s: SurveySummary; onAssign: () => void }) => {
  const open = s.status === 'PENDING' || s.status === 'ASSIGNED';
  return (
    <li className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 p-3 text-sm">
      <div>
        <p className="font-semibold text-slate-900">
          {SURVEY_METHOD_LABEL[s.surveyMethod]} <Badge tone={SURVEY_STATUS[s.status].tone}>{SURVEY_STATUS[s.status].label}</Badge>
        </p>
        <p className="text-xs text-slate-500">
          {slotText(s)} · {s.staff ? `Người khảo sát: ${s.staff.fullName} (${s.staff.staffCode})` : 'Chưa phân người'} · {s.attachmentCount} ảnh/video
        </p>
        {s.departureSoon && open && <p className="mt-1 text-xs font-semibold text-rose-600">Sắp tới giờ đi mà chưa có báo giá</p>}
      </div>
      {open && (
        <Button size="sm" variant={s.staff ? 'secondary' : 'primary'} icon={UserPlus} onClick={onAssign}>
          {s.staff ? 'Đổi người' : 'Phân người'}
        </Button>
      )}
    </li>
  );
};

const QuoteSection = ({ b, onChanged }: { b: BookingDetailResponse; onChanged: () => void }) => {
  const quotes = useApiQuery((s) => managementBookingApi.quotations(b.id, s), [b.id]);
  const surveys = useApiQuery((s) => managementSurveyApi.list({ bookingCode: b.bookingCode, size: 10 }, s), [b.bookingCode], b.serviceMode === 'FULL_PACKAGE');
  const [requote, setRequote] = useState(false);
  const [assigning, setAssigning] = useState<SurveySummary | null>(null);
  const list = quotes.data ?? [];
  const sent = list.find((q) => q.status === 'SENT' && q.validUntil != null) ?? null;
  const effective = list.find((q) => q.status === 'ACCEPTED') ?? sent;
  const canRequote = b.serviceMode === 'FULL_PACKAGE' && b.status === 'SURVEYED_PENDING_CONFIRM';
  const reload = () => {
    quotes.reload();
    surveys.reload();
    onChanged();
  };

  return (
    <div className="space-y-4">
      {b.serviceMode === 'TRUCK_ONLY' && b.status === 'PENDING_REVIEW' && (
        <Card>
          <TruckReviewDetail id={b.id} onDone={reload} />
        </Card>
      )}

      {b.serviceMode === 'FULL_PACKAGE' && (
        <Card>
          <CardHeader title="Khảo sát" icon={ClipboardCheck} />
          {surveys.error ? (
            <Alert tone="danger" title={errorMessage(surveys.error)} />
          ) : !surveys.data ? (
            <p className="flex items-center gap-2 text-sm text-slate-500">
              <Loader2 className="size-4 animate-spin" /> Đang tải…
            </p>
          ) : surveys.data.items.length === 0 ? (
            <p className="text-sm text-slate-400">Đơn chưa có hồ sơ khảo sát.</p>
          ) : (
            <ul className="space-y-2">
              {surveys.data.items.map((s) => (
                <SurveyCard key={s.id} s={s} onAssign={() => setAssigning(s)} />
              ))}
            </ul>
          )}
        </Card>
      )}

      {canRequote && (
        <Card>
          {requote ? (
            <>
              <QuoteForm
                route={b.route}
                initial={sent}
                allowDiscount
                title="Báo giá lại trước khi khách cọc"
                confirmHint="Bản mới thay bản đang gửi và đặt lại hạn cọc. Khách chuyển cọc theo bản mới là chấp nhận."
                submit={(body) => managementBookingApi.createQuote(b.id, body)}
                onSent={() => {
                  setRequote(false);
                  reload();
                }}
              />
              <div className="mt-3 flex justify-end">
                <Button variant="secondary" onClick={() => setRequote(false)}>
                  Đóng
                </Button>
              </div>
            </>
          ) : (
            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="text-sm text-slate-600">Khách chưa cọc. Có thể báo giá lại hoặc giảm giá; bản mới thay bản đang gửi.</p>
              <Button icon={ReceiptText} onClick={() => setRequote(true)}>
                Báo giá lại / giảm giá
              </Button>
            </div>
          )}
        </Card>
      )}

      <Card>
        <CardHeader title="Các phiên bản báo giá" subtitle={list.length ? `${list.length} phiên bản, mới nhất trước` : undefined} icon={ReceiptText} />
        {quotes.error ? (
          <Alert tone="danger" title="Không tải được báo giá">{errorMessage(quotes.error)}</Alert>
        ) : !quotes.data ? (
          <p className="flex items-center gap-2 text-sm text-slate-500">
            <Loader2 className="size-4 animate-spin" /> Đang tải…
          </p>
        ) : list.length === 0 ? (
          <EmptyState icon={ReceiptText} title="Đơn chưa có báo giá">
            {b.serviceMode === 'TRUCK_ONLY' ? 'Hệ thống lập báo giá khi Điều phối duyệt đơn.' : 'Người khảo sát gửi báo giá sau khi khảo sát.'}
          </EmptyState>
        ) : (
          <ul className="space-y-3">
            {list.map((q) => (
              <QuoteCard key={q.id} q={q} effective={q.id === effective?.id} />
            ))}
          </ul>
        )}
      </Card>

      {assigning && (
        <AssignModal
          survey={assigning}
          onClose={() => setAssigning(null)}
          onDone={() => {
            setAssigning(null);
            reload();
          }}
        />
      )}
    </div>
  );
};

const IncidentSection = ({ scheduleId, onChanged }: { scheduleId: number; onChanged: () => void }) => {
  const list = useApiQuery((s) => incidentApi.list({ scheduleId, size: 20 }, s), [scheduleId]);
  if (list.error) return <Alert tone="danger" title={errorMessage(list.error)} />;
  if (!list.data) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải…
      </p>
    );
  }
  if (list.data.items.length === 0) {
    return (
      <Card>
        <EmptyState icon={Siren} title="Chuyến chưa có sự cố xe nào">
          Leader báo sự cố từ hiện trường thì sự cố hiện ở đây và ở trang Sự cố khẩn cấp.
        </EmptyState>
      </Card>
    );
  }
  return (
    <div className="space-y-4">
      {list.data.items.map((i) => (
        <Card key={i.id}>
          <IncidentDetail
            id={i.id}
            onDone={() => {
              list.reload();
              onChanged();
            }}
          />
        </Card>
      ))}
    </div>
  );
};

/**
 * Trang chi tiết một đơn của Điều phối: phần đầu cố định (mã, khách, lộ trình, giờ, trạng thái)
 * + các mục Tổng quan · Khảo sát & Báo giá · Xếp xe · Sự cố · Nhật ký.
 */
export const OrderDetail = ({ id, onIncidentsChanged }: { id: number; onIncidentsChanged: () => void }) => {
  const [params, setParams] = useSearchParams();
  const booking = useApiQuery((s) => managementBookingApi.get(id, s), [id]);
  const b = booking.data;
  const hasSchedule = b != null && SCHEDULED.includes(b.status);
  const schedule = useApiQuery((s) => scheduleApi.ofBooking(id, s), [id, b?.status], hasSchedule);
  const scheduleId = schedule.data?.schedule.id;
  const reported = useApiQuery((s) => incidentApi.list({ scheduleId, status: 'REPORTED', size: 5 }, s), [scheduleId], scheduleId != null);
  const openIncidents = reported.data?.totalElements ?? 0;
  const [cancel, setCancel] = useState(false);

  if (booking.error) {
    return (
      <div className="space-y-4">
        <Link to={ROUTES.coordinator.orders} className="inline-flex items-center gap-1.5 text-sm font-semibold text-slate-500 hover:text-slate-900">
          <ArrowLeft className="size-4" /> Đơn hàng
        </Link>
        <Alert tone="danger" title="Không tải được đơn">{errorMessage(booking.error)}</Alert>
      </div>
    );
  }
  if (!b) {
    return (
      <Card className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải đơn…
      </Card>
    );
  }

  const sections: { id: Section; label: string; dot?: 'brand' | 'danger' }[] = [
    { id: 'overview', label: 'Tổng quan' },
    { id: 'quote', label: b.serviceMode === 'TRUCK_ONLY' ? 'Duyệt & Báo giá' : 'Khảo sát & Báo giá', dot: ['NEW_PENDING_SURVEY', 'PENDING_REVIEW'].includes(b.status) ? 'brand' : undefined },
    ...(hasSchedule ? [{ id: 'dispatch' as const, label: 'Xếp xe & người', dot: b.status === 'QUOTED_PENDING_SCHEDULE' ? ('brand' as const) : undefined }] : []),
    ...(scheduleId != null ? [{ id: 'incident' as const, label: 'Sự cố', dot: openIncidents > 0 ? ('danger' as const) : undefined }] : []),
    { id: 'log', label: 'Nhật ký' },
  ];
  const requested = params.get('tab') as Section | null;
  const fallback = defaultSection(b, openIncidents);
  const section: Section = sections.some((s) => s.id === requested) ? requested! : sections.some((s) => s.id === fallback) ? fallback : 'overview';
  const select = (s: Section) => setParams({ tab: s }, { replace: true });
  const reloadAll = () => {
    booking.reload();
    schedule.reload();
    reported.reload();
  };
  const r = b.route;

  return (
    <div className="space-y-4">
      <Link to={ROUTES.coordinator.orders} className="inline-flex items-center gap-1.5 text-sm font-semibold text-slate-500 hover:text-slate-900">
        <ArrowLeft className="size-4" /> Đơn hàng
      </Link>

      <Card padded={false} className="overflow-hidden">
        <div className="flex flex-wrap items-start justify-between gap-4 p-5 sm:p-6">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-xl font-bold tracking-tight text-slate-900 tabular-nums sm:text-2xl">{b.bookingCode}</h1>
              <Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>
              <Badge tone={b.serviceMode === 'TRUCK_ONLY' ? 'info' : 'neutral'}>{b.serviceMode === 'TRUCK_ONLY' ? 'Chỉ thuê xe' : 'Trọn gói'}</Badge>
              {openIncidents > 0 && (
                <Badge tone="danger" dot pulse>
                  Sự cố xe{reported.data?.items[0] ? `: ${KIND_LABEL[reported.data.items[0].kind]}` : ''}
                </Badge>
              )}
            </div>
            <p className="mt-1 text-sm font-semibold text-slate-800">
              {b.contactName} <span className="font-normal text-slate-500 tabular-nums">· {b.contactPhone}</span>
            </p>
            <p className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-600">
              {r && (
                <span className="inline-flex items-center gap-1.5" title={`${r.pickupAddress} → ${r.dropoffAddress}`}>
                  <MapPin className="size-4 shrink-0 text-slate-400" /> {r.pickupWard} → {r.dropoffWard}
                  {r.estimatedDistanceKm != null && <> · {String(r.estimatedDistanceKm).replace('.', ',')} km</>}
                </span>
              )}
              <span className="inline-flex items-center gap-1.5 tabular-nums">
                <CalendarClock className="size-4 shrink-0 text-slate-400" /> {formatDateTime(schedule.data?.schedule.scheduledStartAt ?? b.desiredStartAt)}
              </span>
            </p>
          </div>
          <a
            href={`tel:${b.contactPhone.replace(/[^\d+]/g, '')}`}
            className="inline-flex h-10 shrink-0 items-center gap-2 rounded-xl bg-slate-900 px-4 text-sm font-semibold text-white hover:bg-slate-800"
          >
            <Phone className="size-4" /> Gọi khách
          </a>
        </div>

        <nav className="scrollbar-none flex gap-1 overflow-x-auto border-t border-slate-100 px-3 sm:px-4" aria-label="Mục của đơn">
          {sections.map((s) => {
            const active = s.id === section;
            return (
              <button
                key={s.id}
                type="button"
                onClick={() => select(s.id)}
                aria-current={active ? 'page' : undefined}
                className={cx(
                  '-mb-px inline-flex h-12 shrink-0 items-center gap-2 border-b-2 px-3 text-sm font-semibold whitespace-nowrap transition-colors',
                  active ? 'border-brand text-slate-900' : 'border-transparent text-slate-500 hover:text-slate-900',
                )}
              >
                {s.label}
                {s.dot && <span className={cx('size-2 rounded-full', s.dot === 'danger' ? 'bg-rose-500' : 'bg-brand')} title="Cần bạn xử lý" />}
              </button>
            );
          })}
        </nav>
      </Card>

      <div key={`${b.id}-${section}`} className="anim-enter">
        {section === 'overview' && <Overview b={b} onCancel={() => setCancel(true)} />}
        {section === 'quote' && <QuoteSection b={b} onChanged={booking.reload} />}
        {section === 'dispatch' && (
          <Card>
            <SchedulePanel bookingId={b.id} onChanged={reloadAll} />
          </Card>
        )}
        {section === 'incident' && scheduleId != null && (
          <IncidentSection
            scheduleId={scheduleId}
            onChanged={() => {
              reloadAll();
              onIncidentsChanged();
            }}
          />
        )}
        {section === 'log' && <AuditLog booking={b} />}
      </div>

      {cancel && (
        <CancelModal
          booking={b}
          onClose={() => setCancel(false)}
          onDone={() => {
            setCancel(false);
            reloadAll();
          }}
        />
      )}
    </div>
  );
};
