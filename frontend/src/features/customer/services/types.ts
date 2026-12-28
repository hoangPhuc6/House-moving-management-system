import type { SurveyItem } from '@/features/staff/services/types';
/**
 * Kiểu dữ liệu theo DTO backend (develop-v3). Số tiền / km là BigDecimal nên JSON trả về number.
 * Ngày giờ là LocalDateTime / LocalDate dạng chuỗi ISO không múi giờ.
 * PageResponse dùng chung nằm ở @/services/httpClient.
 */

// ---------- Đơn hàng ----------

export type ServiceMode = 'FULL_PACKAGE' | 'TRUCK_ONLY';

export type BookingStatus =
  | 'NEW_PENDING_SURVEY'
  | 'PENDING_REVIEW'
  | 'SURVEYED_PENDING_CONFIRM'
  | 'QUOTED_PENDING_SCHEDULE'
  | 'ASSIGNED'
  | 'IN_TRANSIT'
  | 'PENDING_PAYMENT_OR_CLAIM'
  | 'COMPLETED'
  | 'CANCELLED'
  | 'EXPIRED';

export type HouseType = 'GROUND_FLOOR' | 'APARTMENT' | 'DEEP_ALLEY';

export type CancelMode = 'REFUND_FULL' | 'REFUND_PARTIAL' | 'FORFEIT' | 'HOLD';

export type ActorRole = 'CUSTOMER' | 'STAFF' | 'COORDINATOR' | 'ADMIN' | 'SYSTEM';

export type SurveyMethod = 'PHOTO' | 'VIDEO_CALL' | 'ON_SITE';

export interface Coordinate {
  lat: number;
  lng: number;
}

export interface RouteCheckRequest {
  pickup: Coordinate;
  dropoff: Coordinate;
}

export interface RouteCheckResponse {
  distanceKm: number;
  depotToPickupKm: number;
  depotToDropoffKm: number;
  outOfServiceArea: boolean;
  serviceRadiusKm: number;
  onSiteSurveyAllowed: boolean;
  freeSurveyRadiusKm: number;
}

export interface BookingLocationRequest {
  province: string;
  ward: string;
  street: string;
  address: string;
  lat: number;
  lng: number;
  houseType: HouseType;
  floor: number;
  note?: string;
}

export interface RequestedServiceRequest {
  serviceId: number;
  quantity: number;
  note?: string;
}

export interface SurveyPreferenceRequest {
  method: SurveyMethod;
  /** yyyy-MM-dd; bỏ trống với PHOTO. */
  date?: string;
  timeSlotId?: number;
}

export interface BookingVehicleRequest {
  vehicleTypeId: number;
  quantity: number;
}

export interface CreateBookingRequest {
  serviceMode: ServiceMode;
  /** yyyy-MM-ddTHH:mm:ss */
  desiredStartAt: string;
  contactName: string;
  contactPhone: string;
  note?: string;
  pickup: BookingLocationRequest;
  dropoff: BookingLocationRequest;
  services: RequestedServiceRequest[];
  survey?: SurveyPreferenceRequest;
  vehicles: BookingVehicleRequest[];
  workers?: number;
  rentalHours?: number;
  /** Mã voucher khách nhập; bỏ trống = không dùng. */
  voucherCode?: string;
}

export interface BookingRouteResponse {
  id: number;
  pickupProvince: string;
  pickupWard: string;
  pickupStreet: string;
  pickupAddress: string;
  pickupLat: number;
  pickupLng: number;
  pickupHouseType: HouseType;
  pickupFloor: number;
  pickupNote: string | null;
  dropoffProvince: string;
  dropoffWard: string;
  dropoffStreet: string;
  dropoffAddress: string;
  dropoffLat: number;
  dropoffLng: number;
  dropoffHouseType: HouseType;
  dropoffFloor: number;
  dropoffNote: string | null;
  estimatedDistanceKm: number | null;
  depotToPickupKm: number | null;
  depotToDropoffKm: number | null;
  outOfServiceArea: boolean | null;
}

