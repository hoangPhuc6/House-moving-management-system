import axios, { type AxiosRequestConfig, type AxiosResponse } from 'axios';

/**
 * HTTP client dùng chung cho mọi feature (axios).
 * - Gắn token đăng nhập vào header Authorization.
 * - Bóc phần `data` của ApiResponse backend.
 * - Quy mọi lỗi HTTP / mạng về ApiError (thông điệp tiếng Việt + lỗi từng trường).
 *
 * Gốc URL: để trống thì gọi cùng origin, Vite dev server chuyển /api sang backend (xem vite.config.ts).
 * Đặt VITE_API_BASE_URL khi frontend và backend chạy ở hai địa chỉ khác nhau.
 */

// ---------- Token đăng nhập ----------

const ACCESS_TOKEN_KEY = 'moveflow.accessToken';

export const tokenStorage = {
  get: (): string | null => {
    try {
      return window.localStorage.getItem(ACCESS_TOKEN_KEY);
    } catch {
      return null;
    }
  },
  set: (token: string): void => {
    try {
      window.localStorage.setItem(ACCESS_TOKEN_KEY, token);
    } catch {
      /* trình duyệt chặn bộ nhớ: phiên chỉ sống tới khi tải lại trang */
    }
  },
  clear: (): void => {
    try {
      window.localStorage.removeItem(ACCESS_TOKEN_KEY);
    } catch {
      /* bỏ qua */
    }
  },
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

export const httpClient = axios.create({
  baseURL: (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/$/, '') ?? '',
  headers: { Accept: 'application/json' },
});

httpClient.interceptors.request.use((config) => {
  const token = tokenStorage.get();
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

httpClient.interceptors.response.use(
  (res) => res,
  (error: unknown) => {
    // Hủy request (đổi trang, đổi tham số): giữ nguyên để nơi gọi bỏ qua
    if (axios.isCancel(error)) return Promise.reject(error);
    if (axios.isAxiosError<ApiResponse<unknown>>(error) && error.response) {
      const { status, data } = error.response;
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
