import { type ReactNode, useEffect, useState } from 'react';
import { CalendarDays, History, Layers, type LucideIcon, Phone, Route, Truck, User, XCircle } from 'lucide-react';
import { Alert, Badge, Button, Card, Field, KeyValue, Modal, cx } from '@/components/ui';
import { PriceBreakdown } from '@/features/customer/booking/PriceBreakdown';
import { errorMessage } from '@/services/httpClient';
import type { BookingDetailResponse } from '@/features/customer/services/types';
import { auditDetail, auditTitle } from '@/features/order/auditText';
import { formatVND } from '@/services/format';
import { useApp } from '@/services/store/AppStore';
import { ClaimPanel } from './ClaimPanel';
import { FeedbackPanel } from './FeedbackPanel';
import { QuotationPanel } from './QuotationPanel';
import { SETTLEMENT_STATUSES, SettlementPanel } from './SettlementPanel';
import { SurveyPanel } from './SurveyPanel';
import { BOOKING_STATUS, CANCEL_MODE_LABEL, CUSTOMER_CANCELLABLE, DEPOSITED_STATUSES, formatDateTime } from './status';
import { bookingApi } from '@/features/customer/services/bookingApi';
import { settlementApi } from '@/features/customer/services/settlementApi';
import { useApiQuery } from '@/hooks/useApiQuery';

const HOUSE_TYPE_LABEL = { GROUND_FLOOR: 'Nhà mặt đất', APARTMENT: 'Chung cư', DEEP_ALLEY: 'Hẻm sâu' } as const;

const Section = ({ icon: Icon, title, children, action }: { icon: LucideIcon; title: string; children: ReactNode; action?: ReactNode }) => (
  <Card className="space-y-4">
    <div className="flex items-center justify-between gap-2">
      <p className="flex items-center gap-2 text-base font-semibold text-slate-900">
        <Icon className="size-5 text-brand" /> {title}
      </p>
      {action}
    </div>
    {children}
  </Card>
);

