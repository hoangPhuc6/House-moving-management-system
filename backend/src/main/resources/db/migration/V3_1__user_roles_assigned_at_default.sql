-- Bảng user_roles được JPA ghi qua @ManyToMany (User.roles), chỉ có user_id và role_id nên assigned_at bị null
-- và lần đăng ký / gán vai trò nào cũng lỗi. Cho DB tự điền thời điểm gán.
ALTER TABLE "user_roles" ALTER COLUMN "assigned_at" SET DEFAULT now();
