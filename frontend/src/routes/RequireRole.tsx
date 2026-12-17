import { useEffect } from 'react';
import { Navigate, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { primaryRole } from '@/features/auth/session';
import type { AppRole } from '@/features/auth/types';
import { ROLE_HOME, ROUTES } from '@/routes/paths';
import { SESSION_EXPIRED_EVENT, tokenStorage } from '@/services/httpClient';

/** Trạng thái gửi kèm khi chuyển về trang đăng nhập. */
export interface LoginRedirectState {
  from?: string;
  expired?: boolean;
}

/**
 * Chặn một khu vực theo vai trò: chưa đăng nhập thì về /login (nhớ trang đang mở),
 * sai vai trò thì về trang chủ của vai trò mình. Chỉ để giao diện không hiện sai màn; quyền thật do backend kiểm.
 */
export const RequireRole = ({ roles }: { roles: AppRole[] }) => {
  const location = useLocation();
  const navigate = useNavigate();

  useEffect(() => {
    const onExpired = () => {
      const state: LoginRedirectState = { from: location.pathname, expired: true };
      navigate(ROUTES.login, { replace: true, state });
    };
    window.addEventListener(SESSION_EXPIRED_EVENT, onExpired);
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, onExpired);
  }, [navigate, location.pathname]);

  if (!tokenStorage.get()) {
    const state: LoginRedirectState = { from: location.pathname };
    return <Navigate to={ROUTES.login} replace state={state} />;
  }

  const userRoles = tokenStorage.getRoles();
  if (!roles.some((r) => userRoles.includes(r))) {
    const home = primaryRole(userRoles);
    return <Navigate to={home ? ROLE_HOME[home] : ROUTES.login} replace />;
  }

  return <Outlet />;
};
