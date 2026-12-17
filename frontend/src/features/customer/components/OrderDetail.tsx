import { cx } from '@/components/ui';
import { LivePaymentPanels } from '@/features/customer/components/LivePaymentPanels';
import { OrderOverview } from '@/features/customer/components/OrderOverview';
import { PaymentSection } from '@/features/customer/components/PaymentSection';
import { QuoteSection } from '@/features/customer/components/QuoteSection';
import { PAYMENT_STATUSES } from '@/features/customer/constants';
import { computeTotals } from '@/services/pricing';
import { liveRefsOf } from '@/services/store/customerBridge';
import type { Order } from '@/types';

export const OrderDetail = ({ order }: { order: Order }) => {
  // Đơn thật: quyết toán / thanh toán / khiếu nại / đánh giá qua API; demo: PaymentSection bản cũ.
  const live = liveRefsOf(order.id);
  const stickyBar =
    order.status === "SURVEYED_PENDING_CONFIRM" ||
    (order.status === "PENDING_PAYMENT_OR_CLAIM" &&
      computeTotals(order).remaining > 0);
  return (
    <div className={cx("space-y-8", stickyBar && "pb-20 md:pb-0")}>
      <OrderOverview order={order} />
      {order.status !== "CANCELLED_EXPIRED" && order.quoteItems.length > 0 && <QuoteSection order={order} />}
      {live ? (
        <LivePaymentPanels live={live} />
      ) : (
        PAYMENT_STATUSES.includes(order.status) && <PaymentSection order={order} />
      )}
    </div>
  );
};
