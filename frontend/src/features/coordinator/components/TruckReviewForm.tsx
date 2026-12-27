import { useState } from 'react';
import { Send } from 'lucide-react';
import { Alert, Badge, Button, cx, Field, Input } from '@/components/ui';
import { orderShift } from '@/constants/resources';
import { managementBookingApi, scheduleApi } from '@/features/coordinator/services/coordinatorApi';
import { slotOf } from '@/features/coordinator/useSlotAvailability';
import { bookingApi } from '@/features/customer/services/bookingApi';
import { catalogApi } from '@/features/customer/services/catalogApi';
import { shortDate, weekdayOf } from '@/features/order/surveyStage';
import { useApiQuery } from '@/hooks/useApiQuery';
import { MIN_SURVEY_INPUT } from '@/constants/pricing';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { orderRefs } from '@/services/store/apiBridge';
import { useApp } from '@/services/store/AppStore';
import type { Order } from '@/types';

/** Giá của đơn theo cùng API khách xem lúc đặt (backend tự tính km, bảng giá). */
const loadReview = async (bookingId: number, signal: AbortSignal) => {
  const [booking, groups] = await Promise.all([managementBookingApi.get(bookingId, signal), catalogApi.services(signal)]);
  const { route } = booking;
  if (!route) throw new Error('Đơn chưa có lộ trình.');
  const laborId = groups.flatMap((g) => g.services).find((x) => x.code === 'LABOR')?.id;
  const estimate = await bookingApi.estimateTruckOnly(
    {
      pickup: { lat: route.pickupLat, lng: route.pickupLng },
      dropoff: { lat: route.dropoffLat, lng: route.dropoffLng },
      vehicles: booking.vehicles.map((v) => ({ vehicleTypeId: v.vehicleTypeId, quantity: v.quantity })),
      workers: booking.services.find((x) => x.serviceId === laborId)?.quantity ?? 0,
      rentalHours: Number(booking.rentalHours ?? 0),
      floorsFrom: route.pickupFloor,
      floorsTo: route.dropoffFloor,
      materials: booking.services.filter((x) => x.serviceId !== laborId).map((x) => ({ serviceId: x.serviceId, quantity: x.quantity })),
    },
    signal,
  );
  return { booking, estimate };
};

/** Xe, tài xế, người trong khung giờ khách thuê so với đơn cần. Backend chặn duyệt khi thiếu, bảng này để thấy trước. */
const CapacityCheck = ({ order, vehicles, workers, rentalHours }: { order: Order; vehicles: { capacity: number; qty: number }[]; workers: number; rentalHours: number }) => {
  const { state } = useApp();
  const bookingId = orderRefs.get(order.id)?.bookingId;
  const { start, end } = slotOf({ ...order, estimatedHours: rentalHours });
  // Đơn đã cọc chưa xếp đội cũng tính là đang giữ xe: cùng cách đếm với lúc backend duyệt
  const { data: slot, loading } = useApiQuery((s) => scheduleApi.capacity(start, end, bookingId, s), [start, end, bookingId, state.orders]);
  const trucks = vehicles.reduce((n, v) => n + v.qty, 0);
  const rows = [
    ...vehicles.map((v) => ({ label: `Xe ${String(v.capacity).replace('.', ',')} tấn`, need: v.qty, have: slot?.vehicles.find((x) => Number(x.capacityTons) === v.capacity)?.available ?? 0 })),
    { label: 'Tài xế', need: trucks, have: slot?.drivers ?? 0 },
    { label: 'Nhân viên (gồm tài xế)', need: Math.max(workers, trucks), have: slot?.staff ?? 0 },
  ];
  const short = !!slot && rows.some((r) => r.have < r.need);
  return (
    <div className={cx('rounded-xl border p-4 text-sm', short ? 'border-rose-200 bg-rose-50/50' : 'border-slate-200')}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="font-semibold text-slate-900">
          Xe và người còn trống <span className="font-normal text-slate-500 tabular-nums">· {orderShift({ ...order, estimatedHours: rentalHours })}, {weekdayOf(order.scheduledDate)} {shortDate(order.scheduledDate)}</span>
        </p>
        {slot && <Badge tone={short ? 'danger' : 'success'}>{short ? 'Đang thiếu' : 'Đủ để nhận đơn'}</Badge>}
      </div>
      {!slot ? (
        <p className="mt-2 text-slate-500">{loading ? 'Đang kiểm tra lịch…' : 'Chưa kiểm tra được lịch xe và người.'}</p>
      ) : (
        <ul className="mt-2 grid gap-x-6 sm:grid-cols-2">
          {rows.map((r) => (
            <li key={r.label} className="flex justify-between py-1.5">
              <span className="text-slate-600">{r.label}</span>
              <span className={cx('font-semibold tabular-nums', r.have < r.need ? 'text-rose-600' : 'text-emerald-700')}>
                cần {r.need} · còn {r.have}
              </span>
            </li>
          ))}
        </ul>
      )}
      {short && <p className="mt-2 text-rose-700">Gọi khách đổi giờ đi, hoặc hủy đơn nếu không sắp được.</p>}
    </div>
  );
};

