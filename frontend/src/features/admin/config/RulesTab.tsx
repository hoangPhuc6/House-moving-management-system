import { useState } from 'react';
import { Save } from 'lucide-react';
import { Alert, Button, Card, Field, Input } from '@/components/ui';
import { configApi, type PricingSettings } from '@/features/admin/services/configApi';
import { resetPolicies } from '@/hooks/usePolicies';
import { useApiQuery } from '@/hooks/useApiQuery';
import { Loading, LoadError, NumberField, useSave } from './shared';

type Key = Exclude<keyof PricingSettings, 'depotAddress'>;
interface Rule {
  key: Key;
  label: string;
  suffix: string;
  hint: string;
  /** min tính cả bằng; positive = phải lớn hơn 0. */
  check: 'percent' | 'positive' | 'integer';
}

const GROUPS: { title: string; rules: Rule[] }[] = [
  {
    title: 'Cọc và hủy đơn',
    rules: [
      { key: 'depositPercent', label: 'Mức cọc', suffix: '%', check: 'percent', hint: 'Tính trên tổng báo giá' },
      { key: 'rescheduleLockHours', label: 'Mốc hủy và dời lịch', suffix: 'giờ', check: 'integer', hint: 'Trước giờ đi ít nhất chừng này thì dời được và hủy được hoàn đủ cọc' },
      { key: 'customerFaultForfeitPercent', label: 'Giữ cọc khi khách khai sai', suffix: '%', check: 'percent', hint: 'Phần còn lại hoàn cho khách' },
      { key: 'quoteValidHours', label: 'Hạn báo giá', suffix: 'giờ', check: 'integer', hint: 'Quá hạn chưa cọc thì đơn tự hủy' },
    ],
  },
  {
    title: 'Nhân công và chờ khách',
    rules: [
      { key: 'laborIncludedHours', label: 'Số giờ trong giá nhân công', suffix: 'giờ', check: 'positive', hint: 'Làm quá số giờ này thì tính ngoài giờ' },
      { key: 'overtimeBlockMinutes', label: 'Bước tính ngoài giờ', suffix: 'phút', check: 'integer', hint: 'Phần lẻ làm tròn lên theo bước này' },
      { key: 'waitFreeMinutes', label: 'Chờ khách miễn phí', suffix: 'phút', check: 'integer', hint: 'Quá thời gian này mới tính phí chờ' },
    ],
  },
  {
    title: 'Khiếu nại và phạm vi phục vụ',
    rules: [
      { key: 'claimWindowHours', label: 'Hạn khiếu nại', suffix: 'giờ', check: 'integer', hint: 'Kể từ lúc khách xác nhận quyết toán' },
      { key: 'serviceRadiusKm', label: 'Bán kính phục vụ', suffix: 'km', check: 'positive', hint: 'Ngoài bán kính tính thêm phí ngoài vùng của loại xe' },
      { key: 'freeSurveyRadiusKm', label: 'Bán kính khảo sát tận nơi', suffix: 'km', check: 'positive', hint: 'Xa hơn thì chỉ khảo sát qua ảnh hoặc video call' },
    ],
  },
];

const errorOf = (r: Rule, n: number): string | null => {
  if (Number.isNaN(n)) return 'Nhập số';
  if (r.check === 'percent') return n >= 0 && n <= 100 ? null : 'Từ 0 đến 100';
  if (r.check === 'integer') return Number.isInteger(n) && n > 0 ? null : 'Nhập số nguyên lớn hơn 0';
  return n > 0 ? null : 'Phải lớn hơn 0';
};

