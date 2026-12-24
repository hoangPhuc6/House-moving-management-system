import { useState } from 'react';
import { Pencil, Plus, Power, Route, Trash2 } from 'lucide-react';
import { Badge, Button, Card, Field, Input } from '@/components/ui';
import { type AdminVehicleType, configApi, type SaveVehicleTypeRequest } from '@/features/admin/services/configApi';
import type { VehiclePriceTier } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { FormModal, Loading, LoadError, NumberField, useSave } from './shared';

const km = (n: number) => String(Number(n)).replace('.', ',');
const tierRange = (t: VehiclePriceTier) => (t.toKm === null ? `Từ ${km(t.fromKm)} km` : `${km(t.fromKm)} đến ${km(t.toKm)} km`);

const TypeForm = ({ type, onClose, onSaved }: { type: AdminVehicleType | null; onClose: () => void; onSaved: (saved: AdminVehicleType) => void }) => {
  const [v, setV] = useState<SaveVehicleTypeRequest>(
    type
      ? { name: type.name, description: type.description ?? '', capacityTons: type.capacityTons, minFare: type.minFare, outOfAreaPricePerKm: type.outOfAreaPricePerKm, maxWorkers: type.maxWorkers, isActive: type.isActive }
      : { name: '', description: '', capacityTons: Number.NaN, minFare: Number.NaN, outOfAreaPricePerKm: Number.NaN, maxWorkers: 2, isActive: true },
  );
  const [tried, setTried] = useState(false);
  const { saving, error, run } = useSave();
  const e = {
    name: v.name.trim() ? null : 'Nhập tên loại xe',
    capacityTons: v.capacityTons > 0 ? null : 'Phải lớn hơn 0',
    minFare: v.minFare >= 0 ? null : 'Nhập số từ 0',
    outOfAreaPricePerKm: v.outOfAreaPricePerKm >= 0 ? null : 'Nhập số từ 0',
    maxWorkers: Number.isInteger(v.maxWorkers) && v.maxWorkers >= 1 ? null : 'Từ 1 người',
  };
  const show = (k: keyof typeof e) => (tried ? e[k] : null);

  const submit = async () => {
    setTried(true);
    if (Object.values(e).some(Boolean)) return;
    let saved: AdminVehicleType | null = null;
    const body = { ...v, name: v.name.trim(), description: v.description?.trim() || null };
    const ok = await run(async () => {
      saved = type ? await configApi.updateVehicleType(type.id, body) : await configApi.createVehicleType(body);
    }, `Đã lưu ${body.name}`);
    if (ok && saved) onSaved(saved);
  };

  return (
    <FormModal title={type ? 'Sửa loại xe' : 'Thêm loại xe'} saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()} submitLabel={type ? 'Lưu' : 'Lưu và nhập giá km'}>
      <Field label="Tên loại xe" error={show('name')}>
        <Input value={v.name} maxLength={100} placeholder="VD: Xe tải 3,5 tấn" onChange={(x) => setV({ ...v, name: x.target.value })} />
      </Field>
      <div className="grid gap-4 sm:grid-cols-2">
        <NumberField label="Tải trọng" suffix="tấn" value={v.capacityTons} error={show('capacityTons')} onChange={(n) => setV({ ...v, capacityTons: n })} />
        <NumberField label="Số người tối đa trên xe" suffix="người" step={1} value={v.maxWorkers} error={show('maxWorkers')} onChange={(n) => setV({ ...v, maxWorkers: n })} />
        <NumberField label="Giá tối thiểu một chuyến" suffix="đ" step={10_000} value={v.minFare} error={show('minFare')} onChange={(n) => setV({ ...v, minFare: n })} />
        <NumberField label="Phí ngoài vùng mỗi km" suffix="đ" step={1000} value={v.outOfAreaPricePerKm} error={show('outOfAreaPricePerKm')} onChange={(n) => setV({ ...v, outOfAreaPricePerKm: n })} />
      </div>
      <Field label="Mô tả" hint="Khách thấy khi chọn xe">
        <Input value={v.description ?? ''} onChange={(x) => setV({ ...v, description: x.target.value })} />
      </Field>
    </FormModal>
  );
};

