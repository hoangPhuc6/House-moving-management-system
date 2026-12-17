import { type ReactNode, useMemo, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ChevronLeft, ChevronRight, CircleDollarSign, FileSearch, FileWarning, Hourglass, Loader2, RefreshCw, RotateCcw } from 'lucide-react';
import { Alert, Badge, Button, Card, cx, EmptyState, Field, Input, PageHeader, Select, Stat } from '@/components/ui';
import { OrderLookupDrawer, SERVICE_MODE_LABEL } from '@/features/admin/components/OrderLookupDrawer';
import { searchFilter } from '@/features/coordinator/components/search';
import { managementBookingApi, managementClaimApi, managementPaymentApi } from '@/features/coordinator/services/coordinatorApi';
import { CLAIM_STATUS } from '@/features/customer/bookings/ClaimPanel';
import { BOOKING_STATUS, formatDateTime } from '@/features/customer/bookings/status';
import type { BookingStatus, Claim, ServiceMode } from '@/features/customer/services/types';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { errorMessage, type PageResponse } from '@/services/httpClient';
import { formatVND } from '@/services/format';

const PAGE_SIZE = 20;
/** Số khiếu nại tối đa lấy về để gom theo đơn (backend lọc khiếu nại, không lọc đơn có khiếu nại). */
const CLAIM_FETCH = 200;

const STATUS_ORDER: BookingStatus[] = [
  'NEW_PENDING_SURVEY',
  'PENDING_REVIEW',
  'SURVEYED_PENDING_CONFIRM',
  'QUOTED_PENDING_SCHEDULE',
  'ASSIGNED',
  'IN_TRANSIT',
  'PENDING_PAYMENT_OR_CLAIM',
  'COMPLETED',
  'CANCELLED',
  'EXPIRED',
];

/** Nhóm tra cứu: tất cả đơn, đơn còn nợ (API công nợ) hoặc đơn có khiếu nại (gom từ API khiếu nại). */
type Group = '' | 'DEBT' | 'CLAIM';
const GROUP_LABEL: Record<Exclude<Group, ''>, string> = { DEBT: 'Còn nợ', CLAIM: 'Có khiếu nại' };

const readStatus = (raw: string | null): BookingStatus | '' => (STATUS_ORDER.includes(raw as BookingStatus) ? (raw as BookingStatus) : '');
const readGroup = (raw: string | null): Group => (raw === 'DEBT' || raw === 'CLAIM' ? raw : '');

/** Một đơn có khiếu nại: gom các khiếu nại cùng đơn, khiếu nại mới nhất lên đầu. */
interface ClaimRow {
  bookingId: number;
  bookingCode: string;
  claims: Claim[];
}

const Th = ({ children, right }: { children: ReactNode; right?: boolean }) => (
  <th className={cx('px-4 py-3 first:pl-6 last:pr-6', right && 'text-right')}>{children}</th>
);

const Pager = ({ data, page, setPage, unit = 'đơn' }: { data: PageResponse<unknown>; page: number; setPage: (fn: (p: number) => number) => void; unit?: string }) => (
  <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-6 py-3 text-sm text-slate-500">
    <span className="tabular-nums">
      {data.totalElements} {unit} · trang {data.pageNo}/{Math.max(1, data.totalPages)}
    </span>
    <div className="flex items-center gap-2">
      <Button size="sm" variant="secondary" icon={ChevronLeft} disabled={page === 0} onClick={() => setPage((p) => p - 1)} aria-label="Trang trước" />
      <Button size="sm" variant="secondary" icon={ChevronRight} disabled={data.last} onClick={() => setPage((p) => p + 1)} aria-label="Trang sau" />
    </div>
  </div>
);

/** Dòng bấm được để mở chi tiết, hỗ trợ bàn phím. */
const rowProps = (open: () => void) => ({
  tabIndex: 0,
  onClick: open,
  onKeyDown: (e: React.KeyboardEvent) => {
    if (e.key === 'Enter' || e.key === ' ') {
      e.preventDefault();
      open();
    }
  },
  className: 'cursor-pointer hover:bg-slate-50 focus-visible:bg-slate-50 focus-visible:outline-none',
});

