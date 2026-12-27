import { useState } from 'react';
import { UserX } from 'lucide-react';
import { Button, Field, Input, Modal } from '@/components/ui';
import { clearDraft } from '@/features/staff/surveyDraft';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { failSurvey, surveyRefOf } from '@/services/store/staffBridge';
import type { Order } from '@/types';

const REASONS = ['Khách vắng nhà', 'Gọi không liên lạc được', 'Không vào được nhà', 'Khách xin hẹn ngày khác'];

/** Báo không khảo sát được: đơn về lại hàng chờ của Điều phối để hẹn ngày khác. */
export const FailSurveyButton = ({ order }: { order: Order }) => {
  const { dispatch, reload } = useApp();
  const [open, setOpen] = useState(false);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  if (!surveyRefOf(order.id)) return null;

  const send = async () => {
    setBusy(true);
    try {
      await failSurvey(order.id, reason.trim());
      clearDraft(order.id);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã báo Điều phối hẹn lại lịch khảo sát ${order.id}.` });
      setOpen(false);
      await reload?.();
    } catch (e) {
      dispatch({ type: 'PUSH_TOAST', tone: 'danger', message: errorMessage(e) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <button type="button" onClick={() => setOpen(true)} className="mt-2 inline-flex h-10 items-center gap-2 text-sm font-semibold text-slate-500 hover:text-rose-600">
        <UserX className="size-4" /> Không khảo sát được
      </button>
      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title="Không khảo sát được"
        footer={
          <>
            <Button variant="secondary" onClick={() => setOpen(false)}>
              Đóng
            </Button>
            <Button variant="danger" disabled={busy || !reason.trim()} onClick={() => void send()}>
              {busy ? 'Đang gửi…' : 'Báo Điều phối'}
            </Button>
          </>
        }
      >
        <p className="mb-3 text-sm text-slate-600">Lịch này kết thúc và Điều phối hẹn lại ngày khác với khách.</p>
        <div className="mb-3 flex flex-wrap gap-1.5">
          {REASONS.map((r) => (
            <button key={r} type="button" onClick={() => setReason(r)} className="rounded-full border border-slate-200 px-3 py-1.5 text-xs font-semibold text-slate-600 hover:border-slate-300">
              {r}
            </button>
          ))}
        </div>
        <Field label="Lý do *">
          <Input value={reason} onChange={(e) => setReason(e.target.value)} placeholder="VD: Khách vắng nhà, gọi 2 lần không nghe máy" />
        </Field>
      </Modal>
    </>
  );
};