export interface BookingServiceResponse {
  id: number;
  serviceId: number;
  serviceName: string;
  unit: string;
  quantity: number;
  note: string | null;
}

export interface BookingVehicleResponse {
  id: number;
  vehicleTypeId: number;
  vehicleTypeName: string;
  quantity: number;
}

export interface BookingAuditLogResponse {
  id: number;
  actorUserId: number | null;
  actorName: string | null;
  actorRole: ActorRole | null;
  action: string;
  detail: string | null;
  oldStatus: BookingStatus | null;
  newStatus: BookingStatus | null;
  createdAt: string;
}

export interface BookingDetailResponse {
  id: number;
  bookingCode: string;
  customerId: number;
  customerName: string;
  contactName: string;
  contactPhone: string;
  serviceMode: ServiceMode;
  status: BookingStatus;
  finalAmount: number | null;
  rentalHours: number | null;
  cancelMode: CancelMode | null;
  cancelReason: string | null;
  cancelledAt: string | null;
  note: string | null;
  desiredStartAt: string;
  createdAt: string;
  updatedAt: string;
  route: BookingRouteResponse | null;
  services: BookingServiceResponse[];
  vehicles: BookingVehicleResponse[];
  /** Chỉ đơn thuê xe: giá tính theo bảng giá hiện tại. */
  priceEstimate: PricingResult | null;
  auditLogs: BookingAuditLogResponse[];
}

export interface BookingSummaryResponse {
  id: number;
  bookingCode: string;
  serviceMode: ServiceMode;
  status: BookingStatus;
  finalAmount: number | null;
  rentalHours: number | null;
  contactName: string;
  contactPhone: string;
  pickupAddress: string;
  dropoffAddress: string;
  desiredStartAt: string;
  createdAt: string;
}

// ---------- Giá ----------

export type QuoteItemCategory = 'VEHICLE' | 'OUT_OF_AREA' | 'LABOR' | 'MATERIAL' | 'SERVICE' | 'SURCHARGE';

export interface PricingLine {
  category: QuoteItemCategory;
  vehicleTypeId: number | null;
  serviceId: number | null;
  itemName: string;
  unit: string;
  quantity: number;
  unitPrice: number;
  lineAmount: number;
  isOffCatalog: boolean;
  note: string | null;
}

export interface PricingResult {
  lines: PricingLine[];
  amount: number;
  discountAmount: number;
  finalAmount: number;
  depositRequired: number;
  basis: {
    distanceKm: number;
    depotToPickupKm: number;
    depotToDropoffKm: number;
    serviceRadiusKm: number;
    workers: number;
    estimatedHours: number;
    floorsFrom: number;
    floorsTo: number;
  } | null;
}

export interface TruckOnlyEstimateRequest {
  pickup: Coordinate;
  dropoff: Coordinate;
  vehicles: BookingVehicleRequest[];
  workers: number;
  rentalHours: number;
  floorsFrom: number;
  floorsTo: number;
  materials: { serviceId: number; quantity: number }[];
}

// ---------- Danh mục ----------

export type ServiceTypeCode = 'LABOR' | 'PACKING' | 'ASSEMBLY' | 'SURCHARGE';

export interface CatalogService {
  id: number;
  serviceTypeId: number;
  serviceTypeName: string;
  name: string;
  description: string | null;
  unit: string;
  basePrice: number;
  isActive: boolean;
  code: string | null;
}

export interface CatalogServiceType {
  id: number;
  code: ServiceTypeCode;
  name: string;
  description: string | null;
  isActive: boolean;
  services: CatalogService[];
}

export interface VehiclePriceTier {
  fromKm: number;
  toKm: number | null;
  pricePerKm: number;
}

