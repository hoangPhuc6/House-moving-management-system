import { useState } from 'react';
import { Calculator, HandCoins } from 'lucide-react';
import { Alert, Badge, Button, Card, cx, EmptyState, Input, PageHeader, Stat, Tabs } from '@/components/ui';
import { thCls, useSave } from '@/features/admin/config/shared';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { monthLabel, PAYROLL_STATUS } from './PayrollBreakdown';
import { PayrollDrawer } from './PayrollDrawer';
import { SalaryTab } from './SalaryTab';
import { payrollApi, type PayrollSummary } from './payrollApi';

type Tab = 'month' | 'salary';

/** Tháng hiện tại theo giờ máy, dạng yyyy-MM. */
const thisMonth = (now = new Date()) => `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;

/** Điều phối hưởng lương tháng nên không có cột công, trừ tháng vừa chuyển vai trò còn chuyến. */
const byTrips = (p: PayrollSummary) => p.role === 'STAFF' || p.tripCount > 0;

/** Admin: bảng lương theo tháng và mức lương từng nhân viên. */
export const PayrollModule = () => {
  const [tab, setTab] = useState<Tab>('month');
  const [month, setMonth] = useState(thisMonth);
  const [openId, setOpenId] = useState<number | null>(null);
  const query = useApiQuery((s) => payrollApi.month(month, s), [month]);
  const { saving, runToast } = useSave();
  // Đổi tháng: chưa có dữ liệu tháng mới thì không hiện số của tháng cũ
  const data = query.data?.month === month ? query.data : null;
  const items = data?.items ?? [];

  const generate = async () => {
    if (await runToast(() => payrollApi.generate(month), `Đã tính bảng lương ${monthLabel(month)}`)) query.reload();
  };

  return (
    <>
      <PageHeader
        eyebrow="Tài chính"
        title="Lương nhân viên"
        subtitle="Nhân viên vận chuyển: công theo giờ làm, vượt phần đã gồm trong lương cơ bản mới cộng thêm, phụ cấp lái xe tính riêng. Điều phối: lương tháng cố định."
        actions={
          tab === 'month' && (
            <div className="flex items-center gap-2">
              <Input type="month" className="w-44" max={thisMonth()} value={month} aria-label="Tháng" onChange={(e) => e.target.value && setMonth(e.target.value)} />
              <Button icon={Calculator} className="h-11" disabled={saving || !data} onClick={() => void generate()}>
                {saving ? 'Đang tính…' : items.length ? 'Tính lại' : 'Lập bảng lương'}
              </Button>
            </div>
          )
        }
      />
      <Tabs<Tab>
        className="mb-4"
        value={tab}
        onChange={setTab}
        tabs={[
          { id: 'month', label: 'Bảng lương tháng' },
          { id: 'salary', label: 'Mức lương' },
        ]}
      />

      {tab === 'salary' ? (
        <SalaryTab month={thisMonth()} onChanged={query.reload} />
      ) : (
        <>
          {Boolean(query.error) && (
            <Alert tone="danger" className="mb-4" title="Không tải được bảng lương" action={<Button size="sm" variant="secondary" onClick={query.reload}>Thử lại</Button>}>
              {errorMessage(query.error)}
            </Alert>
          )}
          {data && data.staffWithoutConfig.length > 0 && (
            <Alert tone="warning" className="mb-4" title="Có nhân viên chưa có mức lương" action={<Button size="sm" variant="secondary" onClick={() => setTab('salary')}>Nhập mức lương</Button>}>
              {data.staffWithoutConfig.map((s) => s.fullName).join(', ')} chưa được tính lương tháng này.
            </Alert>
          )}
          {data && items.length > 0 && (
            <div className="mb-4 grid gap-4 sm:grid-cols-3">
              <Stat label="Tổng thu nhập" value={formatVND(data.totalGross)} />
              <Stat label="Tổng thực nhận" value={formatVND(data.totalNet)} />
              <Stat label="Đã trả" value={formatVND(data.totalPaid)} hint={`${items.filter((i) => i.status === 'PAID').length}/${items.length} nhân viên`} />
            </div>
          )}
          <Card padded={false}>
            <div className={cx('overflow-x-auto transition-opacity', query.loading && 'opacity-60')}>
              <table className="w-full min-w-[960px] text-sm">
                <thead>
                  <tr className={thCls}>
                    <th className="px-6 py-3">Nhân viên</th>
                    <th className="px-3 py-3 text-right">Cơ bản</th>
                    <th className="px-3 py-3 text-right">Công</th>
                    <th className="px-3 py-3 text-right">Vượt mức</th>
                    <th className="px-3 py-3 text-right">Lái xe</th>
                    <th className="px-3 py-3 text-right">Thưởng</th>
                    <th className="px-3 py-3 text-right">Khấu trừ</th>
                    <th className="px-3 py-3 text-right">Thực nhận</th>
                    <th className="px-3 py-3">Trạng thái</th>
                    <th className="px-6 py-3" />
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {items.length === 0 && !query.error && (
                    <tr>
                      <td colSpan={10} className="p-6">
                        {data ? (
                          <EmptyState icon={HandCoins} title={`Chưa lập bảng lương ${monthLabel(month)}`}>
                            Bấm "Lập bảng lương" để tính từ các chuyến đã bàn giao trong tháng.
                          </EmptyState>
                        ) : (
                          <p className="py-4 text-center text-slate-500">Đang tải bảng lương…</p>
                        )}
                      </td>
                    </tr>
                  )}
                  {items.map((p) => (
                    <tr key={p.id} className="tabular-nums">
                      <td className="px-6 py-3.5">
                        <p className="font-semibold whitespace-nowrap text-slate-900">{p.fullName}</p>
                        <p className="text-xs text-slate-500">
                          {p.staffCode ?? '—'}
                          {p.role === 'COORDINATOR' && ' • Điều phối'}
                        </p>
                      </td>
                      <td className="px-3 py-3.5 text-right whitespace-nowrap">{formatVND(p.basePay)}</td>
                      <td className="px-3 py-3.5 text-right whitespace-nowrap">
                        {byTrips(p) ? (
                          <>
                            {formatVND(p.tripPayTotal)}
                            <p className="text-xs text-slate-500">{p.totalHours.toLocaleString('vi-VN')} giờ, {p.tripCount} chuyến</p>
                          </>
                        ) : (
                          '—'
                        )}
                      </td>
                      <td className="px-3 py-3.5 text-right whitespace-nowrap">{byTrips(p) ? formatVND(p.tripExtraPay) : '—'}</td>
                      <td className="px-3 py-3.5 text-right whitespace-nowrap">{byTrips(p) ? formatVND(p.driverPay) : '—'}</td>
                      <td className="px-3 py-3.5 text-right whitespace-nowrap">{formatVND(p.bonusTotal)}</td>
                      <td className="px-3 py-3.5 text-right whitespace-nowrap">
                        {p.deductionTotal > 0 && '−'}
                        {formatVND(p.deductionTotal)}
                      </td>
                      <td className="px-3 py-3.5 text-right font-bold whitespace-nowrap text-slate-900">{formatVND(p.netPay)}</td>
                      <td className="px-3 py-3.5">
                        <Badge tone={p.needsReview ? 'warning' : PAYROLL_STATUS[p.status].tone}>{p.needsReview ? 'Cần nhập giờ' : PAYROLL_STATUS[p.status].label}</Badge>
                      </td>
                      <td className="px-6 py-3.5 text-right">
                        <Button size="sm" variant="secondary" onClick={() => setOpenId(p.id)}>
                          Xem
                        </Button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </Card>
        </>
      )}
      {openId !== null && data && <PayrollDrawer payrollId={openId} ended={data.ended} onClose={() => setOpenId(null)} onChanged={query.reload} />}
    </>
  );
};
