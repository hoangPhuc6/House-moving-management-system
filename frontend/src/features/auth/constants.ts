import { Headset, type LucideIcon, ShieldCheck, Truck, User } from 'lucide-react';
import type { AppRole, RegisterForm } from '@/features/auth/types';

export const MIN_PASSWORD = 6;

/** Trùng mật khẩu tài khoản mẫu trong seed backend (V2__seed.sql). */
export const DEMO_PASSWORD = "Password@123";

export const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** Trùng quy tắc của backend (UpdateProfileRequest): số 0 đầu, tổng 10–11 chữ số. Bỏ khoảng trắng trước khi kiểm. */
export const PHONE_REGEX = /^0\d{9,10}$/;

export const DEMO_ACCOUNTS: {
  role: AppRole;
  label: string;
  email: string;
  icon: LucideIcon;
}[] = [
  {
    role: "CUSTOMER",
    label: "Khách hàng",
    email: "lan.nguyen@gmail.com",
    icon: User,
  },
  {
    role: "STAFF",
    label: "NV vận chuyển",
    email: "hung.tv@moveflow.vn",
    icon: Truck,
  },
  {
    role: "COORDINATOR",
    label: "Điều phối viên",
    email: "chau.lm@moveflow.vn",
    icon: Headset,
  },
  {
    role: "ADMIN",
    label: "Admin Kho & TC",
    email: "trang.pt@moveflow.vn",
    icon: ShieldCheck,
  },
];

export const EMPTY_FORM: RegisterForm = {
  fullName: "",
  email: "",
  password: "",
  confirm: "",
  phone: "",
  birthDate: "",
};

/** Dòng phụ dưới tên người dùng trên header, theo khu vực đang mở. */
export const ROLE_TITLE: Record<AppRole, string> = {
  CUSTOMER: "Khách hàng",
  STAFF: "Nhân viên vận chuyển",
  COORDINATOR: "Điều phối viên",
  ADMIN: "Quản trị viên",
};
