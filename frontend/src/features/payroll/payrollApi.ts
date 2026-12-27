import { ApiError, http } from '@/services/httpClient';

export type PayrollStatus = 'DRAFT' | 'APPROVED' | 'PAID';
/** STAFF = vận chuyển, tính công theo giờ; COORDINATOR = lương tháng cố định. */
export type PayrollRole = 'STAFF' | 'COORDINATOR';
export type AdjustmentType = 'BONUS' | 'ADVANCE' | 'DAMAGE' | 'INSURANCE' | 'TAX';

/** Mức lương, tháng dạng yyyy-MM (payroll/dto/response/SalaryConfigResponse). */
export interface SalaryConfig {
  id: number;
  effectiveMonth: string;
  baseSalary: number;
  includedTripPay: number;
  hourlyRate: number;
  driverTripAllowance: number;
}

export interface StaffSalary {
  staffId: number;
  staffCode: string | null;
  fullName: string;
  active: boolean;
  role: PayrollRole;
  /** null = chưa có mức lương cho tháng này. */
  current: SalaryConfig | null;
  history: SalaryConfig[];
}

export interface PayrollSummary {
  id: number;
  month: string;
  staffId: number;
  staffCode: string | null;
  fullName: string;
  role: PayrollRole;
  status: PayrollStatus;
  baseSalary: number;
  standardDays: number;
  preHireDays: number;
  unpaidDays: number;
  basePay: number;
  includedPay: number;
  tripCount: number;
  totalHours: number;
  hourlyRate: number;
  tripPayTotal: number;
  tripExtraPay: number;
  driverPay: number;
  bonusTotal: number;
  deductionTotal: number;
  grossPay: number;
  netPay: number;
  /** Còn chuyến chờ Admin nhập giờ. */
  needsReview: boolean;
  approvedAt?: string | null;
  paidAt?: string | null;
}

export interface PayrollTrip {
  /** null ở bản tạm tính (chưa lưu). */
  id: number | null;
  bookingCode: string;
  handedOverAt: string;
  role: 'DRIVER' | 'LOADER';
  replacedMidTrip: boolean;
  /** null = chưa có giờ, Admin phải nhập. */
  hours?: number | null;
  tripPay: number;
  driverAllowance: number;
  manual: boolean;
  needsReview: boolean;
  note?: string | null;
}

export interface PayrollAdjustment {
  id: number;
  type: AdjustmentType;
  amount: number;
  reason: string;
}

export interface StaffLeave {
  reason: 'LEAVE' | 'SICK' | 'OTHER';
  fromDate: string;
  toDate: string;
  note?: string | null;
}

export interface PayrollDetail {
  summary: PayrollSummary;
  maxDamage: number;
  trips: PayrollTrip[];
  adjustments: PayrollAdjustment[];
  leaves: StaffLeave[];
}

export interface PayrollMonth {
  month: string;
  /** Tháng đã hết: mới duyệt được. */
  ended: boolean;
  totalGross: number;
  totalNet: number;
  totalPaid: number;
  items: PayrollSummary[];
  staffWithoutConfig: { staffId: number; staffCode: string | null; fullName: string }[];
}

export type SaveSalaryConfig = Omit<SalaryConfig, 'id'>;
export type SaveTrip = { hours: number; driverAllowance: number; note: string };

/** Lỗi nhập liệu: hiện câu lỗi của từng trường thay cho câu chung "Dữ liệu không hợp lệ". */
const withFieldErrors = async <T>(request: Promise<T>): Promise<T> => {
  try {
    return await request;
  } catch (e) {
    const messages = e instanceof ApiError ? Object.values(e.fieldErrors) : [];
    throw messages.length ? new Error(messages.join('. ')) : e;
  }
};

const BASE = '/api/v1/admin/payrolls';
const CONFIG = '/api/v1/admin/salary-configs';
const MINE = '/api/v1/payslips';

export const payrollApi = {
  month: (month: string, signal?: AbortSignal) => http.get<PayrollMonth>(BASE, { params: { month }, signal }),
  generate: (month: string) => http.post<PayrollMonth>(`${BASE}/generate`, { month }),
  detail: (id: number, signal?: AbortSignal) => http.get<PayrollDetail>(`${BASE}/${id}`, { signal }),
  setUnpaidDays: (id: number, unpaidDays: number) => withFieldErrors(http.patch<PayrollDetail>(`${BASE}/${id}/unpaid-days`, { unpaidDays })),
  saveTrip: (id: number, tripId: number, body: SaveTrip) => withFieldErrors(http.put<PayrollDetail>(`${BASE}/${id}/trips/${tripId}`, body)),
  addAdjustment: (id: number, body: Omit<PayrollAdjustment, 'id'>) =>
    withFieldErrors(http.post<PayrollDetail>(`${BASE}/${id}/adjustments`, body)),
  removeAdjustment: (id: number, adjustmentId: number) => http.delete<PayrollDetail>(`${BASE}/${id}/adjustments/${adjustmentId}`),
  approve: (id: number) => http.patch<PayrollDetail>(`${BASE}/${id}/approve`),
  reopen: (id: number) => http.patch<PayrollDetail>(`${BASE}/${id}/reopen`),
  pay: (id: number) => http.patch<PayrollDetail>(`${BASE}/${id}/pay`),

  salaries: (signal?: AbortSignal) => http.get<StaffSalary[]>(CONFIG, { signal }),
  saveSalary: (staffId: number, body: SaveSalaryConfig) => withFieldErrors(http.put<SalaryConfig>(`${CONFIG}/staff/${staffId}`, body)),

  /** Nhân viên và Điều phối xem phiếu lương của mình: chỉ tháng đã duyệt hoặc đã trả. */
  mine: (signal?: AbortSignal) => http.get<PayrollSummary[]>(MINE, { signal }),
  myDetail: (id: number, signal?: AbortSignal) => http.get<PayrollDetail>(`${MINE}/${id}`, { signal }),
  /** Tạm tính tháng đang chạy, chưa gồm thưởng / khấu trừ; null = chưa có mức lương. */
  myEstimate: async (signal?: AbortSignal) => (await http.get<PayrollDetail | null>(`${MINE}/estimate`, { signal })) ?? null,
};
