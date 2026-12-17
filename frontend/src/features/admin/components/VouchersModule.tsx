import { useState } from 'react';
import { ChevronLeft, ChevronRight, Lock, Pencil, Plus, Search, Ticket } from 'lucide-react';
import { Alert, Badge, Button, Card, EmptyState, Input, Modal, PageHeader, Select, Toggle, cx, type Tone } from '@/components/ui';
import { discountText } from '@/features/customer/booking/voucher';
import type { VoucherPeriod, VoucherResponse } from '@/features/admin/services/types';
import { voucherApi } from '@/features/admin/services/voucherApi';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import { formatVND } from '@/services/format';
import { errorMessage } from '@/services/httpClient';
import { useApp } from '@/services/store/AppStore';
import { VoucherFormModal } from './VoucherFormModal';

const PAGE_SIZE = 10;

const PERIOD_META: Record<VoucherPeriod, { label: string; tone: Tone }> = {
  UPCOMING: { label: 'Sắp diễn ra', tone: 'info' },
  RUNNING: { label: 'Đang diễn ra', tone: 'success' },
  ENDED: { label: 'Đã kết thúc', tone: 'neutral' },
};

const MODE_LABEL = { FULL_PACKAGE: 'Trọn gói', TRUCK_ONLY: 'Thuê xe' } as const;

/** Thời gian theo giờ máy, cùng cách backend so với LocalDateTime.now(). */
const periodOf = (v: VoucherResponse, now = new Date()): VoucherPeriod => {
  if (new Date(v.startsAt) > now) return 'UPCOMING';
  if (new Date(v.endsAt) <= now) return 'ENDED';
  return 'RUNNING';
};

/** "2026-06-01T08:00:00" → "01/06/2026 08:00". */
const dateTimeText = (iso: string) => {
  const [d = '', t = ''] = iso.split('T');
  return `${d.split('-').reverse().join('/')} ${t.slice(0, 5)}`;
};

type ActiveFilter = '' | 'true' | 'false';

