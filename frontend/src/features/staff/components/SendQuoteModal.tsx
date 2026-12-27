import { Loader2, Send } from 'lucide-react';
import { Alert, Button, Modal } from '@/components/ui';
import { type MoveTarget, SlotConflictAlert } from '@/features/staff/components/SlotConflict';
import { useSlotCheck } from '@/features/staff/useSlotCheck';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { previewSurveyQuote } from '@/services/store/staffBridge';
import type { AppAction, Order } from '@/types';

/** Người khảo sát xem đúng báo giá khách sắp nhận rồi mới gửi. Giá do backend tính, cùng công thức lúc lưu. */
export const SendQuoteModal = ({
  order,
  report,
  onClose,
  onSend,
  onMove,
}: {
  order: Order;
  report: Extract<AppAction, { type: 'SUBMIT_SURVEY_REPORT' }>;
  onClose: () => void;
  onSend: () => void;
  onMove: (t: MoveTarget) => void;
}) => {
  const { data, error, reload } = useApiQuery((s) => previewSurveyQuote(order.id, report.proposal, report.items, s), [order.id, report]);
  // Hỏi lại ngay lúc gửi: đơn khác có thể vừa cọc trong lúc khảo sát
  const slot = useSlotCheck(order, report.proposal);
  const conflict = (slot.data?.shortages.length ?? 0) > 0;
  return (
    <Modal
      open
      onClose={onClose}
      title={`Xem trước báo giá gửi ${order.customerName}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Sửa lại
          </Button>
          <Button icon={Send} disabled={!data || conflict || (slot.loading && !slot.data)} onClick={onSend}>
            Gửi báo giá cho khách
          </Button>
        </>
      }
    >
      <SlotConflictAlert order={order} check={slot.data} onMove={onMove} className="mb-4" />
      {error != null && (
        <Alert tone="danger" title="Chưa tính được giá" action={<Button size="sm" variant="secondary" onClick={reload}>Thử lại</Button>}>
          {errorMessage(error)}
        </Alert>
      )}
      {!data && error == null && (
        <p className="flex items-center gap-2 py-6 text-sm text-slate-500">
          <Loader2 className="size-4 animate-spin" /> Đang tính giá…
        </p>
      )}
      {data && (
        <div className="text-sm">
          <ul className="divide-y divide-slate-100">
            {data.lines.map((l, i) => (
              <li key={i} className="flex justify-between gap-4 py-2">
                <span className="min-w-0 text-slate-700">
                  {l.itemName}{' '}
                  <span className="text-slate-400 tabular-nums">
                    · {Number(l.quantity)} {l.unit} × {formatVND(Number(l.unitPrice))}
                  </span>
                </span>
                <span className="shrink-0 font-semibold tabular-nums">{formatVND(Number(l.lineAmount))}</span>
              </li>
            ))}
          </ul>
          <p className="mt-2 flex justify-between border-t border-slate-200 pt-3 text-base font-bold text-slate-900">
            <span>Tổng</span>
            <span className="tabular-nums">{formatVND(Number(data.amount))}</span>
          </p>
          <p className="mt-1 flex justify-between text-slate-600">
            <span>Khách cần cọc</span>
            <span className="font-semibold tabular-nums">{formatVND(Number(data.depositRequired))}</span>
          </p>
          <p className="mt-3 text-xs text-slate-500">Khách có voucher thì hệ thống trừ thêm khi gửi. Gửi xong danh sách đồ và ảnh khảo sát được khóa; cần sửa giá thì nhờ Điều phối báo giá lại.</p>
        </div>
      )}
    </Modal>
  );
};