/** Mỗi dòng chỉ nhập mốc cuối; mốc đầu là mốc cuối của dòng trên, dòng chót không có mốc cuối. */
const TiersForm = ({ type, tiers, onClose, onSaved }: { type: AdminVehicleType; tiers: VehiclePriceTier[]; onClose: () => void; onSaved: () => void }) => {
  const [rows, setRows] = useState<{ to: number; price: number }[]>(
    tiers.length ? tiers.map((t) => ({ to: t.toKm ?? Number.NaN, price: Number(t.pricePerKm) })) : [{ to: Number.NaN, price: Number.NaN }],
  );
  const [tried, setTried] = useState(false);
  const { saving, error, run } = useSave();
  const last = rows.length - 1;
  const fromOf = (i: number) => (i === 0 ? 0 : rows[i - 1]!.to);
  const toError = (i: number) => (i === last || rows[i]!.to > fromOf(i) ? null : `Lớn hơn ${i === 0 ? 0 : km(fromOf(i) || 0)}`);
  const priceError = (i: number) => (rows[i]!.price > 0 ? null : 'Nhập giá');
  const patch = (i: number, p: Partial<{ to: number; price: number }>) => setRows((rs) => rs.map((r, j) => (j === i ? { ...r, ...p } : r)));

  const submit = async () => {
    setTried(true);
    if (rows.some((_, i) => toError(i) || priceError(i))) return;
    const body = rows.map((r, i) => ({ fromKm: fromOf(i), toKm: i === last ? null : r.to, pricePerKm: r.price }));
    if (await run(() => configApi.savePriceTiers(type.id, body), `Đã lưu giá km của ${type.name}`)) onSaved();
  };

  return (
    <FormModal title={`Giá theo km · ${type.name}`} size="lg" saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      <p>Mỗi đoạn đường tính theo giá của bậc đó. Bậc cuối áp dụng cho mọi km còn lại.</p>
      <ul className="space-y-3">
        {rows.map((r, i) => (
          <li key={i} className="grid grid-cols-[1fr_1fr_1fr_auto] items-start gap-2">
            <Field label="Từ km">
              <div className="flex h-11 items-center rounded-xl bg-slate-50 px-3.5 text-slate-600 tabular-nums">{Number.isNaN(fromOf(i)) ? '' : km(fromOf(i))}</div>
            </Field>
            {i === last ? (
              <Field label="Đến km">
                <div className="flex h-11 items-center rounded-xl bg-slate-50 px-3.5 text-slate-600">Trở lên</div>
              </Field>
            ) : (
              <NumberField label="Đến km" value={r.to} error={tried ? toError(i) : null} onChange={(n) => patch(i, { to: n })} />
            )}
            <NumberField label="Giá mỗi km" suffix="đ" step={1000} value={r.price} error={tried ? priceError(i) : null} onChange={(n) => patch(i, { price: n })} />
            <button
              type="button"
              disabled={rows.length === 1}
              aria-label="Bỏ bậc này"
              onClick={() => setRows((rs) => rs.filter((_, j) => j !== i))}
              className="mt-6 grid size-11 place-items-center rounded-xl text-slate-400 hover:bg-rose-50 hover:text-rose-600 disabled:opacity-30"
            >
              <Trash2 className="size-4" />
            </button>
          </li>
        ))}
      </ul>
      <Button size="sm" variant="secondary" icon={Plus} onClick={() => setRows((rs) => [...rs, { to: Number.NaN, price: Number.NaN }])}>
        Thêm bậc
      </Button>
    </FormModal>
  );
};

