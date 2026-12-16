import axios, { type AxiosRequestConfig, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios';

/**
 * HTTP client dùng chung cho mọi feature (axios).
 * - Gắn token đăng nhập vào header Authorization.
 * - Bóc phần `data` của ApiResponse backend.
 * - Quy mọi lỗi HTTP / mạng về ApiError (thông điệp tiếng Việt + lỗi từng trường).
 *
 * Gốc URL: để trống thì gọi cùng origin, Vite dev server chuyển /api sang backend (xem vite.config.ts).
 * Đặt VITE_API_BASE_URL khi frontend và backend chạy ở hai địa chỉ khác nhau.
 */

// ---------- Phiên đăng nhập ----------

const ACCESS_TOKEN_KEY = 'moveflow.accessToken';
const REFRESH_TOKEN_KEY = 'moveflow.refreshToken';
const ROLES_KEY = 'moveflow.roles';
const USER_KEY = 'moveflow.user';

/** Thông tin hiển thị của người đang đăng nhập (tên trên header, menu tài khoản). */
export interface SessionUser {
  email: string;
  fullName: string | null;
  phoneNumber?: string | null;
  /** Mã khách hàng hoặc mã nhân viên. */
  code?: string | null;
}

/** Phát ra khi thông tin người dùng của phiên đổi (đăng nhập, sửa hồ sơ, đăng xuất). */
export const SESSION_USER_EVENT = 'moveflow:session-user';

const read = (key: string): string | null => {
  try {
    return window.localStorage.getItem(key);
  } catch {
    return null;
  }
};
const write = (key: string, value: string): void => {
  try {
    window.localStorage.setItem(key, value);
  } catch {
    /* trình duyệt chặn bộ nhớ: phiên chỉ sống tới khi tải lại trang */
  }
};
const remove = (key: string): void => {
  try {
    window.localStorage.removeItem(key);
  } catch {
    /* bỏ qua */
  }
};

/**
 * Lưu phiên đăng nhập: access token (15 phút), refresh token (1 ngày) và vai trò lấy từ lúc đăng nhập.
 * Vai trò chỉ dùng để giao diện chọn đúng khu vực; quyền thật vẫn do backend kiểm.
 */
export const tokenStorage = {
  get: (): string | null => read(ACCESS_TOKEN_KEY),
  getRefresh: (): string | null => read(REFRESH_TOKEN_KEY),
  getRoles: (): string[] => {
    const raw = read(ROLES_KEY);
    if (!raw) return [];
    try {
      const parsed: unknown = JSON.parse(raw);
      return Array.isArray(parsed) ? parsed.map(String) : [];
    } catch {
      return [];
    }
  },
  /** Chuỗi JSON thô, dùng làm snapshot ổn định cho useSyncExternalStore. */
  getUserRaw: (): string | null => read(USER_KEY),
  setUser: (user: SessionUser): void => {
    write(USER_KEY, JSON.stringify(user));
    window.dispatchEvent(new Event(SESSION_USER_EVENT));
  },
  set: (token: string): void => write(ACCESS_TOKEN_KEY, token),
  setTokens: (accessToken: string, refreshToken?: string | null): void => {
    write(ACCESS_TOKEN_KEY, accessToken);
    if (refreshToken) write(REFRESH_TOKEN_KEY, refreshToken);
  },
  setSession: (accessToken: string, refreshToken: string, roles: string[]): void => {
    write(ACCESS_TOKEN_KEY, accessToken);
    write(REFRESH_TOKEN_KEY, refreshToken);
    write(ROLES_KEY, JSON.stringify(roles));
  },
  clear: (): void => {
    remove(ACCESS_TOKEN_KEY);
    remove(REFRESH_TOKEN_KEY);
    remove(ROLES_KEY);
    remove(USER_KEY);
    window.dispatchEvent(new Event(SESSION_USER_EVENT));
  },
};

/** Phát ra khi phiên hết hạn hẳn (refresh token cũng hỏng); RequireRole nghe và đưa về trang đăng nhập. */
export const SESSION_EXPIRED_EVENT = 'moveflow:session-expired';

const expireSession = (): void => {
  tokenStorage.clear();
  window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT));
};

// ---------- Kiểu dữ liệu chung của backend ----------

/** Vỏ chung mọi response của backend (common/dto/ApiResponse). */
export interface ApiResponse<T> {
  code: number;
  message?: string;
  data?: T;
  errors?: unknown;
}

/** Trang dữ liệu (common/dto/PageResponse). */
export interface PageResponse<T> {
  pageNo: number;
  pageSize: number;
  totalPages: number;
  totalElements: number;
  last: boolean;
  items: T[];
}

// ---------- Lỗi ----------

/** Lỗi từ backend: code nghiệp vụ (vd 4002, 5002), thông điệp tiếng Việt và lỗi từng trường nếu có. */
export class ApiError extends Error {
  readonly status: number;
  readonly code: number | null;
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, code: number | null, message: string, fieldErrors: Record<string, string> = {}) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.fieldErrors = fieldErrors;
  }

  /** Chưa đăng nhập hoặc token hết hạn. */
  get unauthorized(): boolean {
    return this.status === 401;
  }
}

