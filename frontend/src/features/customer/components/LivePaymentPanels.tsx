import { useState } from 'react';
import { ClaimPanel } from '@/features/customer/bookings/ClaimPanel';
import { FeedbackPanel } from '@/features/customer/bookings/FeedbackPanel';
import { SETTLEMENT_STATUSES, SettlementPanel } from '@/features/customer/bookings/SettlementPanel';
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

  if (!hasSettlement) return null;
  return (
    <section id="payment-section" className="scroll-mt-24 space-y-4">
      <SettlementPanel bookingId={live.bookingId} bookingStatus={live.apiStatus} settlement={settlement} version={version} onChanged={changed} />
      {live.serviceMode !== 'TRUCK_ONLY' && afterHandover && <ClaimPanel bookingId={live.bookingId} />}
      {live.apiStatus === 'COMPLETED' && <FeedbackPanel bookingId={live.bookingId} />}
    </section>
  );
};
