import { ESTIMATED_JOB_HOURS } from '@/constants/resources';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { SlotCheck } from '@/features/staff/services/types';
import { type ApiQuery, useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { surveyRefOf, vehicleTypeIdOf } from '@/services/store/staffBridge';
import type { Order, SurveyInput } from '@/types';

/**
 * Giờ khách chọn còn xe và người không, theo đúng số đang đề xuất; kèm các giờ trống trong ngày `date` (mặc định ngày
 * khách chọn). Chưa nhập số giờ thì tính như một ca thông thường, cùng cách với lịch ngày còn xe.
 */
export const useSlotCheck = (order: Order, proposal: SurveyInput, date?: string, enabled = true): ApiQuery<SlotCheck> => {
  const surveyId = surveyRefOf(order.id)?.surveyId ?? 0;
  const vehicleTypeIds = proposal.vehicles.flatMap((v) => Array.from({ length: v.qty }, () => vehicleTypeIdOf(v.capacity))).filter((id) => id > 0);
  const hours = proposal.estimatedHours > 0 ? proposal.estimatedHours : ESTIMATED_JOB_HOURS;
  // Bấm + / − liên tục thì chờ dừng tay mới hỏi lại
  const key = useDebounced(`${vehicleTypeIds.join(',')}|${proposal.workers}|${hours}`);
  return useApiQuery(
    (s) => surveyorApi.slotCheck(surveyId, { vehicleTypeIds, workers: proposal.workers, hours, date }, s),
    [surveyId, key, date, order.scheduledDate, order.timeSlot],
    surveyId > 0 && enabled,
  );
};
