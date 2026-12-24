import { useEffect } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Printer } from 'lucide-react';
import { PageLoading } from '@/components/PageLoading';
import { Alert, Button } from '@/components/ui';
import { managementBookingApi, managementPaymentApi } from '@/features/coordinator/services/coordinatorApi';
import { bookingApi } from '@/features/customer/services/bookingApi';
import { paymentApi } from '@/features/customer/services/paymentApi';
import { quotationApi } from '@/features/customer/services/quotationApi';
import type { Quotation } from '@/features/customer/services/types';
import { ReceiptSheet, type ReceiptData } from '@/features/receipt/ReceiptSheet';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatDateVN } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { bridgeRole } from '@/services/store/apiBridge';

/** Bản giá khách đã đồng ý gần nhất (cọc hoặc xác nhận quyết toán là đồng ý). */
const acceptedOf = (list: Quotation[]) => [...list].sort((a, b) => b.version - a.version).find((q) => q.status === 'ACCEPTED') ?? null;

const load = async (bookingId: number, signal: AbortSignal): Promise<ReceiptData> => {
  const manage = bridgeRole() === 'MANAGE';
  const [b, quotations, payments, info] = await Promise.all([
    manage ? managementBookingApi.get(bookingId, signal) : bookingApi.get(bookingId, signal),
    manage ? managementBookingApi.quotations(bookingId, signal) : quotationApi.list(bookingId, signal),
    manage ? managementPaymentApi.byBooking(bookingId, signal) : paymentApi.listByBooking(bookingId, signal),
    manage ? managementPaymentApi.finalInfo(bookingId, signal) : paymentApi.finalInfo(bookingId, signal),
  ]);
  const cancelled = b.status === 'CANCELLED' || b.status === 'EXPIRED';
  return {
    bookingCode: b.bookingCode,
    status: cancelled ? 'CANCELLED' : b.status === 'COMPLETED' ? 'COMPLETED' : 'OPEN',
    customerName: b.contactName,
    phone: b.contactPhone,
    fromAddress: b.route?.pickupAddress ?? '',
    toAddress: b.route?.dropoffAddress ?? '',
    movedAt: `${formatDateVN(b.desiredStartAt.slice(0, 10))} · ${b.desiredStartAt.slice(11, 16)}`,
    quotation: cancelled ? null : acceptedOf(quotations),
    waitFee: Number(info.waitFee),
    payments,
  };
};

/** Biên nhận của một đơn, mở để in hoặc lưu PDF. Khách xem đơn mình; Điều phối / Admin xem mọi đơn. */
export const ReceiptPage = () => {
  const bookingId = Number(useParams().bookingId);
  const navigate = useNavigate();
  const q = useApiQuery((s) => load(bookingId, s), [bookingId], bookingId > 0);
  const code = q.data?.bookingCode;

  // Tên file mặc định khi lưu PDF lấy theo tiêu đề trang.
  useEffect(() => {
    if (!code) return undefined;
    const old = document.title;
    document.title = `Bien nhan ${code}`;
    return () => {
      document.title = old;
    };
  }, [code]);

  return (
    <div className="min-h-screen bg-canvas px-3 py-4 sm:px-6 sm:py-8 print:bg-white print:p-0">
      <div className="mx-auto mb-4 flex max-w-[794px] items-center justify-between gap-2 print:hidden">
        <Button variant="secondary" icon={ArrowLeft} onClick={() => navigate(-1)}>
          Quay lại
        </Button>
        <Button icon={Printer} disabled={!q.data} onClick={() => window.print()}>
          In hoặc lưu PDF
        </Button>
      </div>
      {q.error ? (
        <div className="mx-auto max-w-[794px]">
          <Alert tone="danger" title="Không tải được biên nhận" action={<Button size="sm" variant="secondary" onClick={q.reload}>Thử lại</Button>}>
            {errorMessage(q.error)}
          </Alert>
        </div>
      ) : q.data ? (
        <ReceiptSheet data={q.data} />
      ) : (
        <PageLoading label="biên nhận" />
      )}
    </div>
  );
};
