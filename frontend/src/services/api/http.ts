import { getAccessToken } from './session';

/**
 * Gốc URL backend. Để trống thì gọi cùng origin, Vite dev server chuyển /api sang backend (xem vite.config.ts).
 * Đặt VITE_API_BASE_URL khi frontend và backend chạy ở hai địa chỉ khác nhau.
 */
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/$/, '') ?? '';

/** Vỏ chung mọi response của backend (common/dto/ApiResponse). */
interface ApiEnvelope<T> {
  code: number;
  message?: string;
  data?: T;
  errors?: unknown;
}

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

type Query = Record<string, string | number | boolean | null | undefined>;

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  query?: Query;
  /** Gửi dạng JSON. */
  body?: unknown;
  /** Gửi dạng multipart (tải tệp); không đặt Content-Type để trình duyệt tự thêm boundary. */
  form?: FormData;
  signal?: AbortSignal;
}

const buildUrl = (path: string, query?: Query): string => {
  const url = `${API_BASE_URL}${path}`;
  if (!query) return url;
  const params = new URLSearchParams();
  Object.entries(query).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') params.append(k, String(v));
  });
  const qs = params.toString();
  return qs ? `${url}?${qs}` : url;
};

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

/** Gọi API, trả phần data của ApiResponse; lỗi HTTP hoặc lỗi mạng ném ApiError. */
export const apiRequest = async <T>(path: string, { method = 'GET', query, body, form, signal }: RequestOptions = {}): Promise<T> => {
  const headers: Record<string, string> = { Accept: 'application/json' };
  const token = getAccessToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';

  let res: Response;
  try {
    res = await fetch(buildUrl(path, query), {
      method,
      headers,
      body: form ?? (body !== undefined ? JSON.stringify(body) : undefined),
      signal,
    });
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') throw e;
    throw new ApiError(0, null, 'Không kết nối được máy chủ. Kiểm tra mạng hoặc thử lại sau.');
  }

  let envelope: ApiEnvelope<T> | null = null;
  const text = await res.text();
  if (text) {
    try {
      envelope = JSON.parse(text) as ApiEnvelope<T>;
    } catch {
      envelope = null;
    }
  }

  if (!res.ok) {
    throw new ApiError(res.status, envelope?.code ?? null, envelope?.message || fallbackMessage(res.status), toFieldErrors(envelope?.errors));
  }
  return envelope?.data as T;
};

/** Thông điệp hiển thị cho mọi loại lỗi. */
export const errorMessage = (e: unknown): string => {
  if (e instanceof ApiError) return e.message;
  if (e instanceof Error && e.message) return e.message;
  return 'Đã có lỗi xảy ra, vui lòng thử lại.';
};
