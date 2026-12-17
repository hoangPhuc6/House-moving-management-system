/** Ngày giờ backend là LocalDateTime (giờ VN, không múi giờ): "2026-12-20T08:00:00". */

const pad = (n: number) => String(n).padStart(2, '0');

/** Date (giờ máy) → "yyyy-MM-ddTHH:mm:ss". */
export const toLocalIso = (d: Date): string =>
  `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}:00`;

export const addHours = (iso: string, hours: number): string => {
  const d = new Date(iso);
  d.setMinutes(d.getMinutes() + Math.round(hours * 60));
  return toLocalIso(d);
};

/** Giá trị cho <input type="datetime-local">: "yyyy-MM-ddTHH:mm". */
export const toInput = (iso: string): string => iso.slice(0, 16);

/** Từ <input type="datetime-local"> về LocalDateTime. */
export const fromInput = (v: string): string => (v.length === 16 ? `${v}:00` : v);
