import { useState } from 'react';
import { Hourglass, Phone, UserCheck } from 'lucide-react';
import { Button, Card, CardHeader, Field, Modal } from '@/components/ui';
import { matches } from '@/features/admin/utils';
import { formatTime } from '@/services/format';
import { errorMessage, http } from '@/services/httpClient';
import { orderRefs } from '@/services/store/apiBridge';
import { useApp } from '@/services/store/AppStore';
import type { Order } from '@/types';

const MIN_REASON = 10;

const sentAt = (o: Order) => Math.max(0, ...o.auditLog.filter((l) => l.action === 'SETTLEMENT_SENT').map((l) => l.timestamp));

/**
 * Đơn đã giao xong, Trưởng nhóm đã gửi quyết toán mà khách chưa bấm xác nhận. Khách không vào được web thì
 * Admin gọi khách rồi xác nhận thay, bắt buộc ghi lý do; không có bước này đơn kẹt ở "Đang vận chuyển".
 */
export const AwaitingHandoverCard = ({ orders, query }: { orders: Order[]; query: string }) => {
  const { dispatch, reload } = useApp();
  const [target, setTarget] = useState<Order | null>(null);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);

  const waiting = orders
    .filter((o) => o.status === 'IN_TRANSIT' && o.fieldStage === 'ARRIVED' && sentAt(o) > 0 && matches(query, o.id, o.customerName, o.phone))
    .sort((a, b) => sentAt(a) - sentAt(b));
  if (waiting.length === 0) return null;

  const confirm = async () => {
    const bookingId = target && orderRefs.get(target.id)?.bookingId;
    if (!target || !bookingId) return;
    setBusy(true);
    try {
      await http.post(`/api/v1/admin/bookings/${bookingId}/settlement/confirm`, { reason: reason.trim() });
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã xác nhận quyết toán ${target.id} thay khách.` });
      setTarget(null);
      await reload?.();
    } catch (e) {
      dispatch({ type: 'PUSH_TOAST', tone: 'danger', message: errorMessage(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <Card className="mb-4" padded={false}>
      <div className="p-6 pb-4">
        <CardHeader title={`Chờ khách xác nhận bàn giao (${waiting.length})`} icon={Hourglass} subtitle="Đội đã gửi quyết toán. Khách xác nhận xong mới thu tiền cuối và tính hạn khiếu nại" />
      </div>
      <ul className="divide-y divide-slate-100 border-t border-slate-100">
        {waiting.map((o) => (
          <li key={o.id} className="flex flex-wrap items-center gap-3 px-6 py-3.5 text-sm">
            <div className="min-w-0 flex-1">
              <p className="font-semibold tabular-nums">#{o.id}</p>
              <p className="text-xs text-slate-500">
                {o.customerName} · gửi quyết toán <span className="tabular-nums">{formatTime(sentAt(o))}</span>
              </p>
            </div>
            <a href={`tel:${o.phone.replace(/[^\d+]/g, '')}`} className="inline-flex h-9 items-center gap-1.5 rounded-xl border border-slate-200 px-3 font-semibold text-slate-700 tabular-nums hover:border-slate-300">
              <Phone className="size-4" /> {o.phone}
            </a>
            <Button
              size="sm"
              variant="secondary"
              icon={UserCheck}
              onClick={() => {
                setReason('');
                setTarget(o);
              }}
            >
              Xác nhận thay khách
            </Button>
          </li>
        ))}
      </ul>
      <Modal
        open={target !== null}
        onClose={() => setTarget(null)}
        tone="warning"
        title={`Xác nhận quyết toán thay khách #${target?.id ?? ''}`}
        footer={
          <>
            <Button variant="secondary" onClick={() => setTarget(null)}>
              Đóng
            </Button>
            <Button icon={UserCheck} disabled={busy || reason.trim().length < MIN_REASON} onClick={() => void confirm()}>
              {busy ? 'Đang lưu…' : 'Xác nhận thay'}
            </Button>
          </>
        }
      >
        <p className="mb-3 text-sm text-slate-600">
          Chỉ dùng khi khách đã nhận đủ đồ và đồng ý số tiền nhưng không vào được web. Khoản quyết toán đang chờ được chấp nhận luôn và hạn khiếu nại tính từ lúc này.
        </p>
        <Field label="Lý do *" hint={`Ghi vào nhật ký đơn, khách xem được. Ít nhất ${MIN_REASON} ký tự.`}>
          <textarea
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            rows={3}
            maxLength={500}
            placeholder="VD: Khách đã ký biên bản giấy, điện thoại hỏng nên nhờ xác nhận giúp"
            className="w-full rounded-xl border border-slate-200 p-3 text-base focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none sm:text-sm"
          />
        </Field>
      </Modal>
    </Card>
  );
};
