import { useState } from 'react';
import { Loader2, XCircle } from 'lucide-react';
import { Alert, Button, cx, Field, Modal } from '@/components/ui';
import { managementBookingApi, managementPaymentApi, type CancelPreview } from '@/features/coordinator/services/coordinatorApi';
import type { CancelCause } from '@/features/coordinator/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { orderRefs } from '@/services/store/apiBridge';
import type { Order } from '@/types';

const CAUSES: { id: CancelCause; label: string; hint: string }[] = [
  { id: 'CUSTOMER_REQUEST', label: 'Khách yêu cầu hủy', hint: 'Khách gọi nhờ hủy, xử lý cọc như khách tự hủy.' },
  { id: 'CUSTOMER_FAULT', label: 'Khách khai sai', hint: 'Thực tế khác lời khai, khách không đồng ý giá mới.' },
  { id: 'COMPANY', label: 'Công ty hủy', hint: 'Hết xe, hỏng xe, thiếu người... lỗi phía công ty.' },
];

/** Khai sai chỉ tính khi khách tự khai qua ảnh / video call; nhân viên đo tận nơi hoặc đơn thuê xe thì không. */
const faultBlockedReason = (order: Order): string | null =>
  order.surveyMethod === 'ON_SITE'
    ? 'Nhân viên đã khảo sát tận nơi nên không tính là khách khai sai.'
    : !order.surveyMethod || order.bookingDetails?.serviceMode === 'TRUCK_ONLY'
      ? 'Đơn chưa có khảo sát qua ảnh hoặc video call.'
      : null;

const moneyText = (o: CancelPreview['options'][number]) => {
  if (o.cancelMode === null) return 'Chưa cọc, hủy miễn phí.';
  if (o.kept === 0) return `Hoàn khách ${formatVND(o.refund)}.`;
  if (o.refund === 0) return `Giữ toàn bộ cọc ${formatVND(o.kept)}, không hoàn.`;
  return `Hoàn khách ${formatVND(o.refund)}, giữ ${formatVND(o.kept)}.`;
};

/** Điều phối / Admin hủy đơn: chọn nguyên nhân, thấy trước tiền cọc xử lý thế nào rồi mới hủy. */
export const CancelOrderDialog = ({ order, onClose }: { order: Order; onClose: () => void }) => {
  const { dispatch, reload } = useApp();
  const bookingId = orderRefs.get(order.id)?.bookingId ?? 0;
  const preview = useApiQuery((s) => managementPaymentApi.cancelPreview(bookingId, s), [bookingId], bookingId > 0);
  const [cause, setCause] = useState<CancelCause | null>(null);
  const [reason, setReason] = useState('');
  const [tried, setTried] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const faultBlocked = faultBlockedReason(order);
  const options = preview.data?.options.map((o) => ({ ...o, refund: Number(o.refund), kept: Number(o.kept) })) ?? [];

  const submit = async () => {
    setTried(true);
    if (!cause || !reason.trim()) return;
    setSaving(true);
    setError(null);
    try {
      await managementBookingApi.cancel(bookingId, reason, cause);
      const refund = options.find((o) => o.cause === cause)?.refund ?? 0;
      dispatch({
        type: 'PUSH_TOAST',
        tone: 'success',
        message: refund > 0 ? `Đã hủy đơn ${order.id}. Khoản hoàn ${formatVND(refund)} chờ Admin chuyển.` : `Đã hủy đơn ${order.id}.`,
      });
      void reload?.();
      onClose();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      tone="danger"
      size="lg"
      onClose={onClose}
      title={`Hủy đơn #${order.id}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={saving}>
            Giữ đơn
          </Button>
          <Button variant="danger" icon={saving ? Loader2 : XCircle} disabled={saving || !preview.data} onClick={() => void submit()}>
            {saving ? 'Đang hủy…' : 'Hủy đơn'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        {preview.data && Number(preview.data.depositPaid) > 0 && (
          <p>
            Khách đã cọc <b className="text-slate-900 tabular-nums">{formatVND(Number(preview.data.depositPaid))}</b>. Nguyên nhân hủy quyết định số tiền hoàn.
          </p>
        )}
        {preview.error ? (
          <Alert tone="danger" title="Chưa tính được tiền cọc" action={<Button size="sm" variant="secondary" onClick={preview.reload}>Thử lại</Button>}>
            {errorMessage(preview.error)}
          </Alert>
        ) : !preview.data ? (
          <p className="flex items-center gap-2 text-slate-500">
            <Loader2 className="size-4 animate-spin" /> Đang tính tiền cọc…
          </p>
        ) : (
          <fieldset className="space-y-2">
            <legend className="mb-1.5 text-[13px] font-semibold text-slate-700">Nguyên nhân hủy</legend>
            {CAUSES.map((c) => {
              const blocked = c.id === 'CUSTOMER_FAULT' ? faultBlocked : null;
              const option = options.find((o) => o.cause === c.id);
              const late = c.id === 'CUSTOMER_REQUEST' && option?.cancelMode === 'FORFEIT';
              return (
                <label
                  key={c.id}
                  className={cx(
                    'flex gap-3 rounded-xl border p-3',
                    blocked ? 'cursor-not-allowed border-slate-200 bg-slate-50 opacity-70' : 'cursor-pointer',
                    cause === c.id ? 'border-brand bg-brand/5' : 'border-slate-200',
                  )}
                >
                  <input type="radio" name="cause" className="mt-1 accent-brand" checked={cause === c.id} disabled={!!blocked} onChange={() => setCause(c.id)} />
                  <span>
                    <span className="block font-semibold text-slate-900">{c.label}</span>
                    <span className="block text-xs text-slate-500">{blocked ?? c.hint}</span>
                    {!blocked && option && (
                      <span className="mt-1 block font-medium text-slate-800 tabular-nums">
                        {moneyText(option)}
                        {late && ` Còn dưới ${preview.data!.lockHours} giờ tới giờ đi.`}
                      </span>
                    )}
                  </span>
                </label>
              );
            })}
            {tried && !cause && <p className="text-xs font-medium text-rose-600">Chọn nguyên nhân hủy</p>}
          </fieldset>
        )}
        <Field label="Lý do (khách đọc được)" error={tried && !reason.trim() ? 'Nhập lý do hủy' : null}>
          <textarea
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            rows={3}
            maxLength={500}
            placeholder="VD: Xe gặp sự cố, không còn xe thay trong ngày"
            className="w-full rounded-xl border border-slate-200 p-3 text-base focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none sm:text-sm"
          />
        </Field>
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};