export interface VehicleTypeCatalog {
  id: number;
  name: string;
  description: string | null;
  capacityTons: number;
  minFare: number;
  outOfAreaPricePerKm: number;
  maxWorkers: number;
  priceTiers: VehiclePriceTier[];
}

// ---------- Khảo sát ----------

export type SurveyStatus = 'PENDING' | 'ASSIGNED' | 'SUBMITTED' | 'CANCELLED';

export type PhotoCategory = 'ROOMS' | 'BIG' | 'ACCESS' | 'PARKING' | 'OTHER';

export interface SurveyTimeSlot {
  id: number;
  label: string;
  /** HH:mm:ss */
  startTime: string;
  endTime: string;
  isActive: boolean;
}

export interface CustomerSurvey {
  id: number;
  surveyMethod: SurveyMethod;
  status: SurveyStatus;
  surveyDate: string | null;
  timeSlotLabel: string | null;
  staffName: string | null;
  attachmentCount: number;
  canReschedule: boolean;
  /** Chưa nộp kết quả thì khách xin đổi được hình thức. */
  canChangeMethod: boolean;
  canUploadPhotos: boolean;
  /** Danh sách đồ, chỉ có khi người khảo sát đã nộp kết quả. */
  items?: SurveyItem[] | null;
  createdAt: string;
}

export interface SurveyAttachment {
  id: number;
  fileType: 'IMAGE' | 'VIDEO';
  contentType: string | null;
  category: PhotoCategory | null;
  stage: 'SURVEY' | 'PICKUP' | 'DROPOFF';
  subject: string | null;
  source: 'CUSTOMER' | 'SURVEYOR' | 'CREW';
  surveyItemId: number | null;
  /** Có hạn 15 phút; null khi backend chưa cấu hình nơi lưu tệp. */
  accessUrl: string | null;
  uploadedById: number | null;
  uploadedByName: string | null;
  createdAt: string;
}

// ---------- Voucher ----------

export type DiscountType = 'PERCENTAGE' | 'FIXED_AMOUNT';

export type VoucherCheckResult =
  | 'VALID'
  | 'NOT_FOUND'
  | 'INACTIVE'
  | 'NOT_STARTED'
  | 'ENDED'
  | 'WRONG_SERVICE_MODE'
  | 'TOTAL_LIMIT_REACHED'
  | 'CUSTOMER_LIMIT_REACHED';

/** GET /api/v1/vouchers/check (voucher/dto/response/VoucherCheckResponse). */
export interface VoucherCheckResponse {
  code: string;
  valid: boolean;
  result: VoucherCheckResult;
  message: string;
  name: string | null;
  description: string | null;
  discountType: DiscountType | null;
  discountValue: number | null;
  maxDiscountAmount: number | null;
  minOrderValue: number | null;
  /** null = áp cả hai gói. */
  serviceMode: ServiceMode | null;
  endsAt: string | null;
  remainingForCustomer: number | null;
  /** null = không giới hạn tổng lượt. */
  remainingTotal: number | null;
}

// ---------- Báo giá ----------

export type QuotationStatus = 'SENT' | 'ACCEPTED' | 'REJECTED' | 'SUPERSEDED' | 'EXPIRED';

export interface QuotationItem {
  id: number;
  category: QuoteItemCategory;
  vehicleTypeId: number | null;
  serviceId: number | null;
  itemName: string;
  unit: string;
  quantity: number;
  unitPrice: number;
  lineAmount: number;
  isOffCatalog: boolean;
  note: string | null;
}

