import { useSessionUser } from '@/features/auth/hooks';
import { selectMyOrders } from '@/features/customer/utils';
import { bridgeRole, snapshotPending } from '@/services/store/apiBridge';
import { useApp } from '@/services/store/AppStore';
import type { Order } from '@/types';

/**
 * Đơn của khách đang xem, mới nhất trước.
 * Đã đăng nhập: store chỉ chứa đơn backend trả cho khách này, lấy hết (số liên hệ trên đơn có thể khác SĐT tài khoản).
 * Chế độ demo: lọc theo SĐT như bản cũ.
 * `loading` = đang chờ lần nạp dữ liệu thật đầu tiên.
 */
export const useMyOrders = (): { orders: Order[]; loading: boolean } => {
  const { state } = useApp();
  const phone = useSessionUser()?.phoneNumber ?? null;
  if (bridgeRole() === 'CUSTOMER') {
    return { orders: [...state.orders].sort((a, b) => b.createdAt - a.createdAt), loading: snapshotPending() };
  }
  return { orders: selectMyOrders(state.orders, state.activeOrderId, phone), loading: false };
};
