import { http, tokenStorage } from '@/services/httpClient';
import type { AuthResponse, UserProfile } from './types';

export const authApi = {
  /**
   * Đăng nhập backend và lưu token cho các lời gọi API sau.
   * Bản tạm trước khi F-01 làm màn đăng nhập thật: lỗi thì token cũ đã bị xóa và lỗi được ném cho nơi gọi xử lý.
   */
  login: async (email: string, password: string): Promise<AuthResponse> => {
    // Token cũ hết hạn có thể làm backend từ chối cả API công khai
    tokenStorage.clear();
    const res = await http.post<AuthResponse>('/api/auth/login', { email: email.trim(), password });
    tokenStorage.set(res.accessToken);
    return res;
  },

  /** Hồ sơ người đang đăng nhập. */
  me: (signal?: AbortSignal) => http.get<UserProfile>('/api/users/me', { signal }),
};
