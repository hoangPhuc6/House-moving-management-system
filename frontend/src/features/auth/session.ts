import { useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import type { AppRole } from '@/features/auth/types';
import { authApi } from '@/features/auth/services/authApi';
import type { UserProfile } from '@/features/auth/services/types';
import { ROUTES } from '@/routes/paths';
import { tokenStorage } from '@/services/httpClient';

/** Thứ tự ưu tiên khi tài khoản có nhiều vai trò (trùng bảng roles của backend). */
export const ROLE_PRIORITY: AppRole[] = ['ADMIN', 'COORDINATOR', 'STAFF', 'CUSTOMER'];

export const primaryRole = (roles: string[]): AppRole | null => ROLE_PRIORITY.find((r) => roles.includes(r)) ?? null;

/** Vai trò chính của phiên hiện tại, null nếu chưa đăng nhập. */
export const currentRole = (): AppRole | null => (tokenStorage.get() ? primaryRole(tokenStorage.getRoles()) : null);

/** Đăng xuất: xóa phiên rồi về trang đăng nhập. */
export const useLogout = () => {
  const navigate = useNavigate();
  return useCallback(() => {
    authApi.logout();
    navigate(ROUTES.login, { replace: true });
  }, [navigate]);
};

/** Ghi hồ sơ lấy từ backend vào phiên để header hiển thị đúng người đang đăng nhập. */
export const rememberProfile = (p: UserProfile): void =>
  tokenStorage.setUser({
    email: p.email,
    fullName: p.fullName,
    phoneNumber: p.phoneNumber,
    code: p.customerCode ?? p.staffCode ?? null,
  });
