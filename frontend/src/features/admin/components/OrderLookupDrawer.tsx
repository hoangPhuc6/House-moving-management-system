import { type ReactNode } from 'react';
import { useNavigate } from 'react-router-dom';
import { ArrowRight, Loader2 } from 'lucide-react';
import { Alert, Badge, Button, Drawer, KeyValue } from '@/components/ui';
import { AuditLog, QuoteCard } from '@/features/coordinator/components/BookingPanels';
import { managementBookingApi, managementClaimApi, managementPaymentApi } from '@/features/coordinator/services/coordinatorApi';
import { CLAIM_STATUS } from '@/features/customer/bookings/ClaimPanel';
import { BOOKING_STATUS, CANCEL_MODE_LABEL, formatDateTime } from '@/features/customer/bookings/status';
import type { PaymentStatus, PaymentType } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { ROUTES } from '@/routes/paths';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';

export const SERVICE_MODE_LABEL = { FULL_PACKAGE: 'Trọn gói', TRUCK_ONLY: 'Chỉ thuê xe' } as const;

const PAYMENT_TYPE: Record<PaymentType, string> = { DEPOSIT: 'Đặt cọc', FINAL: 'Thanh toán cuối', REFUND: 'Hoàn tiền' };
const PAYMENT_STATUS: Record<PaymentStatus, { label: string; tone: 'success' | 'warning' | 'neutral' | 'danger' }> = {
  SUCCESS: { label: 'Thành công', tone: 'success' },
  PENDING: { label: 'Chờ xác nhận', tone: 'warning' },
  FAILED: { label: 'Thất bại', tone: 'danger' },
  CANCELLED: { label: 'Đã hủy', tone: 'neutral' },
};

const Section = ({ title, right, children }: { title: string; right?: ReactNode; children: ReactNode }) => (
  <section className="border-b border-slate-100 py-5 first:pt-0 last:border-0">
    <div className="mb-3 flex items-center justify-between gap-2">
      <h4 className="text-xs font-semibold tracking-wide text-slate-500 uppercase">{title}</h4>
      {right}
    </div>
    {children}
  </section>
);

const Muted = ({ children }: { children: ReactNode }) => <p className="text-sm text-slate-400">{children}</p>;
const Loading = () => (
  <p className="flex items-center gap-2 text-sm text-slate-500">
    <Loader2 className="size-4 animate-spin" /> Đang tải…
  </p>
);

