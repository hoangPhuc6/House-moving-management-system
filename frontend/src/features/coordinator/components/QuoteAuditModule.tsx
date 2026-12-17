import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Ban, CalendarRange, ClipboardCheck, History, Loader2, MapPin, ReceiptText, RefreshCw, Search, Truck } from 'lucide-react';
import { Alert, Badge, Button, Card, CardHeader, cx, EmptyState, Field, Input, KeyValue, Modal, PageHeader, Select } from '@/components/ui';
import { searchFilter } from '@/features/coordinator/components/search';
import { managementBookingApi } from '@/features/coordinator/services/coordinatorApi';
import type { CancelCause } from '@/features/coordinator/services/types';
import { QUOTE_STATUS, QuoteBody, QuoteMeta } from '@/features/customer/bookings/QuotationPanel';
import { BOOKING_STATUS, CANCEL_MODE_LABEL, formatDateTime } from '@/features/customer/bookings/status';
import type { ActorRole, BookingDetailResponse, BookingStatus, Quotation } from '@/features/customer/services/types';
import { QuoteForm } from '@/features/staff/components/QuoteBuilder';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';
import { useApp } from '@/services/store/AppStore';

/** Hủy được tới hết IN_TRANSIT (backend trả 4002 với trạng thái khác). */
const CANCELLABLE: BookingStatus[] = ['NEW_PENDING_SURVEY', 'PENDING_REVIEW', 'SURVEYED_PENDING_CONFIRM', 'QUOTED_PENDING_SCHEDULE', 'ASSIGNED', 'IN_TRANSIT'];

const CAUSES: { value: CancelCause; label: string; hint: string }[] = [
  { value: 'CUSTOMER_REQUEST', label: 'Khách yêu cầu hủy', hint: 'Tính như khách tự hủy: đã cọc mà còn đủ xa giờ đi thì hoàn đủ, sát giờ thì mất cọc.' },
  { value: 'CUSTOMER_FAULT', label: 'Khách khai sai, không đồng ý giá mới', hint: 'Hoàn một phần cọc. Chỉ dùng khi khảo sát qua ảnh / gọi video (khách tự khai).' },
  { value: 'COMPANY', label: 'Công ty hủy', hint: 'Hoàn đủ tiền cọc cho khách.' },
];

const ACTOR: Record<ActorRole, { label: string; dot: string }> = {
  CUSTOMER: { label: 'Khách', dot: 'bg-blue-500' },
  STAFF: { label: 'Nhân viên', dot: 'bg-emerald-500' },
  COORDINATOR: { label: 'Điều phối', dot: 'bg-brand' },
  ADMIN: { label: 'Admin', dot: 'bg-violet-500' },
  SYSTEM: { label: 'Hệ thống', dot: 'bg-slate-400' },
};

/** Màn xử lý bước hiện tại của đơn (nếu có). */
const stepLink = (b: BookingDetailResponse): { to: string; label: string; icon: typeof Truck } | null => {
  if (b.status === 'NEW_PENDING_SURVEY') return { to: ROUTES.coordinator.surveys, label: 'Phân khảo sát', icon: ClipboardCheck };
  if (b.status === 'PENDING_REVIEW') return { to: ROUTES.coordinator.truckReview, label: 'Duyệt đơn thuê xe', icon: Truck };
  if (b.status === 'QUOTED_PENDING_SCHEDULE' || b.status === 'ASSIGNED') return { to: ROUTES.coordinator.dispatch, label: 'Xếp xe & người', icon: CalendarRange };
  return null;
};

