import { type ReactNode, useMemo, useState } from 'react';
import { Clock, Package, Truck, Wrench, X } from 'lucide-react';
import { cx, NumberStepper } from '@/components/ui';
import { capacityLabel, crewHint, qtyOf, setVehicleQty, totalVehicles, VEHICLE_CAPACITIES, WORKERS_LABEL } from '@/constants/pricing';
import { PROPOSAL_FIELDS, type ProposalField } from '@/features/order/proposal';
import type { AssemblyLine } from '@/features/order/assembly';
import { Block } from '@/features/staff/components/Block';
import { pickedListCls, removeBtnCls, SuggestChip } from '@/features/order/components/surveyUi';
import { isQuoteExtraService } from '@/services/pricing';
import { useCatalog } from '@/services/store/CatalogStore';
import type { SurveyExtra, SurveyInput } from '@/types';

const inputCls = 'h-9 min-w-0 rounded-lg border border-slate-200 bg-white px-2.5 text-base focus:border-brand focus:outline-none aria-invalid:border-rose-400 sm:text-sm';

const Chip = SuggestChip;

const RemoveBtn = ({ onClick, label }: { onClick: () => void; label: string }) => (
  <button type="button" onClick={onClick} aria-label={label} className={removeBtnCls}>
    <X className="size-4" />
  </button>
);

const Row = ({ label, hint, children, onRemove }: { label: ReactNode; hint?: string; children: ReactNode; onRemove?: () => void }) => (
  <div className={cx('flex items-center gap-2 py-2.5', onRemove && 'pr-1 pl-3')}>
    <div className="min-w-0 flex-1">
      <p className="text-sm font-medium text-slate-700">{label}</p>
      {hint && <p className="text-xs text-slate-500">{hint}</p>}
    </div>
    <div className="w-40 shrink-0">{children}</div>
    {onRemove && <RemoveBtn onClick={onRemove} label="Bỏ mục này" />}
  </div>
);

const kmText = (km: number) => String(km).replace('.', ',');

/** Gợi ý hạng mục nhập tay hay gặp khi khảo sát (ngoài bảng giá). */
const COMMON_CUSTOM_EXTRAS: Pick<SurveyExtra, 'name' | 'unit'>[] = [
  { name: 'Cẩu / kéo đồ qua ban công', unit: 'lần' },
  { name: 'Đăng ký thang máy hàng', unit: 'lần' },
  { name: 'Đóng thùng gỗ đồ dễ vỡ', unit: 'thùng' },
  { name: 'Vận chuyển đàn piano', unit: 'chiếc' },
];

/**
 * Đề xuất xe, nhân sự, vật tư & điều kiện lối đi của người khảo sát.
 * Chỉ các mục bắt buộc hiện sẵn; mục khác thêm từng cái qua gợi ý, bỏ đi thì về 0 và ẩn.
 */
