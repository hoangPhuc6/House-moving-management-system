import { useMemo } from 'react';
import { useSessionUser } from '@/features/auth/hooks';
import { userApi, type ApiUser, type StaffProfileBody } from '@/features/admin/services/userApi';
import { useApiQuery } from '@/hooks/useApiQuery';
import { uid } from '@/services/format';
import { nextStaffCode, staffChangeBlocker } from '@/services/staff';
import { bridgeEnabled } from '@/services/store/apiBridge';
import { useApp } from '@/services/store/AppStore';
import { useCatalog } from '@/services/store/CatalogStore';
import type { StaffMember, UserAccount, UserRole } from '@/types';

export interface NewUser {
  name: string;
  email: string;
  phone: string;
  role: UserRole;
  /** Bắt buộc khi role là STAFF. */
  profile: StaffMember | null;
  /** Ngày vào làm (ISO) của Nhân viên / Điều phối, để tính lương tháng đầu. */
  hireDate?: string;
}

/**
 * Dữ liệu và thao tác của trang Tài khoản & phân quyền: đăng nhập thật thì gọi API, chưa đăng nhập thì chạy trên dữ liệu
 * demo. Mọi thao tác trả câu thông báo thành công, ném lỗi khi không làm được.
 */
export interface UserAdmin {
  live: boolean;
  loading: boolean;
  error: unknown;
  reload: () => void;
  users: UserAccount[];
  /** Nhân viên vận chuyển; Điều phối cũng có mã NV nhưng không nằm ở đây vì không đi chuyến. */
  staff: StaffMember[];
  /** Mọi mã NV đã cấp, gồm cả của Điều phối: để gợi ý mã kế tiếp và báo trùng. */
  staffCodes: string[];
  /** Tài khoản đang đăng nhập: không tự khóa, tự đổi vai trò. */
  selfEmail: string | null;
  create: (u: NewUser) => Promise<{ message: string; setupLink: string | null }>;
  /** openProfileOf: hồ sơ nhân viên vừa tạo, nên mở để bổ sung. */
  changeRole: (u: UserAccount, role: UserRole) => Promise<{ message: string; openProfileOf: string | null }>;
  toggleLock: (u: UserAccount) => Promise<string>;
  saveInfo: (u: UserAccount, name: string, phone: string, hireDate?: string) => Promise<string>;
  saveProfile: (s: StaffMember) => Promise<string>;
  sendPasswordLink: (u: UserAccount) => Promise<{ message: string; setupLink: string | null }>;
}

// Cùng khóa "u<id>" với danh sách nhân sự của apiBridge để kiểm được người đang trong lệnh nào.
const keyOf = (id: number) => `u${id}`;
const idOf = (key: string) => Number(key.slice(1));

/** Người hưởng lương: có mã NV và ngày vào làm. */
export const isEmployee = (role: UserRole | null) => role === 'STAFF' || role === 'COORDINATOR';

const toAccount = (u: ApiUser): UserAccount => ({
  id: keyOf(u.id),
  name: u.fullName,
  email: u.email,
  phone: u.phoneNumber ?? '',
  role: u.role ?? 'CUSTOMER',
  staffCode: isEmployee(u.role) ? u.staff?.staffCode : null,
  hireDate: isEmployee(u.role) ? u.staff?.hireDate : null,
  locked: !u.isActive,
  emailVerified: u.emailVerified,
});

const toStaff = (u: ApiUser): StaffMember | null =>
  u.staff && u.role !== 'COORDINATOR'
    ? {
        id: keyOf(u.id),
        code: u.staff.staffCode ?? '',
        name: u.fullName,
        phone: u.phoneNumber ?? '',
        userId: keyOf(u.id),
        skills: u.staff.skills,
        license: u.staff.licenseClass ? { licenseClass: u.staff.licenseClass === 'B2' ? 'B2' : 'C', expiresAt: u.staff.licenseExpiresAt ?? '' } : null,
        status: u.staff.workStatus,
      }
    : null;

const profileBody = (s: StaffMember): StaffProfileBody => ({
  staffCode: s.code,
  skills: s.skills,
  licenseClass: s.license?.licenseClass,
  licenseExpiresAt: s.license?.expiresAt,
  workStatus: s.status === 'RESIGNED' ? 'RESIGNED' : 'ACTIVE',
});

