/** Kết quả POST /api/auth/login (identity/dto/response/AuthResponse). */
export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  userId: number;
  email: string;
  fullName: string;
  roles: string[];
}

/** GET/PUT /api/users/me, POST /api/auth/register (identity/dto/response/UserResponse). */
export interface UserProfile {
  id: number;
  email: string;
  fullName: string | null;
  phoneNumber: string | null;
  isActive?: boolean | null;
  roles: string[];
  /** Chỉ khách hàng có. */
  customerCode: string | null;
  /** yyyy-MM-dd, chỉ khách hàng có. */
  birthday?: string | null;
  /** Chỉ nhân viên có. */
  staffCode?: string | null;
  createdAt?: string | null;
}

/** Body POST /api/auth/register (identity/dto/request/RegisterRequest). */
export interface RegisterPayload {
  email: string;
  password: string;
  fullName: string;
  phoneNumber?: string;
  birthday?: string;
}

/** Body PUT /api/users/me (identity/dto/request/UpdateProfileRequest). */
export interface UpdateProfilePayload {
  fullName: string;
  phoneNumber: string;
  birthday?: string | null;
}
