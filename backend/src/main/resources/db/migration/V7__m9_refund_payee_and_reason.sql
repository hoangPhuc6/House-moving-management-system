-- Phiếu hoàn tiền (payments loại REFUND): vì sao hoàn, và khách nhận tiền vào tài khoản nào.
ALTER TABLE "payments" ADD COLUMN "refund_reason" varchar(50);
ALTER TABLE "payments" ADD COLUMN "claim_id" int REFERENCES "claims" ("id");
ALTER TABLE "payments" ADD COLUMN "payee_bank" varchar(100);
ALTER TABLE "payments" ADD COLUMN "payee_account_number" varchar(30);
ALTER TABLE "payments" ADD COLUMN "payee_account_name" varchar(255);

COMMENT ON COLUMN "payments"."refund_reason" IS 'Chỉ phiếu REFUND: DEPOSIT_CANCEL, CLAIM, OVERPAID, TRANSFER_RETURNED, OTHER';
COMMENT ON COLUMN "payments"."claim_id" IS 'Phiếu chi bồi thường: khiếu nại đã duyệt';

-- Mỗi khiếu nại một phiếu chi bồi thường
CREATE UNIQUE INDEX "uq_payments_claim" ON "payments" ("claim_id") WHERE "claim_id" IS NOT NULL;

UPDATE "payments" p SET "refund_reason" = CASE WHEN b."status" = 'CANCELLED' THEN 'DEPOSIT_CANCEL' ELSE 'OTHER' END
FROM "bookings" b WHERE b."id" = p."booking_id" AND p."payment_type" = 'REFUND';

-- Khiếu nại đã duyệt đền từ trước chưa có phiếu chi: tạo phiếu chờ để Admin xác nhận đã trả hoặc từ chối nếu đã trả ngoài
INSERT INTO "payments" ("booking_id", "payment_type", "payment_method", "amount", "status", "refund_reason", "claim_id", "note", "created_at")
SELECT c."booking_id", 'REFUND', 'BANK_TRANSFER', c."agreed_amount", 'PENDING', 'CLAIM', c."id",
       'Bồi thường khiếu nại #' || c."id" || ' (duyệt trước khi có phiếu chi)', now()
FROM "claims" c WHERE c."status" = 'APPROVED' AND c."agreed_amount" > 0;
