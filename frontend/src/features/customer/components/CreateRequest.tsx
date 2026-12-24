import { useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ArrowLeft, ArrowRight, Bookmark, RotateCcw, Send } from 'lucide-react';
import { Alert, Button, cx } from '@/components/ui';
import { WIZARD_STEPS } from '@/features/customer/booking/constants';
import { WizardStepper } from '@/features/customer/booking/parts';
import { StepLocation } from '@/features/customer/booking/StepLocation';
import { StepReview } from '@/features/customer/booking/StepReview';
import { StepServices } from '@/features/customer/booking/StepServices';
import { useBookingWizard, validateStep } from '@/features/customer/booking/useBookingWizard';
import { WizardSidebar } from '@/features/customer/booking/WizardSidebar';
import { StickyActionBar } from '@/layouts/MobileShell';
import { ROUTES } from '@/routes/paths';
import { ApiError, errorMessage } from '@/services/httpClient';
import { usePolicies } from '@/hooks/usePolicies';
import { formatVND } from '@/services/format';
import { useApp } from '@/services/store/AppStore';
import { bookingApi } from '@/features/customer/services/bookingApi';

const STEP_HEADINGS = [
  { eyebrow: 'Bước 1 • Lộ trình & lịch chuyển', title: 'Tạo yêu cầu chuyển nhà', subtitle: 'Cho chúng tôi biết bạn chuyển từ đâu, đến đâu và vào ngày nào. Bước sau bạn chọn gói dịch vụ và cách khảo sát phù hợp.' },
  { eyebrow: 'Bước 2 • Tùy biến giải pháp chuyển dọn', title: 'Chọn dịch vụ', subtitle: 'Trọn gói: chuyên viên khảo sát và đề xuất xe, nhân sự. Chỉ thuê xe: chọn ngay loại xe và số nhân viên bốc vác.' },
  { eyebrow: 'Bước 3 • Xác nhận', title: 'Kiểm tra thông tin & Gửi yêu cầu', subtitle: 'Vui lòng rà soát lại lộ trình, gói dịch vụ và hình thức khảo sát trước khi chuyển tới bộ phận điều phối.' },
];

const scrollTop = () => window.scrollTo({ top: 0, behavior: 'smooth' });

/**
 * Cuộn tới trường lỗi đầu tiên (giữa màn hình để không bị thanh hành động dính đáy che) và focus vào ô nhập / ô tick của nó.
 * Chờ một khung hình để thông báo lỗi kịp render.
 */
const revealFirstError = (root: HTMLElement | null) =>
  window.requestAnimationFrame(() => {
    const field = root?.querySelector('[data-field-error]')?.parentElement;
    if (!field) return;
    field.scrollIntoView({ behavior: 'smooth', block: 'center' });
    const target = field.querySelector<HTMLElement>('input, select, textarea') ?? field.querySelector<HTMLElement>('button');
    target?.focus({ preventScroll: true });
  });