/**
 * Duyệt đơn chỉ thuê xe (dữ liệu thật): hệ thống tự lập báo giá theo đúng xe, số người và giờ khách đã đặt.
 * Điều phối không sửa số liệu ở bước này, nên chỉ hiện giá do backend tính, không tính lại trên trình duyệt.
 */
export const TruckReviewForm = ({ order }: { order: Order }) => {
  const { dispatch } = useApp();
  const [note, setNote] = useState('');
  const bookingId = orderRefs.get(order.id)?.bookingId ?? 0;
  const { data, loading, error } = useApiQuery((s) => loadReview(bookingId, s), [bookingId], bookingId > 0);
  const estimate = data?.estimate ?? null;

  return (
    <div className="space-y-4">
      {loading && !data && <p className="text-sm text-slate-500">Đang tải giá của đơn…</p>}
      {error != null && <Alert tone="danger" title="Không tải được giá của đơn">{errorMessage(error)}</Alert>}
      {estimate && (
        <div className="rounded-xl border border-slate-200 p-4 text-sm">
          <p className="font-semibold text-slate-900">Báo giá hệ thống sẽ gửi khách</p>
          <ul className="mt-3 divide-y divide-slate-100">
            {estimate.lines.map((l, i) => (
              <li key={i} className="flex justify-between gap-4 py-2">
                <span className="text-slate-700">
                  {l.itemName} <span className="text-slate-400 tabular-nums">· {Number(l.quantity)} {l.unit} × {formatVND(Number(l.unitPrice))}</span>
                </span>
                <span className="font-semibold tabular-nums">{formatVND(Number(l.lineAmount))}</span>
              </li>
            ))}
          </ul>
          <p className="mt-2 flex justify-between border-t border-slate-200 pt-3 text-base font-bold text-slate-900">
            <span>Tổng</span>
            <span className="tabular-nums">{formatVND(Number(estimate.amount))}</span>
          </p>
          <p className="mt-1 text-xs text-slate-500">Thuê {Number(data?.booking.rentalHours ?? 0)} giờ. Đơn có voucher thì hệ thống trừ thêm khi gửi báo giá.</p>
        </div>
      )}
      {data && (
        <CapacityCheck
          order={order}
          vehicles={order.bookingDetails?.vehicles ?? []}
          workers={order.bookingDetails?.laborCount ?? 0}
          rentalHours={Number(data.booking.rentalHours ?? 0)}
        />
      )}
      <Field label="Ghi chú duyệt (tùy chọn)">
        <Input value={note} onChange={(e) => setNote(e.target.value)} placeholder="VD: Đã gọi xác nhận khách, đường vào xe 1,25 tấn được" />
      </Field>
      <Button
        icon={Send}
        disabled={!estimate}
        onClick={() =>
          dispatch({
            type: 'SUBMIT_SURVEY',
            orderId: order.id,
            items: [],
            estimatedHours: Number(data?.booking.rentalHours ?? 0),
            input: MIN_SURVEY_INPUT,
            evidence: { note, photos: [] },
            removedRequested: [],
          })
        }
      >
        Duyệt & gửi báo giá cho khách
      </Button>
    </div>
  );
};
