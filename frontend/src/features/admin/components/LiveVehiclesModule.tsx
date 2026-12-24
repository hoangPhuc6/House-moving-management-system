import { useState } from 'react';
import { Pencil, Plus, Power, Truck } from 'lucide-react';
import { Badge, Button, Card, cx, EmptyState, Field, Input, PageHeader, Select } from '@/components/ui';
import { PLATE_REGEX } from '@/constants/resources';
import { FormModal, Loading, LoadError, thCls, useSave } from '@/features/admin/config/shared';
import { type AdminVehicle, type AdminVehicleType, configApi } from '@/features/admin/services/configApi';
import { useApiQuery } from '@/hooks/useApiQuery';
import { useApp } from '@/services/store/AppStore';

const VehicleForm = ({ vehicle, types, onClose, onSaved }: { vehicle: AdminVehicle | null; types: AdminVehicleType[]; onClose: () => void; onSaved: () => void }) => {
  const [plate, setPlate] = useState(vehicle?.licensePlate ?? '');
  const [typeId, setTypeId] = useState(vehicle?.vehicleTypeId ?? 0);
  const [note, setNote] = useState(vehicle?.note ?? '');
  const [tried, setTried] = useState(false);
  const { saving, error, run } = useSave();
  const normalized = plate.trim().toUpperCase();
  const plateError = !normalized ? 'Nhập biển số' : PLATE_REGEX.test(normalized) ? null : 'Sai định dạng, ví dụ 51C-456.78';
  // Loại xe đã ngừng vẫn hiện nếu xe đang thuộc loại đó.
  const options = types.filter((t) => t.isActive || t.id === vehicle?.vehicleTypeId);

  const submit = async () => {
    setTried(true);
    if (plateError || !typeId) return;
    const body = { licensePlate: normalized, vehicleTypeId: typeId, note: note.trim() || undefined };
    if (await run(() => (vehicle ? configApi.updateVehicle(vehicle.id, body) : configApi.createVehicle(body)), vehicle ? `Đã lưu xe ${normalized}` : `Đã thêm xe ${normalized}`)) onSaved();
  };

  return (
    <FormModal title={vehicle ? 'Sửa thông tin xe' : 'Thêm xe'} saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      <Field label="Biển số" error={tried ? plateError : null}>
        <Input value={plate} maxLength={30} placeholder="51C-456.78" invalid={tried && !!plateError} onChange={(e) => setPlate(e.target.value)} />
      </Field>
      <Field label="Loại xe" error={tried && !typeId ? 'Chọn loại xe' : null}>
        <Select value={typeId} onChange={(e) => setTypeId(Number(e.target.value))}>
          <option value={0}>Chọn loại xe</option>
          {options.map((t) => (
            <option key={t.id} value={t.id}>
              {t.name}
            </option>
          ))}
        </Select>
      </Field>
      <Field label="Ghi chú">
        <Input value={note} placeholder="VD: Thùng kín, có bửng nâng" onChange={(e) => setNote(e.target.value)} />
      </Field>
    </FormModal>
  );
};

/** Danh mục xe trên dữ liệu thật. Lịch bảo dưỡng do Điều phối ghi ở Lịch xe & nhân sự. */
export const LiveVehiclesModule = ({ query }: { query: string }) => {
  const { reload } = useApp();
  const list = useApiQuery((s) => configApi.vehicles(s), []);
  const types = useApiQuery((s) => configApi.vehicleTypes(s), []);
  const [form, setForm] = useState<{ vehicle: AdminVehicle | null } | null>(null);
  const { saving, runToast } = useSave();
  const changed = () => {
    list.reload();
    void reload?.();
  };
  const k = query.trim().toLowerCase();
  const rows = (list.data?.items ?? []).filter((v) => !k || v.licensePlate.toLowerCase().includes(k));

  return (
    <>
      <PageHeader
        eyebrow="Vận hành"
        title="Quản lý xe"
        subtitle="Xe đã bán hoặc hỏng hẳn thì bấm Ngừng dùng, lịch sử chuyến vẫn giữ. Bảo dưỡng vài ngày thì Điều phối ghi lịch nghỉ."
        actions={
          <Button icon={Plus} disabled={!types.data} onClick={() => setForm({ vehicle: null })}>
            Thêm xe
          </Button>
        }
      />
      {list.error || types.error ? (
        <LoadError error={list.error ?? types.error} onRetry={() => { list.reload(); types.reload(); }} />
      ) : !list.data || !types.data ? (
        <Loading />
      ) : (
        <Card padded={false}>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[720px] text-sm">
              <thead>
                <tr className={thCls}>
                  <th className="px-6 py-3">Biển số</th>
                  <th className="px-3 py-3">Loại xe</th>
                  <th className="px-3 py-3">Ghi chú</th>
                  <th className="px-3 py-3">Trạng thái</th>
                  <th className="px-6 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {rows.length === 0 && (
                  <tr>
                    <td colSpan={5} className="p-6">
                      <EmptyState icon={Truck} title={k ? 'Không có xe phù hợp' : 'Chưa có xe nào'} />
                    </td>
                  </tr>
                )}
                {rows.map((v) => (
                  <tr key={v.id} className={cx(v.status === 'INACTIVE' && 'bg-slate-50/50 text-slate-400')}>
                    <td className="px-6 py-3.5 font-semibold tabular-nums">{v.licensePlate}</td>
                    <td className="px-3 py-3.5">{v.vehicleTypeName}</td>
                    <td className="px-3 py-3.5 text-slate-500">{v.note}</td>
                    <td className="px-3 py-3.5">
                      <Badge tone={v.status === 'ACTIVE' ? 'success' : 'neutral'}>{v.status === 'ACTIVE' ? 'Đang dùng' : 'Đã ngừng'}</Badge>
                    </td>
                    <td className="px-6 py-3.5">
                      <div className="flex justify-end gap-1.5">
                        <Button size="sm" variant="secondary" icon={Pencil} onClick={() => setForm({ vehicle: v })}>
                          Sửa
                        </Button>
                        <Button
                          size="sm"
                          variant="ghost"
                          icon={Power}
                          disabled={saving}
                          onClick={() =>
                            void runToast(
                              () => configApi.setVehicleStatus(v.id, v.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'),
                              v.status === 'ACTIVE' ? `Đã ngừng dùng xe ${v.licensePlate}` : `Đã dùng lại xe ${v.licensePlate}`,
                            ).then((ok) => ok && changed())
                          }
                        >
                          {v.status === 'ACTIVE' ? 'Ngừng dùng' : 'Dùng lại'}
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}
      {form && types.data && (
        <VehicleForm vehicle={form.vehicle} types={types.data} onClose={() => setForm(null)} onSaved={() => { setForm(null); changed(); }} />
      )}
    </>
  );
};
