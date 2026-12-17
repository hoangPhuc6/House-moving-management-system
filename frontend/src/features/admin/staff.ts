import { useCallback, useEffect, useState } from 'react';
import type { Tone } from '@/components/ui';

/**
 * Hồ sơ nhân viên vận hành cho màn Tài khoản của Admin.
 *
 * TẠM DÙNG DỮ LIỆU GIẢ: backend chưa có API quản lý tài khoản / hồ sơ nhân viên (module identity chỉ có
 * /api/auth và /api/users/me). Dữ liệu lưu ở localStorage của trình duyệt; khi có API, thay
 * `useStaffProfiles` bằng lời gọi API, các component giữ nguyên.
 */

export type StaffSkill = 'DRIVE' | 'LOAD' | 'ASSEMBLY';

/** Hạng GPLX: B2 lái xe tải ≤ 3,5 tấn; C lái mọi xe tải. */
export type LicenseClass = 'B2' | 'C';

export interface DriverLicense {
  licenseClass: LicenseClass;
  /** Ngày hết hạn yyyy-mm-dd. */
  expiresAt: string;
}

/** ACTIVE: đang làm; ON_LEAVE: nghỉ phép (tạm không gán); RESIGNED: nghỉ việc. */
export type StaffWorkStatus = 'ACTIVE' | 'ON_LEAVE' | 'RESIGNED';

export interface StaffProfile {
  id: string;
  code: string;
  name: string;
  phone: string;
  /** Email tài khoản đăng nhập gắn với hồ sơ; null = nhân viên chưa có tài khoản. */
  userEmail: string | null;
  skills: StaffSkill[];
  /** null = không có bằng lái xe tải. */
  license: DriverLicense | null;
  status: StaffWorkStatus;
}

export const SKILL_LABEL: Record<StaffSkill, string> = { DRIVE: 'Lái xe', LOAD: 'Bốc xếp', ASSEMBLY: 'Tháo lắp' };
export const SKILL_ORDER: StaffSkill[] = ['DRIVE', 'LOAD', 'ASSEMBLY'];

export const WORK_STATUS_META: Record<StaffWorkStatus, { label: string; tone: Tone }> = {
  ACTIVE: { label: 'Đang làm', tone: 'success' },
  ON_LEAVE: { label: 'Nghỉ phép', tone: 'warning' },
  RESIGNED: { label: 'Nghỉ việc', tone: 'neutral' },
};

export const LICENSE_LABEL: Record<LicenseClass, string> = { B2: 'B2 · xe ≤ 3,5 tấn', C: 'C · mọi xe tải' };

const pad = (n: number) => String(n).padStart(2, '0');
/** yyyy-mm-dd theo giờ máy. */
export const todayISO = (d = new Date()) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
const plusDays = (iso: string, days: number) => {
  const d = new Date(`${iso}T00:00:00`);
  d.setDate(d.getDate() + days);
  return todayISO(d);
};

/** Bằng lái còn hạn nhưng hết hạn trong `days` ngày tới. */
export const licenseExpiringSoon = (s: StaffProfile, today: string, days = 30): boolean =>
  !!s.license && s.license.expiresAt >= today && s.license.expiresAt <= plusDays(today, days);

export const nextStaffCode = (staff: StaffProfile[]): string => {
  const max = staff.reduce((m, s) => Math.max(m, Number(/\d+/.exec(s.code)?.[0] ?? 0)), 0);
  return `NV-${String(max + 1).padStart(3, '0')}`;
};

/** Hồ sơ hợp lệ: mã duy nhất, có ít nhất một kỹ năng, lái xe thì phải khai bằng lái. */
export const validateStaffProfile = (s: StaffProfile, all: StaffProfile[]): string | null => {
  if (!s.name.trim()) return 'Thiếu họ tên.';
  if (!/^NV-\d{3,}$/.test(s.code)) return 'Mã nhân viên dạng NV-001.';
  if (all.some((x) => x.id !== s.id && x.code === s.code)) return `Mã ${s.code} đã được dùng.`;
  if (s.skills.length === 0) return 'Chọn ít nhất một kỹ năng.';
  if (s.skills.includes('DRIVE') && !s.license) return 'Nhân viên lái xe phải khai báo hạng và hạn bằng lái.';
  if (s.license && !/^\d{4}-\d{2}-\d{2}$/.test(s.license.expiresAt)) return 'Ngày hết hạn bằng lái không hợp lệ.';
  return null;
};

// ---------- Dữ liệu giả ----------

const STORAGE_KEY = 'moveflow.admin.staffProfiles.v1';

const seed = (): StaffProfile[] => {
  const today = todayISO();
  return [
    { id: 'st-1', code: 'NV-001', name: 'Trần Văn Hùng', phone: '0903 111 222', userEmail: 'hung.tv@moveflow.vn', skills: ['DRIVE', 'LOAD'], license: { licenseClass: 'C', expiresAt: plusDays(today, 400) }, status: 'ACTIVE' },
    { id: 'st-2', code: 'NV-002', name: 'Nguyễn Đức Thịnh', phone: '0934 222 333', userEmail: null, skills: ['DRIVE'], license: { licenseClass: 'B2', expiresAt: plusDays(today, 18) }, status: 'ACTIVE' },
    { id: 'st-3', code: 'NV-003', name: 'Phạm Minh Khôi', phone: '0945 333 444', userEmail: null, skills: ['LOAD', 'ASSEMBLY'], license: null, status: 'ACTIVE' },
    { id: 'st-4', code: 'NV-004', name: 'Đặng Hoài Nam', phone: '0977 555 444', userEmail: 'nam.dh@moveflow.vn', skills: ['LOAD'], license: null, status: 'ON_LEAVE' },
  ];
};

const read = (): StaffProfile[] => {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    return raw ? (JSON.parse(raw) as StaffProfile[]) : seed();
  } catch {
    return seed();
  }
};

/** Danh sách hồ sơ nhân viên (giả, lưu localStorage) + thêm / sửa. */
export const useStaffProfiles = () => {
  const [staff, setStaff] = useState<StaffProfile[]>(read);
  useEffect(() => {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify(staff));
  }, [staff]);
  const upsert = useCallback((s: StaffProfile) => setStaff((all) => (all.some((x) => x.id === s.id) ? all.map((x) => (x.id === s.id ? s : x)) : [...all, s])), []);
  return { staff, upsert };
};
