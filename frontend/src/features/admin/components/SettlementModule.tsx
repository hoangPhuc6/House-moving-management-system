import { Fragment, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowRight,
  CheckCircle2,
  ChevronDown,
  CircleDollarSign,
  Lock,
  LockOpen,
  PackageCheck,
  Receipt,
  Scale,
  Warehouse,
  XCircle,
} from 'lucide-react';
import {
  Badge,
  Button,
  Card,
  CardHeader,
  cx,
  EmptyState,
  PageHeader,
  Stat,
  StatusBadge,
  Tooltip,
} from '@/components/ui';
import { MaterialLinesTable, MaterialSlipActions, MaterialStatusBadge, ReturnMaterialsModal } from '@/features/admin/components/MaterialSlip';
import { AwaitingHandoverCard } from '@/features/admin/components/AwaitingHandoverCard';
import { AdminPeriodPicker, OutOfPeriodNotice } from '@/features/admin/components/PeriodPicker';
import { useAdminPeriod } from '@/features/admin/hooks';
import { matches } from '@/features/admin/utils';
import { ROUTES } from '@/routes/paths';
import { formatVND } from '@/services/format';
import { canCloseOrder, computeTotals, selectSettlement } from '@/services/pricing';
import { managementPaymentApi } from '@/features/coordinator/services/coordinatorApi';
import type { FinalPaymentInfo } from '@/features/customer/services/types';
import { useApp } from '@/services/store/AppStore';
import { bridgeRole, orderRefs } from '@/services/store/apiBridge';
import type { Order } from '@/types';

/**
 * Dữ liệu thật: số phải thu / đã thu / phiếu vật tư theo final-info của backend.
 * Backend tự chuyển đơn sang COMPLETED khi FINAL đã SUCCESS và phiếu vật tư RETURNED (chỉ thuê xe: chỉ cần thu đủ).
 */
const useFinalInfos = (orders: Order[]) => {
  const live = bridgeRole() === 'MANAGE';
  const [infos, setInfos] = useState<Map<string, FinalPaymentInfo>>(() => new Map());
  useEffect(() => {
    if (!live) return undefined;
    let cancelled = false;
    const targets = orders
      .filter((o) => o.status === 'PENDING_PAYMENT_OR_CLAIM')
      .map((o) => ({ id: o.id, bookingId: orderRefs.get(o.id)?.bookingId }))
      .filter((x): x is { id: string; bookingId: number } => x.bookingId != null);
    void Promise.all(
      targets.map((x) =>
        managementPaymentApi
          .finalInfo(x.bookingId)
          .then((i) => [x.id, i] as const)
          .catch(() => null),
      ),
    ).then((rows) => {
      if (!cancelled) setInfos(new Map(rows.filter((r): r is readonly [string, FinalPaymentInfo] => r !== null)));
    });
    return () => {
      cancelled = true;
    };
  }, [live, orders]);
  return { live, infos };
};

