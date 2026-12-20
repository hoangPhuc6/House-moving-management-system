import { type ChangeEvent, useMemo, useState } from 'react';
import { Camera, ClipboardCheck, Plus, Trash2, X } from 'lucide-react';
import { Alert, Button, Field, Input, Modal, NumberStepper, Select } from '@/components/ui';
import type { RevisionOffCatalogLine, RevisionServiceLine, SettlementBody } from '@/features/staff/services/fieldApi';
import { formatTime, formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { declaredUsageOf, fieldServiceGroups, liveFieldOf, recordDropoff, sendSettlement } from '@/services/store/fieldBridge';
import type { MaterialQuantities, Order } from '@/types';

/** Dòng phát sinh lúc làm: dịch vụ / vật tư có trong bảng giá, hoặc khoản ngoài bảng giá (bắt buộc ghi chú). */
interface ExtraLine {
  key: number;
  mode: 'CATALOG' | 'OFF';
  serviceId: number | '';
  name: string;
  unit: string;
  quantity: number;
  unitPrice: number;
  note: string;
}

const newLine = (key: number, mode: ExtraLine['mode']): ExtraLine => ({ key, mode, serviceId: '', name: '', unit: '', quantity: 1, unitPrice: 0, note: '' });

const lineError = (l: ExtraLine): string | null => {
  if (!(l.quantity > 0)) return 'Số lượng phải lớn hơn 0';
  if (l.mode === 'CATALOG') return l.serviceId ? null : 'Chọn dịch vụ / vật tư';
  if (!l.name.trim()) return 'Nhập tên khoản';
  if (!l.unit.trim()) return 'Nhập đơn vị';
  if (!(l.unitPrice > 0)) return 'Đơn giá phải lớn hơn 0';
  if (!l.note.trim()) return 'Khoản ngoài bảng giá phải ghi lý do';
  return null;
};

/** Giờ hệ thống ghi (từ lúc bắt đầu làm tới giờ), làm tròn 2 số lẻ như backend. */
const recordedHoursOf = (startedAt: string | null) => {
  if (!startedAt) return null;
  const h = (Date.now() - new Date(startedAt).getTime()) / 3_600_000;
  return h > 0 ? Math.round(h * 100) / 100 : null;
};

/**
 * Bàn giao (dữ liệu thật): ghi tình trạng sau khi giao cho từng món + ảnh lúc giao, khai vật tư đã dùng, giờ làm thực tế và
 * phát sinh lúc làm (nếu có), rồi gửi quyết toán cho khách. Đơn trọn gói bắt buộc mọi món có tình trạng lúc giao
 * (backend 8018). Chuyến sang "Đã bàn giao" khi khách xác nhận.
 */
export const HandoverModal = ({ order, onClose }: { order: Order; onClose: () => void }) => {
  const { dispatch, reload } = useApp();
  const live = liveFieldOf(order.id);
  const items = live?.items ?? [];
  // Dịch vụ có code (nhân công, ngoài giờ, phí chờ) do hệ thống tự tính, không cho thêm tay (backend 3020).
  const groups = useMemo(
    () =>
      fieldServiceGroups()
        .filter((g) => g.isActive)
        .map((g) => ({ ...g, services: g.services.filter((s) => s.isActive && !s.code) }))
        .filter((g) => g.services.length > 0),
    [],
  );
  const serviceOf = (id: number | '') => groups.flatMap((g) => g.services).find((s) => s.id === id);
  const recorded = recordedHoursOf(live?.actualStartAt ?? null);

  const [conditions, setConditions] = useState<Record<number, string>>(() =>
    Object.fromEntries(items.map((i) => [i.id, i.dropoffCondition ?? ''])),
  );
  const [photos, setPhotos] = useState<File[]>([]);
  const [hours, setHours] = useState('');
  const [hoursReason, setHoursReason] = useState('');
  // Vật tư bán cho khách trên phiếu đội đang giữ; khách chỉ trả phần đã dùng.
  const usable = order.materials.status === 'RECEIVED' ? order.materials.lines.filter((l) => l.kind === 'CONSUMABLE' && l.serviceId != null) : [];
  const [used, setUsed] = useState<MaterialQuantities>(() => {
    const declared = declaredUsageOf(order.id);
    return Object.fromEntries(usable.map((l) => [l.id, declared[l.id] ?? l.received ?? 0]));
  });
  const [lines, setLines] = useState<ExtraLine[]>([]);
  const [nextKey, setNextKey] = useState(1);
  const [note, setNote] = useState('');
  const [tried, setTried] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const missing = items.filter((i) => !(conditions[i.id] ?? '').trim());
  const fullPackage = live?.serviceMode === 'FULL_PACKAGE';
  const hoursNum = hours.trim() ? Number(hours) : null;
  const hoursError =
    hoursNum === null ? null : !Number.isFinite(hoursNum) || hoursNum < 0.5 ? 'Tối thiểu 0,5 giờ' : null;
  const reasonError = hoursNum !== null && !hoursReason.trim() ? 'Nhập giờ thì phải ghi lý do (giờ hệ thống ghi chạy tới lúc gửi)' : null;
  const lineErrors = lines.map(lineError);
  const invalid = (fullPackage && missing.length > 0) || !!hoursError || !!reasonError || lineErrors.some(Boolean);
  const offTotal = lines.filter((l) => l.mode === 'OFF').reduce((s, l) => s + l.quantity * l.unitPrice, 0);

  const patchLine = (key: number, patch: Partial<ExtraLine>) => setLines((ls) => ls.map((l) => (l.key === key ? { ...l, ...patch } : l)));
  const addLine = (mode: ExtraLine['mode']) => {
    setLines((ls) => [...ls, newLine(nextKey, mode)]);
    setNextKey((k) => k + 1);
  };

  const addPhotos = (e: ChangeEvent<HTMLInputElement>) => {
    const files = Array.from(e.target.files ?? []);
    e.target.value = '';
    setPhotos((p) => [...p, ...files]);
  };

  const buildBody = (): SettlementBody | undefined => {
    const materials: RevisionServiceLine[] = [];
    const extras: RevisionServiceLine[] = [];
    const offCatalog: RevisionOffCatalogLine[] = [];
    for (const l of lines) {
      if (l.mode === 'CATALOG') {
        const svc = serviceOf(l.serviceId);
        if (!svc) continue;
        const target = groups.find((g) => g.services.includes(svc))?.code === 'PACKING' ? materials : extras;
        target.push({ serviceId: svc.id, quantity: l.quantity, note: l.note.trim() || undefined });
      } else {
        offCatalog.push({
          name: l.name.trim().slice(0, 255),
          category: 'SURCHARGE',
          unit: l.unit.trim(),
          quantity: l.quantity,
          unitPrice: l.unitPrice,
          note: l.note.trim().slice(0, 1000),
        });
      }
    }
    const body: SettlementBody = {
      note: note.trim() || undefined,
      hours: hoursNum ?? undefined,
      hoursReason: hoursNum !== null ? hoursReason.trim() : undefined,
      materialUsage: usable.length ? usable.map((l) => ({ serviceId: l.serviceId!, quantity: used[l.id] ?? 0 })) : undefined,
      materials: materials.length ? materials : undefined,
      extras: extras.length ? extras : undefined,
      offCatalog: offCatalog.length ? offCatalog : undefined,
    };
    return Object.values(body).some((v) => v !== undefined) ? body : undefined;
  };

  const submit = async () => {
    setTried(true);
    if (invalid) return;
    setBusy(true);
    setError(null);
    try {
      // Chỉ ghi món có thay đổi so với lần trước.
      const changed = Object.fromEntries(
        items.filter((i) => (conditions[i.id] ?? '').trim() !== (i.dropoffCondition ?? '').trim()).map((i) => [i.id, conditions[i.id] ?? '']),
      );
      await recordDropoff(order.id, changed, photos);
      const message = await sendSettlement(order.id, buildBody(), usable.length ? used : undefined);
      dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
      await reload?.();
      onClose();
    } catch (e) {
      setError(errorMessage(e));
      // Tình trạng / ảnh có thể đã ghi được dù gửi quyết toán lỗi: nạp lại để lần gửi sau không ghi trùng.
      void reload?.();
    } finally {
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      size="lg"
      onClose={onClose}
      title="Lập biên bản bàn giao & gửi quyết toán"
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={busy}>
            Hủy
          </Button>
          <Button icon={ClipboardCheck} onClick={() => void submit()} disabled={busy}>
            {busy ? 'Đang gửi…' : 'Gửi quyết toán cho khách'}
          </Button>
        </>
      }
    >
      <div className="space-y-5">
        <p className="text-sm text-slate-600">
          Ghi tình trạng từng món sau khi giao (căn cứ khiếu nại) và chụp ảnh lúc giao. Hệ thống tính tiền quyết toán (giờ làm, phí chờ, phát sinh) và
          gửi khách xác nhận.
        </p>

        {/* Tình trạng lúc giao */}
        {items.length === 0 ? (
          <p className="rounded-lg bg-slate-50 p-3 text-sm text-slate-500">Chuyến không có danh sách đồ khảo sát.</p>
        ) : (
          <div>
            <div className="mb-2 flex items-center justify-between">
              <p className="text-sm font-medium text-slate-700">Tình trạng lúc giao ({items.length - missing.length}/{items.length})</p>
              <Button
                size="sm"
                variant="soft"
                onClick={() => setConditions((c) => Object.fromEntries(items.map((i) => [i.id, (c[i.id] ?? '').trim() || 'Nguyên vẹn, khách đã kiểm'])))}
              >
                Điền "Nguyên vẹn" cho món còn trống
              </Button>
            </div>
            <ul className="divide-y divide-slate-100">
              {items.map((i) => (
                <li key={i.id} className="py-2.5">
                  <Field
                    label={`${i.itemName} ×${i.quantity}`}
                    hint={i.pickupCondition ? `Lúc bốc: ${i.pickupCondition}` : undefined}
                    error={tried && fullPackage && !(conditions[i.id] ?? '').trim() ? 'Bắt buộc ghi tình trạng lúc giao' : null}
                  >
                    <Input
                      value={conditions[i.id] ?? ''}
                      maxLength={1000}
                      invalid={tried && fullPackage && !(conditions[i.id] ?? '').trim()}
                      onChange={(e) => setConditions((c) => ({ ...c, [i.id]: e.target.value }))}
                      placeholder="VD: Nguyên vẹn / Trầy nhẹ góc trái (có từ lúc bốc)"
                    />
                  </Field>
                </li>
              ))}
            </ul>
          </div>
        )}

        <Field label={`Ảnh lúc giao (${photos.length})`}>
          <div className="flex flex-wrap gap-2">
            {photos.map((f, idx) => (
              <span key={`${f.name}-${idx}`} className="inline-flex items-center gap-1 rounded-lg bg-slate-100 px-2 py-1 text-xs">
                {f.name}
                <button type="button" aria-label={`Bỏ ảnh ${f.name}`} onClick={() => setPhotos((p) => p.filter((_, k) => k !== idx))}>
                  <X className="size-3.5" />
                </button>
              </span>
            ))}
            <label className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-dashed border-slate-300 px-3 py-1.5 text-xs font-semibold text-slate-600 hover:bg-slate-50">
              <Camera className="size-4" /> Thêm ảnh
              <input type="file" accept="image/*" capture="environment" multiple className="sr-only" onChange={addPhotos} />
            </label>
          </div>
        </Field>

        {/* Vật tư đã dùng */}
        {usable.length > 0 && (
          <div className="rounded-xl border border-slate-200 p-4">
            <p className="text-sm font-semibold text-slate-800">Vật tư đã dùng</p>
            <p className="mt-0.5 text-xs text-slate-500">
              Khách chỉ trả phần đã dùng, phần còn lại mang về kho. Dùng nhiều hơn báo giá thì thêm ở mục Phát sinh bên dưới.
            </p>
            <ul className="mt-2 divide-y divide-slate-100">
              {usable.map((l) => (
                <li key={l.id} className="flex items-center gap-3 py-2.5">
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-sm font-medium text-slate-800">{l.name}</p>
                    <p className="text-xs text-slate-500">{l.unit}</p>
                  </div>
                  <div className="w-36 shrink-0">
                    <NumberStepper
                      value={used[l.id] ?? 0}
                      min={0}
                      max={l.received ?? 0}
                      suffix={`/${l.received ?? 0}`}
                      onChange={(n) => setUsed((u) => ({ ...u, [l.id]: n }))}
                    />
                  </div>
                </li>
              ))}
            </ul>
          </div>
        )}

        {/* Giờ làm thực tế */}
        <div className="rounded-xl border border-slate-200 p-4">
          <p className="text-sm font-semibold text-slate-800">Giờ làm thực tế</p>
          <p className="mt-0.5 text-xs text-slate-500">
            {recorded !== null && live?.actualStartAt
              ? `Hệ thống ghi khoảng ${recorded.toLocaleString('vi-VN')} giờ (từ ${formatTime(new Date(live.actualStartAt).getTime())} lúc bắt đầu làm tới giờ).`
              : 'Hệ thống chưa ghi lúc bắt đầu làm.'}{' '}
            Để trống = giữ số giờ trong báo giá. Giờ tính tiền là số lớn hơn giữa giờ nhập và giờ báo giá.
          </p>
          <div className="mt-3 grid gap-3 sm:grid-cols-[140px_1fr]">
            <Field label="Số giờ" error={tried ? hoursError : null}>
              <Input
                type="number"
                min={0.5}
                step={0.5}
                inputMode="decimal"
                value={hours}
                invalid={tried && !!hoursError}
                onChange={(e) => setHours(e.target.value)}
                placeholder={recorded !== null ? String(Math.max(0.5, Math.ceil(recorded * 2) / 2)) : 'VD: 4,5'}
              />
            </Field>
            <Field label={hoursNum !== null ? 'Lý do *' : 'Lý do'} error={tried ? reasonError : null}>
              <Input
                value={hoursReason}
                maxLength={1000}
                invalid={tried && !!reasonError}
                disabled={hoursNum === null}
                onChange={(e) => setHoursReason(e.target.value)}
                placeholder="VD: Đường cấm tải, phải trung chuyển bằng xe nhỏ"
              />
            </Field>
          </div>
        </div>

        {/* Phát sinh lúc làm */}
        <div className="rounded-xl border border-slate-200 p-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p className="text-sm font-semibold text-slate-800">Phát sinh lúc làm ({lines.length})</p>
              <p className="mt-0.5 text-xs text-slate-500">Vật tư dùng thêm, dịch vụ thêm hoặc khoản ngoài bảng giá. Không có thì bỏ qua.</p>
            </div>
            <div className="flex gap-2">
              <Button size="sm" variant="soft" icon={Plus} onClick={() => addLine('CATALOG')} disabled={groups.length === 0}>
                Theo bảng giá
              </Button>
              <Button size="sm" variant="soft" icon={Plus} onClick={() => addLine('OFF')}>
                Ngoài bảng giá
              </Button>
            </div>
          </div>
          {groups.length === 0 && <p className="mt-2 text-xs text-amber-700">Chưa tải được bảng giá — chỉ thêm được khoản ngoài bảng giá.</p>}
          {lines.length > 0 && (
            <ul className="mt-3 space-y-3">
              {lines.map((l, idx) => {
                const err = tried ? lineErrors[idx] : null;
                const svc = serviceOf(l.serviceId);
                return (
                  <li key={l.key} className="rounded-lg bg-slate-50 p-3">
                    <div className="flex items-start gap-2">
                      <div className="grid flex-1 gap-2 sm:grid-cols-2">
                        {l.mode === 'CATALOG' ? (
                          <Field label="Dịch vụ / vật tư" className="sm:col-span-2" hint={svc ? `${formatVND(svc.basePrice)} / ${svc.unit}` : undefined}>
                            <Select value={l.serviceId} onChange={(e) => patchLine(l.key, { serviceId: e.target.value ? Number(e.target.value) : '' })}>
                              <option value="">Chọn…</option>
                              {groups.map((g) => (
                                <optgroup key={g.id} label={g.name}>
                                  {g.services
                                    .filter((s) => s.isActive)
                                    .map((s) => (
                                      <option key={s.id} value={s.id}>
                                        {s.name} · {s.unit}
                                      </option>
                                    ))}
                                </optgroup>
                              ))}
                            </Select>
                          </Field>
                        ) : (
                          <>
                            <Field label="Tên khoản">
                              <Input value={l.name} maxLength={255} onChange={(e) => patchLine(l.key, { name: e.target.value })} placeholder="VD: Thuê xe nhỏ trung chuyển" />
                            </Field>
                            <div className="grid grid-cols-2 gap-2">
                              <Field label="Đơn vị">
                                <Input value={l.unit} maxLength={50} onChange={(e) => patchLine(l.key, { unit: e.target.value })} placeholder="chuyến" />
                              </Field>
                              <Field label="Đơn giá">
                                <Input
                                  type="number"
                                  min={0}
                                  step={1000}
                                  value={l.unitPrice || ''}
                                  onChange={(e) => patchLine(l.key, { unitPrice: Math.max(0, Number(e.target.value) || 0) })}
                                />
                              </Field>
                            </div>
                          </>
                        )}
                        <Field label="Số lượng">
                          <Input
                            type="number"
                            min={0}
                            step={l.mode === 'CATALOG' && svc?.unit === 'giờ' ? 0.5 : 1}
                            value={l.quantity || ''}
                            onChange={(e) => patchLine(l.key, { quantity: Math.max(0, Number(e.target.value) || 0) })}
                          />
                        </Field>
                        <Field label={l.mode === 'OFF' ? 'Lý do *' : 'Ghi chú'}>
                          <Input value={l.note} maxLength={1000} onChange={(e) => patchLine(l.key, { note: e.target.value })} placeholder="Hiện cho khách xem" />
                        </Field>
                      </div>
                      <button
                        type="button"
                        aria-label="Bỏ dòng"
                        className="mt-6 rounded-lg p-1.5 text-slate-400 hover:bg-white hover:text-rose-600"
                        onClick={() => setLines((ls) => ls.filter((x) => x.key !== l.key))}
                      >
                        <Trash2 className="size-4" />
                      </button>
                    </div>
                    {err && <p className="mt-1.5 text-xs font-medium text-rose-600">{err}</p>}
                  </li>
                );
              })}
            </ul>
          )}
          {offTotal > 0 && (
            <p className="mt-2 text-right text-xs text-slate-500">
              Khoản ngoài bảng giá: <span className="font-semibold tabular-nums text-slate-700">+{formatVND(offTotal)}</span> (tổng cuối do hệ thống tính)
            </p>
          )}
        </div>

        <Field label="Ghi chú quyết toán (hiện cho khách)">
          <Input value={note} maxLength={1000} onChange={(e) => setNote(e.target.value)} placeholder="Không bắt buộc" />
        </Field>

        {tried && invalid && !error && <Alert tone="warning">Còn ô chưa hợp lệ, xem chữ đỏ ở trên.</Alert>}
        {error && <Alert tone="danger">{error}</Alert>}
      </div>
    </Modal>
  );
};
