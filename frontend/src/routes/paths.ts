import type { RoleType } from '@/types';

/** Toàn bộ đường dẫn của ứng dụng — dùng cho Link, NavLink và navigate(). */
export const ROUTES = {
  home: '/',
  login: '/login',
  resetPassword: '/reset-password',
  receipt: (bookingId: number) => `/receipt/${bookingId}`,
  customer: {
    root: '/customer',
    orders: '/customer/orders',
    order: (orderId: string) => `/customer/orders/${orderId}`,
    create: '/customer/create',
    history: '/customer/history',
    historyOrder: (orderId: string) => `/customer/history/${orderId}`,
  },
  staff: {
    root: '/staff',
    jobs: '/staff/jobs',
    job: (orderId: string) => `/staff/jobs/${orderId}`,
    survey: '/staff/survey',
    payslips: '/staff/payslips',
  },
  coordinator: {
    root: '/coordinator',
    queue: '/coordinator/queue',
    orders: '/coordinator/orders',
    order: (orderId: string, section?: string) => `/coordinator/orders/${orderId}${section ? `?tab=${section}` : ''}`,
    schedule: '/coordinator/schedule',
    incident: '/coordinator/incident',
    claims: '/coordinator/claims',
    surcharge: '/coordinator/surcharge',
  },
  admin: {
    root: '/admin',
    dashboard: '/admin/dashboard',
    orders: '/admin/orders',
    settlement: '/admin/settlement',
    payments: '/admin/payments',
    finance: '/admin/finance',
    claims: '/admin/claims',
    payroll: '/admin/payroll',
    inventory: '/admin/inventory',
    vehicles: '/admin/vehicles',
    services: '/admin/services',
    vouchers: '/admin/vouchers',
    users: '/admin/users',
  },
} as const;

/** Trang đầu tiên của từng vai trò. */
export const ROLE_HOME: Record<RoleType, string> = {
  LANDING: ROUTES.home,
  AUTH: ROUTES.login,
  CUSTOMER: ROUTES.customer.orders,
  STAFF: ROUTES.staff.jobs,
  COORDINATOR: ROUTES.coordinator.queue,
  ADMIN: ROUTES.admin.dashboard,
};

/** Suy ra vai trò đang xem từ đường dẫn hiện tại. */
export const roleFromPath = (pathname: string): RoleType => {
  const first = pathname.split('/')[1] ?? '';
  switch (first) {
    case 'login':
    case 'reset-password':
      return 'AUTH';
    case 'customer':
      return 'CUSTOMER';
    case 'staff':
      return 'STAFF';
    case 'coordinator':
      return 'COORDINATOR';
    case 'admin':
      return 'ADMIN';
    default:
      return 'LANDING';
  }
};
