import { useState } from 'react';
import { Button, Field, Input, Modal, Select } from '@/components/ui';
import type { CatalogService } from '@/features/customer/services/types';
import type { CatalogAction, InventoryItem } from '@/types';

/** Sửa tên, đơn vị, mức tồn tối thiểu và dịch vụ lấy giá bán. Loại hàng và tồn không sửa ở đây. */
export const EditMaterialModal = ({
  item,
  live,
  packing,
  inventory,
  run,
  onClose,
}: {
  item: InventoryItem;
  live: boolean;
  /** Dịch vụ đóng gói đang bán. */
  packing: CatalogService[];
  inventory: InventoryItem[];
  run: (action: CatalogAction) => Promise<boolean>;
  onClose: () => void;
}) => {
  const [name, setName] = useState(item.name);
  const [unit, setUnit] = useState(item.unit);
  // Giữ dạng chuỗi để xóa trống được trong lúc gõ.
  const [minStock, setMinStock] = useState(String(item.minStock));
  const [serviceId, setServiceId] = useState<number | ''>(item.serviceId ?? '');
  const [tried, setTried] = useState(false);
  const [saving, setSaving] = useState(false);

  const needsService = live && item.kind === 'CONSUMABLE';
  // Mỗi dịch vụ chỉ gắn một hàng kho: bỏ dịch vụ hàng khác đang giữ. Dịch vụ đang gắn đã ngừng bán vẫn giữ lại được.
  const taken = new Set(inventory.filter((i) => i.id !== item.id).map((i) => i.serviceId));
  const options = packing.filter((s) => !taken.has(s.id)).map((s) => ({ id: s.id, label: `${s.name} · ${s.unit}` }));
  if (item.serviceId && !options.some((o) => o.id === item.serviceId)) {
    options.unshift({ id: item.serviceId, label: `${item.serviceName ?? 'Dịch vụ hiện tại'}${packing.length ? ' (đã ngừng bán)' : ''}` });
  }

  const min = Number(minStock);
  const errors = {
    name: name.trim() ? null : 'Nhập tên hàng',
    unit: unit.trim() ? null : 'Nhập đơn vị tính',
    minStock: minStock.trim() && Number.isInteger(min) && min >= 0 ? null : 'Nhập số nguyên từ 0',
    service: !needsService || serviceId ? null : 'Chọn dịch vụ để lấy giá bán',
  };
  const show = (k: keyof typeof errors) => (tried ? errors[k] : null);

  const submit = async () => {
    setTried(true);
    if (Object.values(errors).some(Boolean)) return;
    setSaving(true);
    const ok = await run({ type: 'UPDATE_INVENTORY_ITEM', id: item.id, name: name.trim(), unit: unit.trim(), minStock: min, serviceId: needsService && serviceId ? serviceId : undefined });
    if (ok) onClose();
    else setSaving(false);
  };

  return (
    <Modal
      open
      onClose={onClose}
      title={`Sửa hàng kho — ${item.name}`}
      footer={
        <>
          <Button variant="secondary" disabled={saving} onClick={onClose}>Hủy</Button>
          <Button disabled={saving} onClick={() => void submit()}>{saving ? 'Đang lưu…' : 'Lưu'}</Button>
        </>
      }
    >
      <div className="space-y-4">
        <Field label={item.kind === 'TOOL' ? 'Tên dụng cụ' : 'Tên vật tư'} error={show('name')}>
          <Input value={name} maxLength={255} invalid={!!show('name')} onChange={(e) => setName(e.target.value)} />
        </Field>
        <div className="grid grid-cols-2 gap-3">
          <Field label="Đơn vị" error={show('unit')}>
            <Input value={unit} maxLength={50} invalid={!!show('unit')} onChange={(e) => setUnit(e.target.value)} />
          </Field>
          <Field label="Mức tối thiểu" error={show('minStock')} hint="Tồn dưới mức này thì báo sắp hết.">
            <Input type="number" min={0} step={1} value={minStock} invalid={!!show('minStock')} onChange={(e) => setMinStock(e.target.value)} />
          </Field>
        </div>
        {needsService && (
          <Field label="Dịch vụ đóng gói trong bảng giá" error={show('service')} hint="Giá bán lấy theo dịch vụ này, sửa giá ở trang Dịch vụ.">
            <Select value={serviceId} onChange={(e) => setServiceId(e.target.value ? Number(e.target.value) : '')}>
              <option value="">Chọn dịch vụ…</option>
              {options.map((o) => (
                <option key={o.id} value={o.id}>
                  {o.label}
                </option>
              ))}
            </Select>
          </Field>
        )}
        <p className="text-xs text-slate-500">
          Tồn hiện tại {item.stock} {item.unit}. Muốn đổi tồn thì dùng Nhập kho, Xuất kho hoặc Điều chỉnh tồn.
        </p>
      </div>
    </Modal>
  );
};