const CancelModal = ({ booking, onClose, onDone }: { booking: BookingDetailResponse; onClose: () => void; onDone: () => void }) => {
  const { dispatch } = useApp();
  const [cause, setCause] = useState<CancelCause>('CUSTOMER_REQUEST');
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const hint = CAUSES.find((c) => c.value === cause)?.hint;

  const submit = async () => {
    setSaving(true);
    setError(null);
    try {
      const b = await managementBookingApi.cancel(booking.id, reason, cause);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã hủy đơn ${b.bookingCode}${b.cancelMode ? ` (${CANCEL_MODE_LABEL[b.cancelMode]})` : ''}` });
      onDone();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      onClose={onClose}
      tone="danger"
      title={`Hủy đơn ${booking.bookingCode}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Quay lại
          </Button>
          <Button variant="danger" icon={Ban} onClick={() => void submit()} disabled={saving || !reason.trim()}>
            {saving ? 'Đang hủy…' : 'Hủy đơn'}
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        <Field label="Nguyên nhân" hint={hint}>
          <Select value={cause} onChange={(e) => setCause(e.target.value as CancelCause)}>
            {CAUSES.map((c) => (
              <option key={c.value} value={c.value}>
                {c.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Lý do (ghi vào nhật ký, khách xem được)">
          <Input value={reason} onChange={(e) => setReason(e.target.value)} maxLength={1000} placeholder="VD: Khách gọi hotline báo dời kế hoạch" />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

const QuoteCard = ({ q, effective }: { q: Quotation; effective: boolean }) => (
  <li className={cx('rounded-xl border p-4', effective ? 'border-brand/40 bg-brand/5' : 'border-slate-200')}>
    <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
      <p className="text-sm font-semibold text-slate-900">
        Phiên bản {q.version}
        {q.validUntil == null && q.version > 1 && <span className="ml-2 text-xs font-normal text-slate-500">phát sinh / quyết toán</span>}
      </p>
      <div className="flex items-center gap-1.5">
        {effective && <Badge tone="brand">Đang áp dụng</Badge>}
        <Badge tone={QUOTE_STATUS[q.status].tone}>{QUOTE_STATUS[q.status].label}</Badge>
      </div>
    </div>
    <QuoteBody q={q} />
    <div className="mt-2 space-y-0.5">
      <QuoteMeta q={q} />
      {q.validUntil && <p className="text-xs text-slate-500">Hạn cọc {formatDateTime(q.validUntil)}</p>}
      {q.note && <p className="text-xs text-slate-600">Ghi chú: {q.note}</p>}
    </div>
  </li>
);

const AuditLog = ({ booking }: { booking: BookingDetailResponse }) => {
  const logs = [...booking.auditLogs].reverse();
  return (
    <Card>
      <CardHeader title="Audit Log" subtitle={`${logs.length} sự kiện`} icon={History} />
      <ol className="relative max-h-[640px] space-y-4 overflow-y-auto border-l border-slate-200 pl-5">
        {logs.map((l) => {
          const actor = l.actorRole ? ACTOR[l.actorRole] : ACTOR.SYSTEM;
          return (
            <li key={l.id} className="relative">
              <span className={cx('absolute top-1 -left-[25px] size-2.5 rounded-full ring-4 ring-white', actor.dot)} />
              <p className="text-sm font-semibold text-slate-900">{l.action}</p>
              {l.detail && <p className="mt-0.5 text-sm break-words text-slate-600">{l.detail}</p>}
              {l.newStatus && l.oldStatus !== l.newStatus && (
                <p className="mt-0.5 text-xs text-slate-500">
                  {l.oldStatus ? BOOKING_STATUS[l.oldStatus].label : '—'} → {BOOKING_STATUS[l.newStatus].label}
                </p>
              )}
              <p className="mt-1 text-xs text-slate-400">
                {l.actorName ?? actor.label} ({actor.label}) · <span className="tabular-nums">{formatDateTime(l.createdAt)}</span>
              </p>
            </li>
          );
        })}
        {logs.length === 0 && <li className="text-sm text-slate-400">Chưa có lịch sử.</li>}
      </ol>
    </Card>
  );
};

const BookingWorkspace = ({ id, onChanged }: { id: number; onChanged: () => void }) => {
  const navigate = useNavigate();
  const booking = useApiQuery((s) => managementBookingApi.get(id, s), [id]);
  const quotes = useApiQuery((s) => managementBookingApi.quotations(id, s), [id]);
  const [requote, setRequote] = useState(false);
  const [cancel, setCancel] = useState(false);

  const reload = () => {
    booking.reload();
    quotes.reload();
    onChanged();
  };

  if (booking.error) return <Alert tone="danger" title="Không tải được đơn">{errorMessage(booking.error)}</Alert>;
  if (!booking.data) {
    return (
      <Card className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải đơn…
      </Card>
    );
  }
  const b = booking.data;
  const list = quotes.data ?? [];
  const sent = list.find((q) => q.status === 'SENT' && q.validUntil != null) ?? null;
  const effective = list.find((q) => q.status === 'ACCEPTED') ?? sent;
  const canRequote = b.serviceMode === 'FULL_PACKAGE' && b.status === 'SURVEYED_PENDING_CONFIRM';
  const step = stepLink(b);
  const r = b.route;

  return (
    <div className="space-y-4">
      <Card>
        <CardHeader
          title={b.bookingCode}
          subtitle={`${b.serviceMode === 'TRUCK_ONLY' ? 'Chỉ thuê xe' : 'Trọn gói'} · ${b.contactName} · ${b.contactPhone}`}
          icon={ReceiptText}
          action={<Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>}
        />
        <div className="grid gap-x-6 gap-y-1.5 text-sm sm:grid-cols-2">
          <KeyValue label="Giờ đi mong muốn" value={formatDateTime(b.desiredStartAt)} />
          <KeyValue label="Đặt lúc" value={formatDateTime(b.createdAt)} />
          {b.customerName && b.customerName !== b.contactName && <KeyValue label="Chủ tài khoản" value={b.customerName} />}
          {b.rentalHours != null && <KeyValue label="Số giờ thuê" value={`${String(b.rentalHours).replace('.', ',')} giờ`} />}
          {r?.estimatedDistanceKm != null && <KeyValue label="Quãng đường" value={`${String(r.estimatedDistanceKm).replace('.', ',')} km`} />}
          <KeyValue label="Giá chốt" value={b.finalAmount != null ? formatVND(Number(b.finalAmount)) : 'Chưa chốt'} strong />
        </div>
        {r && (
          <div className="mt-3 space-y-1 text-sm text-slate-600">
            <p className="flex gap-2">
              <MapPin className="mt-0.5 size-4 shrink-0 text-emerald-600" /> {r.pickupAddress} (tầng {r.pickupFloor})
            </p>
            <p className="flex gap-2">
              <MapPin className="mt-0.5 size-4 shrink-0 text-rose-600" /> {r.dropoffAddress} (tầng {r.dropoffFloor})
            </p>
          </div>
        )}
        {b.note && <p className="mt-2 text-sm text-slate-600">Ghi chú của khách: {b.note}</p>}
        {b.status === 'CANCELLED' && (
          <Alert tone="danger" className="mt-3" title={`Đã hủy ${formatDateTime(b.cancelledAt)}${b.cancelMode ? ` · ${CANCEL_MODE_LABEL[b.cancelMode]}` : ''}`}>
            {b.cancelReason}
          </Alert>
        )}
        <div className="mt-4 flex flex-wrap gap-2">
          {step && (
            <Button variant="secondary" icon={step.icon} onClick={() => navigate(step.to)}>
              {step.label}
            </Button>
          )}
          {canRequote && !requote && (
            <Button icon={ReceiptText} onClick={() => setRequote(true)}>
              Báo giá lại / giảm giá
            </Button>
          )}
          {CANCELLABLE.includes(b.status) && (
            <Button variant="danger" icon={Ban} onClick={() => setCancel(true)}>
              Hủy đơn
            </Button>
          )}
        </div>
      </Card>

      {canRequote && requote && (
        <Card>
          <QuoteForm
            route={r}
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

      <AuditLog booking={b} />

      {cancel && (
        <CancelModal
          booking={b}
          onClose={() => setCancel(false)}
          onDone={() => {
            setCancel(false);
            reload();
          }}
        />
      )}
    </div>
  );
};

/**
 * Điều phối xem báo giá và nhật ký của một đơn bất kỳ, báo giá lại (có giảm giá) khi khách chưa cọc và hủy đơn.
 * Danh sách bên trái: đơn chờ khách cọc, hoặc kết quả tìm theo mã / tên / số điện thoại.
 */
export const QuoteAuditModule = ({ query }: { query: string }) => {
  const [params, setParams] = useSearchParams();
  const [local, setLocal] = useState(query);
  const text = useDebounced(local || query, 400);
  const searching = text.trim().length > 0;
  const list = useApiQuery(
    (s) => managementBookingApi.list(searching ? { size: 30, sort: 'createdAt,desc', ...searchFilter(text) } : { status: 'SURVEYED_PENDING_CONFIRM', size: 50 }, s),
    [text, searching],
  );
  const items = list.data?.items ?? [];
  const selected = Number(params.get('booking')) || items[0]?.id || null;
  const select = (id: number) => setParams({ booking: String(id) }, { replace: true });

  return (
    <>
      <PageHeader
        eyebrow="Báo giá"
        title="Báo giá & Audit Log"
        subtitle="Xem mọi phiên bản báo giá và nhật ký của đơn. Báo giá lại hoặc giảm giá khi khách chưa cọc."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={list.reload} disabled={list.loading}>
            Làm mới
          </Button>
        }
      />
      <div className="grid gap-4 lg:grid-cols-[320px_1fr] lg:items-start">
        <Card padded={false}>
          <div className="border-b border-slate-100 p-3">
            <div className="relative">
              <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-slate-400" />
              <Input value={local} onChange={(e) => setLocal(e.target.value)} placeholder="Mã đơn, tên hoặc SĐT" className="pl-9" />
            </div>
            <p className="mt-2 text-xs text-slate-500">{searching ? 'Kết quả tìm kiếm, mọi trạng thái' : 'Đơn đã có báo giá, chờ khách cọc'}</p>
          </div>
          {list.error ? (
            <div className="p-3">
              <Alert tone="danger" title={errorMessage(list.error)} />
            </div>
          ) : !list.data ? (
            <p className="flex items-center gap-2 p-4 text-sm text-slate-500">
              <Loader2 className="size-4 animate-spin" /> Đang tải…
            </p>
          ) : items.length === 0 ? (
            <p className="p-4 text-sm text-slate-400">{searching ? 'Không tìm thấy đơn.' : 'Không có đơn chờ khách cọc.'}</p>
          ) : (
            <ul className="max-h-[70vh] divide-y divide-slate-100 overflow-y-auto">
              {items.map((b) => (
                <li key={b.id}>
                  <button type="button" onClick={() => select(b.id)} className={cx('w-full px-4 py-3 text-left text-sm hover:bg-slate-50', selected === b.id && 'bg-brand/5')}>
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-slate-900">{b.bookingCode}</span>
                      <Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>
                    </div>
                    <p className="text-xs text-slate-500">
                      {b.contactName} • {formatDateTime(b.desiredStartAt)}
                    </p>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </Card>
        {selected ? (
          <BookingWorkspace key={selected} id={selected} onChanged={list.reload} />
        ) : (
          <Card>
            <EmptyState icon={ReceiptText} title="Chọn một đơn để xem báo giá và nhật ký" />
          </Card>
        )}
      </div>
    </>
  );
};
