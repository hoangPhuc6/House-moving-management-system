import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ReceiptText } from 'lucide-react';
import { ClaimPanel } from '@/features/customer/bookings/ClaimPanel';
import { FeedbackPanel } from '@/features/customer/bookings/FeedbackPanel';
import { SETTLEMENT_STATUSES, SettlementPanel } from '@/features/customer/bookings/SettlementPanel';
import { RefundPanel } from '@/features/customer/bookings/RefundPanel';
import { paymentApi } from '@/features/customer/services/paymentApi';
import { ROUTES } from '@/routes/paths';
import { settlementApi } from '@/features/customer/services/settlementApi';
import { useApiQuery } from '@/hooks/useApiQuery';
import { useApp } from '@/services/store/AppStore';
import type { LiveOrderRefs } from '@/services/store/customerBridge';

/**
 * Khối thanh toán của đơn thật (thay PaymentSection bản demo): quyết toán & thanh toán cuối qua QR,
 * khiếu nại kèm ảnh, đánh giá — dùng lại các panel đã nối API.
 */
export const LivePaymentPanels = ({ live }: { live: LiveOrderRefs }) => {
  const { reload } = useApp();
  const [version, setVersion] = useState(0);
  const hasSettlement = SETTLEMENT_STATUSES.includes(live.apiStatus);
  const settlement = useApiQuery((sig) => settlementApi.get(live.bookingId, sig), [live.bookingId, live.apiStatus, version], hasSettlement);
  const changed = () => {
    setVersion((v) => v + 1);
    void reload?.();
  };
  const afterHandover = live.apiStatus === 'PENDING_PAYMENT_OR_CLAIM' || live.apiStatus === 'COMPLETED';

  // Tiền trả lại khách có thể phát sinh cả khi đơn đã hủy.
  const payments = useApiQuery((sig) => paymentApi.listByBooking(live.bookingId, sig), [live.bookingId, live.apiStatus, version]);
  const list = payments.data ?? [];
  const paid = list.some((p) => p.status === 'SUCCESS');

  if (!hasSettlement && list.length === 0) return null;
  return (
    <section id="payment-section" className="scroll-mt-24 space-y-4">
      <RefundPanel payments={list} onChanged={payments.reload} />
      {hasSettlement && <SettlementPanel bookingId={live.bookingId} bookingStatus={live.apiStatus} settlement={settlement} version={version} onChanged={changed} />}
      {live.serviceMode !== 'TRUCK_ONLY' && afterHandover && <ClaimPanel bookingId={live.bookingId} />}
      {live.apiStatus === 'COMPLETED' && <FeedbackPanel bookingId={live.bookingId} />}
      {paid && (
        <Link to={ROUTES.receipt(live.bookingId)} className="flex h-11 items-center justify-center gap-2 rounded-xl border border-slate-200 bg-white text-sm font-semibold text-slate-800 hover:bg-slate-50">
          <ReceiptText className="size-4" /> {live.apiStatus === 'COMPLETED' ? 'Xem biên nhận' : 'Xem bảng kê thanh toán'}
        </Link>
      )}
    </section>
  );
};