const RulesForm = ({ initial, onSaved }: { initial: PricingSettings; onSaved: () => void }) => {
  const [v, setV] = useState<PricingSettings>(initial);
  const { saving, error, run } = useSave();
  const rules = GROUPS.flatMap((g) => g.rules);
  const latBad = Number.isNaN(v.depotLat) || Math.abs(v.depotLat) > 90;
  const lngBad = Number.isNaN(v.depotLng) || Math.abs(v.depotLng) > 180;
  const invalid = rules.some((r) => errorOf(r, v[r.key])) || !v.depotAddress.trim() || latBad || lngBad;
  const dirty = JSON.stringify(v) !== JSON.stringify(initial);
  const moved = v.depotAddress.trim() !== initial.depotAddress && v.depotLat === initial.depotLat && v.depotLng === initial.depotLng;

  const submit = async () => {
    if (await run(() => configApi.saveSettings({ ...v, depotAddress: v.depotAddress.trim() }), 'Đã lưu quy định')) {
      resetPolicies();
      onSaved();
    }
  };

  return (
    <div className="space-y-4">
      {GROUPS.map((g) => (
        <Card key={g.title}>
          <h2 className="mb-4 text-[15px] font-semibold text-slate-900">{g.title}</h2>
          <div className="grid gap-x-6 gap-y-4 sm:grid-cols-2 lg:grid-cols-3">
            {g.rules.map((r) => (
              <NumberField key={r.key} label={r.label} suffix={r.suffix} hint={r.hint} value={v[r.key]} error={errorOf(r, v[r.key])} onChange={(n) => setV({ ...v, [r.key]: n })} />
            ))}
          </div>
        </Card>
      ))}
      <Card>
        <h2 className="mb-4 text-[15px] font-semibold text-slate-900">Bãi xe</h2>
        <div className="grid gap-x-6 gap-y-4 sm:grid-cols-2">
          <Field label="Địa chỉ" className="sm:col-span-2" error={v.depotAddress.trim() ? null : 'Nhập địa chỉ bãi xe'}>
            <Input value={v.depotAddress} maxLength={500} onChange={(e) => setV({ ...v, depotAddress: e.target.value })} />
          </Field>
          <NumberField label="Vĩ độ" value={v.depotLat} error={latBad ? 'Từ -90 đến 90' : null} onChange={(n) => setV({ ...v, depotLat: n })} />
          <NumberField label="Kinh độ" value={v.depotLng} error={lngBad ? 'Từ -180 đến 180' : null} onChange={(n) => setV({ ...v, depotLng: n })} />
        </div>
        <p className="mt-3 text-xs text-slate-500">Quãng đường từ bãi xe tính theo tọa độ, không theo chữ địa chỉ.</p>
        {moved && <Alert tone="warning" className="mt-3" title="Đã đổi địa chỉ nhưng tọa độ vẫn như cũ">Bấm chuột phải vào vị trí mới trên Google Maps để chép tọa độ.</Alert>}
      </Card>
      {error && <Alert tone="danger" title={error} />}
      <div className="sticky bottom-3 flex flex-row-reverse flex-wrap items-center justify-end gap-3 rounded-2xl border border-slate-200 bg-white px-5 py-3 shadow-lg">
        <p className="text-sm text-slate-500">{dirty ? 'Có thay đổi chưa lưu. Báo giá đã gửi khách giữ số cũ.' : 'Chưa có thay đổi.'}</p>
        <div className="flex gap-2">
          <Button variant="secondary" disabled={!dirty || saving} onClick={() => setV(initial)}>
            Bỏ thay đổi
          </Button>
          <Button icon={Save} disabled={!dirty || invalid || saving} onClick={() => void submit()}>
            {saving ? 'Đang lưu…' : 'Lưu quy định'}
          </Button>
        </div>
      </div>
    </div>
  );
};

export const RulesTab = () => {
  const q = useApiQuery((s) => configApi.settings(s), []);
  if (q.error) return <LoadError error={q.error} onRetry={q.reload} />;
  if (!q.data) return <Loading />;
  const { updatedAt, ...rest } = q.data;
  const { updatedBy: _by, ...settings } = rest as PricingSettings & { updatedBy?: number | null };
  return <RulesForm key={updatedAt ?? 'moi'} initial={settings} onSaved={q.reload} />;
};
