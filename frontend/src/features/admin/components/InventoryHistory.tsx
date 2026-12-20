import { useCallback, useEffect, useRef, useState } from 'react';
import { History } from 'lucide-react';
import { Alert, Badge, Button, Card, cx, EmptyState, Field, Input, Modal, Select } from '@/components/ui';
import { TXN_META } from '@/features/admin/constants';
import { inventoryApi, type InventoryTransaction, type MaterialHistory } from '@/features/admin/services/inventoryApi';
import { formatTime } from '@/services/format';
import { errorMessage, type PageResponse } from '@/services/httpClient';
import { useCatalog } from '@/services/store/CatalogStore';
import type { InventoryItem, InventoryTxnType } from '@/types';

const PAGE_SIZE = 50;
const numOf = (key: string) => Number(key.replace(/^[a-z]+/, ''));

/** Dòng hiển thị chung cho dữ liệu thật (có tồn sau giao dịch) và demo. */
interface Row {
  id: string;
  at: number;
  type: InventoryTxnType;
  itemName: string;
  note: string;
  delta: number;
  stockAfter: number | null;
  orderId: string | null;
  by: string;
}

const fromApi = (t: InventoryTransaction): Row => ({
  id: `tx${t.id}`,
  at: new Date(t.createdAt).getTime(),
  type: t.txnType,
  itemName: t.itemName,
  note: t.note ?? '',
  delta: t.delta,
  stockAfter: t.stockAfter,
  orderId: t.bookingCode,
  by: t.createdBy ?? '',
});

const TxnTable = ({ rows, showItem = true }: { rows: Row[]; showItem?: boolean }) => (
  <div className="overflow-x-auto">
    <table className="w-full min-w-[760px] text-sm">
      <thead>
        <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
          <th className="px-6 py-3">Thời điểm</th>
          <th className="px-3 py-3">Loại</th>
          <th className="px-3 py-3">{showItem ? 'Vật tư' : 'Ghi chú'}</th>
          <th className="px-3 py-3 text-right">Thay đổi</th>
          <th className="px-3 py-3 text-right">Tồn sau</th>
          <th className="px-3 py-3">Đơn</th>
          <th className="px-6 py-3">Người thực hiện</th>
        </tr>
      </thead>
      <tbody className="divide-y divide-slate-100">
        {rows.map((t) => (
          <tr key={t.id}>
            <td className="px-6 py-3.5 whitespace-nowrap text-slate-500 tabular-nums">{formatTime(t.at)}</td>
            <td className="px-3 py-3.5">
              <Badge tone={TXN_META[t.type].tone}>{TXN_META[t.type].label}</Badge>
            </td>
            <td className="px-3 py-3.5">
              {showItem && <p className="font-medium">{t.itemName}</p>}
              {t.note && <p className={cx(showItem ? 'text-xs text-slate-500' : 'text-slate-600')}>{t.note}</p>}
              {!showItem && !t.note && <span className="text-slate-400">—</span>}
            </td>
            <td className={cx('px-3 py-3.5 text-right font-semibold tabular-nums', t.delta < 0 ? 'text-rose-600' : 'text-emerald-600')}>
              {t.delta > 0 ? '+' : ''}
              {t.delta}
            </td>
            <td className="px-3 py-3.5 text-right tabular-nums text-slate-500">{t.stockAfter ?? '—'}</td>
            <td className="px-3 py-3.5 tabular-nums">{t.orderId ? `#${t.orderId}` : '—'}</td>
            <td className="px-6 py-3.5 text-slate-600">{t.by}</td>
          </tr>
        ))}
      </tbody>
    </table>
  </div>
);

/**
 * Tải giao dịch theo trang, cộng dồn khi bấm "Tải thêm". Đổi bộ lọc (key) thì tải lại từ trang đầu.
 * onPage nhận cả trang để màn lịch sử từng vật tư lấy thêm phần tổng.
 */
