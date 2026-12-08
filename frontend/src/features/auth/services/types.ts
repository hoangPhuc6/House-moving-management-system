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

/** GET /api/users/me (identity/dto/response/UserResponse). */
export interface UserProfile {
  id: number;
  email: string;
  fullName: string | null;
  phoneNumber: string | null;
  roles: string[];
  customerCode: string | null;
}
