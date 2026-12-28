import { useCallback, useEffect, useState } from 'react';
import { catalogApi } from '@/features/customer/services/catalogApi';
import type { CatalogService } from '@/features/customer/services/types';
import { useApp } from '@/services/store/AppStore';
import { useCatalog } from '@/services/store/CatalogStore';
import { bridgeRole } from '@/services/store/apiBridge';
import { INVENTORY_ACTIONS, loadInventory } from '@/services/store/materialBridge';
import type { CatalogAction, InventoryItem } from '@/types';

/**
 * Kho dữ liệu thật cho Admin (F-04): nạp tồn / giao dịch / hàng tồn thấp từ backend vào CatalogStore,
 * thao tác kho đi qua API rồi nạp lại. Chưa đăng nhập (demo) thì chạy trên store cục bộ như bản cũ.
 */
export const useLiveInventory = () => {
  const { state, dispatch } = useApp();
  const { dispatchCatalog } = useCatalog();
  const live = bridgeRole() === 'MANAGE';
  const [lowIds, setLowIds] = useState<Set<string> | null>(null);
  const [packing, setPacking] = useState<CatalogService[]>([]);

  const load = useCallback(async () => {
    if (!live) return;
    try {
      const snap = await loadInventory();
      dispatchCatalog({ type: 'HYDRATE_INVENTORY', inventory: snap.inventory, txns: snap.txns });
      setLowIds(snap.lowIds);
    } catch (e) {
      dispatch({ type: 'PUSH_TOAST', tone: 'danger', message: `Không tải được kho: ${e instanceof Error ? e.message : String(e)}` });
    }
  }, [live, dispatch, dispatchCatalog]);

  // Bỏ dữ liệu demo ngay khi vào chế độ thật; nạp lại mỗi lần danh sách đơn được nạp lại (sau thao tác phiếu, chu kỳ 30 giây).
  useEffect(() => {
    if (live) dispatchCatalog({ type: 'HYDRATE_INVENTORY', inventory: [], txns: [] });
  }, [live, dispatchCatalog]);
  useEffect(() => {
    void load();
  }, [load, state.orders]);

  // Vật tư tiêu hao phải gắn dịch vụ đóng gói (PACKING) để lấy giá bán.
  useEffect(() => {
    if (!live) return;
    catalogApi
      .services()
      .then((groups) => setPacking(groups.filter((g) => g.code === 'PACKING').flatMap((g) => g.services).filter((s) => s.isActive)))
      .catch(() => setPacking([]));
  }, [live]);

  /** Thao tác kho: dữ liệu thật → API + thông báo + nạp lại; demo → store cục bộ. Trả true khi thành công. */
  const run = useCallback(
    async (action: CatalogAction): Promise<boolean> => {
      const handler = live ? INVENTORY_ACTIONS[action.type] : undefined;
      if (!handler) {
        dispatchCatalog(action);
        return true;
      }
      try {
        const message = await handler(action as never);
        dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
        await load();
        return true;
      } catch (e) {
        dispatch({ type: 'PUSH_TOAST', tone: 'danger', message: e instanceof Error ? e.message : String(e) });
        await load();
        return false;
      }
    },
    [live, load, dispatch, dispatchCatalog],
  );

  /** Dưới mức tối thiểu: dữ liệu thật theo backend (stock < minStock), demo như bản cũ. */
  const isLow = useCallback((i: InventoryItem) => (lowIds ? lowIds.has(i.id) : i.active !== false && i.stock <= i.minStock), [lowIds]);

  return { live, run, isLow, packing };
};
