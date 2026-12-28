import { Button, Modal } from '@/components/ui';
import { usePolicies } from '@/hooks/usePolicies';
import { formatVND } from '@/services/format';

/** Điều khoản dịch vụ khách đồng ý khi đặt đơn. Số liệu lấy từ quy định Admin đang áp dụng. */
export const TermsModal = ({ open, onClose }: { open: boolean; onClose: () => void }) => {
  const p = usePolicies();
  const sections: [string, string][] = [
    ['Báo giá và đặt cọc', `Báo giá có hiệu lực ${p.quoteValidHours} giờ; xe đi trong ngày thì hạn dừng trước giờ đi 2 giờ. Chuyển cọc ${p.depositPercent}% nghĩa là bạn đồng ý báo giá. Quá hạn chưa cọc thì đơn tự hết hạn.`],
    ['Phát sinh ngày chuyển', 'Nếu thực tế khác khảo sát (nhiều đồ hơn, cần tháo lắp thêm…), trưởng nhóm gửi báo giá điều chỉnh và chỉ bắt đầu làm sau khi bạn phản hồi. MoveFlow không thu phí riêng theo tầng lầu hay hẻm.'],
    ['Thời gian chờ', `${p.waitFreeMinutes} phút chờ đầu miễn phí.${p.waitFeePerHour ? ` Sau đó tính theo phút, ${formatVND(p.waitFeePerHour)} mỗi giờ.` : ''}`],
    ['Dời lịch và hủy đơn', `Bạn gửi yêu cầu dời lịch miễn phí trước khi xe chạy, lịch mới có hiệu lực khi điều phối duyệt. Hủy trước ${p.rescheduleLockHours} giờ được hoàn đủ cọc; hủy muộn hơn thì không được hoàn cọc, nhưng có thể chọn bảo lưu cọc 3 tháng cho lần đặt sau.`],
    ['Thanh toán', 'Bạn thanh toán phần còn lại sau khi xác nhận quyết toán. Vật tư chỉ tính phần đã dùng.'],
    ['Khiếu nại và bồi thường', `Đơn trọn gói được gửi khiếu nại trong ${p.claimWindowHours} giờ kể từ lúc xác nhận quyết toán. MoveFlow đối chiếu tình trạng và ảnh lúc bốc, lúc giao để xác định mức bồi thường.`],
    ['Thông tin cá nhân', 'Tên, số điện thoại, địa chỉ và ảnh khảo sát chỉ dùng để thực hiện đơn của bạn.'],
  ];
  return (
    <Modal open={open} onClose={onClose} size="lg" title="Điều khoản dịch vụ" footer={<Button onClick={onClose}>Đã hiểu</Button>}>
      <ol className="space-y-4">
        {sections.map(([title, body], i) => (
          <li key={title}>
            <p className="font-semibold text-slate-900">
              {i + 1}. {title}
            </p>
            <p className="mt-0.5">{body}</p>
          </li>
        ))}
      </ol>
    </Modal>
  );
};
