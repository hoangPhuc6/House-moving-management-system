import { useState } from 'react';
import { CalendarClock, Check, X } from 'lucide-react';
import { Alert, Button, Card, Field, Input, Modal, Select } from '@/components/ui';
import { orderShift } from '@/constants/resources';
import { managementSurveyApi, scheduleApi } from '@/features/coordinator/services/coordinatorApi';
import { slotOf, useWindowAvailability } from '@/features/coordinator/useSlotAvailability';
import { appointmentLabel } from '@/features/order/surveyStage';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatDateVN } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { managementRescheduleRequestApi, wantedLabel, type RescheduleRequest } from '@/services/rescheduleRequestApi';
import { bridgeEnabled, orderRefs } from '@/services/store/apiBridge';
import { useApp } from '@/services/store/AppStore';
import type { Order } from '@/types';

const MIN_REASON = 5;

/** Mọi yêu cầu đổi lịch đang chờ; hỏi lại mỗi lần đơn được nạp lại. */
export const usePendingRescheduleRequests = () => {
  const { state } = useApp();
  return useApiQuery((s) => managementRescheduleRequestApi.pending(s), [state.orders], bridgeEnabled());
};

/** Giờ đi mới: báo trước thiếu xe / người, và đội đang xếp có phải trả lại không. */
const useMovingCheck = (order: Order, r: RescheduleRequest) => {
  const { state } = useApp();
  const startAt = r.target === 'MOVING' ? r.newStartAt : null;
  const shortages = useApiQuery((s) => scheduleApi.shortagesAt(r.bookingId, startAt!, s), [r.bookingId, startAt, state.orders], startAt !== null);
  const next = startAt && order.crewIds.length > 0 ? slotOf({ scheduledDate: startAt.slice(0, 10), timeSlot: startAt.slice(11, 16), estimatedHours: order.estimatedHours }) : null;
  const slot = useWindowAvailability(next, orderRefs.get(order.id)?.scheduleId);
  const teamBusy = next !== null && slot.known && (order.vehicleIds.some((id) => !slot.isVehicleFree(id)) || order.crewIds.some((id) => slot.staffBusyReason(id)));
  return { missing: shortages.data ?? [], teamBusy };
};

/** Khung giờ khảo sát mới: ai rảnh, ai bận. */
const useSurveyors = (r: RescheduleRequest) => {
  const { state } = useApp();
  const { data } = useApiQuery(
    async (s) => {
      const movers = await managementSurveyApi.movers(s);
      return Promise.all(
        movers.map(async (m) => {
          const day = await managementSurveyApi.moverAvailability(m.userId, r.newSurveyDate!, s);
          const slot = day.slots.find((x) => x.slot.id === r.newTimeSlotId);
          // Chính lịch đang xin đổi không tính là bận
          return { ...m, free: slot !== undefined && (slot.available || slot.surveyId === r.surveyId) };
        }),
      );
    },
    [r.id, state.orders],
    r.target === 'SURVEY' && r.newSurveyDate !== null,
  );
  return data;
};