const TypeCard = ({ type, version, onEdit, onTiers, onChanged }: { type: AdminVehicleType; version: number; onEdit: () => void; onTiers: (tiers: VehiclePriceTier[]) => void; onChanged: () => void }) => {
  const tiers = useApiQuery((s) => configApi.priceTiers(type.id, s), [type.id, version]);
  const { saving, runToast } = useSave();
  return (
    <Card>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <p className="flex items-center gap-2 text-[15px] font-semibold text-slate-900">
            {type.name} <Badge tone={type.isActive ? 'success' : 'neutral'}>{type.isActive ? 'Đang dùng' : 'Đã ngừng'}</Badge>
          </p>
          <p className="mt-0.5 text-sm text-slate-500">
            {km(type.capacityTons)} tấn, tối đa {type.maxWorkers} người{type.description ? ` · ${type.description}` : ''}
          </p>
        </div>
        <div className="flex flex-wrap gap-1.5">
          <Button size="sm" variant="secondary" icon={Pencil} onClick={onEdit}>
            Sửa
          </Button>
          <Button size="sm" variant="secondary" icon={Route} disabled={!tiers.data} onClick={() => onTiers(tiers.data ?? [])}>
            Sửa giá km
          </Button>
          <Button
            size="sm"
            variant="ghost"
            icon={Power}
            disabled={saving}
            onClick={() => void runToast(() => configApi.toggleVehicleType(type.id), type.isActive ? `Đã ngừng ${type.name}` : `Đã dùng lại ${type.name}`).then((ok) => ok && onChanged())}
          >
            {type.isActive ? 'Ngừng' : 'Dùng lại'}
          </Button>
        </div>
      </div>
      <dl className="mt-4 flex flex-wrap gap-x-8 gap-y-3 text-sm">
        {(tiers.data ?? []).map((t) => (
          <div key={t.fromKm}>
            <dt className="text-xs text-slate-500">{tierRange(t)}</dt>
            <dd className="font-semibold text-slate-900 tabular-nums">{formatVND(Number(t.pricePerKm))} / km</dd>
          </div>
        ))}
        {tiers.data?.length === 0 && <p className="font-medium text-amber-700">Chưa có giá km nên khách chưa chọn được loại xe này.</p>}
        <div>
          <dt className="text-xs text-slate-500">Tối thiểu một chuyến</dt>
          <dd className="font-semibold text-slate-900 tabular-nums">{formatVND(Number(type.minFare))}</dd>
        </div>
        <div>
          <dt className="text-xs text-slate-500">Phí ngoài vùng</dt>
          <dd className="font-semibold text-slate-900 tabular-nums">{formatVND(Number(type.outOfAreaPricePerKm))} / km</dd>
        </div>
      </dl>
    </Card>
  );
};

export const VehicleTypesTab = () => {
  const [version, setVersion] = useState(0);
  const list = useApiQuery((s) => configApi.vehicleTypes(s), [version]);
  const [form, setForm] = useState<{ type: AdminVehicleType | null } | null>(null);
  const [tiersOf, setTiersOf] = useState<{ type: AdminVehicleType; tiers: VehiclePriceTier[] } | null>(null);
  const changed = () => setVersion((n) => n + 1);

  if (list.error) return <LoadError error={list.error} onRetry={list.reload} />;
  if (!list.data) return <Loading />;
  return (
    <div className="space-y-4">
      <div className="flex justify-end">
        <Button icon={Plus} onClick={() => setForm({ type: null })}>
          Thêm loại xe
        </Button>
      </div>
      {[...list.data]
        .sort((a, b) => a.capacityTons - b.capacityTons)
        .map((t) => (
          <TypeCard key={t.id} type={t} version={version} onEdit={() => setForm({ type: t })} onTiers={(tiers) => setTiersOf({ type: t, tiers })} onChanged={changed} />
        ))}
      {form && (
        <TypeForm
          type={form.type}
          onClose={() => setForm(null)}
          onSaved={(saved) => {
            // Loại xe mới chưa có giá km thì chưa dùng được: mở luôn form giá.
            if (!form.type) setTiersOf({ type: saved, tiers: [] });
            setForm(null);
            changed();
          }}
        />
      )}
      {tiersOf && <TiersForm type={tiersOf.type} tiers={tiersOf.tiers} onClose={() => setTiersOf(null)} onSaved={() => { setTiersOf(null); changed(); }} />}
    </div>
  );
};
