import { useEffect } from 'react';
import { Outlet, useLocation } from 'react-router-dom';
import { DevToolbar } from '@/features/demo/components/DevToolbar';
import { ProjectNotice, SHOW_PROJECT_NOTICE } from '@/layouts/ProjectNotice';
import { Toaster } from '@/layouts/Toaster';
import { cx } from '@/components/ui';
import { ROUTES } from '@/routes/paths';

/** Khi chuyển trang, cuộn về đầu; đường dẫn có #mục thì cuộn tới mục đó. */
const ScrollToTop = () => {
  const { pathname, hash } = useLocation();
  useEffect(() => {
    const target = hash ? document.getElementById(hash.slice(1)) : null;
    if (target) target.scrollIntoView();
    else window.scrollTo({ top: 0 });
  }, [pathname, hash]);
  return null;
};

/** Thanh công cụ mô phỏng chỉ dành cho lúc phát triển: bật bằng VITE_DEMO_TOOLS=true, bản chạy thật không hiện. */
const SHOW_DEMO_TOOLS = import.meta.env.VITE_DEMO_TOOLS === 'true';

/** Khung ngoài cùng: nền theo trang và toast. Các trang hiển thị qua <Outlet />. */
export const RootLayout = () => {
  const { pathname } = useLocation();
  return (
    <div className={cx(pathname === ROUTES.home ? 'bg-white' : 'min-h-screen bg-canvas', SHOW_PROJECT_NOTICE && 'has-notice pt-(--notice-h) print:pt-0')}>
      {SHOW_PROJECT_NOTICE && <ProjectNotice />}
      <ScrollToTop />
      <Outlet />
      <div className="print:hidden">
        {SHOW_DEMO_TOOLS && <DevToolbar />}
        <Toaster />
      </div>
    </div>
  );
};