const usePagedTxns = <P,>(key: string, fetchPage: (page: number) => Promise<P>, pageOf: (p: P) => PageResponse<InventoryTransaction>, enabled = true) => {
  const [rows, setRows] = useState<Row[]>([]);
  const [first, setFirst] = useState<P | null>(null);
  const [page, setPage] = useState(0);
  const [last, setLast] = useState(true);
  const [total, setTotal] = useState(0);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const seq = useRef(0);
  const fetchRef = useRef(fetchPage);
  fetchRef.current = fetchPage;
  const pageOfRef = useRef(pageOf);
  pageOfRef.current = pageOf;

  const load = useCallback(async (p: number) => {
    const my = ++seq.current;
    setLoading(true);
    setError(null);
    try {
      const res = await fetchRef.current(p);
      if (my !== seq.current) return;
      const pg = pageOfRef.current(res);
      setRows((prev) => (p === 0 ? pg.items.map(fromApi) : [...prev, ...pg.items.map(fromApi)]));
      if (p === 0) setFirst(res);
      setPage(p);
      setLast(pg.last || pg.items.length === 0);
      setTotal(pg.totalElements);
    } catch (e) {
      if (my === seq.current) setError(errorMessage(e));
    } finally {
      if (my === seq.current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (enabled) void load(0);
  }, [key, enabled, load]);

  return { rows, first, total, last, loading, error, loadMore: () => void load(page + 1), retry: () => void load(0) };
};

const PagerFooter = ({ shown, total, last, loading, onMore }: { shown: number; total: number; last: boolean; loading: boolean; onMore: () => void }) => (
  <div className="flex items-center justify-between gap-3 border-t border-slate-100 px-6 py-3 text-xs text-slate-500">
    <span>
      Đang hiện <span className="font-semibold text-slate-700 tabular-nums">{shown}</span> / <span className="tabular-nums">{total}</span> giao dịch
    </span>
    {!last && (
      <Button size="sm" variant="secondary" onClick={onMore} disabled={loading}>
        {loading ? 'Đang tải…' : `Tải thêm ${PAGE_SIZE}`}
      </Button>
    )}
  </div>
);

/** Tab Lịch sử (dữ liệu thật): lọc theo vật tư / loại / khoảng ngày, tải từng trang từ backend. */
export const LiveTxnHistory = ({ items, refreshKey }: { items: InventoryItem[]; refreshKey: unknown }) => {
  const [itemId, setItemId] = useState('');
  const [txnType, setTxnType] = useState<InventoryTxnType | ''>('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const rangeError = from && to && from > to ? 'Ngày bắt đầu sau ngày kết thúc' : null;
  // refreshKey đổi (kho vừa nạp lại sau thao tác) → tải lại trang đầu.
  const [tick, setTick] = useState(0);
  const mounted = useRef(false);
  useEffect(() => {
    if (mounted.current) setTick((t) => t + 1);
    mounted.current = true;
  }, [refreshKey]);

  const key = JSON.stringify([itemId, txnType, from, to, tick]);
  const { rows, total, last, loading, error, loadMore, retry } = usePagedTxns(
    key,
    (page) =>
      inventoryApi.transactions({
        itemId: itemId ? numOf(itemId) : undefined,
        txnType: txnType || undefined,
        from: from || undefined,
        to: to || undefined,
        page,
        size: PAGE_SIZE,
      }),
    (p) => p,
    !rangeError,
  );
  const filtered = !!(itemId || txnType || from || to);

  return (
    <Card padded={false}>
      <div className="grid gap-3 border-b border-slate-100 px-6 py-4 sm:grid-cols-2 lg:grid-cols-[1fr_180px_160px_160px_auto] lg:items-end">
        <Field label="Vật tư">
          <Select value={itemId} onChange={(e) => setItemId(e.target.value)}>
            <option value="">Tất cả</option>
            {items.map((i) => (
              <option key={i.id} value={i.id}>
                {i.name}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Loại">
          <Select value={txnType} onChange={(e) => setTxnType(e.target.value as InventoryTxnType | '')}>
            <option value="">Tất cả</option>
            {(Object.keys(TXN_META) as InventoryTxnType[]).map((t) => (
              <option key={t} value={t}>
                {TXN_META[t].label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Từ ngày" error={rangeError}>
          <Input type="date" value={from} max={to || undefined} onChange={(e) => setFrom(e.target.value)} />
        </Field>
        <Field label="Đến ngày">
          <Input type="date" value={to} min={from || undefined} onChange={(e) => setTo(e.target.value)} />
        </Field>
        <Button
          variant="secondary"
          disabled={!filtered}
          onClick={() => {
            setItemId('');
            setTxnType('');
            setFrom('');
            setTo('');
          }}
        >
          Bỏ lọc
        </Button>
      </div>
      {error && (
        <div className="px-6 pt-4">
          <Alert tone="danger" action={<Button size="sm" variant="secondary" onClick={retry}>Thử lại</Button>}>
            Không tải được lịch sử kho: {error}
          </Alert>
        </div>
      )}
      {rows.length === 0 && !loading && !error ? (
        <div className="p-6">
          <EmptyState icon={History} title={filtered ? 'Không có giao dịch khớp bộ lọc' : 'Chưa có giao dịch kho'} />
        </div>
      ) : (
        <TxnTable rows={rows} />
      )}
      {rows.length === 0 && loading && <p className="px-6 py-4 text-sm text-slate-500">Đang tải…</p>}
      {rows.length > 0 && <PagerFooter shown={rows.length} total={total} last={last} loading={loading} onMore={loadMore} />}
    </Card>
  );
};

/** Tổng delta theo loại trong khoảng lọc (backend trả đủ 4 loại). */
const Totals = ({ totals }: { totals: MaterialHistory['totals'] }) => (
  <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
    {(Object.keys(TXN_META) as InventoryTxnType[]).map((t) => (
      <div key={t} className="rounded-xl bg-slate-50 px-3 py-2">
        <p className="text-xs text-slate-500">{TXN_META[t].label}</p>
        <p className={cx('text-base font-semibold tabular-nums', (totals[t] ?? 0) < 0 ? 'text-rose-600' : 'text-slate-800')}>
          {(totals[t] ?? 0) > 0 ? '+' : ''}
          {totals[t] ?? 0}
        </p>
      </div>
    ))}
  </div>
);

/** Lịch sử nhập xuất của một vật tư: dữ liệu thật gọi GET /management/materials/{id}/transactions; demo lọc giao dịch cục bộ. */
export const MaterialHistoryModal = ({ item, live, onClose }: { item: InventoryItem; live: boolean; onClose: () => void }) => {
  const { catalog } = useCatalog();
  const [txnType, setTxnType] = useState<InventoryTxnType | ''>('');
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const rangeError = from && to && from > to ? 'Ngày bắt đầu sau ngày kết thúc' : null;
  const key = JSON.stringify([item.id, txnType, from, to]);
  const paged = usePagedTxns(
    key,
    (page) => inventoryApi.history(numOf(item.id), { txnType: txnType || undefined, from: from || undefined, to: to || undefined, page, size: PAGE_SIZE }),
    (h) => h.transactions,
    live && !rangeError,
  );

  const demoRows: Row[] = live
    ? []
    : catalog.txns
        .filter((t) => t.itemId === item.id && (!txnType || t.type === txnType))
        .map((t) => ({ id: t.id, at: t.at, type: t.type, itemName: item.name, note: t.note, delta: t.delta, stockAfter: null, orderId: t.orderId, by: t.by }));
  const rows = live ? paged.rows : demoRows;
  const material = paged.first?.material;

  return (
    <Modal open size="lg" onClose={onClose} title={`Lịch sử kho — ${item.name}`}>
      <div className="space-y-4">
        <p className="text-sm text-slate-600">
          Tồn hiện tại: <span className="font-semibold tabular-nums text-slate-800">{material?.stock ?? item.stock}</span> {item.unit} · tối thiểu{' '}
          <span className="tabular-nums">{material?.minStock ?? item.minStock}</span>
          {material?.serviceName && <> · giá theo dịch vụ “{material.serviceName}”</>}
        </p>
        <div className="grid gap-3 sm:grid-cols-3">
          <Field label="Loại">
            <Select value={txnType} onChange={(e) => setTxnType(e.target.value as InventoryTxnType | '')}>
              <option value="">Tất cả</option>
              {(Object.keys(TXN_META) as InventoryTxnType[]).map((t) => (
                <option key={t} value={t}>
                  {TXN_META[t].label}
                </option>
              ))}
            </Select>
          </Field>
          {live && (
            <>
              <Field label="Từ ngày" error={rangeError}>
                <Input type="date" value={from} max={to || undefined} onChange={(e) => setFrom(e.target.value)} />
              </Field>
              <Field label="Đến ngày">
                <Input type="date" value={to} min={from || undefined} onChange={(e) => setTo(e.target.value)} />
              </Field>
            </>
          )}
        </div>
        {live && paged.first && <Totals totals={paged.first.totals} />}
        {paged.error && (
          <Alert tone="danger" action={<Button size="sm" variant="secondary" onClick={paged.retry}>Thử lại</Button>}>
            Không tải được lịch sử: {paged.error}
          </Alert>
        )}
        <div className="-mx-6 border-y border-slate-100">
          {rows.length === 0 ? (
            <p className="px-6 py-6 text-center text-sm text-slate-500">{live && paged.loading ? 'Đang tải…' : 'Chưa có giao dịch nào.'}</p>
          ) : (
            <TxnTable rows={rows} showItem={false} />
          )}
          {live && rows.length > 0 && <PagerFooter shown={rows.length} total={paged.total} last={paged.last} loading={paged.loading} onMore={paged.loadMore} />}
        </div>
      </div>
    </Modal>
  );
};
