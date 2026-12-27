import { localISO } from '@/services/downtime';

/** Ngày theo giờ trên máy: đơn tạo lúc 1 giờ sáng phải tính vào ngày hôm đó, không lùi về hôm trước như giờ UTC. */
export const isoDate = (t: number): string => localISO(new Date(t));

export const capLabel = (t: number): string => `${String(t).replace('.', ',')} tấn`;

export const matches = (q: string, ...fields: string[]) =>
  !q.trim() || fields.join(" ").toLowerCase().includes(q.trim().toLowerCase());
