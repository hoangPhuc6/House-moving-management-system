import { useState } from 'react';
import { Layers, Lock, Pencil, Plus, Power, SlidersHorizontal } from 'lucide-react';
import { Badge, Button, Card, cx, EmptyState, Field, Input, Select } from '@/components/ui';
import { type AdminServiceType, configApi, type SaveServiceRequest } from '@/features/admin/services/configApi';
import type { CatalogService } from '@/features/customer/services/types';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { ServiceTypesDialog } from './ServiceTypesDialog';
import { FormModal, Loading, LoadError, NumberField, thCls, useSave } from './shared';

/** Dịch vụ hệ thống tự cộng khi tính giá: sửa giá được, không tắt được. */
const SYSTEM_NOTE: Record<string, string> = {
  LABOR: 'Giá mỗi người cho những giờ đầu, số giờ đặt ở tab Phí và quy định',
  LABOR_OVERTIME: 'Cộng khi làm quá số giờ đầu',
  WAIT_FEE: 'Cộng khi đội xe chờ khách quá thời gian miễn phí',
  SURCHARGE_STAIRS: 'Đã ngừng tính, nhân công tính theo giờ',
  SURCHARGE_DEEP_ALLEY: 'Đã ngừng tính, nhân công tính theo giờ',
};

/** Màn khảo sát dò vật tư theo tên, đổi mất các chữ này thì không cộng được tiền. */
const NAME_RULES: [RegExp, string][] = [
  [/carton/i, 'Giữ chữ "carton" và cỡ "nhỏ", "vừa" hoặc "lớn" trong tên, màn khảo sát tìm theo các chữ này.'],
  [/băng keo/i, 'Giữ chữ "băng keo" trong tên, màn khảo sát tìm theo chữ này.'],
  [/màng pe/i, 'Giữ chữ "màng PE" trong tên, màn khảo sát tìm theo chữ này.'],
];