const CancelModal = ({ booking, open, onClose, onCancelled }: { booking: BookingDetailResponse; open: boolean; onClose: () => void; onCancelled: (b: BookingDetailResponse) => void }) => {
  const [reason, setReason] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const deposited = DEPOSITED_STATUSES.includes(booking.status);

  const confirm = async () => {
    if (!reason.trim()) {
      setError('Vui lòng nhập lý do hủy đơn');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      onCancelled(await bookingApi.cancel(booking.id, reason.trim()));
      onClose();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      tone="danger"
      title={`Hủy đơn ${booking.bookingCode}?`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Giữ đơn
          </Button>
          <Button variant="danger" onClick={() => void confirm()} disabled={saving}>
            {saving ? 'Đang hủy…' : 'Xác nhận hủy'}
          </Button>
        </>
      }
    >
      <div className="space-y-3">
        <p>
          {deposited
            ? 'Bạn đã đặt cọc. Hủy trước giờ chuyển đủ lâu thì được hoàn đủ cọc; hủy sát giờ thì không được hoàn cọc. Hệ thống tự xác định khi bạn xác nhận.'
            : 'Đơn chưa đặt cọc nên hủy không mất phí.'}
        </p>
        <Field label="Lý do hủy *">
          <textarea
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            rows={3}
            maxLength={500}
            className="w-full rounded-xl border border-slate-200 bg-white p-3 text-sm text-slate-900 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none"
            placeholder="VD: Đổi kế hoạch chuyển nhà"
          />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

/** Chi tiết một đơn của khách (GET /api/v1/bookings/{id}). */
export const BookingDetailView = ({ booking: initial, onRefresh }: { booking: BookingDetailResponse; onRefresh: () => void }) => {
  const { dispatch } = useApp();
  const [booking, setBooking] = useState(initial);
  // Trang tải lại đơn (vd sau khi phản hồi báo giá): nhận bản mới
  useEffect(() => setBooking(initial), [initial]);
  // Tăng khi một phần của trang đổi dữ liệu dùng chung (báo giá, quyết toán, thanh toán) để các phần khác tải lại
  const [version, setVersion] = useState(0);
  const hasSettlement = SETTLEMENT_STATUSES.includes(booking.status);
  const settlement = useApiQuery((sig) => settlementApi.get(booking.id, sig), [booking.id, booking.status, version], hasSettlement);
  const changed = () => {
    setVersion((v) => v + 1);
    onRefresh();
  };
  const [cancelOpen, setCancelOpen] = useState(false);
  const status = BOOKING_STATUS[booking.status];
  const truckOnly = booking.serviceMode === 'TRUCK_ONLY';
  const r = booking.route;
  const canCancel = CUSTOMER_CANCELLABLE.includes(booking.status);

  return (
    <div className="space-y-4">
      <Card className="space-y-3">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">{truckOnly ? 'Chỉ thuê xe' : 'Chuyển nhà trọn gói'}</p>
            <h1 className="text-2xl font-bold tracking-tight text-slate-900 tabular-nums">{booking.bookingCode}</h1>
            <p className="text-xs text-slate-500">Đặt lúc {formatDateTime(booking.createdAt)}</p>
          </div>
          <Badge tone={status.tone}>{status.label}</Badge>
        </div>
        <p className="rounded-xl bg-slate-50 px-3 py-2 text-sm text-slate-600">{status.hint}</p>
        {booking.status === 'CANCELLED' && (
          <Alert tone="danger" title="Đơn đã hủy">
            {booking.cancelReason}
            {booking.cancelMode && <> • {CANCEL_MODE_LABEL[booking.cancelMode]}</>}
            {booking.cancelledAt && <> • {formatDateTime(booking.cancelledAt)}</>}
          </Alert>
        )}
        {canCancel && (
          <div className="flex justify-end">
            <Button variant="secondary" size="sm" icon={XCircle} onClick={() => setCancelOpen(true)}>
              Hủy đơn
            </Button>
          </div>
        )}
      </Card>

      {hasSettlement && (
        <SettlementPanel bookingId={booking.id} bookingStatus={booking.status} settlement={settlement} version={version} onChanged={changed} />
      )}
      {!truckOnly && (booking.status === 'PENDING_PAYMENT_OR_CLAIM' || booking.status === 'COMPLETED') && <ClaimPanel bookingId={booking.id} />}
      {booking.status === 'COMPLETED' && <FeedbackPanel bookingId={booking.id} />}

      <QuotationPanel
        bookingId={booking.id}
        bookingStatus={booking.status}
        settlementPending={hasSettlement && !!settlement.data?.sent && !settlement.data.confirmed}
        version={version}
        onChanged={changed}
      />

      <Section icon={Route} title="Lộ trình & lịch chuyển">
        <div className="flex items-center gap-3 rounded-xl bg-slate-50 px-4 py-3 text-sm">
          <CalendarDays className="size-5 text-slate-500" />
          <div>
            <p className="text-xs text-slate-500">Thời gian bắt đầu mong muốn</p>
            <p className="font-semibold text-slate-900">{formatDateTime(booking.desiredStartAt)}</p>
          </div>
          {r?.estimatedDistanceKm != null && (
            <Badge tone="brand" icon={Route} className="ml-auto">
              ~{r.estimatedDistanceKm} km
            </Badge>
          )}
        </div>
        {r && (
          <ol className="space-y-3 text-sm">
            {[
              { marker: 'A', label: 'Điểm đi', addr: r.pickupAddress, house: r.pickupHouseType, floor: r.pickupFloor, note: r.pickupNote },
              { marker: 'B', label: 'Điểm đến', addr: r.dropoffAddress, house: r.dropoffHouseType, floor: r.dropoffFloor, note: r.dropoffNote },
            ].map((p) => (
              <li key={p.marker} className="flex gap-3">
                <span className={cx('grid size-7 shrink-0 place-items-center rounded-full text-xs font-bold text-white', p.marker === 'A' ? 'bg-slate-900' : 'bg-brand')}>{p.marker}</span>
                <div className="min-w-0">
                  <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">{p.label}</p>
                  <p className="font-semibold text-slate-900">{p.addr}</p>
                  <p className="text-xs text-slate-500">
                    {HOUSE_TYPE_LABEL[p.house]} • khiêng bộ {p.floor} tầng{p.note && <> • {p.note}</>}
                  </p>
                </div>
              </li>
            ))}
          </ol>
        )}
        {r?.outOfServiceArea && <Alert tone="warning" title="Ngoài bán kính phục vụ">Báo giá có phí ngoài vùng.</Alert>}
      </Section>

      <Section icon={Layers} title="Dịch vụ">
        {truckOnly && (
          <div className="flex flex-wrap gap-1.5">
            {booking.vehicles.map((v) => (
              <Badge key={v.id} tone="brand" icon={Truck}>
                {v.vehicleTypeName} ×{v.quantity}
              </Badge>
            ))}
            {booking.rentalHours != null && <Badge tone="neutral">Thuê {String(booking.rentalHours).replace('.', ',')} giờ</Badge>}
          </div>
        )}
        {booking.services.length > 0 ? (
          <ul className="divide-y divide-slate-100 text-sm">
            {booking.services.map((s) => (
              <li key={s.id} className="flex justify-between gap-3 py-2">
                <span className="text-slate-700">{s.serviceName}</span>
                <span className="font-semibold tabular-nums text-slate-900">
                  {s.quantity} {s.unit}
                </span>
              </li>
            ))}
          </ul>
        ) : (
          <p className="text-sm text-slate-500">{truckOnly ? 'Không mua kèm vật tư.' : 'Không chọn tiện ích bổ sung.'}</p>
        )}
        {truckOnly && booking.priceEstimate && (
          <div className="border-t border-slate-100 pt-3">
            <PriceBreakdown result={booking.priceEstimate} />
          </div>
        )}
        {!truckOnly && booking.finalAmount == null && <p className="text-xs text-slate-500">Báo giá chi tiết gửi bạn sau khi khảo sát.</p>}
        {booking.finalAmount != null && <KeyValue label="Giá chốt theo báo giá" value={formatVND(booking.finalAmount)} strong />}
      </Section>

      {!truckOnly && <SurveyPanel bookingId={booking.id} desiredStartAt={booking.desiredStartAt} />}

      <Section icon={User} title="Người liên hệ">
        <div className="grid gap-2 text-sm sm:grid-cols-2">
          <p className="flex items-center gap-2">
            <User className="size-4 text-slate-400" /> {booking.contactName}
          </p>
          <p className="flex items-center gap-2 tabular-nums">
            <Phone className="size-4 text-slate-400" /> {booking.contactPhone}
          </p>
        </div>
        {booking.note && <p className="whitespace-pre-line rounded-xl border border-slate-200 px-3 py-2 text-xs text-slate-600">{booking.note}</p>}
      </Section>

      {booking.auditLogs.length > 0 && (
        <Section icon={History} title="Nhật ký đơn">
          <ol className="relative space-y-3 pl-5">
            <span aria-hidden className="absolute top-1.5 bottom-1.5 left-[5px] w-px bg-slate-200" />
            {[...booking.auditLogs].reverse().map((l) => (
              <li key={l.id} className="relative text-sm">
                <span className="absolute top-1.5 -left-5 size-2.5 rounded-full bg-slate-300 ring-4 ring-white" />
                <p className="text-slate-800">{l.detail ? auditDetail(l.detail) : auditTitle(l.action)}</p>
                <p className="text-xs text-slate-400 tabular-nums">
                  {formatDateTime(l.createdAt)}
                  {l.actorName && <> • {l.actorName}</>}
                </p>
              </li>
            ))}
          </ol>
        </Section>
      )}

      <CancelModal
        key={String(cancelOpen)}
        booking={booking}
        open={cancelOpen}
        onClose={() => setCancelOpen(false)}
        onCancelled={(b) => {
          setBooking(b);
          dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã hủy đơn ${b.bookingCode}` });
        }}
      />
    </div>
  );
};
