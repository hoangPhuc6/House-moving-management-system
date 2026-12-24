import { http, type PageResponse } from '@/services/httpClient';
import type { CatalogService, SurveyTimeSlot, VehiclePriceTier } from '@/features/customer/services/types';

const A = '/api/v1/admin';

/** pricing/dto/request/UpdatePricingSettingsRequest — lưu phải gửi đủ mọi trường. */
export interface PricingSettings {
  depotAddress: string;
  depotLat: number;
  depotLng: number;
  serviceRadiusKm: number;
  freeSurveyRadiusKm: number;
  depositPercent: number;
  customerFaultForfeitPercent: number;
  laborIncludedHours: number;
  overtimeBlockMinutes: number;
  waitFreeMinutes: number;
  rescheduleLockHours: number;
  quoteValidHours: number;
  claimWindowHours: number;
}

export interface ServiceTypeOption {
  id: number;
  code: string;
  name: string;
}

export interface SaveServiceRequest {
  serviceTypeId: number;
  name: string;
  description: string;
  unit: string;
  basePrice: number;
}

export interface AdminVehicleType {
  id: number;
  name: string;
  description: string | null;
  capacityTons: number;
  minFare: number;
  outOfAreaPricePerKm: number;
  maxWorkers: number;
  isActive: boolean;
}

export type SaveVehicleTypeRequest = Omit<AdminVehicleType, 'id'>;

export type VehicleStatus = 'ACTIVE' | 'INACTIVE';

export interface AdminVehicle {
  id: number;
  licensePlate: string;
  vehicleTypeId: number;
  vehicleTypeName: string;
  capacityTons: number;
  status: VehicleStatus;
  note: string | null;
}

export interface SaveVehicleRequest {
  licensePlate: string;
  vehicleTypeId: number;
  note?: string;
}

export type SaveTimeSlotRequest = Omit<SurveyTimeSlot, 'id'>;

/** Admin cấu hình bảng giá, quy định, đội xe và khung giờ khảo sát. */
export const configApi = {
  settings: (signal?: AbortSignal) => http.get<PricingSettings & { updatedAt: string | null }>(`${A}/pricing-settings`, { signal }),
  saveSettings: (body: PricingSettings) => http.put<PricingSettings>(`${A}/pricing-settings`, body),

  serviceTypes: (signal?: AbortSignal) => http.get<ServiceTypeOption[]>(`${A}/service-types`, { signal }),
  services: (signal?: AbortSignal) => http.get<CatalogService[]>(`${A}/services`, { signal }),
  createService: (body: SaveServiceRequest) => http.post<CatalogService>(`${A}/services`, body),
  updateService: (id: number, body: SaveServiceRequest) => http.put<CatalogService>(`${A}/services/${id}`, body),
  setServiceActive: (id: number, isActive: boolean) => http.patch<CatalogService>(`${A}/services/${id}/active`, { isActive }),

  vehicleTypes: (signal?: AbortSignal) => http.get<AdminVehicleType[]>(`${A}/vehicle-types`, { signal }),
  createVehicleType: (body: SaveVehicleTypeRequest) => http.post<AdminVehicleType>(`${A}/vehicle-types`, body),
  updateVehicleType: (id: number, body: SaveVehicleTypeRequest) => http.put<AdminVehicleType>(`${A}/vehicle-types/${id}`, body),
  toggleVehicleType: (id: number) => http.patch<AdminVehicleType>(`${A}/vehicle-types/${id}/toggle-active`),
  priceTiers: (id: number, signal?: AbortSignal) => http.get<VehiclePriceTier[]>(`${A}/vehicle-types/${id}/price-tiers`, { signal }),
  savePriceTiers: (id: number, tiers: VehiclePriceTier[]) => http.put<VehiclePriceTier[]>(`${A}/vehicle-types/${id}/price-tiers`, { tiers }),

  vehicles: (signal?: AbortSignal) => http.get<PageResponse<AdminVehicle>>(`${A}/vehicles`, { params: { page: 0, size: 200, sort: 'id,asc' }, signal }),
  createVehicle: (body: SaveVehicleRequest) => http.post<AdminVehicle>(`${A}/vehicles`, body),
  updateVehicle: (id: number, body: SaveVehicleRequest) => http.put<AdminVehicle>(`${A}/vehicles/${id}`, body),
  setVehicleStatus: (id: number, status: VehicleStatus) => http.patch<AdminVehicle>(`${A}/vehicles/${id}/status`, { status }),

  timeSlots: (signal?: AbortSignal) => http.get<SurveyTimeSlot[]>(`${A}/survey-time-slots`, { signal }),
  createTimeSlot: (body: SaveTimeSlotRequest) => http.post<SurveyTimeSlot>(`${A}/survey-time-slots`, body),
  updateTimeSlot: (id: number, body: SaveTimeSlotRequest) => http.put<SurveyTimeSlot>(`${A}/survey-time-slots/${id}`, body),
  toggleTimeSlot: (id: number) => http.patch<SurveyTimeSlot>(`${A}/survey-time-slots/${id}/toggle`),
};
