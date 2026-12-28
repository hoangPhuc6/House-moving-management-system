import { useState } from 'react';
import { CalendarClock, Lock, ShieldCheck, XCircle } from 'lucide-react';
import { Button, Card, cx, Field, Input, Modal } from '@/components/ui';
import { isValidStartTime, toStartTime } from '@/constants/resources';
import { RescheduleRequestNotice, useLatestRescheduleRequest } from '@/features/customer/components/RescheduleRequestNotice';
import { StartTimePicker } from '@/features/customer/components/StartTimePicker';
import { minMoveDate } from '@/features/customer/booking/useBookingWizard';
import { paymentApi } from '@/features/customer/services/paymentApi';
import type { RefundPayee } from '@/features/customer/services/types';
import { PayeeFields } from '@/features/payments/PayeeFields';
import { EMPTY_PAYEE, isPayeeEmpty, isPayeeValid } from '@/features/payments/refund';
import { useApiQuery } from '@/hooks/useApiQuery';
import { usePolicies } from '@/hooks/usePolicies';
import { formatVND } from '@/services/format';
import { useApp } from '@/services/store/AppStore';
import { liveRefsOf } from '@/services/store/customerBridge';
import type { Order } from '@/types';

export const ScheduleCard = ({ order }: { order: Order }) => {
  const { dispatch } = useApp();
  const { rescheduleLockHours: lockHours } = usePolicies();
  const [rescheduleOpen, setRescheduleOpen] = useState(false);
  const [cancelOpen, setCancelOpen] = useState(false);
  const [cancelReason, setCancelReason] = useState("");
  const reasonOk = cancelReason.trim().length >= 5;
  const [newDate, setNewDate] = useState(order.scheduledDate);
  const [newSlot, setNewSlot] = useState(() => toStartTime(order.timeSlot));
  const [moveReason, setMoveReason] = useState('');
  const request = useLatestRescheduleRequest(order.id, 'MOVING');
  const late = order.flags.hoursUntilDeparture < lockHours;
  // Đơn thật: sát giờ vẫn gửi yêu cầu được, Điều phối quyết định
  const locked = late && liveRefsOf(order.id) === null;
  // Chưa cọc thì hủy lúc nào cũng miễn phí, không có gì để mất hay bảo lưu.
  const losesDeposit = late && order.depositPaid > 0;
  // Có tiền hoàn thì hỏi luôn tài khoản nhận; bỏ trống vẫn hủy được, nhập sau ở trang đơn.
  const asksPayee = order.depositPaid > 0 && !late && liveRefsOf(order.id) !== null;
  const lastPayee = useApiQuery((s) => paymentApi.lastPayee(s), [], cancelOpen && asksPayee);
  const [payeeDraft, setPayeeDraft] = useState<RefundPayee | null>(null);
  const [payeeTried, setPayeeTried] = useState(false);
  const payee = payeeDraft ?? lastPayee.data ?? EMPTY_PAYEE;
  const newTimeError = !isValidStartTime(newSlot)
    ? null
    : !newDate || newDate < minMoveDate()
      ? 'Chọn ngày từ ngày mai trở đi'
      : newDate === order.scheduledDate && newSlot === toStartTime(order.timeSlot)
        ? 'Chọn ngày hoặc giờ khác lịch hiện tại'
        : null;
  const preDeparture =
    [
      "NEW_PENDING_SURVEY",
      "SURVEYED_PENDING_CONFIRM",
      "QUOTED_PENDING_SCHEDULE",
      "ASSIGNED",
    ].includes(order.status) && order.fieldStage === "NOT_STARTED";

  if (order.status === "CANCELLED_EXPIRED") {
    return (
      <Card>
        <h3 className="text-[15px] font-semibold">Đơn đã hủy</h3>
        <p className="mt-1 text-sm text-slate-500">
          {order.depositReservedUntil
            ? `Khoản cọc được bảo lưu tới ${order.depositReservedUntil}. Lần đặt sau, bấm "Dùng cọc bảo lưu" ở bước chuyển cọc.`
            : "Đơn hàng không còn hiệu lực."}
        </p>
      </Card>
    );
  }
  if (!preDeparture) return null;

  return (
    <Card>
      <h3 className="text-[15px] font-semibold">Thay đổi lịch</h3>
      <div
        className={cx(
          "mt-3 flex items-center justify-between rounded-xl px-3.5 py-3",
          late ? "bg-rose-50" : "bg-emerald-50",
        )}
      >
        <span
          className={cx(
            "text-sm font-medium",
            late ? "text-rose-700" : "text-emerald-700",
          )}
        >
          Còn tới giờ khởi hành
        </span>
        <span
          className={cx(
            "text-lg font-bold tabular-nums",
            late ? "text-rose-700" : "text-emerald-700",
          )}
        >
          {order.flags.hoursUntilDeparture} giờ
        </span>
      </div>
      <div className="mt-3 grid grid-cols-2 gap-2">
        <Button
          variant="secondary"
          icon={locked ? Lock : CalendarClock}
          disabled={locked || request.pending}
          onClick={() => setRescheduleOpen(true)}
        >
          Xin dời lịch
        </Button>
        <Button
          variant="secondary"
          icon={XCircle}
          className="text-rose-600 hover:border-rose-200 hover:bg-rose-50"
          onClick={() => setCancelOpen(true)}
        >
          Hủy đơn
        </Button>
      </div>
      {late && (
        <p className="mt-3 flex gap-2 rounded-lg bg-slate-50 p-3 text-xs leading-relaxed text-slate-600">
          <Lock className="mt-0.5 size-3.5 shrink-0" />
          Còn dưới {lockHours} giờ là tới giờ khởi hành. Nếu cần dời lịch, vui lòng gọi thêm Hotline để điều phối viên xử lý
          kịp.
        </p>
      )}
      {request.latest && (
        <div className="mt-3">
          <RescheduleRequestNotice request={request.latest} onChanged={request.reload} />
        </div>
      )}

      <Modal
        open={rescheduleOpen}
        onClose={() => setRescheduleOpen(false)}
        title="Xin dời lịch chuyển nhà"
        footer={
          <>
            <Button
              variant="secondary"
              onClick={() => setRescheduleOpen(false)}
            >
              Hủy bỏ
            </Button>
            <Button
              disabled={!isValidStartTime(newSlot) || Boolean(newTimeError)}
              onClick={() => {
                dispatch({
                  type: "RESCHEDULE",
                  orderId: order.id,
                  newDate,
                  newSlot,
                  reason: moveReason.trim() || undefined,
                });
                setMoveReason('');
                setRescheduleOpen(false);
              }}
            >
              Gửi yêu cầu
            </Button>
          </>
        }
      >
        <p className="mb-4">
          Dời lịch miễn phí. Điều phối viên kiểm tra xe và người ở giờ mới rồi duyệt; lịch hiện tại giữ nguyên tới khi được duyệt.
        </p>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label="Ngày mới">
            <Input
              type="date"
              min={minMoveDate()}
              value={newDate}
              onChange={(e) => setNewDate(e.target.value)}
            />
          </Field>
          <div className="sm:col-span-2">
            <p className="mb-1.5 text-[13px] font-semibold text-slate-700">Giờ bắt đầu đi</p>
            <StartTimePicker value={newSlot} onChange={setNewSlot} />
          </div>
          <Field label="Lý do" hint="Không bắt buộc" className="sm:col-span-2">
            <Input value={moveReason} maxLength={500} onChange={(e) => setMoveReason(e.target.value)} placeholder="VD: Chưa nhận được nhà mới" />
          </Field>
        </div>
        {newTimeError && <p className="mt-3 text-xs font-medium text-slate-500">{newTimeError}</p>}
      </Modal>

      {losesDeposit ? (
        <Modal
          open={cancelOpen}
          onClose={() => setCancelOpen(false)}
          tone="danger"
          title="Hủy đơn sát giờ vận chuyển"
          footer={
            <>
              <Button
                variant="ghost"
                className="text-rose-600 hover:bg-rose-50"
                disabled={!reasonOk}
                onClick={() => {
                  dispatch({
                    type: "CANCEL_ORDER",
                    orderId: order.id,
                    mode: "FORFEIT",
                    reason: cancelReason.trim(),
                  });
                  setCancelReason("");
                  setCancelOpen(false);
                }}
              >
                Vẫn hủy (mất cọc)
              </Button>
              <Button variant="secondary" onClick={() => setCancelOpen(false)}>
                Giữ đơn
              </Button>
              <Button
                icon={ShieldCheck}
                disabled={!reasonOk}
                onClick={() => {
                  dispatch({
                    type: "CANCEL_ORDER",
                    orderId: order.id,
                    mode: "RESERVE_3_MONTHS",
                    reason: cancelReason.trim(),
                  });
                  setCancelReason("");
                  setCancelOpen(false);
                }}
              >
                Bảo lưu cọc 3 tháng
              </Button>
            </>
          }
        >
          <p className="text-[15px] text-slate-800">
            Bạn đang hủy đơn sát giờ vận chuyển (
            <b className="text-rose-600">dưới {lockHours} giờ</b>). Khoản cọc{" "}
            <b className="tabular-nums">
              {formatVND(order.depositPaid || order.depositRequired)}
            </b>{" "}
            sẽ <b>không được hoàn lại</b> theo chính sách.
          </p>
          <p className="mt-3">
            Bạn có muốn chuyển sang phương án{" "}
            <b className="text-brand">Bảo lưu cọc 3 tháng</b> không? Khoản cọc
            sẽ được trừ vào lần đặt lịch tiếp theo.
          </p>
          <Field
            label="Lý do hủy đơn (bắt buộc)"
            className="mt-4"
            error={
              cancelReason.length > 0 && !reasonOk
                ? "Vui lòng nhập ít nhất 5 ký tự"
                : null
            }
          >
            <textarea
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              rows={3}
              placeholder="VD: Thay đổi kế hoạch, dời lịch chuyển nhà…"
              className="w-full rounded-xl border border-slate-200 p-3 text-base focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none sm:text-sm"
            />
          </Field>
        </Modal>
      ) : (
        <Modal
          open={cancelOpen}
          onClose={() => setCancelOpen(false)}
          tone="warning"
          title="Xác nhận hủy đơn hàng"
          footer={
            <>
              <Button variant="secondary" onClick={() => setCancelOpen(false)}>
                Giữ đơn
              </Button>
              <Button
                variant="danger"
                disabled={!reasonOk}
                onClick={() => {
                  const givesPayee = asksPayee && !isPayeeEmpty(payee);
                  if (givesPayee && !isPayeeValid(payee)) {
                    setPayeeTried(true);
                    return;
                  }
                  dispatch({
                    type: "CANCEL_ORDER",
                    orderId: order.id,
                    mode: "REFUND_FULL",
                    reason: cancelReason.trim(),
                    payee: givesPayee ? payee : undefined,
                  });
                  setCancelReason("");
                  setCancelOpen(false);
                }}
              >
                {order.depositPaid > 0 ? "Hủy & hoàn cọc 100%" : "Xác nhận hủy"}
              </Button>
            </>
          }
        >
          {order.flags.hoursUntilDeparture > 0 && (
            <>
              Bạn đang hủy trước{" "}
              <b className="tabular-nums">{order.flags.hoursUntilDeparture} giờ</b>{" "}
              so với giờ khởi hành.{" "}
            </>
          )}
          {order.depositPaid > 0 ? (
            <>
              Khoản cọc <b>{formatVND(order.depositPaid)}</b> sẽ được hoàn 100%
              về tài khoản của bạn trong 1–3 ngày làm việc.
            </>
          ) : (
            "Bạn chưa đặt cọc nên không phát sinh chi phí."
          )}
          {asksPayee && (
            <div className="mt-4 rounded-xl border border-slate-200 p-3">
              <p className="mb-3 text-[13px] font-semibold text-slate-700">Tài khoản nhận tiền hoàn</p>
              <PayeeFields value={payee} onChange={setPayeeDraft} showErrors={payeeTried} />
              <p className="mt-2 text-xs text-slate-500">Chưa tiện nhập thì để trống, bạn nhập sau ở trang đơn này.</p>
            </div>
          )}
          <Field
            label="Lý do hủy đơn (bắt buộc)"
            className="mt-4"
            error={
              cancelReason.length > 0 && !reasonOk
                ? "Vui lòng nhập ít nhất 5 ký tự"
                : null
            }
          >
            <textarea
              value={cancelReason}
              onChange={(e) => setCancelReason(e.target.value)}
              rows={3}
              placeholder="VD: Thay đổi kế hoạch, dời lịch chuyển nhà…"
              className="w-full rounded-xl border border-slate-200 p-3 text-base focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none sm:text-sm"
            />
          </Field>
        </Modal>
      )}
    </Card>
  );
};