export const ProposalEditor = ({
  value: p,
  onChange,
  errors,
  assembly = [],
  systemKm = null,
}: {
  value: SurveyInput;
  onChange: (next: SurveyInput) => void;
  errors: { distance: boolean; vehicles: boolean; hours: boolean; extras: boolean };
  /** Tháo lắp tính từ các món bật "Tháo lắp" — chỉ hiển thị, muốn đổi thì sửa ở danh sách đồ. */
  assembly?: AssemblyLine[];
  /** Quãng đường hệ thống tính, để người khảo sát đối chiếu khi chốt lại. */
  systemKm?: number | null;
}) => {
  const { catalog } = useCatalog();
  const set = <K extends keyof SurveyInput>(k: K, v: SurveyInput[K]) => onChange({ ...p, [k]: v });

  // Ô tùy chọn đang hiện: có sẵn giá trị (điền từ thông tin khách) hoặc người khảo sát vừa thêm.
  const [shown, setShown] = useState<string[]>(() => PROPOSAL_FIELDS.filter((f) => f.get(p) > 0).map((f) => f.key));
  const addField = (f: ProposalField) => {
    setShown((xs) => [...xs, f.key]);
    if (f.get(p) === 0) onChange(f.set(p, f.initial));
  };
  const removeField = (f: ProposalField) => {
    setShown((xs) => xs.filter((k) => k !== f.key));
    onChange(f.set(p, 0));
  };

  const vehicleLines = p.vehicles.filter((l) => l.qty > 0).sort((a, b) => b.capacity - a.capacity);
  const missingCaps = VEHICLE_CAPACITIES.filter((cap) => qtyOf(p.vehicles, cap) === 0);

  const extras = p.extras ?? [];
  const setExtras = (xs: SurveyExtra[]) => set('extras', xs);
  const patchExtra = (i: number, patch: Partial<SurveyExtra>) => setExtras(extras.map((x, j) => (j === i ? { ...x, ...patch } : x)));
  const services = useMemo(() => catalog.services.filter(isQuoteExtraService), [catalog.services]);
  // Tháo lắp đã đánh dấu theo từng món đồ — không gợi ý lại ở đây.
  const serviceSuggestions = services.filter((s) => s.group !== 'ASSEMBLY' && !extras.some((x) => x.serviceId === s.id));
  const customSuggestions = COMMON_CUSTOM_EXTRAS.filter((c) => !extras.some((x) => x.name.toLowerCase() === c.name.toLowerCase()));

  const fieldsOf = (group: ProposalField['group']) => PROPOSAL_FIELDS.filter((f) => f.group === group);
  const renderGroup = (group: ProposalField['group']) => {
    const all = fieldsOf(group);
    const active = all.filter((f) => shown.includes(f.key));
    const rest = all.filter((f) => !shown.includes(f.key));
    return (
      <div className="space-y-2.5">
        {active.length > 0 && (
          <div className={pickedListCls}>
            {active.map((f) => (
              <Row key={f.key} label={f.label} hint={f.hint} onRemove={() => removeField(f)}>
                <NumberStepper value={f.get(p)} onChange={(v) => onChange(f.set(p, v))} max={f.max} step={f.step} suffix={f.unit} />
              </Row>
            ))}
          </div>
        )}
        {rest.length > 0 && (
          <div className="flex flex-wrap gap-2">
            {rest.map((f) => (
              <Chip key={f.key} onClick={() => addField(f)}>
                {f.label}
              </Chip>
            ))}
          </div>
        )}
      </div>
    );
  };

  return (
    <>
      <Block title="Thời gian & nhân sự" icon={Clock} accent>
        <div className="divide-y divide-slate-100">
          <div id="survey-distance">
            <Row label="Quãng đường" hint={systemKm ? `Hệ thống tính ${kmText(systemKm)} km từ địa chỉ khách đặt — sửa nếu thực tế khác` : 'Đơn chưa có quãng đường tự tính'}>
              <div className="relative">
                <input
                  type="number"
                  inputMode="decimal"
                  min={0.1}
                  max={2000}
                  step={0.1}
                  value={p.distanceKm || ''}
                  onChange={(e) => set('distanceKm', Math.max(0, Math.round(Number(e.target.value) * 10) / 10))}
                  aria-label="Quãng đường (km)"
                  aria-invalid={errors.distance}
                  className="h-11 w-full rounded-xl border border-slate-200 bg-white pr-10 pl-3 text-right text-base font-semibold text-slate-900 tabular-nums focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none aria-invalid:border-rose-400 sm:text-sm"
                />
                <span className="pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-sm font-medium text-slate-400">km</span>
              </div>
            </Row>
            {errors.distance && <p className="-mt-1 pb-2 text-xs font-medium text-rose-600">Nhập quãng đường của chuyến</p>}
          </div>
          <div id="survey-hours">
            <Row label="Thời gian dự kiến *">
              <NumberStepper value={p.estimatedHours} onChange={(v) => set('estimatedHours', v)} max={24} step={0.5} suffix="giờ" />
            </Row>
            <p className={cx('-mt-1 pb-2 text-xs', errors.hours ? 'font-medium text-rose-600' : 'text-slate-500')}>
              {errors.hours ? 'Bắt buộc — ' : ''}Tổng thời gian bốc xếp + di chuyển + dỡ đồ. Xe & người được giữ lịch trong khoảng này.
            </p>
          </div>
          <Row label={WORKERS_LABEL} hint={crewHint(p.workers, totalVehicles(p.vehicles))}>
            <NumberStepper value={p.workers} onChange={(v) => set('workers', v)} min={0} max={12} suffix="người" />
          </Row>
        </div>
      </Block>

      <div id="survey-vehicles">
        <Block title="Xe *" icon={Truck} accent>
          {vehicleLines.length > 0 && (
            <div className={pickedListCls}>
              {vehicleLines.map((l) => (
                <Row key={l.capacity} label={`Xe ${String(l.capacity).replace('.', ',')} tấn`} onRemove={() => set('vehicles', setVehicleQty(p.vehicles, l.capacity, 0))}>
                  <NumberStepper value={l.qty} onChange={(v) => set('vehicles', setVehicleQty(p.vehicles, l.capacity, v))} min={1} max={5} suffix="xe" />
                </Row>
              ))}
            </div>
          )}
          {missingCaps.length > 0 && (
            <div className="mt-2.5 flex flex-wrap gap-2">
              {missingCaps.map((cap) => (
                <Chip key={cap} onClick={() => set('vehicles', setVehicleQty(p.vehicles, cap, 1))}>
                  {capacityLabel(cap).replace(/^xe/, 'Xe')}
                </Chip>
              ))}
            </div>
          )}
          {errors.vehicles && <p className="mt-1 text-xs font-medium text-rose-600">Đề xuất ít nhất một xe</p>}
        </Block>
      </div>

      <Block title="Vật tư đóng gói" icon={Package} accent>
        {renderGroup('MATERIAL')}
      </Block>

      <Block title="Hạng mục đề xuất thêm" icon={Wrench} accent>
        {assembly.length > 0 && (
          <ul className={cx(pickedListCls, 'mb-2.5')}>
            {assembly.map((l) => (
              <li key={l.kind} className="flex items-start justify-between gap-3 px-3 py-2.5">
                <div className="min-w-0">
                  <p className="text-sm font-medium text-slate-800">{l.label}</p>
                  <p className="text-xs text-slate-500">Tự tính từ món bật Tháo lắp: {l.itemNames.join(', ')}</p>
                </div>
                <span className="shrink-0 text-sm font-semibold text-slate-800 tabular-nums">
                  {l.quantity} <span className="font-medium text-slate-400">{l.unit}</span>
                </span>
              </li>
            ))}
          </ul>
        )}
        {extras.length > 0 && (
          <ul id="survey-extras" className={pickedListCls}>
            {extras.map((x, i) => (
              <li key={i} className="space-y-1.5 px-2.5 py-2">
                <div className="flex items-center gap-1.5">
                  {x.serviceId ? (
                    <span className="min-w-0 flex-1 truncate text-sm font-medium text-slate-800">{x.name}</span>
                  ) : (
                    <input
                      value={x.name}
                      onChange={(e) => patchExtra(i, { name: e.target.value })}
                      placeholder="Tên hạng mục"
                      aria-invalid={errors.extras && !x.name.trim()}
                      className={cx(inputCls, 'flex-1')}
                    />
                  )}
                  <div className="w-32 shrink-0">
                    <NumberStepper value={x.qty} onChange={(v) => patchExtra(i, { qty: v })} min={1} max={50} suffix={x.unit} />
                  </div>
                  <RemoveBtn onClick={() => setExtras(extras.filter((_, j) => j !== i))} label="Bỏ hạng mục này" />
                </div>
                <div className="flex gap-1.5">
                  {!x.serviceId && (
                    <>
                      <input value={x.unit} onChange={(e) => patchExtra(i, { unit: e.target.value })} placeholder="Đơn vị" aria-label="Đơn vị" className={cx(inputCls, 'w-20')} />
                      <input
                        inputMode="numeric"
                        value={x.unitPrice ? x.unitPrice.toLocaleString('vi-VN') : ''}
                        onChange={(e) => patchExtra(i, { unitPrice: Number(e.target.value.replace(/\D/g, '')) || undefined })}
                        placeholder="Đơn giá *"
                        aria-label="Đơn giá (đồng)"
                        aria-invalid={errors.extras && !(Number(x.unitPrice) > 0)}
                        className={cx(inputCls, 'w-28 text-right tabular-nums')}
                      />
                    </>
                  )}
                  <input
                    value={x.note}
                    onChange={(e) => patchExtra(i, { note: e.target.value })}
                    placeholder={x.serviceId ? 'Ghi chú (VD: tủ 3 cánh, 2 máy lạnh treo tường)' : 'Lý do, khách đọc được *'}
                    aria-invalid={errors.extras && !x.serviceId && !x.note.trim()}
                    className={cx(inputCls, 'flex-1')}
                  />
                </div>
                {!x.serviceId && <p className="text-[11px] text-slate-500">Ngoài bảng giá: khách thấy rõ đơn giá và lý do trong báo giá.</p>}
              </li>
            ))}
          </ul>
        )}
        {errors.extras && <p className="mt-1.5 text-xs font-medium text-rose-600">Khoản ngoài bảng giá cần đủ tên, đơn giá và lý do.</p>}
        <div className={cx('flex flex-wrap gap-2', extras.length > 0 && 'mt-2.5')}>
          {serviceSuggestions.map((s) => (
            <Chip key={s.id} onClick={() => setExtras([...extras, { serviceId: s.id, name: s.name, qty: 1, unit: s.unit, note: '' }])}>
              {s.name}
            </Chip>
          ))}
          {customSuggestions.map((c) => (
            <Chip key={c.name} onClick={() => setExtras([...extras, { serviceId: null, name: c.name, qty: 1, unit: c.unit, note: '' }])}>
              {c.name}
            </Chip>
          ))}
          <Chip onClick={() => setExtras([...extras, { serviceId: null, name: '', qty: 1, unit: 'gói', note: '' }])}>Khác…</Chip>
        </div>
      </Block>
    </>
  );
};
