import { useMemo } from 'react';
import { ESTIMATED_JOB_HOURS } from '@/constants/resources';
import { scheduleApi } from '@/features/coordinator/services/coordinatorApi';
import type { AvailableStaff } from '@/features/coordinator/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { orderRefs } from '@/services/store/apiBridge';
import { useApp } from '@/services/store/AppStore';
import type { Order, Vehicle } from '@/types';

const BUSY_LABEL: Record<string, string> = {
  MOVING: 'Bận chuyến khác giờ này',
  LEAVE: 'Nghỉ ngày này',
  SURVEY: 'Có lịch khảo sát giờ này',
};

const pad = (n: number) => String(n).padStart(2, '0');
const isoLocal = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:00`;

export interface SlotAvailability {
  /** Chưa nối backend, đang tải hoặc lỗi: chưa biết ai rảnh, không chặn chọn (backend vẫn kiểm khi gán). */
  known: boolean;
  loading: boolean;
  /** Xe rảnh trong khung giờ. */
  vehicles: Vehicle[];
  /** Mọi nhân viên hiện trường kèm tình trạng trong khung giờ. */
  staff: AvailableStaff[];
  isVehicleFree: (vehicleId: string) => boolean;
  /** Lý do một người bận trong khung giờ; null = rảnh. */
  staffBusyReason: (staffId: string) => string | null;
}

/** Xe và người rảnh trong một khung giờ, hỏi backend theo đúng truy vấn lúc gán (bỏ qua chính chuyến của đơn). */
export const useWindowAvailability = (window: { start: string; end: string } | null, excludeScheduleId?: number | null): SlotAvailability => {
  const { state } = useApp();
  // state.orders đổi sau mỗi lần nạp lại: hỏi lại để không giữ kết quả cũ khi người khác vừa xếp xe.
  const { data, loading } = useApiQuery(
    async (signal) => {
      const [vehicles, staff] = await Promise.all([
        scheduleApi.availableVehicles(window!.start, window!.end, signal, excludeScheduleId),
        scheduleApi.availableStaff(window!.start, window!.end, signal, excludeScheduleId),
      ]);
      return { key: `${window!.start}|${window!.end}`, vehicles, staff };
    },
    [window?.start, window?.end, excludeScheduleId, state.orders],
    window !== null,
  );

  return useMemo(() => {
    const fresh = data && window && data.key === `${window.start}|${window.end}` ? data : null;
    const free = new Set(fresh?.vehicles.map((v) => `v${v.id}`));
    const busy = new Map(fresh?.staff.filter((s) => !s.available).map((s) => [`u${s.userId}`, BUSY_LABEL[s.busyReason ?? ''] ?? 'Bận giờ này']));
    return {
      known: fresh !== null,
      loading,
      vehicles: (fresh?.vehicles ?? []).map((v) => ({
        id: `v${v.id}`,
        plateNumber: v.licensePlate,
        capacityTons: Number(v.capacityTons),
        status: 'AVAILABLE' as const,
        currentShiftTime: null,
        busyOrderId: null,
      })),
      staff: fresh?.staff ?? [],
      isVehicleFree: (id: string) => !fresh || free.has(id),
      staffBusyReason: (id: string) => busy.get(id) ?? null,
    };
  }, [data, window?.start, window?.end, loading]); // eslint-disable-line react-hooks/exhaustive-deps
};

/** Khung giờ xe và người của một đơn bị giữ: giờ đi + thời gian dự kiến theo báo giá. */
export const slotOf = (order: Pick<Order, 'scheduledDate' | 'timeSlot' | 'estimatedHours'>) => {
  const start = `${order.scheduledDate}T${order.timeSlot.slice(0, 5)}:00`;
  return { start, end: isoLocal(new Date(new Date(start).getTime() + (order.estimatedHours ?? ESTIMATED_JOB_HOURS) * 3_600_000)) };
};

export const useSlotAvailability = (order: Order): SlotAvailability => {
  const refs = orderRefs.get(order.id);
  return useWindowAvailability(refs ? slotOf(order) : null, refs?.scheduleId);
};
