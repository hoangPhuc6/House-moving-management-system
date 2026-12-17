/** Trạng thái dùng chung giữa các trang con của Điều phối (qua <Outlet context>). */
export interface CoordinatorOutletContext {
  /** Từ khóa ô tìm kiếm trên thanh trên cùng: mã đơn, tên hoặc số điện thoại người liên hệ. */
  query: string;
  /** Số sự cố xe đang chờ xử lý; gọi reloadIncidents sau khi xử lý xong để cập nhật badge. */
  openIncidents: number;
  reloadIncidents: () => void;
}
