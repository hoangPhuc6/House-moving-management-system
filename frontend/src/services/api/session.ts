/**
 * Token đăng nhập dùng chung cho mọi lời gọi API.
 * Màn đăng nhập (F-01) gọi setAccessToken sau khi /api/auth/login trả token; đăng xuất gọi clearAccessToken.
 */
const ACCESS_TOKEN_KEY = 'moveflow.accessToken';

export const getAccessToken = (): string | null => {
  try {
    return window.localStorage.getItem(ACCESS_TOKEN_KEY);
  } catch {
    return null;
  }
};

export const setAccessToken = (token: string): void => {
  try {
    window.localStorage.setItem(ACCESS_TOKEN_KEY, token);
  } catch {
    /* trình duyệt chặn bộ nhớ: phiên chỉ sống tới khi tải lại trang */
  }
};

export const clearAccessToken = (): void => {
  try {
    window.localStorage.removeItem(ACCESS_TOKEN_KEY);
  } catch {
    /* bỏ qua */
  }
};
