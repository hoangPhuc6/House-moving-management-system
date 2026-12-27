import { http, type PageResponse } from '@/services/httpClient';
import type { LicenseClass, StaffSkill, UserRole } from '@/types';

/** Hồ sơ nhân viên trong API tài khoản. */
export interface ApiStaffProfile {
  staffId: number;
  staffCode: string | null;
  skills: StaffSkill[];
  licenseClass: string | null;
  licenseExpiresAt: string | null;
  workStatus: 'ACTIVE' | 'RESIGNED';
  hireDate: string | null;
  note: string | null;
}

export interface ApiUser {
  id: number;
  email: string;
  fullName: string;
  phoneNumber: string | null;
  role: UserRole | null;
  isActive: boolean;
  emailVerified: boolean;
  staff: ApiStaffProfile | null;
  /** Có sau khi khóa: việc còn dang dở cần chuyển người khác. */
  openWork: string[] | null;
  /** Có sau khi tạo / cấp lại liên kết mà máy chủ chưa cấu hình gửi thư. */
  setupLink: string | null;
}

export interface StaffProfileBody {
  staffCode?: string;
  skills: StaffSkill[];
  licenseClass?: LicenseClass;
  licenseExpiresAt?: string;
  workStatus?: 'ACTIVE' | 'RESIGNED';
}

const A = '/api/v1/admin/users';

/** Admin quản lý tài khoản và hồ sơ nhân viên. */
export const userApi = {
  listAll: async (signal?: AbortSignal): Promise<ApiUser[]> => {
    const out: ApiUser[] = [];
    for (let page = 0; page < 20; page += 1) {
      const res = await http.get<PageResponse<ApiUser>>(A, { params: { page, size: 100, sort: 'id,desc' }, signal });
      out.push(...res.items);
      if (res.last || res.items.length === 0) break;
    }
    return out;
  },
  create: (body: { email: string; fullName: string; phoneNumber?: string; role: UserRole; staffProfile?: StaffProfileBody; hireDate?: string }) => http.post<ApiUser>(A, body),
  update: (id: number, body: { fullName: string; phoneNumber?: string; hireDate?: string }) => http.put<ApiUser>(`${A}/${id}`, body),
  changeRole: (id: number, role: UserRole) => http.patch<ApiUser>(`${A}/${id}/role`, { role }),
  setActive: (id: number, isActive: boolean) => http.patch<ApiUser>(`${A}/${id}/active`, { isActive }),
  updateStaffProfile: (id: number, body: StaffProfileBody) => http.put<ApiUser>(`${A}/${id}/staff-profile`, body),
  sendPasswordLink: (id: number) => http.post<ApiUser>(`${A}/${id}/password-link`),
};
