import {
  BadgeCheck,
  Building2,
  Calendar,
  FileText,
  Headset,
  type LucideIcon,
  ScanLine,
  ShieldCheck,
  Store,
  Truck,
  UserRound,
} from 'lucide-react';
import type { Policies } from '@/hooks/usePolicies';
import { formatVND } from '@/services/format';

export const LINKS = [
  { href: '#features', label: 'Dịch vụ' },
  { href: '#process', label: 'Quy trình' },
  { href: '#roles', label: 'Vai trò' },
  { href: '#pricing', label: 'Bảng giá' },
  { href: '#faq', label: 'Hỏi đáp' },
];

/** Số liệu trong câu trả lời lấy từ quy định đang áp dụng. */
export const faqsOf = (p: Policies): [string, string][] => [
  ['Báo giá có thay đổi vào ngày chuyển không?', 'Không, trừ khi hiện trường khác với khảo sát (VD: nhiều đồ hơn, có món cần tháo lắp). Khi đó đội xe gửi báo giá điều chỉnh và chỉ tiếp tục vận chuyển sau khi bạn xác nhận trên web.'],
  ['Báo giá được giữ trong bao lâu?', `Báo giá có hiệu lực ${p.quoteValidHours} giờ. Bạn đồng ý và đặt cọc ${p.depositPercent}% qua VietQR để giữ lịch xe; quá hạn chưa cọc, đơn tự hết hạn. Xe đi trong ngày thì hạn ngắn hơn, dừng trước giờ đi 2 giờ.`],
  ['Tôi có thể dời lịch hoặc hủy đơn không?', `Bạn tự dời lịch miễn phí khi còn trên ${p.rescheduleLockHours} giờ trước giờ khởi hành. Hủy trước ${p.rescheduleLockHours} giờ được hoàn cọc 100%; dưới ${p.rescheduleLockHours} giờ có thể chọn bảo lưu cọc trong 3 tháng.`],
  ['Phí chờ được tính như thế nào?', `${p.waitFreeMinutes} phút chờ đầu tiên miễn phí.${p.waitFeePerHour ? ` Sau đó tính theo phút, ${formatVND(p.waitFeePerHour)} mỗi giờ, ghi rõ trong quyết toán.` : ''}`],
  ['Nếu đồ đạc bị hư hỏng thì sao?', `Trong ${p.claimWindowHours} giờ kể từ lúc bạn xác nhận quyết toán, bạn mở đơn và gửi khiếu nại kèm mô tả, ảnh hoặc video. Điều phối đối chiếu với ảnh đội chụp lúc bốc hàng và lúc giao, Admin duyệt số tiền bồi thường rồi chuyển khoản cho bạn.`],
];

export const FOOTER_COLS: { title: string; links: { label: string; href: string }[] }[] = [
  { title: 'Dịch vụ', links: [{ label: 'Chuyển nhà trọn gói', href: '#pricing' }, { label: 'Chỉ thuê xe tải', href: '#pricing' }, { label: 'Báo giá nhanh', href: '#top' }] },
  { title: 'Hệ thống', links: [{ label: 'Quy trình 7 bước', href: '#process' }, { label: 'Vai trò người dùng', href: '#roles' }, { label: 'Tính năng', href: '#features' }] },
  { title: 'Hỗ trợ', links: [{ label: 'Chính sách dời lịch & hủy đơn', href: '#faq' }, { label: 'Phí chờ', href: '#faq' }, { label: 'Khiếu nại & bồi thường', href: '#faq' }] },
];