export const SettlementModule = ({ query }: { query: string }) => {
  const { state, dispatch } = useApp();
  const { live, infos } = useFinalInfos(state.orders);
  /** Trạng thái quyết toán: dữ liệu thật đọc final-info; demo tính như bản cũ. */
  const settlementOf = (o: Order) => {
    const i = infos.get(o.id);
    if (!live || !i) return { ...selectSettlement(o), total: computeTotals(o).grandTotal, info: null };
    return {
      remainingBalance: Number(i.remaining),
      materialsSettled: !i.slipRequired || i.slipReturned,
      total: Number(i.finalAmount) + Number(i.waitFee),
      info: i,
    };
  };
  const [expanded, setExpanded] = useState<string | null>(null);
  const [returning, setReturning] = useState<string | null>(null);
  const returningOrder = state.orders.find((o) => o.id === returning);
  // Lọc theo kỳ chọn chung, tính theo ngày chuyển của đơn.
  const { inPeriod } = useAdminPeriod();
  const pendingAll = state.orders.filter(
    (o) =>
      o.status === "PENDING_PAYMENT_OR_CLAIM" &&
      matches(query, o.id, o.customerName),
  );
  const pending = pendingAll.filter((o) => inPeriod(o.scheduledDate));
  const completed = state.orders.filter((o) => o.status === "COMPLETED" && inPeriod(o.scheduledDate));
  const revenue = completed.reduce((s, o) => s + (o.finalRevenue ?? 0), 0);
  const receivable = pending.reduce(
    (s, o) => s + settlementOf(o).remainingBalance,
    0,
  );

  return (
    <>
      <PageHeader
        eyebrow="Quyết toán"
        title="Kiểm soát vật tư & đóng hồ sơ"
        actions={<AdminPeriodPicker />}
      />
      {live && <AwaitingHandoverCard orders={state.orders} query={query} />}
      <OutOfPeriodNotice count={pendingAll.length - pending.length} what="hồ sơ chờ đóng" />
      <div className="mb-4 grid grid-cols-2 gap-4 xl:grid-cols-4">
        <Stat
          label="Chờ quyết toán"
          value={pending.length}
          icon={Receipt}
          tone="warning"
          hint="Đã bàn giao, chờ đóng hồ sơ"
        />
        <Stat
          label="Công nợ phải thu"
          value={formatVND(receivable)}
          icon={CircleDollarSign}
          tone="danger"
        />
        <Stat
          label="Doanh thu đã khóa"
          value={formatVND(revenue)}
          icon={Lock}
          tone="success"
          hint={`${completed.length} đơn hoàn tất`}
        />
        <Stat
          label="Vật tư chưa quyết toán"
          value={pending.filter((o) => !settlementOf(o).materialsSettled).length}
          icon={Warehouse}
          tone="info"
          hint="Đơn còn vật tư / dụng cụ chưa kiểm nhận trả"
        />
      </div>

      <Card padded={false}>
        <div className="p-6 pb-4">
          <CardHeader
            title="Hồ sơ chờ đóng"
            icon={Scale}
            subtitle={live ? "Hệ thống tự hoàn tất khi đủ 2 điều kiện: đã thu đủ (FINAL thành công) và phiếu vật tư đã kiểm nhận" : "Cần đủ 2 điều kiện: công nợ = 0đ và đã quyết toán phiếu vật tư"}
          />
        </div>
        {pending.length === 0 ? (
          <div className="px-6 pb-6">
            <EmptyState icon={PackageCheck} title="Không có hồ sơ chờ đóng">
              Đơn sẽ xuất hiện sau khi đội xe lập biên bản bàn giao.
            </EmptyState>
          </div>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[920px] text-sm">
              <thead>
                <tr className="border-y border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <th className="px-6 py-3">Đơn hàng</th>
                  <th className="px-3 py-3 text-right whitespace-nowrap">
                    Tổng giá trị
                  </th>
                  <th className="px-3 py-3">Công nợ khách hàng</th>
                  <th className="px-3 py-3">Vật tư & dụng cụ</th>
                  <th className="px-6 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {pending.map((o) => {
                  const s = settlementOf(o);
                  const ok = canCloseOrder(s);
                  const hasLines = o.materials.lines.length > 0;
                  const open = expanded === o.id;
                  return (
                    <Fragment key={o.id}>
                    <tr className="align-middle">
                      <td className="px-6 py-4 whitespace-nowrap">
                        <p className="font-semibold tabular-nums">#{o.id}</p>
                        <p className="text-xs text-slate-500">
                          {o.customerName}
                        </p>
                      </td>
                      <td className="px-3 py-4 text-right font-semibold whitespace-nowrap tabular-nums">
                        {formatVND(s.total)}
                      </td>
                      <td className="px-3 py-4">
                        <Badge
                          tone={s.remainingBalance === 0 ? "success" : "danger"}
                          icon={
                            s.remainingBalance === 0 ? CheckCircle2 : XCircle
                          }
                          className="tabular-nums"
                        >
                          {s.remainingBalance === 0
                            ? "Đã thu đủ · 0 đ"
                            : `Còn nợ ${formatVND(s.remainingBalance)}`}
                        </Badge>
                      </td>
                      <td className="px-3 py-4">
                        {hasLines ? (
                          <div className="flex flex-col items-start gap-1.5">
                            <div className="flex items-center gap-1.5">
                              <MaterialStatusBadge slip={o.materials} />
                              <button
                                type="button"
                                onClick={() => setExpanded(open ? null : o.id)}
                                className="inline-flex items-center gap-0.5 text-xs font-semibold text-slate-500 hover:text-slate-800"
                                aria-expanded={open}
                              >
                                Đối chiếu
                                <ChevronDown className={cx("size-3.5 transition-transform", open && "rotate-180")} />
                              </button>
                            </div>
                            <MaterialSlipActions order={o} onReturn={() => setReturning(o.id)} />
                          </div>
                        ) : (
                          <Badge tone="neutral" icon={PackageCheck}>
                            Không dùng vật tư
                          </Badge>
                        )}
                      </td>
                      <td className="px-6 py-4 text-right">
                        {live ? (
                          <div className="flex flex-col items-end gap-1 text-xs">
                            {ok ? (
                              <Badge tone="success" icon={CheckCircle2}>Đủ điều kiện · hệ thống đang hoàn tất</Badge>
                            ) : (
                              <>
                                <span className="font-semibold text-slate-600">Tự hoàn tất khi đủ điều kiện</span>
                                {s.remainingBalance > 0 && <span className="text-rose-600 tabular-nums">Chưa thu đủ · còn {formatVND(s.remainingBalance)}</span>}
                                {!s.materialsSettled && <span className="text-amber-700">Phiếu vật tư chưa kiểm nhận (RETURNED)</span>}
                                {s.info && !s.info.open && s.info.closedReason && <span className="text-slate-500">{s.info.closedReason}</span>}
                              </>
                            )}
                          </div>
                        ) : (
                        <Tooltip
                          enabled={!ok}
                          content={`Chưa thể đóng: ${[
                            s.remainingBalance > 0 ? "khách còn nợ " + formatVND(s.remainingBalance) : "",
                            !s.materialsSettled ? "phiếu vật tư chưa quyết toán" : "",
                          ].filter(Boolean).join(" · ")}.`}
                        >
                          <Button
                            size="sm"
                            variant={ok ? "success" : "secondary"}
                            icon={ok ? LockOpen : Lock}
                            disabled={!ok}
                            onClick={() =>
                              dispatch({ type: "CLOSE_ORDER", orderId: o.id })
                            }
                          >
                            Đóng hồ sơ
                          </Button>
                        </Tooltip>
                        )}
                      </td>
                    </tr>
                    {open && hasLines && (
                      <tr>
                        <td colSpan={5} className="bg-slate-50/60 px-6 py-4">
                          <MaterialLinesTable slip={o.materials} />
                          {o.materials.resolutionNote && o.materials.lines.some((l) => l.lost > 0) && (
                            <p className="mt-3 rounded-lg bg-amber-50 p-3 text-xs text-amber-800">
                              Biên bản chênh lệch: {o.materials.resolutionNote}
                            </p>
                          )}
                        </td>
                      </tr>
                    )}
                    </Fragment>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Card className="mt-4" padded={false}>
        <div className="p-6 pb-4">
          <CardHeader
            title="Hồ sơ đã đóng trong kỳ"
            icon={Lock}
            subtitle="Doanh thu đã khóa — không thể chỉnh sửa"
            action={
              <Link
                to={`${ROUTES.admin.orders}?status=COMPLETED`}
                className="inline-flex items-center gap-1 text-sm font-semibold text-brand hover:underline"
              >
                Xem tất cả <ArrowRight className="size-4" />
              </Link>
            }
          />
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[640px] text-sm">
            <tbody className="divide-y divide-slate-100 border-t border-slate-100">
              {completed.map((o) => (
                <tr key={o.id}>
                  <td className="px-6 py-3.5 font-semibold tabular-nums">
                    #{o.id}
                  </td>
                  <td className="px-3 py-3.5 text-slate-600">
                    {o.customerName}
                  </td>
                  <td className="px-3 py-3.5">
                    <StatusBadge status={o.status} />
                  </td>
                  <td className="px-6 py-3.5 text-right font-semibold tabular-nums">
                    <span className="inline-flex items-center gap-1.5">
                      <Lock className="size-3.5 text-slate-400" />
                      {formatVND(o.finalRevenue ?? 0)}
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>

      {returningOrder && <ReturnMaterialsModal order={returningOrder} onClose={() => setReturning(null)} />}
    </>
  );
};