/** Wizard đặt lịch chuyển nhà 3 bước: Địa điểm → Dịch vụ & Khảo sát → Xác nhận. Danh mục đồ & ảnh được chốt ở giai đoạn khảo sát. */
export const CreateRequest = () => {
  const { rescheduleLockHours } = usePolicies();
  const { dispatch, reload } = useApp();
  const navigate = useNavigate();
  const wizard = useBookingWizard();
  const [step, setStep] = useState(0);
  const [maxReached, setMaxReached] = useState(0);
  const [attempted, setAttempted] = useState<Set<number>>(() => new Set());
  const [showRestored, setShowRestored] = useState(wizard.restored);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const stepRef = useRef<HTMLDivElement>(null);

  const errorsFor = (s: number) => validateStep(wizard.draft, s, wizard.routeInfo, wizard.voucher);
  const errors = attempted.has(step) ? errorsFor(step) : {};
  const last = step === WIZARD_STEPS.length - 1;
  const heading = STEP_HEADINGS[step]!;
  const truckOnly = wizard.draft.serviceMode === 'TRUCK_ONLY';
  const mobileEstimate = step >= 1 && truckOnly && wizard.estimateFresh ? wizard.estimate.data : null;
  const mobileDiscount = wizard.voucher.status === 'valid' ? (wizard.voucher.discount ?? 0) : 0;

  const goTo = (s: number) => {
    setStep(s);
    scrollTop();
  };

  const submit = async () => {
    const request = wizard.buildRequest();
    if (!request) {
      setAttempted((a) => new Set(a).add(0));
      goTo(0);
      return;
    }
    setSubmitting(true);
    setSubmitError(null);
    try {
      const booking = await bookingApi.create(request);
      wizard.clearDraft();
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã gửi yêu cầu ${booking.bookingCode}` });
      // Nạp lại đơn từ backend trước khi mở chi tiết đơn mới (trang chi tiết đọc theo mã đơn).
      await reload?.();
      navigate(ROUTES.customer.order(booking.bookingCode));
    } catch (e) {
      // Lỗi từng trường (vd SĐT sai định dạng) gộp vào thông điệp để khách biết sửa ô nào
      const fields = e instanceof ApiError ? Object.values(e.fieldErrors) : [];
      setSubmitError([errorMessage(e), ...fields].join(' • '));
      // Mã voucher hết lượt / hết hạn trong lúc khách điền form: kiểm lại để ô voucher hiện lý do
      if (wizard.draft.voucherCode) wizard.reloadVoucher();
      if (e instanceof ApiError && e.unauthorized) dispatch({ type: 'PUSH_TOAST', tone: 'warning', message: 'Vui lòng đăng nhập lại rồi gửi yêu cầu.' });
    } finally {
      setSubmitting(false);
    }
  };

  const next = () => {
    if (submitting) return;
    setAttempted((a) => new Set(a).add(step));
    if (Object.keys(errorsFor(step)).length > 0) {
      dispatch({ type: 'PUSH_TOAST', tone: 'warning', message: 'Vui lòng hoàn thiện các trường bắt buộc được đánh dấu.' });
      revealFirstError(stepRef.current);
      return;
    }
    if (!last) {
      setMaxReached((m) => Math.max(m, step + 1));
      goTo(step + 1);
      return;
    }
    // Kiểm tra lại toàn bộ các bước trước khi gửi (phòng khi khách sửa ngược).
    const broken = WIZARD_STEPS.findIndex((_, i) => Object.keys(errorsFor(i)).length > 0);
    if (broken !== -1) {
      setAttempted((a) => new Set(a).add(broken));
      setStep(broken);
      // Bước vừa mở cần render xong mới có thông báo lỗi để cuộn tới.
      window.setTimeout(() => revealFirstError(stepRef.current), 50);
      return;
    }
    void submit();
  };

  const back = () => step > 0 && goTo(step - 1);

  const saveDraft = () =>
    dispatch(
      wizard.saveDraft()
        ? { type: 'PUSH_TOAST', tone: 'success', message: 'Đã lưu nháp. Bạn có thể quay lại hoàn tất bất cứ lúc nào' }
        : { type: 'PUSH_TOAST', tone: 'warning', message: 'Trình duyệt không cho phép lưu nháp.' },
    );

  return (
    <div className="pb-24 md:pb-4">
      <div className="mb-5 flex flex-wrap items-end justify-between gap-4 px-1">
        <div className="min-w-0 max-w-2xl">
          <p className="mb-1 text-[11px] font-semibold uppercase tracking-wider text-brand">{heading.eyebrow}</p>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900 sm:text-[28px]">{heading.title}</h1>
          <p className="mt-1 text-sm text-slate-500">{heading.subtitle}</p>
        </div>
        <Button variant="secondary" size="sm" icon={Bookmark} onClick={saveDraft}>
          Lưu nháp
        </Button>
      </div>

      {showRestored && (
        <Alert
          tone="info"
          title="Đã khôi phục bản nháp trước đó"
          className="mb-4"
          action={
            <Button
              size="sm"
              variant="secondary"
              icon={RotateCcw}
              onClick={() => {
                wizard.resetDraft();
                setStep(0);
                setMaxReached(0);
                setAttempted(new Set());
                setShowRestored(false);
              }}
            >
              Bắt đầu lại
            </Button>
          }
        >
          Thông tin bạn nhập lần trước đã được điền sẵn.
        </Alert>
      )}

      {submitError && (
        <Alert tone="danger" title="Chưa gửi được yêu cầu" className="mb-4">
          {submitError}
        </Alert>
      )}

      <div className="mb-4">
        <WizardStepper step={step} maxReached={maxReached} onJump={goTo} />
      </div>

      <form
        noValidate
        onSubmit={(e) => {
          e.preventDefault();
          next();
        }}
        className="grid items-start gap-4 lg:grid-cols-[minmax(0,1fr)_320px]"
      >
        <div key={step} ref={stepRef} className="anim-enter min-w-0">
          {step === 0 && <StepLocation wizard={wizard} errors={errors} />}
          {step === 1 && <StepServices wizard={wizard} errors={errors} />}
          {step === 2 && <StepReview wizard={wizard} errors={errors} onEdit={goTo} />}

          {/* Từ md: điều hướng cuối form, điền xong là bấm được ngay. Mobile dùng thanh dính đáy. */}
          <div className="mt-4 hidden items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white px-5 py-4 md:flex">
            <p className="text-xs text-slate-500">
              {last ? `Bước cuối cùng: miễn phí hủy lịch trước ${rescheduleLockHours} giờ so với thời điểm vận chuyển.` : `Bước ${step + 1}/${WIZARD_STEPS.length} — thông tin được giữ lại khi chuyển bước.`}
            </p>
            <div className="flex shrink-0 gap-2">
              {step > 0 && (
                <Button variant="secondary" icon={ArrowLeft} onClick={back}>
                  Quay lại Bước {step}
                </Button>
              )}
              <Button type="submit" icon={last ? Send : undefined} disabled={submitting}>
                {last ? (submitting ? 'Đang gửi…' : 'Gửi yêu cầu chuyển nhà') : 'Tiếp tục'}
                {!last && <ArrowRight className="size-4" />}
              </Button>
            </div>
          </div>
        </div>

        <aside className="lg:sticky lg:top-20">
          <WizardSidebar wizard={wizard} step={step} onEdit={goTo} />
        </aside>

        {/* pb-7: chừa chỗ cho nút "Đặt mới" nổi của thanh điều hướng dưới, tránh đè lên nút. */}
        <StickyActionBar className="pb-7 shadow-[0_-4px_16px_rgba(15,23,42,0.06)] md:hidden">
          <div className="mb-2 flex items-center justify-between text-xs">
            <span className="font-semibold text-slate-900">
              Bước {step + 1}/{WIZARD_STEPS.length}
              <span className="font-medium text-slate-500"> · {WIZARD_STEPS[step]!.title}</span>
            </span>
            {mobileEstimate ? (
              <span className="shrink-0 text-slate-500">
                Giá thuê xe <b className="text-sm text-brand tabular-nums">{formatVND(mobileEstimate.finalAmount - mobileDiscount)}</b>
              </span>
            ) : (
              <span className="flex gap-1" aria-hidden>
                {WIZARD_STEPS.map((s, i) => (
                  <span key={s.title} className={cx('h-1.5 rounded-full transition-all', i === step ? 'w-5 bg-brand' : i < step ? 'w-1.5 bg-brand' : 'w-1.5 bg-slate-200')} />
                ))}
              </span>
            )}
          </div>
          <div className="flex items-center gap-2">
            {step > 0 && (
              <Button variant="secondary" icon={ArrowLeft} onClick={back} className="h-12 shrink-0 px-4">
                Quay lại
              </Button>
            )}
            <Button type="submit" block icon={last ? Send : undefined} disabled={submitting} className="h-12 min-w-0 flex-1">
              <span className="truncate">{last ? (submitting ? 'Đang gửi…' : 'Gửi yêu cầu') : 'Tiếp tục'}</span>
              {!last && <ArrowRight className="size-4 shrink-0" />}
            </Button>
          </div>
        </StickyActionBar>
      </form>
    </div>
  );
};