/**
 * Tra cứu đơn hàng cho Admin (chỉ xem). Nhóm "Tất cả" lọc theo trạng thái, gói, ngày chuyển;
 * nhóm "Còn nợ" lấy từ API công nợ, nhóm "Có khiếu nại" gom từ API khiếu nại — hai nhóm này chỉ lọc theo từ khóa.
 */
export const OrdersModule = ({ query }: { query: string }) => {
  const [params, setParams] = useSearchParams();
  const [group, setGroupState] = useState<Group>(() => readGroup(params.get('group')));
  const [status, setStatusState] = useState<BookingStatus | ''>(() => readStatus(params.get('status')));
  const [mode, setMode] = useState<ServiceMode | ''>('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [local, setLocal] = useState('');
  const [page, setPage] = useState(0);
  const [openId, setOpenId] = useState<number | null>(null);
  const search = useDebounced(local || query, 400);

  const range = { startFrom: from ? `${from}T00:00:00` : undefined, startTo: to ? `${to}T23:59:59` : undefined };
  const list = useApiQuery(
    (s) =>
      managementBookingApi.list(
        { status: status || undefined, serviceMode: mode || undefined, ...range, page, size: PAGE_SIZE, sort: 'createdAt,desc', ...searchFilter(search) },
        s,
      ),
    [status, mode, from, to, page, search],
    group === '',
  );
  const debts = useApiQuery((s) => managementPaymentApi.receivables({ keyword: search, page, size: PAGE_SIZE }, s), [search, page], group === 'DEBT');
  const claims = useApiQuery((s) => managementClaimApi.list({ keyword: search, size: CLAIM_FETCH }, s), [search], group === 'CLAIM');

  // Số liệu nhanh cho thẻ thống kê (size 1 chỉ lấy totalElements)
  const debtCount = useApiQuery((s) => managementPaymentApi.receivables({ size: 1 }, s), []);
  const openClaims = useApiQuery((s) => managementClaimApi.list({ status: 'OPEN', size: 1 }, s), []);
  const allClaims = useApiQuery((s) => managementClaimApi.list({ size: 1 }, s), []);

  const claimRows = useMemo<ClaimRow[]>(() => {
    const byBooking = new Map<number, ClaimRow>();
    for (const c of claims.data?.items ?? []) {
      const row = byBooking.get(c.bookingId) ?? { bookingId: c.bookingId, bookingCode: c.bookingCode, claims: [] };
      row.claims.push(c);
      byBooking.set(c.bookingId, row);
    }
    return [...byBooking.values()].map((r) => ({ ...r, claims: r.claims.sort((a, b) => b.createdAt.localeCompare(a.createdAt)) }));
  }, [claims.data]);
  const claimPages = Math.max(1, Math.ceil(claimRows.length / PAGE_SIZE));
  const claimPage = Math.min(page, claimPages - 1);
  const visibleClaims = claimRows.slice(claimPage * PAGE_SIZE, (claimPage + 1) * PAGE_SIZE);

  const changeGroup = (g: Group) => {
    setGroupState(g);
    setPage(0);
    setParams(g ? { group: g } : status ? { status } : {}, { replace: true });
  };
  const changeStatus = (v: BookingStatus | '') => {
    setStatusState(v);
    setPage(0);
    setParams(v ? { status: v } : {}, { replace: true });
  };
  const reset = () => {
    setGroupState('');
    changeStatus('');
    setMode('');
    setFrom('');
    setTo('');
    setLocal('');
  };
  const filtered = !!group || !!status || !!mode || !!from || !!to || !!local;
  const reload = group === 'DEBT' ? debts.reload : group === 'CLAIM' ? claims.reload : list.reload;
  const loading = group === 'DEBT' ? debts.loading : group === 'CLAIM' ? claims.loading : list.loading;
  const pageDebt = (debts.data?.items ?? []).reduce((s, d) => s + Number(d.remaining), 0);

  const loadingCard = (
    <Card className="flex items-center gap-2 text-sm text-slate-500">
      <Loader2 className="size-4 animate-spin" /> Đang tải…
    </Card>
  );
  const empty = (
    <Card>
      <EmptyState icon={FileSearch} title="Không tìm thấy đơn phù hợp">Thử nới bộ lọc hoặc đổi từ khóa tìm kiếm.</EmptyState>
    </Card>
  );
  const fail = (e: unknown) => <Alert tone="danger" title="Không tải được danh sách">{errorMessage(e)}</Alert>;

  return (
    <>
      <PageHeader
        eyebrow="Vận hành"
        title="Tra cứu đơn hàng"
        subtitle="Mọi đơn trong hệ thống, chỉ xem. Bấm vào đơn để xem tài chính, báo giá, khiếu nại và nhật ký."
        actions={
          <Button variant="secondary" icon={RefreshCw} onClick={reload} disabled={loading}>
            Làm mới
          </Button>
        }
      />

      <div className="mb-4 grid grid-cols-2 gap-4 xl:grid-cols-4">
        <Stat label="Kết quả" value={(group === 'DEBT' ? debts.data?.totalElements : group === 'CLAIM' ? claimRows.length : list.data?.totalElements) ?? '—'} icon={FileSearch} hint={group ? GROUP_LABEL[group] : 'Theo bộ lọc'} />
        <Stat
          label="Đơn còn nợ"
          value={debtCount.data?.totalElements ?? '—'}
          icon={Hourglass}
          tone="warning"
          hint={
            group === 'DEBT' ? (
              `Trang này còn thu ${formatVND(pageDebt)}`
            ) : (
              <button type="button" className="font-semibold text-brand hover:underline" onClick={() => changeGroup('DEBT')}>
                Xem nhóm này
              </button>
            )
          }
        />
        <Stat
          label="Khiếu nại"
          value={allClaims.data?.totalElements ?? '—'}
          icon={FileWarning}
          tone="danger"
          hint={
            group === 'CLAIM' ? (
              `${openClaims.data?.totalElements ?? 0} chờ tiếp nhận`
            ) : (
              <button type="button" className="font-semibold text-brand hover:underline" onClick={() => changeGroup('CLAIM')}>
                Xem đơn có khiếu nại
              </button>
            )
          }
        />
        <Stat
          label="Giá chốt trong trang"
          value={formatVND((list.data?.items ?? []).filter((b) => b.status !== 'CANCELLED' && b.status !== 'EXPIRED').reduce((s, b) => s + Number(b.finalAmount ?? 0), 0))}
          icon={CircleDollarSign}
          tone="success"
          hint="Nhóm Tất cả · không tính đơn hủy / hết hạn"
        />
      </div>

      <Card className="mb-4">
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-6">
          <Field label="Nhóm">
            <Select value={group} onChange={(e) => changeGroup(e.target.value as Group)}>
              <option value="">Tất cả đơn</option>
              <option value="DEBT">{GROUP_LABEL.DEBT}</option>
              <option value="CLAIM">{GROUP_LABEL.CLAIM}</option>
            </Select>
          </Field>
          <Field label="Tìm kiếm">
            <Input
              value={local}
              onChange={(e) => {
                setLocal(e.target.value);
                setPage(0);
              }}
              placeholder="BK-…, tên hoặc SĐT"
            />
          </Field>
          <Field label="Trạng thái">
            <Select value={status} disabled={!!group} onChange={(e) => changeStatus(e.target.value as BookingStatus | '')}>
              <option value="">Tất cả trạng thái</option>
              {STATUS_ORDER.map((s) => (
                <option key={s} value={s}>
                  {BOOKING_STATUS[s].label}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Gói dịch vụ">
            <Select
              value={mode}
              disabled={!!group}
              onChange={(e) => {
                setMode(e.target.value as ServiceMode | '');
                setPage(0);
              }}
            >
              <option value="">Tất cả gói</option>
              <option value="FULL_PACKAGE">{SERVICE_MODE_LABEL.FULL_PACKAGE}</option>
              <option value="TRUCK_ONLY">{SERVICE_MODE_LABEL.TRUCK_ONLY}</option>
            </Select>
          </Field>
          <Field label="Chuyển từ ngày">
            <Input
              type="date"
              value={from}
              disabled={!!group}
              max={to || undefined}
              onChange={(e) => {
                setFrom(e.target.value);
                setPage(0);
              }}
            />
          </Field>
          <Field label="Đến ngày">
            <Input
              type="date"
              value={to}
              disabled={!!group}
              min={from || undefined}
              onChange={(e) => {
                setTo(e.target.value);
                setPage(0);
              }}
            />
          </Field>
        </div>
        <div className="mt-3 flex flex-wrap items-center gap-2">
          <p className="text-xs text-slate-400">
            {group === 'DEBT'
              ? 'Đơn chờ thanh toán đã có giá chốt mà còn phải thu; nợ lâu nhất lên trước. Chỉ lọc theo từ khóa.'
              : group === 'CLAIM'
                ? `Gom theo đơn từ ${CLAIM_FETCH} khiếu nại mới nhất. Chỉ lọc theo từ khóa.`
                : 'Ngày lọc theo giờ xe bắt đầu.'}
          </p>
          {filtered && (
            <Button variant="ghost" size="sm" icon={RotateCcw} onClick={reset} className="ml-auto">
              Xóa bộ lọc
            </Button>
          )}
        </div>
      </Card>

      {group === 'DEBT' ? (
        debts.error ? (
          fail(debts.error)
        ) : !debts.data ? (
          loadingCard
        ) : debts.data.items.length === 0 ? (
          empty
        ) : (
          <Card padded={false}>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[920px] text-sm">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                    <Th>Đơn hàng</Th>
                    <Th>Người liên hệ</Th>
                    <Th right>Phải trả</Th>
                    <Th right>Đã thu</Th>
                    <Th>Quyết toán</Th>
                    <Th right>Còn phải thu</Th>
                  </tr>
                </thead>
                <tbody className={cx('divide-y divide-slate-100', debts.loading && 'opacity-60')}>
                  {debts.data.items.map((d) => (
                    <tr key={d.bookingId} {...rowProps(() => setOpenId(d.bookingId))}>
                      <td className="py-3.5 pr-4 pl-6 font-semibold whitespace-nowrap tabular-nums">{d.bookingCode}</td>
                      <td className="px-4 py-3.5">
                        <p className="font-medium text-slate-800">{d.contactName}</p>
                        <p className="text-xs text-slate-500 tabular-nums">{d.contactPhone}</p>
                      </td>
                      <td className="px-4 py-3.5 text-right whitespace-nowrap tabular-nums">
                        {formatVND(Number(d.amountDue))}
                        {Number(d.waitFee) > 0 && <span className="block text-xs text-slate-500">gồm phí chờ {formatVND(Number(d.waitFee))}</span>}
                      </td>
                      <td className="px-4 py-3.5 text-right whitespace-nowrap tabular-nums">{formatVND(Number(d.finalPaid))}</td>
                      <td className="px-4 py-3.5">
                        {d.handoverConfirmed ? (
                          <Badge tone="success">Khách đã xác nhận{d.handoverConfirmedAt && ` · ${formatDateTime(d.handoverConfirmedAt)}`}</Badge>
                        ) : (
                          <Badge tone="warning">Chờ khách xác nhận</Badge>
                        )}
                      </td>
                      <td className="py-3.5 pr-6 pl-4 text-right font-semibold whitespace-nowrap text-rose-600 tabular-nums">{formatVND(Number(d.remaining))}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pager data={debts.data} page={page} setPage={setPage} />
          </Card>
        )
      ) : group === 'CLAIM' ? (
        claims.error ? (
          fail(claims.error)
        ) : !claims.data ? (
          loadingCard
        ) : claimRows.length === 0 ? (
          empty
        ) : (
          <Card padded={false}>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[820px] text-sm">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                    <Th>Đơn hàng</Th>
                    <Th>Khiếu nại mới nhất</Th>
                    <Th>Trạng thái</Th>
                    <Th right>Đã duyệt đền</Th>
                  </tr>
                </thead>
                <tbody className={cx('divide-y divide-slate-100', claims.loading && 'opacity-60')}>
                  {visibleClaims.map((r) => {
                    const last = r.claims[0]!;
                    const agreed = r.claims.filter((c) => c.status === 'APPROVED').reduce((s, c) => s + Number(c.agreedAmount ?? 0), 0);
                    return (
                      <tr key={r.bookingId} {...rowProps(() => setOpenId(r.bookingId))}>
                        <td className="py-3.5 pr-4 pl-6 whitespace-nowrap">
                          <p className="font-semibold tabular-nums">{r.bookingCode}</p>
                          <p className="text-xs text-slate-500">{r.claims.length} khiếu nại</p>
                        </td>
                        <td className="max-w-[360px] px-4 py-3.5">
                          <p className="line-clamp-2 text-slate-700">{last.description}</p>
                          <p className="text-xs text-slate-500 tabular-nums">
                            {last.reportedByName ?? 'Khách'} · {formatDateTime(last.createdAt)}
                          </p>
                        </td>
                        <td className="px-4 py-3.5">
                          <Badge tone={CLAIM_STATUS[last.status].tone}>{CLAIM_STATUS[last.status].label}</Badge>
                        </td>
                        <td className="py-3.5 pr-6 pl-4 text-right whitespace-nowrap tabular-nums">{agreed > 0 ? formatVND(agreed) : <span className="text-slate-400">—</span>}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-6 py-3 text-sm text-slate-500">
              <span className="tabular-nums">
                {claimRows.length} đơn · trang {claimPage + 1}/{claimPages}
                {claims.data.totalElements > CLAIM_FETCH && ` · chỉ xét ${CLAIM_FETCH}/${claims.data.totalElements} khiếu nại mới nhất`}
              </span>
              <div className="flex items-center gap-2">
                <Button size="sm" variant="secondary" icon={ChevronLeft} disabled={claimPage === 0} onClick={() => setPage(claimPage - 1)} aria-label="Trang trước" />
                <Button size="sm" variant="secondary" icon={ChevronRight} disabled={claimPage >= claimPages - 1} onClick={() => setPage(claimPage + 1)} aria-label="Trang sau" />
              </div>
            </div>
          </Card>
        )
      ) : list.error ? (
        fail(list.error)
      ) : !list.data ? (
        loadingCard
      ) : list.data.items.length === 0 ? (
        empty
      ) : (
        <Card padded={false}>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[920px] text-sm">
              <thead>
                <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <Th>Đơn hàng</Th>
                  <Th>Người liên hệ</Th>
                  <Th>Giờ xe bắt đầu</Th>
                  <Th>Gói</Th>
                  <Th>Trạng thái</Th>
                  <Th right>Giá chốt</Th>
                </tr>
              </thead>
              <tbody className={cx('divide-y divide-slate-100', list.loading && 'opacity-60')}>
                {list.data.items.map((b) => (
                  <tr key={b.id} {...rowProps(() => setOpenId(b.id))}>
                    <td className="py-3.5 pr-4 pl-6 font-semibold whitespace-nowrap tabular-nums">{b.bookingCode}</td>
                    <td className="px-4 py-3.5">
                      <p className="font-medium text-slate-800">{b.contactName}</p>
                      <p className="text-xs text-slate-500 tabular-nums">{b.contactPhone}</p>
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap tabular-nums">{formatDateTime(b.desiredStartAt)}</td>
                    <td className="px-4 py-3.5 whitespace-nowrap">{SERVICE_MODE_LABEL[b.serviceMode]}</td>
                    <td className="px-4 py-3.5">
                      <Badge tone={BOOKING_STATUS[b.status].tone}>{BOOKING_STATUS[b.status].label}</Badge>
                    </td>
                    <td className="py-3.5 pr-6 pl-4 text-right font-semibold whitespace-nowrap tabular-nums">
                      {b.finalAmount != null ? formatVND(Number(b.finalAmount)) : <span className="font-normal text-slate-400">Chưa báo giá</span>}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pager data={list.data} page={page} setPage={setPage} />
        </Card>
      )}

      {openId != null && <OrderLookupDrawer bookingId={openId} onClose={() => setOpenId(null)} />}
    </>
  );
};
