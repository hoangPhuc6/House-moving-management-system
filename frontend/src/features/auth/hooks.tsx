import { useEffect, useMemo, useState, useSyncExternalStore } from 'react';
import { ProfileModal } from '@/features/auth/components/ProfileModal';
import { ROLE_TITLE } from '@/features/auth/constants';
import { authApi } from '@/features/auth/services/authApi';
import { currentRole, rememberProfile } from '@/features/auth/session';
import type { AppRole } from '@/features/auth/types';
import type { AppUser } from '@/layouts/shell';
import { SESSION_USER_EVENT, type SessionUser, tokenStorage } from '@/services/httpClient';

/** Mở màn hồ sơ từ menu tài khoản: trả hàm mở và phần tử modal để layout tự đặt vào. */
export const useProfileModal = () => {
  const [open, setOpen] = useState(false);
  return {
    openProfile: () => setOpen(true),
    profileModal: <ProfileModal open={open} onClose={() => setOpen(false)} />,
  };
};

const subscribe = (onChange: () => void) => {
  window.addEventListener(SESSION_USER_EVENT, onChange);
  // Đăng nhập / đăng xuất ở tab khác
  window.addEventListener('storage', onChange);
  return () => {
    window.removeEventListener(SESSION_USER_EVENT, onChange);
    window.removeEventListener('storage', onChange);
  };
};

const parseUser = (raw: string | null): SessionUser | null => {
  if (!raw) return null;
  try {
    return JSON.parse(raw) as SessionUser;
  } catch {
    return null;
  }
};

/** "Nguyễn Thị Lan" → "NL"; một từ → hai chữ đầu. */
export const initialsOf = (name: string): string => {
  const words = name.trim().split(/\s+/).filter(Boolean);
  const first = words[0] ?? '';
  const last = words[words.length - 1] ?? '';
  if (!first) return '?';
  if (words.length === 1) return first.slice(0, 2).toUpperCase();
  return (first.charAt(0) + last.charAt(0)).toUpperCase();
};

/** Thông tin người đang đăng nhập (đọc từ phiên). */
export const useSessionUser = (): SessionUser | null => {
  const raw = useSyncExternalStore(subscribe, tokenStorage.getUserRaw);
  return useMemo(() => parseUser(raw), [raw]);
};

/**
 * Người đang đăng nhập, dạng hiển thị trên header. Dòng chức danh theo vai trò chính của phiên
 * (Admin mở khu Điều phối vẫn hiện "Quản trị viên"); `areaRole` chỉ dùng khi chưa đọc được vai trò.
 * Dùng ngay tên lưu lúc đăng nhập, rồi gọi /api/users/me một lần để lấy đủ hồ sơ (số điện thoại, mã).
 */
export const useCurrentUser = (areaRole: AppRole): AppUser => {
  const user = useSessionUser();
  const role = currentRole() ?? areaRole;

  useEffect(() => {
    if (!tokenStorage.get()) return;
    const controller = new AbortController();
    authApi
      .me(controller.signal)
      .then(rememberProfile)
      .catch(() => {
        /* giữ tên lưu lúc đăng nhập; lỗi phiên đã có interceptor xử lý */
      });
    return () => controller.abort();
  }, []);

  return useMemo(() => {
    const name = user?.fullName?.trim() || user?.email || 'Người dùng';
    const title = user?.code ? `${ROLE_TITLE[role]} · ${user.code}` : ROLE_TITLE[role];
    return { name, title, initials: initialsOf(name) };
  }, [user, role]);
};
