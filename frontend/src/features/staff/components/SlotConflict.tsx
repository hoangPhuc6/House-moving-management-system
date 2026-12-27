import { useState } from 'react';
import { CalendarClock, Loader2 } from 'lucide-react';
import { Alert, Button, cx, Field, Input, Modal } from '@/components/ui';
import { isValidStartTime, LAST_START_TIME, OPEN_TIME } from '@/constants/resources';
import { shortDate, weekdayOf } from '@/features/order/surveyStage';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { SlotCheck } from '@/features/staff/services/types';
import { useSlotCheck } from '@/features/staff/useSlotCheck';
import { addDaysISO, todayLocalISO } from '@/services/downtime';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { surveyRefOf } from '@/services/store/staffBridge';
import type { Order, SurveyInput } from '@/types';

/** Giờ muốn đổi sang; time trống = chưa chọn. */
export interface MoveTarget {
  date: string;
  time: string;
}

const MIN_REASON = 5;

const TimeChips = ({ times, value, onPick }: { times: string[]; value?: string; onPick: (t: string) => void }) => (
  <div className="flex flex-wrap gap-1.5">
    {times.map((t) => (
      <button
        key={t}
        type="button"
        onClick={() => onPick(t)}
        aria-pressed={t === value}
        className={cx(
          'h-9 rounded-lg px-3 text-sm font-semibold tabular-nums ring-1 ring-inset',
          t === value ? 'bg-brand text-white ring-brand' : 'bg-white text-emerald-700 ring-emerald-200 hover:bg-emerald-50',
        )}
      >
        {t}
      </button>
    ))}
  </div>
);

/** Cảnh báo đỏ khi giờ khách chọn không còn đủ xe hoặc người. Đủ thì không hiện gì. */
export const SlotConflictAlert = ({ order, check, onMove, className }: { order: Order; check: SlotCheck | null; onMove: (t: MoveTarget) => void; className?: string }) => {
  if (!check || check.shortages.length === 0) return null;
  const sameDay = check.date === order.scheduledDate ? check.freeStartTimes : [];
  return (
    <Alert tone="danger" title={`Trùng lịch: ${order.timeSlot.slice(0, 5)} ${weekdayOf(order.scheduledDate)} ${shortDate(order.scheduledDate)} không đủ xe hoặc người`} className={className}>
      <p>Còn thiếu: {check.shortages.join('; ')}.</p>
      <p className="mt-1">Hỏi khách đổi giờ đi, hoặc đổi loại xe / số người ở phần đề xuất. Còn thiếu thì chưa gửi được báo giá.</p>
      {sameDay.length > 0 ? (
        <div className="mt-2.5">
          <p className="mb-1.5 font-semibold">Giờ còn trống cùng ngày:</p>
          <TimeChips times={sameDay} onPick={(time) => onMove({ date: order.scheduledDate, time })} />
        </div>
      ) : (
        <p className="mt-1 font-semibold">Cả ngày này không còn giờ nào đủ, hỏi khách chọn ngày khác.</p>
      )}
      <Button size="sm" variant="danger" icon={CalendarClock} className="mt-3" onClick={() => onMove({ date: order.scheduledDate, time: '' })}>
        Đổi giờ đi
      </Button>
    </Alert>
  );
};

/** Người khảo sát đổi giờ đi sau khi khách đồng ý: chọn ngày, chọn một giờ còn trống, ghi lý do. */
export const ChangeMovingTimeModal = ({ order, proposal, target, onClose }: { order: Order; proposal: SurveyInput; target: MoveTarget; onClose: () => void }) => {
  const { dispatch, reload } = useApp();
  const [date, setDate] = useState(target.date);
  const [time, setTime] = useState(target.time);
  const [reason, setReason] = useState('Khách đồng ý đổi giờ vì giờ cũ hết xe');
  const [saving, setSaving] = useState(false);
  const [failed, setFailed] = useState<string | null>(null);
  const { data, error, loading } = useSlotCheck(order, proposal, date, !!date);
  const slots = data?.date === date ? data.freeStartTimes : null;
  const same = date === order.scheduledDate && time === order.timeSlot.slice(0, 5);
  // Giờ lẻ (VD 08:30) nhập tay được, nhưng hệ thống chỉ liệt kê giờ chẵn nên chưa biết còn xe không
  const unlisted = isValidStartTime(time) && slots !== null && !slots.includes(time);
  const ok = !!date && isValidStartTime(time) && !same && reason.trim().length >= MIN_REASON;

  const save = async () => {
    setSaving(true);
    setFailed(null);
    try {
      await surveyorApi.changeMovingTime(surveyRefOf(order.id)!.surveyId, `${date}T${time}:00`, reason);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã đổi giờ đi ${order.id} sang ${time} ngày ${date.split('-').reverse().join('/')}.` });
      await reload?.();
      onClose();
    } catch (e) {
      setFailed(errorMessage(e));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Modal
      open
      onClose={onClose}
      title={`Đổi giờ đi #${order.id}`}
      footer={
        <>
          <Button variant="secondary" disabled={saving} onClick={onClose}>
            Đóng
          </Button>
          <Button icon={CalendarClock} disabled={!ok || saving} onClick={() => void save()}>
            {saving ? 'Đang lưu…' : 'Lưu giờ mới'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <p className="text-sm text-slate-600">
          Hỏi khách trước khi đổi. Giờ hiện tại: <b className="tabular-nums">{order.timeSlot.slice(0, 5)}</b> ngày{' '}
          <b className="tabular-nums">{order.scheduledDate.split('-').reverse().join('/')}</b>.
        </p>
        <Field label="Ngày đi mới">
          <Input
            type="date"
            min={addDaysISO(todayLocalISO(), 1)}
            value={date}
            onChange={(e) => {
              setDate(e.target.value);
              setTime('');
            }}
            className="tabular-nums"
          />
        </Field>
        <div>
          <p className="mb-1.5 text-[13px] font-semibold text-slate-700">Giờ còn đủ xe và người</p>
          {error != null ? (
            <p className="text-sm text-rose-600">{errorMessage(error)}</p>
          ) : slots === null ? (
            <p className="flex items-center gap-2 text-sm text-slate-500">{loading && <Loader2 className="size-4 animate-spin" />} Đang tìm giờ trống…</p>
          ) : slots.length === 0 ? (
            <p className="text-sm text-rose-600">Ngày này không còn giờ nào đủ. Chọn ngày khác.</p>
          ) : (
            <TimeChips times={slots} value={time} onPick={setTime} />
          )}
        </div>
        <Field label="Hoặc nhập giờ khác" hint={`Từ ${OPEN_TIME} đến ${LAST_START_TIME}.`}>
          <Input type="time" min={OPEN_TIME} max={LAST_START_TIME} step={900} value={time} onChange={(e) => setTime(e.target.value)} className="tabular-nums" />
        </Field>
        {unlisted && !same && (
          <Alert tone="warning" title={time.endsWith(':00') ? 'Giờ này không đủ xe hoặc người' : 'Chưa kiểm được giờ lẻ này'}>
            {time.endsWith(':00') ? 'Đổi sang giờ này thì vẫn chưa gửi được báo giá.' : 'Lưu xong màn hình khảo sát sẽ báo nếu giờ này còn thiếu xe hoặc người.'}
          </Alert>
        )}
        <Field label="Lý do" hint={`Khách thấy lý do này trong nhật ký đơn. Ít nhất ${MIN_REASON} ký tự.`}>
          <Input value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} />
        </Field>
        {failed && <Alert tone="danger" title={failed} />}
      </div>
    </Modal>
  );
};
