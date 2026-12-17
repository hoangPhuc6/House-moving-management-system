import { useMemo, useState } from 'react';
import { Calculator, Loader2, Send } from 'lucide-react';
import { Alert, Button, Field, Input, KeyValue, Modal, NumberStepper } from '@/components/ui';
import { PriceBreakdown } from '@/features/customer/booking/PriceBreakdown';
import { catalogApi } from '@/features/customer/services/catalogApi';
import type { BookingRouteResponse, CatalogService, Quotation } from '@/features/customer/services/types';
import { surveyorApi } from '@/features/staff/services/surveyorApi';
import type { FieldQuoteRequest, FieldSurvey } from '@/features/staff/services/types';

export type QuoteFormRequest = FieldQuoteRequest & { discountAmount?: number };
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { errorMessage } from '@/services/httpClient';
import { formatVND } from '@/services/format';
import { useApp } from '@/services/store/AppStore';

interface Draft {
  vehicles: Record<number, number>;
  workers: number;
  hours: number;
  floorsFrom: number;
  floorsTo: number;
  alleyFromM: number;
  alleyToM: number;
  materials: Record<number, number>;
  extras: Record<number, number>;
  note: string;
  discount: number;
}

const lines = (m: Record<number, number>) =>
  Object.entries(m)
    .filter(([, q]) => q > 0)
    .map(([id, quantity]) => ({ serviceId: Number(id), quantity }));

const toRequest = (d: Draft, withDiscount: boolean): QuoteFormRequest => ({
  vehicles: Object.entries(d.vehicles)
    .filter(([, q]) => q > 0)
    .map(([id, quantity]) => ({ vehicleTypeId: Number(id), quantity })),
  workers: d.workers,
  estimatedHours: d.hours,
  floorsFrom: d.floorsFrom,
  floorsTo: d.floorsTo,
  alleyFromM: d.alleyFromM,
  alleyToM: d.alleyToM,
  materials: lines(d.materials),
  extras: lines(d.extras),
  note: d.note.trim() || undefined,
  ...(withDiscount && d.discount > 0 ? { discountAmount: d.discount } : {}),
});

const sumBy = (items: Quotation['items'], key: 'vehicleTypeId' | 'serviceId', categories: string[]) => {
  const m: Record<number, number> = {};
  for (const i of items) {
    const id = i[key];
    if (id != null && categories.includes(i.category)) m[id] = (m[id] ?? 0) + Number(i.quantity);
  }
  return m;
};

/** Điền sẵn từ báo giá đang hiệu lực để Điều phối chỉ chỉnh lại. */
const draftOf = (route: BookingRouteResponse | null, q?: Quotation | null): Draft => ({
  vehicles: q ? sumBy(q.items, 'vehicleTypeId', ['VEHICLE']) : {},
  workers: q?.basis?.workers ?? 2,
  hours: q?.estimatedHours != null ? Number(q.estimatedHours) : 3,
  floorsFrom: q?.basis?.floorsFrom ?? route?.pickupFloor ?? 0,
  floorsTo: q?.basis?.floorsTo ?? route?.dropoffFloor ?? 0,
  alleyFromM: q?.basis?.alleyFromM ?? 0,
  alleyToM: q?.basis?.alleyToM ?? 0,
  materials: q ? sumBy(q.items, 'serviceId', ['MATERIAL']) : {},
  extras: q ? sumBy(q.items, 'serviceId', ['SERVICE']) : {},
  note: '',
  discount: 0,
});

const ServiceList = ({ title, services, values, onChange }: { title: string; services: CatalogService[]; values: Record<number, number>; onChange: (id: number, q: number) => void }) =>
  services.length === 0 ? null : (
    <div className="space-y-2">
      <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">{title}</p>
      <ul className="space-y-2">
        {services.map((s) => (
          <li key={s.id} className="flex items-center justify-between gap-3 text-sm">
            <span className="min-w-0">
              <span className="block text-slate-800">{s.name}</span>
              <span className="block text-xs text-slate-500">
                {formatVND(s.basePrice)} / {s.unit}
              </span>
            </span>
            <NumberStepper value={values[s.id] ?? 0} onChange={(q) => onChange(s.id, q)} min={0} max={999} />
          </li>
        ))}
      </ul>
    </div>
  );

export interface QuoteFormProps {
  route: BookingRouteResponse | null;
  /** Báo giá đang hiệu lực, để điền sẵn khi báo giá lại. */
  initial?: Quotation | null;
  /** Điều phối / Admin được nhập giảm giá; người khảo sát thì không. */
  allowDiscount?: boolean;
  /** Lý do chưa gửi được (vd chưa có món đồ nào); null = gửi được. */
  blocked?: string | null;
  title?: string;
  confirmHint: string;
  submit: (body: QuoteFormRequest) => Promise<Quotation>;
  onSent: () => void;
}