/** GET /api/v1/bookings/{bookingId}/quotations (quotation/dto/response/QuotationResponse). */
export interface Quotation {
  id: number;
  bookingId: number;
  bookingCode: string;
  version: number;
  status: QuotationStatus;
  /** null với đơn thuê xe và bản phát sinh / quyết toán. */
  surveyId: number | null;
  amount: number;
  discountAmount: number;
  finalAmount: number;
  depositRequired: number;
  estimatedHours: number | null;
  basis: {
    distanceKm: number | null;
    depotToPickupKm: number | null;
    depotToDropoffKm: number | null;
    serviceRadiusKm: number | null;
    workers: number | null;
    floorsFrom: number | null;
    floorsTo: number | null;
    alleyFromM: number | null;
    alleyToM: number | null;
  } | null;
  note: string | null;
  /** Có hạn = bản lập trước khi cọc (khách cọc là chấp nhận); null = bản phát sinh / quyết toán. */
  validUntil: string | null;
  createdById: number | null;
  createdByName: string | null;
  acceptedAt: string | null;
  createdAt: string;
  items: QuotationItem[];
}

// ---------- Thanh toán ----------

export type PaymentType = 'DEPOSIT' | 'FINAL' | 'REFUND';
export type PaymentMethod = 'CASH' | 'BANK_TRANSFER';
export type PaymentStatus = 'PENDING' | 'SUCCESS' | 'FAILED' | 'CANCELLED';

/**
 * Backend trả số tiền của phần thanh toán dạng chuỗi (@JsonFormat STRING); paymentApi đổi sang number
 * trước khi trả ra, nên các kiểu dưới đây đều là number.
 */
export interface DepositInfo {
  bookingId: number;
  bookingCode: string;
  quotationId: number;
  quotationVersion: number;
  finalAmount: number;
  /** Số còn phải chuyển, đã trừ tiền đã nhận và cọc bảo lưu đang dùng. */
  depositAmount: number;
  /** Tiền đã chuyển mà chưa đủ cọc. */
  receivedAmount: number;
  creditApplied: number;
  /** Nội dung chuyển khoản bắt buộc, ví dụ BK20260001. */
  paymentCode: string;
  bankCode: string | null;
  accountNumber: string | null;
  accountName: string | null;
  /** null khi server chưa cấu hình tài khoản nhận. */
  qrUrl: string | null;
  validUntil: string | null;
}

/** Khoản cọc bảo lưu còn hạn. */
export interface DepositCredit {
  id: number;
  amount: number;
  expiresAt: string;
  sourceBookingCode: string;
  reservedBookingId: number | null;
}

/** Vì sao công ty trả tiền lại (payment/enums/RefundReason). */
export type RefundReason = 'DEPOSIT_CANCEL' | 'CLAIM' | 'OVERPAID' | 'TRANSFER_RETURNED' | 'OTHER';

/** Tài khoản khách nhận tiền hoàn. */
export interface RefundPayee {
  bank: string;
  accountNumber: string;
  accountName: string;
}

/** Các trường chỉ có ở phiếu REFUND. */
export interface RefundInfo {
  refundReason?: RefundReason;
  claimId?: number;
  payeeBank?: string;
  payeeAccountNumber?: string;
  payeeAccountName?: string;
}

export interface CustomerPayment extends RefundInfo {
  id: number;
  bookingId: number;
  bookingCode: string;
  paymentMethod: PaymentMethod;
  paymentType: PaymentType;
  amount: number;
  status: PaymentStatus;
  transactionCode?: string;
  confirmedAt?: string;
  note?: string;
  createdAt: string;
}

// ---------- Quyết toán, thanh toán cuối ----------

export type FieldStage = 'NOT_STARTED' | 'MATERIALS_PICKED' | 'WORKING' | 'MOVING' | 'ARRIVED' | 'HANDED_OVER';

/** GET /api/v1/bookings/{bookingId}/settlement (scheduling/dto/response/SettlementResponse). */
export interface Settlement {
  /** Bản quyết toán chờ khách nếu có, ngược lại là bản đang hiệu lực. */
  quotation: Quotation;
  /** true = quotation đang chờ khách; xác nhận quyết toán sẽ chấp nhận luôn bản này. */
  pendingAcceptance: boolean;
  waitFee: number;
  depositAmount: number;
  /** finalAmount + waitFee − depositAmount. */
  amountDue: number;
  fieldStage: FieldStage | null;
  /** Leader đã gửi quyết toán chưa. */
  sent: boolean;
  /** Khách đã từ chối bản quyết toán mới nhất, chờ Leader gửi lại. */
  rejected: boolean;
  /** Đồng hồ chờ còn chạy thì chưa xác nhận được. */
  waitRunning: boolean;
  confirmed: boolean;
  handoverConfirmedAt: string | null;
}