/** Admin quản lý voucher: danh sách, lọc, tạo, sửa, bật / tắt, số lượt đã dùng (F-07). */
export const VouchersModule = () => {
  const { dispatch } = useApp();
  const [keyword, setKeyword] = useState('');
  const [active, setActive] = useState<ActiveFilter>('');
  const [period, setPeriod] = useState<VoucherPeriod | ''>('');
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<{ voucher: VoucherResponse | null } | null>(null);
  const [toggling, setToggling] = useState<VoucherResponse | null>(null);
  const [toggleBusy, setToggleBusy] = useState(false);

  const debouncedKeyword = useDebounced(keyword.trim(), 350);
  const list = useApiQuery(
    (s) =>
      voucherApi.search(
        { keyword: debouncedKeyword, isActive: active === '' ? undefined : active === 'true', period: period || undefined, page, size: PAGE_SIZE },
        s,
      ),
    [debouncedKeyword, active, period, page],
  );

  const resetPage = <T,>(setter: (v: T) => void) => (v: T) => {
    setter(v);
    setPage(0);
  };

  const toast = (tone: 'success' | 'danger', message: string) => dispatch({ type: 'PUSH_TOAST', tone, message });

  const confirmToggle = async () => {
    if (!toggling || toggleBusy) return;
    setToggleBusy(true);
    try {
      const saved = await voucherApi.setActive(toggling.id, !toggling.isActive);
      toast('success', saved.isActive ? `Đã bật voucher ${saved.code}` : `Đã tắt voucher ${saved.code}`);
      setToggling(null);
      list.reload();
    } catch (e) {
      toast('danger', errorMessage(e));
    } finally {
      setToggleBusy(false);
    }
  };

  const data = list.data;
  const items = data?.items ?? [];

  return (
    <>
      <PageHeader
        eyebrow="Kinh doanh"
        title="Voucher khuyến mãi"
        subtitle="Mã giảm giá khách nhập khi đặt đơn. Đơn thuê xe trừ ngay vào giá; đơn trọn gói giữ mã và trừ khi lập báo giá. Voucher đã có lượt dùng thì không đổi được mức giảm."
        actions={
          <Button icon={Plus} onClick={() => setEditing({ voucher: null })}>
            Tạo voucher
          </Button>
        }
      />

      <Card className="mb-4 grid gap-3 sm:grid-cols-[1fr_180px_180px]">
        <div className="relative">
          <Search className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-slate-400" />
          <Input value={keyword} onChange={(e) => resetPage(setKeyword)(e.target.value)} placeholder="Tìm theo mã hoặc tên chương trình" className="pl-10" aria-label="Tìm voucher" />
        </div>
        <Select value={active} onChange={(e) => resetPage(setActive)(e.target.value as ActiveFilter)} aria-label="Lọc trạng thái bật / tắt">
          <option value="">Bật & tắt</option>
          <option value="true">Đang bật</option>
          <option value="false">Đang tắt</option>
        </Select>
        <Select value={period} onChange={(e) => resetPage(setPeriod)(e.target.value as VoucherPeriod | '')} aria-label="Lọc theo thời gian">
          <option value="">Mọi thời gian</option>
          <option value="UPCOMING">Sắp diễn ra</option>
          <option value="RUNNING">Đang diễn ra</option>
          <option value="ENDED">Đã kết thúc</option>
        </Select>
      </Card>

      {Boolean(list.error) && (
        <Alert tone="danger" title="Không tải được danh sách voucher" className="mb-4" action={<Button size="sm" variant="secondary" onClick={list.reload}>Thử lại</Button>}>
          {errorMessage(list.error)}
        </Alert>
      )}

      <Card padded={false}>
        <div className={cx('overflow-x-auto transition-opacity', list.loading && 'opacity-60')}>
          <table className="w-full min-w-[960px] text-sm">
            <thead>
              <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                <th className="px-6 py-3">Voucher</th>
                <th className="px-3 py-3">Mức giảm</th>
                <th className="px-3 py-3">Điều kiện</th>
                <th className="px-3 py-3">Thời gian</th>
                <th className="px-3 py-3 text-right">Đã dùng</th>
                <th className="px-3 py-3">Bật / tắt</th>
                <th className="px-6 py-3 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {!list.loading && items.length === 0 && !list.error && (
                <tr>
                  <td colSpan={7} className="p-6">
                    <EmptyState icon={Ticket} title={debouncedKeyword || active || period ? 'Không có voucher phù hợp' : 'Chưa có voucher nào'}>
                      {!debouncedKeyword && !active && !period && 'Bấm "Tạo voucher" để mở chương trình khuyến mãi đầu tiên.'}
                    </EmptyState>
                  </td>
                </tr>
              )}
              {list.loading && items.length === 0 && (
                <tr>
                  <td colSpan={7} className="px-6 py-8 text-center text-slate-500">Đang tải danh sách voucher…</td>
                </tr>
              )}
              {items.map((v) => {
                const p = PERIOD_META[periodOf(v)];
                return (
                  <tr key={v.id} className={cx(!v.isActive && 'bg-slate-50/60 text-slate-500')}>
                    <td className="px-6 py-3.5">
                      <p className="flex items-center gap-1.5 font-mono font-semibold text-slate-900">
                        {v.code}
                        {v.locked && <Lock className="size-3.5 text-slate-400" aria-label="Đã có lượt dùng" />}
                      </p>
                      <p className="mt-0.5 max-w-[220px] truncate text-xs text-slate-500" title={v.name}>
                        {v.name}
                      </p>
                    </td>
                    <td className="px-3 py-3.5 font-medium text-slate-800">{discountText(v)}</td>
                    <td className="px-3 py-3.5 text-xs text-slate-600">
                      <p>{v.serviceMode ? MODE_LABEL[v.serviceMode] : 'Cả hai gói'}</p>
                      <p>{v.minOrderValue > 0 ? `Đơn từ ${formatVND(v.minOrderValue)}` : 'Không yêu cầu đơn tối thiểu'}</p>
                    </td>
                    <td className="px-3 py-3.5 text-xs tabular-nums text-slate-600">
                      <Badge tone={p.tone} dot>
                        {p.label}
                      </Badge>
                      <p className="mt-1">
                        {dateTimeText(v.startsAt)} → {dateTimeText(v.endsAt)}
                      </p>
                    </td>
                    <td className="px-3 py-3.5 text-right tabular-nums">
                      <p className="font-semibold text-slate-900">
                        {v.usedCount}
                        <span className="font-normal text-slate-400"> / {v.usageLimitTotal ?? '∞'}</span>
                      </p>
                      <p className="text-[11px] text-slate-500">{v.usageLimitPerCustomer} lượt / khách</p>
                    </td>
                    <td className="px-3 py-3.5">
                      <span className="inline-flex text-slate-700">
                        <Toggle checked={v.isActive} onChange={() => setToggling(v)} label={v.isActive ? 'Đang bật' : 'Đang tắt'} />
                      </span>
                    </td>
                    <td className="px-6 py-3.5">
                      <div className="flex justify-end">
                        <Button size="sm" variant="secondary" icon={Pencil} onClick={() => setEditing({ voucher: v })}>
                          Sửa
                        </Button>
                      </div>
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
        {data && data.totalElements > 0 && (
          <div className="flex items-center justify-between gap-3 border-t border-slate-100 px-6 py-3 text-xs text-slate-500">
            <span>
              {data.totalElements} voucher • Trang {data.pageNo}/{Math.max(1, data.totalPages)}
            </span>
            <div className="flex gap-1.5">
              <Button size="sm" variant="secondary" icon={ChevronLeft} disabled={page === 0 || list.loading} onClick={() => setPage((p) => p - 1)}>
                Trước
              </Button>
              <Button size="sm" variant="secondary" disabled={data.last || list.loading} onClick={() => setPage((p) => p + 1)}>
                Sau <ChevronRight className="size-4" />
              </Button>
            </div>
          </div>
        )}
      </Card>

      <VoucherFormModal
        open={editing !== null}
        voucher={editing?.voucher ?? null}
        onClose={() => setEditing(null)}
        onSaved={(saved, created) => {
          toast('success', created ? `Đã tạo voucher ${saved.code}` : `Đã cập nhật voucher ${saved.code}`);
          setEditing(null);
          if (created) setPage(0);
          list.reload();
        }}
      />

      <Modal
        open={toggling !== null}
        onClose={() => !toggleBusy && setToggling(null)}
        tone={toggling?.isActive ? 'warning' : undefined}
        title={toggling?.isActive ? `Tắt voucher ${toggling.code}?` : `Bật voucher ${toggling?.code ?? ''}?`}
        footer={
          <>
            <Button variant="secondary" onClick={() => setToggling(null)} disabled={toggleBusy}>
              Hủy
            </Button>
            <Button variant={toggling?.isActive ? 'danger' : 'primary'} onClick={() => void confirmToggle()} disabled={toggleBusy}>
              {toggleBusy ? 'Đang lưu…' : toggling?.isActive ? 'Tắt voucher' : 'Bật voucher'}
            </Button>
          </>
        }
      >
        {toggling?.isActive
          ? 'Khách sẽ không nhập được mã này nữa. Các đơn đã giữ mã vẫn được giảm khi lập báo giá.'
          : 'Khách nhập được mã này trở lại (trong thời gian áp dụng và còn lượt).'}
      </Modal>
    </>
  );
};
