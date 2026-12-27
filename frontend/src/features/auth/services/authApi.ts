import { http, tokenStorage } from '@/services/httpClient';
import type { AuthResponse, RegisterPayload, UpdateProfilePayload, UserProfile } from './types';

export const authApi = {
  /** Đăng nhập, lưu access token, refresh token và vai trò cho các lời gọi sau. Lỗi được ném cho nơi gọi hiển thị. */
  login: async (email: string, password: string): Promise<AuthResponse> => {
    // Token cũ hết hạn có thể làm backend từ chối cả API công khai
    tokenStorage.clear();
    const res = await http.post<AuthResponse>('/api/auth/login', { email: email.trim(), password });
    tokenStorage.setSession(res.accessToken, res.refreshToken, res.roles ?? []);
    tokenStorage.setUser({ email: res.email, fullName: res.fullName });
    return res;
  },

  /** Khách tự đăng ký. Backend không trả token, nên đăng ký xong phải gọi login. */
  register: (payload: RegisterPayload) => http.post<UserProfile>('/api/auth/register', payload),

  /** Luôn thành công, không cho biết email có tài khoản hay không. */
  forgotPassword: (email: string) => http.post<void>('/api/auth/forgot-password', { email: email.trim() }),

  /** Đặt mật khẩu mới bằng mã trong liên kết gửi qua email. */
  resetPassword: (token: string, newPassword: string) => http.post<void>('/api/auth/reset-password', { token, newPassword }),

  /** Hồ sơ người đang đăng nhập. */
  me: (signal?: AbortSignal) => http.get<UserProfile>('/api/users/me', { signal }),

  /** Sửa họ tên, số điện thoại; ngày sinh chỉ áp dụng cho khách. */
  updateMe: (payload: UpdateProfilePayload) => http.put<UserProfile>('/api/users/me', payload),

  /** Đổi mật khẩu: các thiết bị khác bị đăng xuất, thiết bị này nhận phiên mới. */
  changePassword: async (currentPassword: string, newPassword: string): Promise<void> => {
    const res = await http.post<AuthResponse>('/api/users/me/password', { currentPassword, newPassword });
    tokenStorage.setSession(res.accessToken, res.refreshToken, res.roles ?? []);
  },

  /** Backend chưa có API thu hồi refresh token, nên đăng xuất chỉ xóa phiên phía trình duyệt. */
  logout: (): void => tokenStorage.clear(),
};