/** Chi tiết một đơn cho Admin — chỉ xem; thao tác làm ở trang chức năng tương ứng (nút ở chân panel). */
export const OrderLookupDrawer = ({ bookingId, onClose }: { bookingId: number; onClose: () => void }) => {
  const navigate = useNavigate();
  const detail = useApiQuery((s) => managementBookingApi.get(bookingId, s), [bookingId]);
  const quotes = useApiQuery((s) => managementBookingApi.quotations(bookingId, s), [bookingId]);
  const payments = useApiQuery((s) => managementPaymentApi.byBooking(bookingId, s), [bookingId]);
  const collected = useApiQuery((s) => managementPaymentApi.collected(bookingId, s), [bookingId]);
  const claims = useApiQuery((s) => managementClaimApi.list({ bookingId, size: 50 }, s), [bookingId]);
  const b = detail.data;

  const go = (to: string) => {
    onClose();
    navigate(to);
  };
  const quoteList = quotes.data ?? [];
  const effective = quoteList.find((q) => q.status === 'ACCEPTED') ?? quoteList.find((q) => q.status === 'SENT' && q.validUntil != null) ?? null;
  const claimItems = claims.data?.items ?? [];
  const c = collected.data;
  const status = b ? BOOKING_STATUS[b.status] : null;

  return (
    <Drawer
      open
      size="lg"
      onClose={onClose}
      title={
        <span className="flex flex-wrap items-center gap-2">
          {b?.bookingCode ?? 'Đơn hàng'} {status && <Badge tone={status.tone}>{status.label}</Badge>}
        </span>
      }
      subtitle={b ? `${b.contactName} · ${b.contactPhone} · tạo lúc ${formatDateTime(b.createdAt)}` : undefined}
      footer={
        b && (
          <div className="flex w-full flex-wrap justify-end gap-2">
            {b.status === 'PENDING_PAYMENT_OR_CLAIM' && (
              <Button size="sm" variant="secondary" icon={ArrowRight} onClick={() => go(ROUTES.admin.settlement)}>
                Quyết toán
              </Button>
            )}
            {claimItems.length > 0 && (
              <Button size="sm" variant="secondary" icon={ArrowRight} onClick={() => go(ROUTES.admin.claims)}>
                Khiếu nại
              </Button>
            )}
            <Button size="sm" variant="secondary" icon={ArrowRight} onClick={() => go(ROUTES.admin.payments)}>
              Thanh toán
            </Button>
          </div>
        )
      }
    >
      {detail.error ? (
        <Alert tone="danger" title="Không tải được đơn">{errorMessage(detail.error)}</Alert>
      ) : !b ? (
        <Loading />
      ) : (
        <>
          <Section title="Thông tin đơn">
            <KeyValue label="Gói dịch vụ" value={SERVICE_MODE_LABEL[b.serviceMode]} />
            <KeyValue label="Khách hàng" value={b.customerName} />
            <KeyValue label="Giờ xe bắt đầu" value={formatDateTime(b.desiredStartAt)} />
            {b.route && (
              <KeyValue
                label="Lộ trình"
                value={
                  <span className="text-right">
                    {b.route.pickupAddress} → {b.route.dropoffAddress}
                    {b.route.estimatedDistanceKm != null && <span className="block text-xs text-slate-500">~{b.route.estimatedDistanceKm} km</span>}
                  </span>
                }
              />
            )}
            {b.serviceMode === 'TRUCK_ONLY' && b.vehicles.length > 0 && (
              <KeyValue label="Xe thuê" value={b.vehicles.map((v) => `${v.vehicleTypeName} ×${v.quantity}`).join(', ')} />
            )}
            {b.services.length > 0 && <KeyValue label="Dịch vụ" value={<span className="text-right">{b.services.map((s) => `${s.serviceName} ×${s.quantity}`).join(', ')}</span>} />}
            {b.note && <KeyValue label="Ghi chú của khách" value={<span className="text-right whitespace-pre-line">{b.note}</span>} />}
            {b.status === 'CANCELLED' && (
              <KeyValue
                label="Hủy"
                value={<span className="text-right">{[b.cancelReason, b.cancelMode && CANCEL_MODE_LABEL[b.cancelMode], b.cancelledAt && formatDateTime(b.cancelledAt)].filter(Boolean).join(' · ')}</span>}
              />
            )}
          </Section>

          <Section title="Tài chính">
            <KeyValue label="Giá chốt" value={b.finalAmount != null ? formatVND(Number(b.finalAmount)) : 'Chưa có'} strong />
            {collected.error ? (
              <p className="text-xs text-rose-600">{errorMessage(collected.error)}</p>
            ) : c ? (
              <>
                <KeyValue label="Đã cọc" value={formatVND(Number(c.depositPaid))} />
                <KeyValue label="Thanh toán cuối" value={formatVND(Number(c.finalPaid))} />
                {Number(c.refunded) > 0 && <KeyValue label="Đã hoàn" value={`−${formatVND(Number(c.refunded))}`} />}
                <KeyValue label="Công ty thực giữ" value={formatVND(Number(c.netCollected))} tone="success" strong />
              </>
            ) : (
              <Loading />
            )}
            {payments.error ? (
              <p className="mt-2 text-xs text-rose-600">{errorMessage(payments.error)}</p>
            ) : (
              (payments.data?.length ?? 0) > 0 && (
                <ul className="mt-3 divide-y divide-slate-100 rounded-xl border border-slate-200 text-sm">
                  {payments.data!.map((p) => (
                    <li key={p.id} className="flex items-center justify-between gap-3 px-3 py-2">
                      <span>
                        {PAYMENT_TYPE[p.paymentType]} · {p.paymentMethod === 'CASH' ? 'Tiền mặt' : 'Chuyển khoản'}
                        <span className="block text-xs text-slate-500 tabular-nums">{formatDateTime(p.createdAt)}</span>
                      </span>
                      <span className="flex items-center gap-2">
                        <span className="font-semibold tabular-nums">{formatVND(Number(p.amount))}</span>
                        <Badge tone={PAYMENT_STATUS[p.status].tone}>{PAYMENT_STATUS[p.status].label}</Badge>
                      </span>
                    </li>
                  ))}
                </ul>
              )
            )}
          </Section>

          <Section title="Báo giá" right={quoteList.length > 0 && <span className="text-xs text-slate-400">{quoteList.length} phiên bản</span>}>
            {quotes.error ? (
              <p className="text-xs text-rose-600">{errorMessage(quotes.error)}</p>
            ) : !quotes.data ? (
              <Loading />
            ) : quoteList.length === 0 ? (
              <Muted>Chưa có báo giá.</Muted>
            ) : (
              <ul className="space-y-3">
                {[...quoteList]
                  .sort((x, y) => y.version - x.version)
                  .map((q) => (
                    <QuoteCard key={q.id} q={q} effective={q.id === effective?.id} />
                  ))}
              </ul>
            )}
          </Section>

          <Section title="Khiếu nại">
            {claims.error ? (
              <p className="text-xs text-rose-600">{errorMessage(claims.error)}</p>
            ) : !claims.data ? (
              <Loading />
            ) : claimItems.length === 0 ? (
              <Muted>Không có.</Muted>
            ) : (
              <ul className="space-y-2 text-sm">
                {claimItems.map((cl) => (
                  <li key={cl.id} className="flex items-start justify-between gap-3">
                    <span className="min-w-0">
                      <b>#{cl.id}</b> · <span className="line-clamp-2 inline">{cl.description}</span>
                      <span className="block text-xs text-slate-500">
                        {formatDateTime(cl.createdAt)}
                        {cl.agreedAmount != null && ` · đền ${formatVND(Number(cl.agreedAmount))}`}
                      </span>
                    </span>
                    <Badge tone={CLAIM_STATUS[cl.status].tone}>{CLAIM_STATUS[cl.status].label}</Badge>
                  </li>
                ))}
              </ul>
            )}
          </Section>

          <div className="pt-5">
            <AuditLog booking={b} />
          </div>
        </>
      )}
    </Drawer>
  );
};