/** Luồng công việc thực tế của từng vai trò trong ứng dụng (khớp menu & thao tác của từng role). */
export const ROLE_FLOWS: { id: string; role: string; app: string; icon: LucideIcon; summary: string; steps: { title: string; desc: string }[] }[] = [
  {
    id: 'customer',
    role: 'Khách hàng',
    app: 'Web & mobile',
    icon: UserRound,
    summary: 'Đặt lịch, chốt báo giá, theo dõi và thanh toán — tất cả trên một trang đơn hàng.',
    steps: [
      { title: 'Đặt lịch 3 bước', desc: 'Địa điểm & thời gian → chọn gói trọn gói hoặc chỉ thuê xe → xác nhận & gửi. Nhận ngay báo giá tham khảo.' },
      { title: 'Chọn hình thức khảo sát', desc: 'Video call ~10 phút, khảo sát trực tiếp tận nơi, hoặc tự tải ảnh / video đồ đạc. Miễn phí.' },
      { title: 'Đồng ý báo giá & đặt cọc', desc: 'Xem báo giá chi tiết từng dòng, đặt cọc qua VietQR để giữ lịch xe.' },
      { title: 'Theo dõi tiến độ trực tiếp', desc: 'Xem đội xe ở mốc nào, xác nhận báo giá điều chỉnh khi có phát sinh hiện trường, tự dời lịch khi còn sớm.' },
      { title: 'Thanh toán & hỗ trợ sau chuyển', desc: 'Thanh toán phần còn lại qua QR, gửi khiếu nại kèm ảnh nếu có hư hỏng.' },
    ],
  },
  {
    id: 'staff',
    role: 'Nhân viên vận chuyển',
    app: 'Ứng dụng di động',
    icon: Truck,
    summary: 'Nhận lệnh việc, cập nhật hiện trường và xử lý phát sinh ngay trên điện thoại.',
    steps: [
      { title: 'Nhận lệnh việc', desc: 'Danh sách lệnh trong ca với xe, nhân viên bốc xếp, vật tư và dụng cụ xuất kho.' },
      { title: 'Khảo sát & gửi báo giá', desc: 'Khi được phân, khảo sát qua ảnh, video call hoặc tại nhà khách, chốt số liệu rồi gửi báo giá.' },
      { title: 'Cập nhật tiến độ hiện trường', desc: 'Nhận vật tư tại kho → bắt đầu → đang di chuyển → đã tới nơi → lập biên bản bàn giao.' },
      { title: 'Xử lý phát sinh', desc: 'Báo sai lệch hiện trường để khách xác nhận giá điều chỉnh, bật đồng hồ chờ khách, báo xe hỏng.' },
    ],
  },
  {
    id: 'coordinator',
    role: 'Điều phối viên',
    app: 'Bảng điều khiển',
    icon: Headset,
    summary: 'Quản lý vòng đời đơn, lập báo giá và phân bổ xe, nhân sự theo khung giờ.',
    steps: [
      { title: 'Hàng đợi & Kanban', desc: 'Theo dõi đơn qua 6 cột trạng thái, từ chờ khảo sát đến đóng / hủy.' },
      { title: 'Phân khảo sát & chỉnh báo giá', desc: 'Phân người khảo sát, duyệt đơn thuê xe, báo giá lại khi khách thương lượng. Mọi thay đổi ghi vào nhật ký đơn.' },
      { title: 'Điều phối nguồn lực', desc: 'Gán xe & nhân sự trên bảng theo giờ, hệ thống cảnh báo trùng lịch và chặn xe không khả dụng.' },
      { title: 'Xử lý sự cố khẩn cấp', desc: 'Khi xe hỏng giữa đường, chuyển giao phương tiện (tăng bo) sang xe thay thế.' },
    ],
  },
  {
    id: 'admin',
    role: 'Admin',
    app: 'Kho & Tài chính',
    icon: ShieldCheck,
    summary: 'Quyết toán, kiểm soát dòng tiền và quản trị danh mục của toàn hệ thống.',
    steps: [
      { title: 'Dashboard & báo cáo', desc: 'Doanh thu, booking theo trạng thái và các chỉ số vận hành.' },
      { title: 'Thanh toán & công nợ', desc: 'Xác nhận giao dịch, theo dõi khoản còn phải thu của từng đơn.' },
      { title: 'Vật tư & đóng hồ sơ', desc: 'Xác nhận thu hồi dụng cụ, công nợ = 0đ mới được đóng hồ sơ và khóa doanh thu.' },
      { title: 'Hoàn tiền & khiếu nại', desc: 'Duyệt phiếu chi hoàn cọc, xem bằng chứng và duyệt số tiền bồi thường.' },
      { title: 'Quản trị danh mục', desc: 'Kho & dụng cụ, quản lý xe, dịch vụ & bảng giá, tài khoản & phân quyền.' },
    ],
  },
];

export const STEP_ICONS: LucideIcon[] = [
  Calendar,
  ScanLine,
  FileText,
  Building2,
  Truck,
  BadgeCheck,
  Store,
];