const RequestCard = ({ order, r, onDone }: { order: Order; r: RescheduleRequest; onDone: (message: string) => void }) => {
  const { missing, teamBusy } = useMovingCheck(order, r);
  const surveyors = useSurveyors(r);
  const current = order.surveyAssignment ? Number(order.surveyAssignment.surveyorId.replace(/\D/g, '')) : null;
  const [picked, setPicked] = useState('');
  const [rejecting, setRejecting] = useState(false);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const moving = r.target === 'MOVING';
  const currentName = surveyors?.find((s) => s.userId === current)?.fullName;
  const currentBusy = !!surveyors && current !== null && surveyors.some((s) => s.userId === current && !s.free);
  const nobodyFree = !!surveyors && !surveyors.some((s) => s.free);

  const run = async (call: () => Promise<unknown>, message: string) => {
    setBusy(true);
    setError(null);
    try {
      await call();
      onDone(message);
    } catch (e) {
      setError(errorMessage(e));
      setRejecting(false);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Card className="space-y-3 border-amber-200">
      <div className="flex items-start gap-3">
        <span className="grid size-9 shrink-0 place-items-center rounded-lg bg-amber-100 text-amber-700">
          <CalendarClock className="size-4" />
        </span>
        <div className="min-w-0 flex-1 text-sm">
          <p className="font-semibold text-slate-900">{moving ? 'Khách xin dời giờ chuyển nhà' : 'Khách xin đổi lịch khảo sát'}</p>
          <p className="mt-1 text-slate-600">
            {moving ? `${orderShift(order)} ngày ${formatDateVN(order.scheduledDate)}` : (appointmentLabel(order) ?? 'Chưa hẹn lịch')} → <b className="text-slate-900">{wantedLabel(r)}</b>
          </p>
          {r.reason && <p className="mt-1 text-slate-500">Lý do: {r.reason}</p>}
        </div>
      </div>

      {missing.length > 0 && (
        <Alert tone="danger" title="Giờ mới không đủ xe hoặc người">
          Còn thiếu: {missing.join('; ')}. Gọi khách chọn giờ khác, hoặc đổi giờ đơn đang giữ xe trước.
        </Alert>
      )}
      {missing.length === 0 && teamBusy && (
        <Alert tone="warning" title="Đội đã xếp bận ở giờ mới">
          Duyệt thì hệ thống trả xe và người, đơn quay về chờ xếp lại.
        </Alert>
      )}
      {nobodyFree && (
        <Alert tone="danger" title="Không ai rảnh khung giờ khảo sát này">
          Gọi khách chọn khung giờ khác rồi từ chối yêu cầu này.
        </Alert>
      )}
      {!moving && surveyors && !nobodyFree && (
        <Field label="Người khảo sát" className="sm:w-80">
          <Select value={picked} onChange={(e) => setPicked(e.target.value)}>
            <option value="">{current === null ? 'Phân người sau' : currentBusy ? `Chọn người thay ${currentName}` : `Giữ ${currentName ?? 'người đang phân'}`}</option>
            {surveyors
              .filter((s) => s.userId !== current)
              .map((s) => (
                <option key={s.userId} value={s.userId} disabled={!s.free}>
                  {s.fullName} ({s.staffCode}){s.free ? '' : ', bận giờ này'}
                </option>
              ))}
          </Select>
        </Field>
      )}
      {currentBusy && !nobodyFree && !picked && <p className="text-xs font-medium text-amber-700">{currentName} bận khung giờ này, chọn người khác để duyệt.</p>}
      {error && <Alert tone="danger" title={error} />}

      <div className="flex flex-wrap gap-2">
        <Button
          icon={Check}
          disabled={busy || missing.length > 0 || nobodyFree || (currentBusy && !picked)}
          onClick={() => void run(() => managementRescheduleRequestApi.approve(r.id, picked ? Number(picked) : undefined), `Đã đổi lịch ${order.id} theo yêu cầu của khách.`)}
        >
          Duyệt, đổi lịch
        </Button>
        <Button variant="secondary" icon={X} disabled={busy} onClick={() => setRejecting(true)}>
          Từ chối
        </Button>
      </div>

      <Modal
        open={rejecting}
        onClose={() => setRejecting(false)}
        title="Từ chối yêu cầu đổi lịch"
        footer={
          <>
            <Button variant="secondary" onClick={() => setRejecting(false)}>
              Đóng
            </Button>
            <Button disabled={busy || reason.trim().length < MIN_REASON} onClick={() => void run(() => managementRescheduleRequestApi.reject(r.id, reason), `Đã từ chối yêu cầu đổi lịch ${order.id}.`)}>
              Từ chối, giữ lịch cũ
            </Button>
          </>
        }
      >
        <Field label="Lý do *" hint={`Khách đọc được lý do này. Ít nhất ${MIN_REASON} ký tự.`}>
          <Input value={reason} maxLength={500} onChange={(e) => setReason(e.target.value)} placeholder="VD: Sáng Chủ nhật đã kín xe, còn trống từ 13:00" />
        </Field>
      </Modal>
    </Card>
  );
};

/** Yêu cầu đổi lịch đang chờ của đơn: Điều phối duyệt hoặc từ chối. Không có thì không hiện gì. */
export const RescheduleRequestPanel = ({ order }: { order: Order }) => {
  const { dispatch, reload } = useApp();
  const query = usePendingRescheduleRequests();
  const bookingId = orderRefs.get(order.id)?.bookingId;
  const mine = query.data?.filter((r) => r.bookingId === bookingId) ?? [];
  const done = (message: string) => {
    dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
    query.reload();
    void reload?.();
  };
  return (
    <>
      {mine.map((r) => (
        <RequestCard key={r.id} order={order} r={r} onDone={done} />
      ))}
    </>
  );
};
