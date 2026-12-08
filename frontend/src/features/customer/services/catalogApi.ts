import { http } from '@/services/httpClient';
import type { CatalogServiceType, SurveyTimeSlot, VehicleTypeCatalog } from './types';

/** Danh mục dùng khi khách đặt đơn: dịch vụ, loại xe, khung giờ khảo sát. */
export const catalogApi = {
  services: (signal?: AbortSignal) =>
    http.get<CatalogServiceType[]>('/api/v1/services', { params: { grouped: true }, signal }),

  vehicleTypes: (signal?: AbortSignal) => http.get<VehicleTypeCatalog[]>('/api/v1/vehicle-types', { signal }),

  surveyTimeSlots: (signal?: AbortSignal) => http.get<SurveyTimeSlot[]>('/api/v1/survey-time-slots', { signal }),
};
