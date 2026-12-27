import { useState } from 'react';
import { CalendarClock } from 'lucide-react';
import { Alert, Button, Field, Input, Modal } from '@/components/ui';
import { isValidStartTime, orderShift, toStartTime } from '@/constants/resources';
import { slotOf, useWindowAvailability } from '@/features/coordinator/useSlotAvailability';
import { scheduleApi } from '@/features/coordinator/services/coordinatorApi';
import { StartTimePicker } from '@/features/customer/components/StartTimePicker';
import { useApiQuery } from '@/hooks/useApiQuery';
import { todayLocalISO } from '@/services/downtime';
import { orderRefs } from '@/services/store/apiBridge';
import { useApp } from '@/services/store/AppStore';
import type { Order } from '@/types';

/** Đơn còn đổi được giờ đi: từ lúc đặt tới trước khi đội bắt đầu. */
export const canReschedule = (o: Order): boolean =>
  ['NEW_PENDING_SURVEY', 'SURVEYED_PENDING_CONFIRM', 'QUOTED_PENDING_SCHEDULE', 'ASSIGNED'].includes(o.status) && o.fieldStage === 'NOT_STARTED';

const MIN_REASON = 5;

/** Điều phối đổi giờ đi sau khi đã chốt với khách, kể cả khi sát giờ hoặc giờ cũ đã qua. */
export const RescheduleButton = ({ order }: { order: Order }) => {
  const { dispatch } = useApp();
  const [open, setOpen] = useState(false);
  const [date, setDate] = useState(order.scheduledDate);
  const [time, setTime] = useState(() => toStartTime(order.timeSlot));
  const [reason, setReason] = useState('');

  const timeOk = isValidStartTime(time) && !!date;
  const next = { scheduledDate: date, timeSlot: time, estimatedHours: order.estimatedHours };
  const past = timeOk && new Date(`${date}T${time}:00`).getTime() <= Date.now();
  const same = date === order.scheduledDate && time === toStartTime(order.timeSlot);
  const error = !timeOk ? 'Chọn ngày và giờ đi mới' : past ? 'Giờ mới phải ở tương lai' : same ? 'Chọn giờ khác giờ hiện tại' : null;

  // Báo trước đội đang xếp còn rảnh ở giờ mới không, để Điều phối biết có phải xếp lại.
  const window = open && !error && order.crewIds.length > 0 ? slotOf(next) : null;
  const slot = useWindowAvailability(window, orderRefs.get(order.id)?.scheduleId);
  const teamBusy = window !== null && slot.known && (order.vehicleIds.some((id) => !slot.isVehicleFree(id)) || order.crewIds.some((id) => slot.staffBusyReason(id)));

  // Đơn đã có báo giá: giờ mới có thể đang được một đơn đã cọc khác giữ mà chưa xếp xe
  const bookingId = orderRefs.get(order.id)?.bookingId ?? 0;
  const { data: shortages } = useApiQuery((s) => scheduleApi.shortagesAt(bookingId, `${date}T${time}:00`, s), [bookingId, date, time], open && !error && bookingId > 0);

  const start = () => {
    setDate(order.scheduledDate);
    setTime(toStartTime(order.timeSlot));
    setReason('');
    setOpen(true);
  };

  if (!canReschedule(order)) return null;
  return (
    <>
      <Button variant="secondary" icon={CalendarClock} onClick={start}>
        Đổi giờ đi
      </Button>
      <Modal
        open={open}
        onClose={() => setOpen(false)}
        title={`Đổi giờ đi #${order.id}`}
        footer={
          <>
            <Button variant="secondary" onClick={() => setOpen(false)}>
              Đóng
            </Button>
            <Button
              icon={CalendarClock}
              disabled={!!error || reason.trim().length < MIN_REASON}
              onClick={() => {
                dispatch({ type: 'RESCHEDULE', orderId: order.id, newDate: date, newSlot: time, reason: reason.trim() });
                setOpen(false);
              }}
            >
              Lưu giờ mới
            </Button>
          </>
        }
      >
        <div className="space-y-4">
          <p className="text-sm text-slate-600">
            Gọi khách chốt giờ trước khi đổi. Giờ hiện tại: <b className="tabular-nums">{orderShift(order)}</b> ngày{' '}
            <b className="tabular-nums">{order.scheduledDate.split('-').reverse().join('/')}</b>.
          </p>
          <Field label="Ngày đi mới *">
            <Input type="date" min={todayLocalISO()} value={date} onChange={(e) => setDate(e.target.value)} className="tabular-nums" />
          </Field>
          <div>
            <p className="mb-1.5 text-[13px] font-semibold text-slate-700">Giờ bắt đầu đi *</p>
            <StartTimePicker value={time} onChange={setTime} showCurfewNote={false} />
          </div>
          <Field label="Lý do *" hint={`Khách thấy lý do này trong nhật ký đơn. Ít nhất ${MIN_REASON} ký tự.`}>
            <Input value={reason} onChange={(e) => setReason(e.target.value)} placeholder="VD: Khách chưa nhận được nhà mới, xin dời 1 ngày" />
          </Field>
          {error && !same && <p className="text-xs font-medium text-rose-600">{error}</p>}
          {!error && shortages && shortages.length > 0 && (
            <Alert tone="danger" title="Giờ mới không đủ xe hoặc người">
              Còn thiếu: {shortages.join('; ')}. Chọn giờ khác, hoặc đổi giờ đơn đang giữ xe trước.
            </Alert>
          )}
          {teamBusy && (
            <Alert tone="warning" title="Đội đã xếp bận ở giờ mới">
              Đổi giờ thì hệ thống trả xe và người, đơn quay về chờ xếp lại.
            </Alert>
          )}
        </div>
      </Modal>
    </>
  );
};