const ServiceForm = ({ service, types, onClose, onSaved }: { service: CatalogService | null; types: AdminServiceType[]; onClose: () => void; onSaved: () => void }) => {
  // Nhóm đã ngừng không nhận dịch vụ mới; dịch vụ đang sửa thì giữ nhóm cũ trong danh sách.
  const options = types.filter((t) => t.isActive || t.id === service?.serviceTypeId);
  const [v, setV] = useState<SaveServiceRequest>({
    serviceTypeId: service?.serviceTypeId ?? options.find((t) => t.code === 'PACKING')?.id ?? options[0]?.id ?? 0,
    name: service?.name ?? '',
    description: service?.description ?? '',
    unit: service?.unit ?? '',
    basePrice: service ? Number(service.basePrice) : Number.NaN,
  });
  const [tried, setTried] = useState(false);
  const { saving, error, run } = useSave();
  const errors = {
    name: v.name.trim() ? null : 'Nhập tên dịch vụ',
    unit: v.unit.trim() ? null : 'Nhập đơn vị tính',
    price: v.basePrice > 0 ? null : 'Đơn giá phải lớn hơn 0',
  };
  const system = !!service?.code;
  const nameHint = service ? NAME_RULES.find(([re]) => re.test(service.name))?.[1] : undefined;

  const submit = async () => {
    setTried(true);
    if (Object.values(errors).some(Boolean)) return;
    const body = { ...v, name: v.name.trim(), unit: v.unit.trim(), description: v.description.trim() };
    if (await run(() => (service ? configApi.updateService(service.id, body) : configApi.createService(body)), service ? `Đã lưu ${body.name}` : `Đã thêm ${body.name}`)) onSaved();
  };

  return (
    <FormModal title={service ? 'Sửa dịch vụ' : 'Thêm dịch vụ'} saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      <Field label="Tên dịch vụ" error={tried ? errors.name : null} hint={nameHint}>
        <Input value={v.name} maxLength={255} onChange={(e) => setV({ ...v, name: e.target.value })} />
      </Field>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field label="Nhóm">
          <Select value={v.serviceTypeId} disabled={system} onChange={(e) => setV({ ...v, serviceTypeId: Number(e.target.value) })}>
            {options.map((t) => (
              <option key={t.id} value={t.id}>
                {t.name}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Đơn vị tính" error={tried ? errors.unit : null}>
          <Input value={v.unit} maxLength={50} placeholder="thùng, món, người…" onChange={(e) => setV({ ...v, unit: e.target.value })} />
        </Field>
      </div>
      <NumberField
        label="Đơn giá"
        value={v.basePrice}
        suffix="đ"
        step={1000}
        error={tried ? errors.price : null}
        hint="Báo giá đã gửi khách giữ giá cũ, giá mới áp dụng cho báo giá lập sau."
        onChange={(n) => setV({ ...v, basePrice: n })}
      />
      {!system && (
        <Field label="Mô tả">
          <Input value={v.description} onChange={(e) => setV({ ...v, description: e.target.value })} />
        </Field>
      )}
    </FormModal>
  );
};

export const ServicesTab = ({ query }: { query: string }) => {
  const types = useApiQuery((s) => configApi.serviceTypes(s), []);
  const list = useApiQuery((s) => configApi.services(s), []);
  const [type, setType] = useState(0);
  const [form, setForm] = useState<{ service: CatalogService | null } | null>(null);
  const [managingTypes, setManagingTypes] = useState(false);
  const { saving, runToast } = useSave();

  if (list.error || types.error) return <LoadError error={list.error ?? types.error} onRetry={() => { list.reload(); types.reload(); }} />;
  if (!list.data || !types.data) return <Loading />;
  const stoppedTypes = new Set(types.data.filter((t) => !t.isActive).map((t) => t.id));
  const k = query.trim().toLowerCase();
  const rows = list.data.filter((s) => (type === 0 || s.serviceTypeId === type) && (!k || s.name.toLowerCase().includes(k)));

  return (
    <>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="w-56">
        <Select value={type} onChange={(e) => setType(Number(e.target.value))} aria-label="Lọc theo nhóm">
          <option value={0}>Mọi nhóm</option>
          {types.data.map((t) => (
            <option key={t.id} value={t.id}>
              {t.name}
            </option>
          ))}
        </Select>
        </div>
        <div className="flex gap-2">
          <Button variant="secondary" icon={Layers} onClick={() => setManagingTypes(true)}>
            Nhóm dịch vụ
          </Button>
          <Button icon={Plus} onClick={() => setForm({ service: null })}>
            Thêm dịch vụ
          </Button>
        </div>
      </div>
      <Card padded={false}>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[760px] text-sm">
            <thead>
              <tr className={thCls}>
                <th className="px-6 py-3">Dịch vụ</th>
                <th className="px-3 py-3">Nhóm</th>
                <th className="px-3 py-3 text-right">Đơn giá</th>
                <th className="px-3 py-3">Trạng thái</th>
                <th className="px-6 py-3 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {rows.length === 0 && (
                <tr>
                  <td colSpan={5} className="p-6">
                    <EmptyState icon={SlidersHorizontal} title="Không có dịch vụ phù hợp" />
                  </td>
                </tr>
              )}
              {rows.map((s) => (
                <tr key={s.id} className={cx(!s.isActive && 'bg-slate-50/50 text-slate-400')}>
                  <td className="px-6 py-3.5">
                    <p className="font-semibold">{s.name}</p>
                    <p className="text-xs text-slate-500">{(s.code && SYSTEM_NOTE[s.code]) ?? s.description}</p>
                  </td>
                  <td className="px-3 py-3.5">{s.serviceTypeName}</td>
                  <td className="px-3 py-3.5 text-right tabular-nums">
                    {formatVND(Number(s.basePrice))} <span className="text-xs text-slate-400">/ {s.unit}</span>
                  </td>
                  <td className="px-3 py-3.5">
                    {s.isActive && stoppedTypes.has(s.serviceTypeId) ? (
                      <Badge tone="warning">Nhóm đã ngừng</Badge>
                    ) : (
                      <Badge tone={s.isActive ? 'success' : 'neutral'}>{s.isActive ? 'Đang dùng' : 'Đã ngừng'}</Badge>
                    )}
                  </td>
                  <td className="px-6 py-3.5">
                    <div className="flex items-center justify-end gap-1.5">
                      <Button size="sm" variant="secondary" icon={Pencil} onClick={() => setForm({ service: s })}>
                        Sửa
                      </Button>
                      {s.code ? (
                        <span className="inline-flex h-8 items-center gap-1 px-2 text-xs whitespace-nowrap text-slate-400" title="Hệ thống tự cộng khi tính giá nên không tắt được">
                          <Lock className="size-3.5" /> Hệ thống
                        </span>
                      ) : (
                        <Button
                          size="sm"
                          variant="ghost"
                          icon={Power}
                          disabled={saving}
                          onClick={() => void runToast(() => configApi.setServiceActive(s.id, !s.isActive), s.isActive ? `Đã ngừng ${s.name}` : `Đã dùng lại ${s.name}`).then((ok) => ok && list.reload())}
                        >
                          {s.isActive ? 'Ngừng' : 'Dùng lại'}
                        </Button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>
      {managingTypes && <ServiceTypesDialog types={types.data} services={list.data} onClose={() => setManagingTypes(false)} onChanged={() => { types.reload(); list.reload(); }} />}
      {form && <ServiceForm service={form.service} types={types.data} onClose={() => setForm(null)} onSaved={() => { setForm(null); list.reload(); }} />}
    </>
  );
};
