import { EMAIL_REGEX, MIN_PASSWORD, PHONE_REGEX } from '@/features/auth/constants';
import type { FormErrors, RegisterForm } from '@/features/auth/types';

/** Bỏ khoảng trắng trong số điện thoại người dùng gõ (0912 345 678 → 0912345678). */
export const normalizePhone = (v: string): string => v.replace(/\s/g, '');

/** Tên trường lỗi của backend (RegisterRequest) → tên ô trên form đăng ký. */
const REGISTER_FIELD_MAP: Record<string, keyof RegisterForm> = {
  email: 'email',
  password: 'password',
  fullName: 'fullName',
  phoneNumber: 'phone',
  birthday: 'birthDate',
};

export const mapRegisterFieldErrors = (fieldErrors: Record<string, string>): FormErrors => {
  const out: FormErrors = {};
  Object.entries(fieldErrors).forEach(([k, v]) => {
    const key = REGISTER_FIELD_MAP[k];
    if (key) out[key] = v;
  });
  return out;
};

export const validateEmail = (email: string): string | undefined => {
  if (!email.trim()) return "Vui lòng nhập email";
  if (!EMAIL_REGEX.test(email.trim())) return "Email không hợp lệ";
  return undefined;
};

export const validatePassword = (password: string): string | undefined => {
  if (!password) return "Vui lòng nhập mật khẩu";
  if (password.length < MIN_PASSWORD)
    return `Mật khẩu tối thiểu ${MIN_PASSWORD} ký tự`;
  return undefined;
};

export const validateRegister = (f: RegisterForm): FormErrors => {
  const errors: FormErrors = {};
  if (!f.fullName.trim()) errors.fullName = "Vui lòng nhập họ và tên";
  // Email trùng do backend kiểm khi đăng ký
  errors.email = validateEmail(f.email);
  errors.password = validatePassword(f.password);
  if (!f.confirm) errors.confirm = "Vui lòng xác nhận mật khẩu";
  else if (f.confirm !== f.password)
    errors.confirm = "Mật khẩu xác nhận không khớp";
  // Không bắt buộc — chỉ kiểm tra định dạng khi khách có nhập.
  if (f.phone.trim() && !PHONE_REGEX.test(normalizePhone(f.phone)))
    errors.phone = "Số điện thoại không hợp lệ (VD: 0912 345 678)";
  if (f.birthDate && f.birthDate > new Date().toISOString().slice(0, 10))
    errors.birthDate = "Ngày sinh không được ở tương lai";
  return Object.fromEntries(
    Object.entries(errors).filter(([, v]) => v),
  ) as FormErrors;
};