export const useUserAdmin = (): UserAdmin => {
  const { state, dispatch, reload: reloadApp } = useApp();
  const { catalog, dispatchCatalog } = useCatalog();
  const session = useSessionUser();
  const live = bridgeEnabled();
  const query = useApiQuery((s) => userApi.listAll(s), [], live);
  const liveUsers = useMemo(() => (query.data ?? []).map(toAccount), [query.data]);
  const liveCodes = useMemo(() => (query.data ?? []).flatMap((u) => u.staff?.staffCode ?? []), [query.data]);
  const liveStaff = useMemo(() => (query.data ?? []).map(toStaff).filter((s): s is StaffMember => s !== null), [query.data]);

  if (live) {
    // Danh sách người của các màn Điều phối lấy từ kho chung nên nạp lại cả hai
    const done = <T,>(v: T): T => {
      query.reload();
      void reloadApp?.();
      return v;
    };
    return {
      live,
      loading: query.loading && !query.data,
      error: query.error,
      reload: query.reload,
      users: liveUsers,
      staff: liveStaff,
      staffCodes: liveCodes,
      selfEmail: session?.email ?? null,
      create: async (u) => {
        const r = await userApi.create({
          email: u.email,
          fullName: u.name,
          phoneNumber: u.phone || undefined,
          role: u.role,
          staffProfile: u.profile ? profileBody(u.profile) : undefined,
          hireDate: u.hireDate || undefined,
        });
        return done({ message: r.setupLink ? `Đã tạo tài khoản ${r.email}.` : `Đã tạo tài khoản ${r.email} và gửi email đặt mật khẩu.`, setupLink: r.setupLink });
      },
      changeRole: async (u, role) => {
        const isNew = role === 'STAFF' && !liveStaff.some((s) => s.id === u.id);
        await userApi.changeRole(idOf(u.id), role);
        return done({ message: `Đã đổi vai trò của ${u.name}.`, openProfileOf: isNew ? u.id : null });
      },
      toggleLock: async (u) => {
        const r = await userApi.setActive(idOf(u.id), u.locked);
        const left = r.openWork?.length ? ` Còn việc cần chuyển người khác: ${r.openWork.join(', ')}.` : '';
        return done(u.locked ? `Đã mở khóa ${u.name}.` : `Đã khóa ${u.name}.${left}`);
      },
      saveInfo: async (u, name, phone, hireDate) => {
        await userApi.update(idOf(u.id), { fullName: name, phoneNumber: phone || undefined, hireDate: hireDate || undefined });
        return done(`Đã cập nhật ${name}.`);
      },
      saveProfile: async (s) => {
        await userApi.updateStaffProfile(idOf(s.id), profileBody(s));
        return done(`Đã lưu hồ sơ ${s.name}.`);
      },
      sendPasswordLink: async (u) => {
        const r = await userApi.sendPasswordLink(idOf(u.id));
        return { message: r.setupLink ? `Đã tạo liên kết đặt mật khẩu cho ${u.email}.` : `Đã gửi liên kết đặt mật khẩu tới ${u.email}.`, setupLink: r.setupLink };
      },
    };
  }

  const staff = state.resources.staff;
  const profileOf = (u: UserAccount) => staff.find((s) => s.userId === u.id);
  return {
    live,
    loading: false,
    error: null,
    reload: () => undefined,
    users: catalog.users,
    staff,
    staffCodes: staff.map((s) => s.code),
    selfEmail: null,
    create: async (u) => {
      const id = uid('u');
      dispatchCatalog({ type: 'ADD_USER', user: { id, name: u.name, email: u.email, phone: u.phone, role: u.role } });
      if (u.profile) dispatch({ type: 'UPSERT_STAFF', staff: { ...u.profile, id: uid('st'), userId: id } });
      return { message: `Đã tạo tài khoản ${u.email}.`, setupLink: null };
    },
    /** Rời STAFF → hồ sơ chuyển "nghỉ việc"; vào STAFF → kích hoạt lại / tạo hồ sơ mới. */
    changeRole: async (u, role) => {
      const profile = profileOf(u);
      let openProfileOf: string | null = null;
      if (u.role === 'STAFF' && role !== 'STAFF' && profile && profile.status !== 'RESIGNED') {
        const resigned = { ...profile, status: 'RESIGNED' as const };
        const blocker = staffChangeBlocker(resigned, state.orders);
        if (blocker) throw new Error(blocker);
        dispatch({ type: 'UPSERT_STAFF', staff: resigned });
      }
      if (role === 'STAFF' && u.role !== 'STAFF') {
        if (profile) dispatch({ type: 'UPSERT_STAFF', staff: { ...profile, status: 'ACTIVE' } });
        else {
          openProfileOf = uid('st');
          dispatch({ type: 'UPSERT_STAFF', staff: { id: openProfileOf, code: nextStaffCode(staff.map((s) => s.code)), name: u.name, phone: u.phone, userId: u.id, skills: ['LOAD'], license: null, status: 'ACTIVE' } });
        }
      }
      dispatchCatalog({ type: 'SET_USER_ROLE', id: u.id, role });
      return { message: `Đã đổi vai trò của ${u.name}.`, openProfileOf };
    },
    toggleLock: async (u) => {
      dispatchCatalog({ type: 'TOGGLE_USER_LOCK', id: u.id });
      return u.locked ? `Đã mở khóa ${u.name}.` : `Đã khóa ${u.name}.`;
    },
    saveInfo: async () => {
      throw new Error('Bản demo chưa sửa được thông tin tài khoản.');
    },
    saveProfile: async (s) => {
      dispatch({ type: 'UPSERT_STAFF', staff: s });
      return `Đã lưu hồ sơ ${s.name}.`;
    },
    sendPasswordLink: async (u) => ({ message: `Đã gửi lại email xác thực tới ${u.email}.`, setupLink: null }),
  };
};