/**
 * Form lập báo giá trọn gói dùng chung cho người khảo sát (F-08, Q-05) và Điều phối báo giá lại: chọn xe, số người,
 * giờ, lầu, hẻm, vật tư và dịch vụ thêm; xem trước giá theo bảng giá rồi gửi. Km lấy từ lộ trình đơn.
 */
export const QuoteForm = ({ route: r, initial, allowDiscount = false, blocked = null, title = 'Lập báo giá', confirmHint, submit, onSent }: QuoteFormProps) => {
  const { dispatch } = useApp();
  const vehicleTypes = useApiQuery((s) => catalogApi.vehicleTypes(s), []);
  const services = useApiQuery((s) => catalogApi.services(s), []);
  const [d, setD] = useState<Draft>(() => draftOf(r, initial));
  const [confirm, setConfirm] = useState(false);
  const [sending, setSending] = useState(false);
  const [sendError, setSendError] = useState<string | null>(null);

  const request = useMemo(() => toRequest(d, allowDiscount), [d, allowDiscount]);
  const debounced = useDebounced(JSON.stringify(request), 400);
  const ready = request.vehicles.length > 0 && request.estimatedHours >= 0.5 && r?.estimatedDistanceKm != null;
  const preview = useApiQuery(
    (s) => {
      const body = JSON.parse(debounced) as QuoteFormRequest;
      return surveyorApi.preview(
        {
          ...body,
          distanceKm: Number(r!.estimatedDistanceKm),
          depotToPickupKm: Number(r!.depotToPickupKm ?? 0),
          depotToDropoffKm: Number(r!.depotToDropoffKm ?? 0),
        },
        s,
      );
    },
    [debounced],
    ready,
  );
  const fresh = debounced === JSON.stringify(request);

  const packing = services.data?.find((t) => t.code === 'PACKING')?.services.filter((s) => s.isActive) ?? [];
  const assembly = services.data?.find((t) => t.code === 'ASSEMBLY')?.services.filter((s) => s.isActive) ?? [];
  const maxWorkers = (vehicleTypes.data ?? []).reduce((n, v) => n + (d.vehicles[v.id] ?? 0) * v.maxWorkers, 0);

  const send = async () => {
    setSending(true);
    setSendError(null);
    try {
      const q = await submit(request);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message: `Đã gửi báo giá ${formatVND(q.finalAmount)} cho khách` });
      setConfirm(false);
      onSent();
    } catch (e) {
      setSendError(errorMessage(e));
    } finally {
      setSending(false);
    }
  };

  if (vehicleTypes.error || services.error) return <Alert tone="danger" title="Không tải được bảng giá">{errorMessage(vehicleTypes.error ?? services.error)}</Alert>;
  if (!vehicleTypes.data || !services.data) {
    return (
      <p className="flex items-center gap-2 text-sm text-slate-500">
        <Loader2 className="size-4 animate-spin" /> Đang tải bảng giá…
      </p>
    );
  }

  return (
    <div className="space-y-4">
      <p className="flex items-center gap-2 text-sm font-semibold text-slate-900">
        <Calculator className="size-4 text-brand" /> {title}
      </p>
      {r?.estimatedDistanceKm == null && <Alert tone="warning" title="Đơn chưa có quãng đường nên chưa xem trước giá được" />}

      <div className="space-y-2">
        <p className="text-xs font-semibold uppercase tracking-wider text-slate-400">Xe</p>
        <ul className="space-y-2">
          {vehicleTypes.data.map((v) => (
            <li key={v.id} className="flex items-center justify-between gap-3 text-sm">
              <span>
                <span className="block text-slate-800">{v.name}</span>
                <span className="block text-xs text-slate-500">
                  {String(v.capacityTons).replace('.', ',')} tấn • tối đa {v.maxWorkers} người
                </span>
              </span>
              <NumberStepper value={d.vehicles[v.id] ?? 0} onChange={(q) => setD({ ...d, vehicles: { ...d.vehicles, [v.id]: q } })} min={0} max={10} />
            </li>
          ))}
        </ul>
      </div>

      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Số người (gồm tài xế)" hint={maxWorkers > 0 ? `Xe đã chọn chở tối đa ${maxWorkers} người` : undefined}>
          <NumberStepper value={d.workers} onChange={(workers) => setD({ ...d, workers })} min={1} max={50} suffix="người" />
        </Field>
        <Field label="Số giờ ước tính">
          <NumberStepper value={d.hours} onChange={(hours) => setD({ ...d, hours })} min={0.5} max={24} step={0.5} suffix="giờ" />
        </Field>
        <Field label="Số lầu khiêng bộ điểm đi">
          <NumberStepper value={d.floorsFrom} onChange={(floorsFrom) => setD({ ...d, floorsFrom })} min={0} max={50} />
        </Field>
        <Field label="Số lầu khiêng bộ điểm đến">
          <NumberStepper value={d.floorsTo} onChange={(floorsTo) => setD({ ...d, floorsTo })} min={0} max={50} />
        </Field>
        <Field label="Hẻm điểm đi (mét xe không vào được)">
          <NumberStepper value={d.alleyFromM} onChange={(alleyFromM) => setD({ ...d, alleyFromM })} min={0} max={2000} step={10} suffix="m" />
        </Field>
        <Field label="Hẻm điểm đến (mét)">
          <NumberStepper value={d.alleyToM} onChange={(alleyToM) => setD({ ...d, alleyToM })} min={0} max={2000} step={10} suffix="m" />
        </Field>
      </div>

      <ServiceList title="Vật tư đóng gói" services={packing} values={d.materials} onChange={(id, q) => setD({ ...d, materials: { ...d.materials, [id]: q } })} />
      <ServiceList title="Dịch vụ thêm" services={assembly} values={d.extras} onChange={(id, q) => setD({ ...d, extras: { ...d.extras, [id]: q } })} />

      {allowDiscount && (
        <Field label="Giảm giá (đồng)" hint="Đơn khách đã nhập voucher thì không giảm tay thêm được">
          <NumberStepper value={d.discount} onChange={(discount) => setD({ ...d, discount })} min={0} max={1_000_000_000} step={10_000} suffix="đ" />
        </Field>
      )}

      <Field label="Ghi chú báo giá (khách xem được)">
        <Input value={d.note} onChange={(e) => setD({ ...d, note: e.target.value })} maxLength={1000} placeholder="VD: Đã thống nhất chuyển sáng 27/12" />
      </Field>

      <div className="rounded-xl border border-slate-200 p-3">
        {!ready ? (
          <p className="text-sm text-slate-500">Chọn ít nhất một xe để xem trước giá.</p>
        ) : preview.error ? (
          <Alert tone="danger" title="Chưa tính được giá">{errorMessage(preview.error)}</Alert>
        ) : !preview.data ? (
          <p className="flex items-center gap-2 text-sm text-slate-500">
            <Loader2 className="size-4 animate-spin" /> Đang tính giá…
          </p>
        ) : (
          <div className={!fresh || preview.loading ? 'opacity-60' : undefined}>
            <PriceBreakdown result={preview.data} />
          </div>
        )}
      </div>

      {blocked && <Alert tone="warning" title={blocked} />}
      <div className="flex justify-end">
        <Button icon={Send} onClick={() => setConfirm(true)} disabled={!ready || !preview.data || !!preview.error || !fresh || !!blocked}>
          Gửi báo giá cho khách
        </Button>
      </div>

      {confirm && preview.data && (
        <Modal
          open
          onClose={() => setConfirm(false)}
          title="Gửi báo giá cho khách?"
          footer={
            <>
              <Button variant="secondary" onClick={() => setConfirm(false)}>
                Quay lại
              </Button>
              <Button icon={Send} onClick={() => void send()} disabled={sending}>
                {sending ? 'Đang gửi…' : 'Gửi báo giá'}
              </Button>
            </>
          }
        >
          <div className="space-y-2 text-sm">
            {preview.data.discountAmount > 0 && <KeyValue label="Giảm giá" value={`−${formatVND(preview.data.discountAmount)}`} />}
            <KeyValue label="Tổng (trước voucher nếu có)" value={formatVND(preview.data.finalAmount)} strong />
            <KeyValue label="Cọc" value={formatVND(preview.data.depositRequired)} />
            <p className="pt-1 text-slate-600">{confirmHint}</p>
            {sendError && <Alert tone="danger" title={sendError} />}
          </div>
        </Modal>
      )}
    </div>
  );
};

/** Người khảo sát gửi báo giá cho đơn mình khảo sát. */
export const QuoteBuilder = ({ survey, onSent }: { survey: FieldSurvey; onSent: () => void }) => (
  <QuoteForm
    route={survey.route}
    blocked={survey.items.length === 0 ? 'Thêm ít nhất một món vào danh sách đồ trước khi gửi báo giá' : null}
    confirmHint="Gửi xong thì lần khảo sát được chốt: danh sách đồ và ảnh bị khóa. Khách chuyển cọc qua QR là chấp nhận báo giá. Chỉ gửi bản khách đã đồng ý."
    submit={(body) => surveyorApi.sendQuote(survey.booking.bookingId, body)}
    onSent={onSent}
  />
);
