import { http } from '@/services/httpClient';
import type { Coordinate } from './types';

export interface PlaceSuggestion {
  placeId: string;
  /** Số nhà, tên đường; không gồm phường và tỉnh. */
  street: string;
  /** Tên phường / xã, không có chữ "Phường" / "Xã" ở đầu. */
  commune: string;
}

/** Tìm địa chỉ trên bản đồ (backend gọi Goong). */
export const placeApi = {
  suggest: (q: string, signal?: AbortSignal) => http.get<PlaceSuggestion[]>('/api/v1/places/suggestions', { params: { q }, signal }),
  locate: (placeId: string) => http.get<Coordinate>('/api/v1/places/location', { params: { placeId } }),
};