/** Validation lỗi của backend có thể là map {field: message} hoặc danh sách; quy về map. */
const toFieldErrors = (errors: unknown): Record<string, string> => {
  if (!errors || typeof errors !== 'object') return {};
  if (Array.isArray(errors)) {
    const out: Record<string, string> = {};
    errors.forEach((e) => {
      if (e && typeof e === 'object' && 'field' in e && 'message' in e) out[String(e.field)] = String(e.message);
    });
    return out;
  }
  return Object.fromEntries(Object.entries(errors as Record<string, unknown>).map(([k, v]) => [k, String(v)]));
};

const fallbackMessage = (status: number): string => {
  if (status === 401) return 'Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.';
  if (status === 403) return 'Bạn không có quyền thực hiện thao tác này.';
  if (status === 404) return 'Không tìm thấy dữ liệu.';
  if (status >= 500) return 'Máy chủ đang gặp sự cố, vui lòng thử lại sau.';
  return 'Yêu cầu không hợp lệ.';
};

/** Thông điệp hiển thị cho mọi loại lỗi. */
export const errorMessage = (e: unknown): string => {
  if (e instanceof ApiError) return e.message;
  if (e instanceof Error && e.message) return e.message;
  return 'Đã có lỗi xảy ra, vui lòng thử lại.';
};

// ---------- Axios instance ----------

const BASE_URL = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/$/, '') ?? '';

export const httpClient = axios.create({
  baseURL: BASE_URL,
  headers: { Accept: 'application/json' },
});

httpClient.interceptors.request.use((config) => {
  const token = tokenStorage.get();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// ---------- Làm mới access token ----------

/** Lời gọi refresh đang chạy: nhiều request cùng gặp 401 thì chỉ refresh một lần rồi dùng chung kết quả. */
let refreshing: Promise<string> | null = null;

const refreshAccessToken = (): Promise<string> => {
  if (!refreshing) {
    const refreshToken = tokenStorage.getRefresh();
    // Gọi bằng axios gốc, không qua httpClient, để không lặp vào interceptor này
    const request: Promise<string> = refreshToken
      ? axios
          .post<ApiResponse<{ accessToken: string; refreshToken: string }>>(`${BASE_URL}/api/auth/refresh-token`, { refreshToken })
          .then((res) => {
            const data = res.data?.data;
            if (!data?.accessToken) throw new Error('Không nhận được access token mới');
            tokenStorage.setTokens(data.accessToken, data.refreshToken);
            return data.accessToken;
          })
      : Promise.reject(new Error('Chưa có refresh token'));
    refreshing = request.finally(() => {
      refreshing = null;
    });
  }
  return refreshing;
};

type RetriableConfig = InternalAxiosRequestConfig & { _retried?: boolean };

httpClient.interceptors.response.use(
  (res) => res,
  async (error: unknown) => {
    // Hủy request (đổi trang, đổi tham số): giữ nguyên để nơi gọi bỏ qua
    if (axios.isCancel(error)) return Promise.reject(error);
    if (axios.isAxiosError<ApiResponse<unknown>>(error) && error.response) {
      const { status, data } = error.response;
      const original = error.config as RetriableConfig | undefined;
      // Đăng nhập sai mật khẩu cũng trả 401: các API /api/auth/ không refresh
      const isAuthCall = original?.url?.includes('/api/auth/') ?? false;

      if (status === 401 && !isAuthCall && original) {
        if (!original._retried && tokenStorage.getRefresh()) {
          original._retried = true;
          try {
            // Request gửi đi bằng token cũ nhưng request khác đã refresh xong: dùng luôn token mới, không refresh lần nữa
            const sentToken = String(original.headers.Authorization ?? '').replace(/^Bearer /, '');
            const current = tokenStorage.get();
            const token = current && current !== sentToken ? current : await refreshAccessToken();
            original.headers.Authorization = `Bearer ${token}`;
            return await httpClient(original);
          } catch (retryError) {
            // Request gửi lại vẫn lỗi (không phải lỗi refresh): trả lỗi đó cho nơi gọi
            if (retryError instanceof ApiError) return Promise.reject(retryError);
            expireSession();
          }
        } else if (tokenStorage.get()) {
          expireSession();
        }
      }

      return Promise.reject(
        new ApiError(status, data?.code ?? null, data?.message || fallbackMessage(status), toFieldErrors(data?.errors)),
      );
    }
    return Promise.reject(new ApiError(0, null, 'Không kết nối được máy chủ. Kiểm tra mạng hoặc thử lại sau.'));
  },
);

const unwrap = <T>(req: Promise<AxiosResponse<ApiResponse<T>>>): Promise<T> => req.then((res) => res.data?.data as T);

/** Gọi API và nhận thẳng phần `data` của ApiResponse. */
export const http = {
  get: <T>(url: string, config?: AxiosRequestConfig) => unwrap<T>(httpClient.get(url, config)),
  post: <T>(url: string, body?: unknown, config?: AxiosRequestConfig) => unwrap<T>(httpClient.post(url, body, config)),
  put: <T>(url: string, body?: unknown, config?: AxiosRequestConfig) => unwrap<T>(httpClient.put(url, body, config)),
  patch: <T>(url: string, body?: unknown, config?: AxiosRequestConfig) => unwrap<T>(httpClient.patch(url, body, config)),
  delete: <T>(url: string, config?: AxiosRequestConfig) => unwrap<T>(httpClient.delete(url, config)),
};
