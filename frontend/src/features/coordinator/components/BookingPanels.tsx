/** Các phần dùng chung của trang chi tiết đơn phía Điều phối: hủy đơn, thẻ báo giá, nhật ký. */
import { useState } from 'react';
import { Ban, History } from 'lucide-react';
import { Alert, Badge, Button, Card, CardHeader, cx, Field, Input, Modal, Select } from '@/components/ui';
import { managementBookingApi } from '@/features/coordinator/services/coordinatorApi';
import type { CancelCause } from '@/features/coordinator/services/types';
import { QUOTE_STATUS, QuoteBody, QuoteMeta } from '@/features/customer/bookings/QuotationPanel';
import { BOOKING_STATUS, CANCEL_MODE_LABEL, formatDateTime } from '@/features/customer/bookings/status';
import type { ActorRole, BookingDetailResponse, BookingStatus, Quotation } from '@/features/customer/services/types';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';

/** Hủy được tới hết IN_TRANSIT (backend trả 4002 với trạng thái khác). */
export const CANCELLABLE: BookingStatus[] = ['NEW_PENDING_SURVEY', 'PENDING_REVIEW', 'SURVEYED_PENDING_CONFIRM', 'QUOTED_PENDING_SCHEDULE', 'ASSIGNED', 'IN_TRANSIT'];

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

export const CancelModal = ({ booking, onClose, onDone }: { booking: BookingDetailResponse; onClose: () => void; onDone: () => void }) => {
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

export const QuoteCard = ({ q, effective }: { q: Quotation; effective: boolean }) => (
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

export const AuditLog = ({ booking }: { booking: BookingDetailResponse }) => {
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
