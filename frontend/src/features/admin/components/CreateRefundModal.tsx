import { useState } from 'react';
import { Search } from 'lucide-react';
import { Alert, Badge, Button, Field, Input, KeyValue, Modal, Select } from '@/components/ui';
import { managementBookingApi, managementPaymentApi, type ManagedPayment } from '@/features/coordinator/services/coordinatorApi';
import { BOOKING_STATUS } from '@/features/customer/bookings/status';
import type { BookingSummaryResponse, PaymentMethod } from '@/features/customer/services/types';
import { refundReasonLabel } from '@/features/payments/refund';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';

const MIN_AMOUNT = 1000;

const BookingPicker = ({ onPick }: { onPick: (b: BookingSummaryResponse) => void }) => {
  const [text, setText] = useState('');
  const code = useDebounced(text.trim().replace(/^#/, ''));
  const found = useApiQuery((s) => managementBookingApi.list({ bookingCode: code, size: 6, sort: 'createdAt,desc' }, s), [code], code.length >= 3);
  const items = code.length >= 3 ? (found.data?.items ?? []) : [];
  return (
    <div className="space-y-2">
      <Field label="Mã đơn" hint="Nhập từ 3 ký tự rồi chọn đơn bên dưới.">
        <div className="relative">
          <Search className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-slate-400" />
          <Input autoFocus value={text} onChange={(e) => setText(e.target.value)} className="pl-10" />
        </div>
      </Field>
      {found.error != null && <Alert tone="danger" title={errorMessage(found.error)} />}
      {items.length > 0 && (
        <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
          {items.map((b) => (
            <li key={b.id}>
              <button type="button" onClick={() => onPick(b)} className="flex w-full items-center gap-3 px-3 py-2.5 text-left hover:bg-slate-50">
                <span className="min-w-0 flex-1">
                  <span className="block font-semibold text-slate-900 tabular-nums">#{b.bookingCode}</span>
                  <span className="block truncate text-xs text-slate-500">{b.contactName}</span>
                </span>
                <Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>
              </button>
            </li>
          ))}
        </ul>
      )}
      {code.length >= 3 && found.data && !found.loading && items.length === 0 && <p className="text-xs text-slate-500">Không có đơn nào khớp mã này.</p>}
    </div>
  );
};

/**
 * Ghi nhận khoản đã trả lại khách mà hệ thống không tự lập phiếu. Backend ghi thẳng là đã chuyển,
 * nên chỉ lập sau khi tiền đã ra khỏi tài khoản. Mức tối đa do backend tính và chặn.
 */
export const CreateRefundModal = ({ pending, onClose }: { pending: ManagedPayment[]; onClose: (message?: string) => void }) => {
  const [booking, setBooking] = useState<BookingSummaryResponse | null>(null);
  const [amount, setAmount] = useState('');
  const [method, setMethod] = useState<PaymentMethod>('BANK_TRANSFER');
  const [note, setNote] = useState('');
  const [tried, setTried] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const money = useApiQuery((s) => managementPaymentApi.collected(booking!.id, s), [booking?.id], !!booking);
  const collected = booking && money.data?.bookingId === booking.id ? money.data : null;
  const waiting = pending.filter((p) => p.bookingId === booking?.id);

  const value = Number(amount);
  const amountError = Number.isInteger(value) && value >= MIN_AMOUNT ? null : `Nhập số tiền từ ${formatVND(MIN_AMOUNT)}`;
  const noteError = note.trim() ? null : 'Nhập lý do hoàn';

  const submit = async () => {
    setTried(true);
    if (!booking || amountError || noteError) return;
    setSaving(true);
    setError(null);
    try {
      await managementPaymentApi.createRefund({ bookingId: booking.id, paymentMethod: method, amount: value, note });
      onClose(`Đã ghi nhận hoàn ${formatVND(value)} cho đơn #${booking.bookingCode}`);
    } catch (e) {
      setError(errorMessage(e));
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      onClose={() => onClose()}
      title="Lập phiếu hoàn tiền"
      footer={
        <>
          <Button variant="secondary" disabled={saving} onClick={() => onClose()}>
            Quay lại
          </Button>
          <Button variant="success" disabled={saving || !booking} onClick={() => void submit()}>
            {saving ? 'Đang lưu…' : 'Ghi nhận đã hoàn'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <Alert tone="info" title="Chỉ lập khi đã trả tiền cho khách">
          Phiếu được ghi là đã chuyển ngay, không nằm ở danh sách chờ. Hoàn cọc khi hủy đơn, bồi thường và tiền thừa đã có phiếu tự lập.
        </Alert>
        {!booking ? (
          <BookingPicker onPick={setBooking} />
        ) : (
          <>
            <div className="rounded-xl bg-slate-50 px-4 py-3">
              <div className="flex items-center justify-between gap-3">
                <p className="font-semibold text-slate-900 tabular-nums">
                  #{booking.bookingCode} <span className="font-normal text-slate-500">· {booking.contactName}</span>
                </p>
                <button
                  type="button"
                  disabled={saving}
                  className="text-xs font-semibold text-brand hover:underline"
                  onClick={() => {
                    setBooking(null);
                    setError(null);
                  }}
                >
                  Đổi đơn
                </button>
              </div>
              {collected && (
                <div className="mt-1">
                  <KeyValue label="Khách đã trả" value={formatVND(Number(collected.totalPaid))} />
                  <KeyValue label="Đã hoàn" value={formatVND(Number(collected.refunded))} />
                </div>
              )}
              {money.error != null && <p className="mt-1 text-xs text-rose-600">{errorMessage(money.error)}</p>}
            </div>
            {waiting.length > 0 && (
              <Alert tone="warning" title="Đơn này đang có phiếu chờ chuyển">
                {waiting.map((p) => `${refundReasonLabel(p.refundReason)} ${formatVND(Number(p.amount))}`).join(', ')}. Nếu bạn vừa chuyển khoản này thì bấm “Đã chuyển” ở danh sách, đừng lập phiếu mới.
              </Alert>
            )}
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Số tiền đã hoàn" error={tried ? amountError : null} hint={value > 0 ? formatVND(value) : undefined}>
                <Input type="number" min={MIN_AMOUNT} step={1000} value={amount} invalid={tried && !!amountError} onChange={(e) => setAmount(e.target.value)} />
              </Field>
              <Field label="Hình thức">
                <Select value={method} onChange={(e) => setMethod(e.target.value as PaymentMethod)}>
                  <option value="BANK_TRANSFER">Chuyển khoản</option>
                  <option value="CASH">Tiền mặt</option>
                </Select>
              </Field>
            </div>
            <Field label="Lý do" error={tried ? noteError : null}>
              <Input value={note} maxLength={500} invalid={tried && !!noteError} onChange={(e) => setNote(e.target.value)} placeholder="VD: Giảm giá sau chuyến do đến trễ, mã GD FT2612…" />
            </Field>
          </>
        )}
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};
