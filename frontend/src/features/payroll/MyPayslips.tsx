import { useState } from 'react';
import { ChevronRight, HandCoins } from 'lucide-react';
import { Alert, Badge, Button, Card, Drawer, EmptyState, PageHeader } from '@/components/ui';
import { useApiQuery } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { monthLabel, PAYROLL_STATUS, PayrollBreakdown } from './PayrollBreakdown';
import { payrollApi, type PayrollSummary } from './payrollApi';

const PayslipDrawer = ({ slip, onClose }: { slip: PayrollSummary; onClose: () => void }) => {
  const query = useApiQuery((s) => payrollApi.myDetail(slip.id, s), [slip.id]);
  return (
    <Drawer open onClose={onClose} title={`Phiếu lương ${monthLabel(slip.month)}`} subtitle={PAYROLL_STATUS[slip.status].label}>
      {query.data && <PayrollBreakdown detail={query.data} />}
      {query.loading && <p className="text-sm text-slate-500">Đang tải…</p>}
      {Boolean(query.error) && <Alert tone="danger" title={errorMessage(query.error)} />}
    </Drawer>
  );
};

/** Tháng đang chạy: số tạm tính từ các chuyến đã bàn giao, đổi theo từng chuyến và chưa phải lương chốt. */
const EstimateCard = () => {
  const query = useApiQuery((s) => payrollApi.myEstimate(s), []);
  const [open, setOpen] = useState(false);
  if (query.error) return <Alert tone="warning" className="mb-4" title="Không tải được lương tạm tính">{errorMessage(query.error)}</Alert>;
  if (query.loading && !query.data) return null;
  if (!query.data) return <Alert tone="info" className="mb-4" title="Bạn chưa có mức lương">Nhờ Quản trị viên nhập mức lương để xem lương tạm tính.</Alert>;
  const s = query.data.summary;
  return (
    <>
      <Card className="mb-6">
        <div className="flex items-start justify-between gap-3">
          <div>
            <p className="font-semibold text-slate-900">Tháng này ({monthLabel(s.month)})</p>
            <Badge tone="warning" className="mt-1">Tạm tính, chưa chốt</Badge>
          </div>
          <p className="shrink-0 text-xl font-bold tabular-nums text-slate-900">{formatVND(s.netPay)}</p>
        </div>
        {s.role === 'STAFF' && (
          <dl className="mt-4 grid grid-cols-2 gap-3 rounded-xl bg-slate-50 p-3 text-sm">
            <div>
              <dt className="text-xs text-slate-500">Chuyến đã bàn giao</dt>
              <dd className="font-semibold tabular-nums text-slate-900">{s.tripCount}</dd>
            </div>
            <div>
              <dt className="text-xs text-slate-500">Số giờ làm</dt>
              <dd className="font-semibold tabular-nums text-slate-900">{s.totalHours.toLocaleString('vi-VN')} giờ</dd>
            </div>
          </dl>
        )}
        <p className="mt-3 text-xs text-slate-500">Tính như bạn làm đủ ngày công cả tháng, chưa gồm thưởng, khấu trừ và ngày nghỉ không lương.</p>
        <Button size="sm" variant="secondary" className="mt-3" onClick={() => setOpen(true)}>
          Xem cách tính
        </Button>
      </Card>
      {open && (
        <Drawer open onClose={() => setOpen(false)} title={`Tạm tính ${monthLabel(s.month)}`} subtitle="Chưa chốt">
          <PayrollBreakdown detail={query.data} estimate />
        </Drawer>
      )}
    </>
  );
};

/** Nhân viên, Điều phối xem lương tạm tính tháng này và phiếu lương các tháng đã duyệt của mình. */
export const MyPayslips = () => {
  const list = useApiQuery((s) => payrollApi.mine(s), []);
  const [open, setOpen] = useState<PayrollSummary | null>(null);
  return (
    <>
      <PageHeader title="Phiếu lương" subtitle="Phiếu hiện ra sau khi Quản trị viên duyệt lương của tháng." />
      <EstimateCard />
      <h2 className="mb-3 text-[15px] font-semibold text-slate-900">Các tháng đã duyệt</h2>
      {Boolean(list.error) && (
        <Alert tone="danger" title="Không tải được phiếu lương" action={<Button size="sm" variant="secondary" onClick={list.reload}>Thử lại</Button>}>
          {errorMessage(list.error)}
        </Alert>
      )}
      {list.loading && !list.data && <p className="text-sm text-slate-500">Đang tải…</p>}
      {list.data?.length === 0 && <EmptyState icon={HandCoins} title="Chưa có tháng nào được duyệt" />}
      <div className="space-y-3">
        {list.data?.map((p) => (
          <button key={p.id} type="button" className="block w-full text-left" onClick={() => setOpen(p)}>
            <Card className="flex items-center justify-between gap-3 hover:border-slate-300">
              <div>
                <p className="font-semibold text-slate-900">Tháng {monthLabel(p.month)}</p>
                <Badge tone={PAYROLL_STATUS[p.status].tone} className="mt-1">{PAYROLL_STATUS[p.status].label}</Badge>
              </div>
              <span className="flex items-center gap-2 text-lg font-bold tabular-nums text-slate-900">
                {formatVND(p.netPay)}
                <ChevronRight className="size-4 text-slate-400" />
              </span>
            </Card>
          </button>
        ))}
      </div>
      {open && <PayslipDrawer slip={open} onClose={() => setOpen(null)} />}
    </>
  );
};
