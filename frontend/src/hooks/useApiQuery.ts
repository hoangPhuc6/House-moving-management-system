import { type DependencyList, useCallback, useEffect, useRef, useState } from 'react';

export interface ApiQuery<T> {
  data: T | null;
  error: unknown;
  loading: boolean;
  /** Gọi lại (sau khi thao tác làm dữ liệu đổi). */
  reload: () => void;
}

/**
 * Tải dữ liệu khi deps đổi; lời gọi cũ bị hủy khi deps đổi hoặc component gỡ.
 * enabled = false thì không gọi (vd chưa đủ dữ liệu để kiểm lộ trình).
 */
export const useApiQuery = <T>(fetcher: (signal: AbortSignal) => Promise<T>, deps: DependencyList, enabled = true): ApiQuery<T> => {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(enabled);
  const [version, setVersion] = useState(0);
  const fetcherRef = useRef(fetcher);
  fetcherRef.current = fetcher;

  useEffect(() => {
    if (!enabled) {
      setLoading(false);
      return undefined;
    }
    const ctrl = new AbortController();
    setLoading(true);
    setError(null);
    fetcherRef
      .current(ctrl.signal)
      .then((d) => {
        if (!ctrl.signal.aborted) setData(d);
      })
      .catch((e: unknown) => {
        if (!ctrl.signal.aborted) setError(e);
      })
      .finally(() => {
        if (!ctrl.signal.aborted) setLoading(false);
      });
    return () => ctrl.abort();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [...deps, enabled, version]);

  const reload = useCallback(() => setVersion((v) => v + 1), []);
  return { data, error, loading, reload };
};

/** Giá trị chỉ cập nhật sau khi ngừng thay đổi `delayMs` (giảm số lần gọi ước tính giá khi khách bấm liên tục). */
export const useDebounced = <T>(value: T, delayMs = 400): T => {
  const [v, setV] = useState(value);
  useEffect(() => {
    const t = window.setTimeout(() => setV(value), delayMs);
    return () => window.clearTimeout(t);
  }, [value, delayMs]);
  return v;
};
