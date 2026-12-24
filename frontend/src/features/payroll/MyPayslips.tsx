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

/** Nhân viên xem phiếu lương các tháng đã duyệt của mình. */
export const MyPayslips = () => {
  const list = useApiQuery((s) => payrollApi.mine(s), []);
  const [open, setOpen] = useState<PayrollSummary | null>(null);
  return (
    <>
      <PageHeader title="Phiếu lương" subtitle="Phiếu hiện ra sau khi Quản trị viên duyệt lương của tháng." />
      {Boolean(list.error) && (
        <Alert tone="danger" title="Không tải được phiếu lương" action={<Button size="sm" variant="secondary" onClick={list.reload}>Thử lại</Button>}>
          {errorMessage(list.error)}
        </Alert>
      )}
      {list.loading && !list.data && <p className="text-sm text-slate-500">Đang tải…</p>}
      {list.data?.length === 0 && <EmptyState icon={HandCoins} title="Chưa có phiếu lương nào" />}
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
