import { createContext, type ReactNode, useCallback, useContext, useEffect, useMemo, useReducer, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { appReducer } from '@/services/store/appReducer';
import { createInitialState } from '@/services/store/initialState';
import { actionHandler, bridgeEnabled, bridgeRole, loadSnapshot, rememberSnapshot } from '@/services/store/apiBridge';
import { setLiveStaffId } from '@/features/staff/session';
import type { AppAction, AppContextValue, Order } from '@/types';

export const AppContext = createContext<AppContextValue | null>(null);

/** Chu kỳ nạp lại dữ liệu thật khi đã đăng nhập (Khách hàng, Nhân viên, Điều phối, Admin). */
const REFRESH_MS = 30_000;

export const AppProvider = ({ children }: { children: ReactNode }) => {
  const [state, rawDispatch] = useReducer(appReducer, undefined, createInitialState);
  const stateRef = useRef(state);
  stateRef.current = state;
  const location = useLocation();
  const [live, setLive] = useState(bridgeRole);

  // Đăng nhập / đăng xuất làm đổi quyền; kiểm lại mỗi lần đổi trang.
  useEffect(() => {
    setLive(bridgeRole());
  }, [location.pathname]);

  const loading = useRef(false);
  const reload = useCallback(async () => {
    if (!bridgeEnabled() || loading.current) return;
    loading.current = true;
    try {
      const snap = await loadSnapshot();
      rememberSnapshot(snap);
      rawDispatch({ type: 'HYDRATE', ...snap });
    } catch (e) {
      rawDispatch({ type: 'PUSH_TOAST', tone: 'danger', message: `Không tải được dữ liệu: ${e instanceof Error ? e.message : String(e)}` });
    } finally {
      loading.current = false;
    }
  }, []);

  useEffect(() => {
    if (!live) {
      setLiveStaffId(null);
      return undefined;
    }
    rememberSnapshot(null);
    rawDispatch({ type: 'HYDRATE', orders: [], claims: [], resources: { vehicles: [], staff: [], downtimes: [] } });
    void reload();
    const t = window.setInterval(() => void reload(), REFRESH_MS);
    return () => window.clearInterval(t);
  }, [live, reload]);

  /** Thao tác có API thì gọi backend rồi nạp lại; còn lại chạy trên store như bản cũ. */
  const dispatch = useCallback(
    (action: AppAction) => {
      const handler = actionHandler(action.type);
      if (!handler) {
        rawDispatch(action);
        return;
      }
      handler(action as never, stateRef.current.orders)
        .then(async (message) => {
          rawDispatch({ type: 'PUSH_TOAST', tone: 'success', message });
          await reload();
        })
        .catch((e: unknown) => rawDispatch({ type: 'PUSH_TOAST', tone: 'danger', message: e instanceof Error ? e.message : String(e) }));
    },
    [reload],
  );

  // Dữ liệu thật: số phút & phí chờ do backend tính, nạp lại theo chu kỳ; không tự đếm trên trình duyệt.
  const hasPaused = !live && state.orders.some((o) => o.status === 'PAUSED_WAITING_CUSTOMER');
  useEffect(() => {
    if (!hasPaused) return undefined;
    const t = window.setInterval(() => rawDispatch({ type: 'TICK_WAIT_TIMERS' }), 1000);
    return () => window.clearInterval(t);
  }, [hasPaused]);

  const value = useMemo(() => ({ state, dispatch, reload }), [state, dispatch, reload]);
  return <AppContext.Provider value={value}>{children}</AppContext.Provider>;
};

export const useApp = (): AppContextValue => {
  const ctx = useContext(AppContext);
  if (!ctx) throw new Error('useApp must be used within AppProvider');
  return ctx;
};

/** Đơn đang chọn; null khi hệ thống chưa có đơn nào. */
export const useActiveOrder = (): Order | null => {
  const { state } = useApp();
  return state.orders.find((o) => o.id === state.activeOrderId) ?? state.orders[0] ?? null;
};

export const useNow = (intervalMs = 1000): number => {
  const [now, setNow] = useReducer((_: number, n: number) => n, Date.now());
  useEffect(() => {
    const t = window.setInterval(() => setNow(Date.now()), intervalMs);
    return () => window.clearInterval(t);
  }, [intervalMs]);
  return now;
};
