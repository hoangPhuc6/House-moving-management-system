import { useState } from 'react';
import { Lock, Pencil, Plus, Power } from 'lucide-react';
import { Badge, Button, Field, Input, Modal, Select } from '@/components/ui';
import { type AdminServiceType, configApi } from '@/features/admin/services/configApi';
import type { CatalogService, ServiceTypeCode } from '@/features/customer/services/types';
import { FormModal, useSave } from './shared';

/** Backend chỉ có 4 mã nhóm, mỗi mã một nhóm: hệ thống dựa vào mã để biết cách tính giá. */
const CODE_LABEL: Record<ServiceTypeCode, string> = {
  LABOR: 'Nhân công',
  PACKING: 'Vật tư đóng gói',
  ASSEMBLY: 'Tháo lắp',
  SURCHARGE: 'Phụ phí',
};
const CODES = Object.keys(CODE_LABEL) as ServiceTypeCode[];

const TypeForm = ({ type, freeCodes, onClose, onSaved }: { type: AdminServiceType | null; freeCodes: ServiceTypeCode[]; onClose: () => void; onSaved: () => void }) => {
  const [code, setCode] = useState<ServiceTypeCode>(type?.code ?? freeCodes[0]!);
  const [name, setName] = useState(type?.name ?? CODE_LABEL[code]);
  const [description, setDescription] = useState(type?.description ?? '');
  const [tried, setTried] = useState(false);
  const { saving, error, run } = useSave();
  const nameError = tried && !name.trim() ? 'Nhập tên nhóm' : null;

  const submit = async () => {
    setTried(true);
    if (!name.trim()) return;
    const body = { name: name.trim(), description: description.trim() || null, isActive: type?.isActive ?? true };
    if (await run(() => (type ? configApi.updateServiceType(type.id, body) : configApi.createServiceType({ ...body, code })), type ? `Đã lưu nhóm ${body.name}` : `Đã thêm nhóm ${body.name}`)) onSaved();
  };

  return (
    <FormModal title={type ? 'Sửa nhóm dịch vụ' : 'Thêm nhóm dịch vụ'} saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      {!type && (
        <Field label="Loại nhóm" hint="Quyết định cách hệ thống tính giá, không đổi được sau khi tạo.">
          <Select
            value={code}
            onChange={(e) => {
              const next = e.target.value as ServiceTypeCode;
              if (name === CODE_LABEL[code]) setName(CODE_LABEL[next]);
              setCode(next);
            }}
          >
            {freeCodes.map((c) => (
              <option key={c} value={c}>
                {CODE_LABEL[c]}
              </option>
            ))}
          </Select>
        </Field>
      )}
      <Field label="Tên nhóm" error={nameError} hint="Khách thấy tên này khi chọn dịch vụ.">
        <Input value={name} maxLength={255} invalid={!!nameError} onChange={(e) => setName(e.target.value)} />
      </Field>
      <Field label="Mô tả">
        <Input value={description} onChange={(e) => setDescription(e.target.value)} />
      </Field>
    </FormModal>
  );
};

/** Ngừng cả nhóm ảnh hưởng mọi dịch vụ bên trong nên hỏi lại trước. */
const StopTypeForm = ({ type, serviceCount, onClose, onSaved }: { type: AdminServiceType; serviceCount: number; onClose: () => void; onSaved: () => void }) => {
  const { saving, error, run } = useSave();
  const submit = async () => {
    if (await run(() => configApi.toggleServiceType(type.id), `Đã ngừng nhóm ${type.name}`)) onSaved();
  };
  return (
    <FormModal title={`Ngừng nhóm ${type.name}?`} submitLabel="Ngừng nhóm" saving={saving} error={error} onClose={onClose} onSubmit={() => void submit()}>
      <p>
        {serviceCount > 0 ? `${serviceCount} dịch vụ đang dùng trong nhóm sẽ` : 'Dịch vụ trong nhóm sẽ'} không hiện cho khách chọn và không đưa vào báo giá mới được. Bật lại nhóm thì dùng như cũ.
      </p>
    </FormModal>
  );
};

export const ServiceTypesDialog = ({ types, services, onClose, onChanged }: { types: AdminServiceType[]; services: CatalogService[]; onClose: () => void; onChanged: () => void }) => {
  const [form, setForm] = useState<{ type: AdminServiceType | null } | null>(null);
  const [stopping, setStopping] = useState<AdminServiceType | null>(null);
  const { saving, runToast } = useSave();
  const freeCodes = CODES.filter((c) => !types.some((t) => t.code === c));

  if (form) {
    return <TypeForm type={form.type} freeCodes={freeCodes} onClose={() => setForm(null)} onSaved={() => { setForm(null); onChanged(); }} />;
  }
  if (stopping) {
    const count = services.filter((s) => s.serviceTypeId === stopping.id && s.isActive).length;
    return <StopTypeForm type={stopping} serviceCount={count} onClose={() => setStopping(null)} onSaved={() => { setStopping(null); onChanged(); }} />;
  }

  return (
    <Modal
      open
      size="lg"
      onClose={onClose}
      title="Nhóm dịch vụ"
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>
            Đóng
          </Button>
          {freeCodes.length > 0 && (
            <Button icon={Plus} onClick={() => setForm({ type: null })}>
              Thêm nhóm
            </Button>
          )}
        </>
      }
    >
      <ul className="divide-y divide-slate-100">
        {types.map((t) => {
          const inType = services.filter((s) => s.serviceTypeId === t.id);
          const system = inType.some((s) => s.code);
          return (
            <li key={t.id} className="flex flex-wrap items-center gap-3 py-3">
              <div className="min-w-0 flex-1 basis-60">
                <p className="flex flex-wrap items-center gap-2 font-semibold text-slate-900">
                  {t.name} <Badge tone={t.isActive ? 'success' : 'neutral'}>{t.isActive ? 'Đang dùng' : 'Đã ngừng'}</Badge>
                </p>
                <p className="text-xs text-slate-500">
                  {inType.length} dịch vụ{t.description ? ` · ${t.description}` : ''}
                </p>
              </div>
              <div className="flex items-center gap-1.5">
                <Button size="sm" variant="secondary" icon={Pencil} onClick={() => setForm({ type: t })}>
                  Sửa
                </Button>
                {system && t.isActive ? (
                  <span className="inline-flex h-8 items-center gap-1 px-2 text-xs whitespace-nowrap text-slate-400" title="Nhóm có dịch vụ hệ thống tự cộng khi tính giá nên không tắt được">
                    <Lock className="size-3.5" /> Hệ thống
                  </span>
                ) : (
                  <Button
                    size="sm"
                    variant="ghost"
                    icon={Power}
                    disabled={saving}
                    onClick={() => (t.isActive ? setStopping(t) : void runToast(() => configApi.toggleServiceType(t.id), `Đã dùng lại nhóm ${t.name}`).then((ok) => ok && onChanged()))}
                  >
                    {t.isActive ? 'Ngừng' : 'Dùng lại'}
                  </Button>
                )}
              </div>
            </li>
          );
        })}
      </ul>
      {freeCodes.length === 0 && (
        <p className="mt-3 text-xs text-slate-500">Hệ thống có đúng {CODES.length} loại nhóm và đã tạo đủ, nên không thêm nhóm mới được. Cần mục mới thì thêm dịch vụ vào nhóm có sẵn.</p>
      )}
    </Modal>
  );
};
