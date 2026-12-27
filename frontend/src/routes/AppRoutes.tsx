import { Navigate, Route, Routes } from 'react-router-dom';
import { AdminLayout } from '@/layouts/AdminLayout';
import { CoordinatorLayout } from '@/layouts/CoordinatorLayout';
import { CustomerLayout } from '@/layouts/CustomerLayout';
import { RootLayout } from '@/layouts/RootLayout';
import { StaffLayout } from '@/layouts/StaffLayout';
import { AdminClaimsPage } from '@/pages/admin/AdminClaimsPage';
import { AdminDashboardPage } from '@/pages/admin/AdminDashboardPage';
import { AdminFinancePage } from '@/pages/admin/AdminFinancePage';
import { AdminInventoryPage } from '@/pages/admin/AdminInventoryPage';
import { AdminOrdersPage } from '@/pages/admin/AdminOrdersPage';
import { AdminPaymentsPage } from '@/pages/admin/AdminPaymentsPage';
import { AdminPayrollPage } from '@/pages/admin/AdminPayrollPage';
import { AdminServicesPage } from '@/pages/admin/AdminServicesPage';
import { AdminSettlementPage } from '@/pages/admin/AdminSettlementPage';
import { AdminUsersPage } from '@/pages/admin/AdminUsersPage';
import { AdminVehiclesPage } from '@/pages/admin/AdminVehiclesPage';
import { AdminVouchersPage } from '@/pages/admin/AdminVouchersPage';
import { AuthPage } from '@/pages/AuthPage';
import { CoordinatorClaimsPage } from '@/pages/coordinator/CoordinatorClaimsPage';
import { RequireRole } from '@/routes/RequireRole';
import { CoordinatorIncidentPage } from '@/pages/coordinator/CoordinatorIncidentPage';
import { CoordinatorOrderDetailPage } from '@/pages/coordinator/CoordinatorOrderDetailPage';
import { CoordinatorOrdersPage } from '@/pages/coordinator/CoordinatorOrdersPage';
import { CoordinatorPayslipsPage } from '@/pages/coordinator/CoordinatorPayslipsPage';
import { CoordinatorQueuePage } from '@/pages/coordinator/CoordinatorQueuePage';
import { CoordinatorSchedulePage } from '@/pages/coordinator/CoordinatorSchedulePage';
import { CustomerCreatePage } from '@/pages/customer/CustomerCreatePage';
import { CustomerHistoryPage } from '@/pages/customer/CustomerHistoryPage';
import { CustomerOrderDetailPage } from '@/pages/customer/CustomerOrderDetailPage';
import { CustomerOrdersPage } from '@/pages/customer/CustomerOrdersPage';
import { LandingPage } from '@/pages/LandingPage';
import { ReceiptPage } from '@/pages/ReceiptPage';
import { ResetPasswordPage } from '@/pages/ResetPasswordPage';
import { StaffJobDetailPage } from '@/pages/staff/StaffJobDetailPage';
import { StaffJobsPage } from '@/pages/staff/StaffJobsPage';
import { StaffPayslipsPage } from '@/pages/staff/StaffPayslipsPage';
import { StaffSurveyPage } from '@/pages/staff/StaffSurveyPage';

/**
 * Bảng định tuyến: mỗi khu vực là một layout route, các trang con hiển thị qua <Outlet />.
 * RequireRole chặn khu vực theo vai trò; Điều phối mở cho cả Quản trị viên (giống vùng /api/v1/management của backend).
 */
export const AppRoutes = () => (
  <Routes>
    <Route element={<RootLayout />}>
      <Route index element={<LandingPage />} />
      <Route path="login" element={<AuthPage />} />
      <Route path="reset-password" element={<ResetPasswordPage />} />

      <Route element={<RequireRole roles={['CUSTOMER', 'COORDINATOR', 'ADMIN']} />}>
        <Route path="receipt/:bookingId" element={<ReceiptPage />} />
      </Route>

      <Route element={<RequireRole roles={['CUSTOMER']} />}>
        <Route path="customer" element={<CustomerLayout />}>
          <Route index element={<Navigate to="orders" replace />} />
          <Route path="orders" element={<CustomerOrdersPage />} />
          <Route path="orders/:orderId" element={<CustomerOrderDetailPage />} />
          <Route path="create" element={<CustomerCreatePage />} />
          <Route path="history" element={<CustomerHistoryPage />} />
          <Route path="history/:orderId" element={<CustomerOrderDetailPage />} />
        </Route>
      </Route>

      <Route element={<RequireRole roles={['STAFF']} />}>
        <Route path="staff" element={<StaffLayout />}>
          <Route index element={<Navigate to="jobs" replace />} />
          <Route path="jobs" element={<StaffJobsPage />} />
          <Route path="jobs/:orderId" element={<StaffJobDetailPage />} />
          <Route path="survey" element={<StaffSurveyPage />} />
          <Route path="payslips" element={<StaffPayslipsPage />} />
        </Route>
      </Route>

      <Route element={<RequireRole roles={['COORDINATOR', 'ADMIN']} />}>
        <Route path="coordinator" element={<CoordinatorLayout />}>
          <Route index element={<Navigate to="queue" replace />} />
          <Route path="queue" element={<CoordinatorQueuePage />} />
          <Route path="orders" element={<CoordinatorOrdersPage />} />
          <Route path="orders/:orderId" element={<CoordinatorOrderDetailPage />} />
          <Route path="schedule" element={<CoordinatorSchedulePage />} />
          <Route path="incident" element={<CoordinatorIncidentPage />} />
          <Route path="claims" element={<CoordinatorClaimsPage />} />
          <Route path="payslips" element={<CoordinatorPayslipsPage />} />
          {/* Đường dẫn cũ — chuyển về danh sách đơn. */}
          <Route path="editor" element={<Navigate to="../orders" replace />} />
          <Route path="dispatch" element={<Navigate to="../schedule" replace />} />
          {/* Phát sinh hiện trường: Trưởng nhóm gửi báo giá điều chỉnh thẳng cho khách, Điều phối không duyệt nữa. */}
          <Route path="surcharge" element={<Navigate to="../orders" replace />} />
        </Route>
      </Route>

      <Route element={<RequireRole roles={['ADMIN']} />}>
        <Route path="admin" element={<AdminLayout />}>
          <Route index element={<Navigate to="dashboard" replace />} />
          <Route path="dashboard" element={<AdminDashboardPage />} />
          <Route path="orders" element={<AdminOrdersPage />} />
          <Route path="settlement" element={<AdminSettlementPage />} />
          <Route path="payments" element={<AdminPaymentsPage />} />
          <Route path="finance" element={<AdminFinancePage />} />
          <Route path="claims" element={<AdminClaimsPage />} />
          <Route path="payroll" element={<AdminPayrollPage />} />
          <Route path="inventory" element={<AdminInventoryPage />} />
          <Route path="vehicles" element={<AdminVehiclesPage />} />
          <Route path="services" element={<AdminServicesPage />} />
          <Route path="vouchers" element={<AdminVouchersPage />} />
          <Route path="users" element={<AdminUsersPage />} />
        </Route>
      </Route>

      <Route path="*" element={<Navigate to="/" replace />} />
    </Route>
  </Routes>
);