/** Chuyến của đơn cho khách — scheduling/dto/response/CustomerMovingTripResponse (các trường FE dùng). */
export interface CustomerTrip {
  id: number;
  /** false = đơn không lấy gì ở kho, bỏ bước nhận vật tư. */
  materialsRequired?: boolean;
  fieldStage: FieldStage;
  waitingMinutes?: number;
  waitFee?: number;
  licensePlates?: string[];
  leader?: { fullName: string; phoneNumber: string | null };
}

/** GET /api/v1/bookings/{bookingId}/moving-history; trip vắng mặt = chưa xếp lịch. */
export interface CustomerMovingHistory {
  bookingId: number;
  bookingCode: string;
  bookingStatus: BookingStatus;
  trip?: CustomerTrip;
}

/** GET /api/v1/payments/bookings/{bookingId}/final-info; số tiền đã đổi sang number. */
export interface FinalPaymentInfo {
  bookingId: number;
  bookingCode: string;
  bookingStatus: BookingStatus;
  finalAmount: number;
  waitFee: number;
  depositPaid: number;
  /** Âm nghĩa là cọc nhiều hơn số phải trả. */
  amountDue: number;
  finalPaid: number;
  /** Còn phải thu, không âm. */
  remaining: number;
  /** Đã mở thanh toán cuối (khách đã xác nhận quyết toán). */
  open: boolean;
  closedReason: string | null;
  slipRequired: boolean;
  slipReturned: boolean;
  paymentCode: string;
  bankCode: string | null;
  accountNumber: string | null;
  accountName: string | null;
  qrUrl: string | null;
}

// ---------- Khiếu nại ----------

export type ClaimStatus = 'OPEN' | 'INVESTIGATING' | 'PENDING_APPROVAL' | 'APPROVED' | 'REJECTED';

export interface ClaimEligibility {
  canClaim: boolean;
  /** Lý do không khiếu nại được; null khi canClaim. */
  reason: string | null;
  /** Hạn khiếu nại = lúc xác nhận quyết toán + claim_window_hours. */
  deadline: string | null;
  /** Khiếu nại chưa có kết quả của đơn (mỗi đơn chỉ một). */
  openClaimId: number | null;
}

export interface ClaimAttachment {
  id: number;
  fileType: 'IMAGE' | 'VIDEO';
  contentType: string | null;
  /** Có hạn; null khi chưa cấu hình nơi lưu tệp. */
  accessUrl: string | null;
  createdAt: string;
}

export interface Claim {
  id: number;
  bookingId: number;
  bookingCode: string;
  status: ClaimStatus;
  description: string;
  reportedById: number | null;
  reportedByName: string | null;
  /** Chỉ có khi đã APPROVED / REJECTED. */
  agreedAmount: number | null;
  /** Phiếu chi bồi thường: PENDING chờ chuyển, SUCCESS đã chuyển, FAILED Admin không trả khoản này. */
  payoutStatus?: PaymentStatus;
  payoutPaidAt?: string;
  handlingNote: string | null;
  approvedById: number | null;
  approvedByName: string | null;
  createdAt: string;
  resolvedAt: string | null;
  attachments: ClaimAttachment[];
}

// ---------- Đánh giá ----------

export interface Feedback {
  id: number;
  bookingId: number;
  bookingCode: string;
  rating: number;
  comment: string | null;
  status: 'VISIBLE' | 'HIDDEN';
  customerId: number | null;
  customerName: string | null;
  customerDisplayName: string | null;
  createdAt: string;
}
