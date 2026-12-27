import { useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ArrowLeft,
  CheckCircle2,
  Lock,
  Navigation,
  Phone,
  Siren,
  StopCircle,
  Timer,
  UserRound,
  Warehouse,
} from 'lucide-react';
import { Badge, Button, cx, Field, Modal, Select, StatusBadge } from '@/components/ui';
import { FIELD_STAGE_LABEL, FIELD_STAGE_ORDER, fieldStagesOf, isFieldStageDone, nextFieldStage } from '@/constants/order';
import { VEHICLE_INCIDENT_KINDS } from '@/constants/resources';
import { isSurchargeBlocking, surchargesWithStatus } from '@/constants/surcharge';
import { Block } from '@/features/staff/components/Block';
import { CustomerInfo } from '@/features/staff/components/CustomerInfo';
import { HandoverModal } from '@/features/staff/components/HandoverModal';
import { SurchargeBlock } from '@/features/staff/components/SurchargeBlock';
import { PickupBlock, PickupModal } from '@/features/staff/components/PickupBlock';
import { MaterialsBlock, useMaterialReceipt } from '@/features/staff/components/MaterialsBlock';
import { needsToolReturn, RUNNING, STAGE_ICONS } from '@/features/staff/constants';
import { StickyActionBar } from '@/layouts/MobileShell';
import { ROUTES } from '@/routes/paths';
import { formatDateVN, formatVND } from '@/services/format';
import { VEHICLE_STANDARD_EQUIPMENT } from '@/services/materials';
import { TRIP_ROLE_LABEL } from '@/services/staff';
import { waitFee } from '@/services/pricing';
import { useApp } from '@/services/store/AppStore';
import { canReportRevision, hasPendingRevision, liveFieldOf, missingPickup } from '@/services/store/fieldBridge';
import type { FieldStage, Order, VehicleIncidentKind } from '@/types';

/** Lý do đang khóa theo trạng thái các khoản phát sinh. */
const lockReason = (order: Order): string => {
  const parts = [
    [surchargesWithStatus(order, 'PROPOSED').length, 'chờ Điều phối duyệt'],
    [surchargesWithStatus(order, 'WAITING_CUSTOMER').length, 'chờ khách xác nhận'],
    [surchargesWithStatus(order, 'REJECTED_BY_CUSTOMER').length, 'khách từ chối — Điều phối đang thương lượng'],
  ] as const;
  return parts.filter(([n]) => n > 0).map(([n, l]) => `${n} khoản ${l}`).join(' · ') + '.';
};

export const JobDetail = ({ order }: { order: Order }) => {
  const { state, dispatch } = useApp();
  const vehicle = state.resources.vehicles.find(
    (v) => v.id === order.vehicleId,
  );
  const crew = state.resources.staff.filter((s) =>
    order.crewIds.includes(s.id),
  );
  const stageIdx = FIELD_STAGE_ORDER.indexOf(order.fieldStage);
  const stages = fieldStagesOf(order);
  const next = nextFieldStage(order);
  const doneCount = stages.filter((s) => isFieldStageDone(order, s.stage)).length;
  const locked = isSurchargeBlocking(order);
  const revisionPending = hasPendingRevision(order.id);
  const paused = order.status === "PAUSED_WAITING_CUSTOMER";
  const active = RUNNING.includes(order.status);
  const nextLocked =
    !!next &&
    (((next.stage === "WORKING" || next.stage === "MOVING") && locked) ||
      (next.stage === "WORKING" && revisionPending));
  const incidentBlock =
    !!next && next.stage === "MOVING" && order.flags.isVehicleIncident;
  // Bước "Nhận vật tư tại kho": nút chính xác nhận luôn phiếu vật tư (kiểm từng dòng + tick đã kiểm tra).
  const receipt = useMaterialReceipt(order);
  const materialsRef = useRef<HTMLDivElement>(null);
  // Đơn cần vật tư mà kho chưa lập phiếu (chưa có dòng nào) thì Trưởng nhóm cũng phải chờ.
  const live = liveFieldOf(order.id);
  const receivingStep =
    !!next && next.stage === "MATERIALS_PICKED" && (order.materials.lines.length > 0 || !!live?.leader);
  // Chỉ khóa khi kho chưa xuất phiếu; phiếu đã xuất thì nút luôn bấm được, thiếu điều kiện sẽ báo đỏ ở phiếu.
  const materialBlock = receivingStep && !receipt.active;
  const blocked = nextLocked || incidentBlock || materialBlock;
  // Dữ liệu thật: phí chờ do backend tính; bàn giao = ghi tình trạng lúc giao rồi gửi quyết toán cho khách.
  const [handoverOpen, setHandoverOpen] = useState(false);
  // "edit": Trưởng nhóm tự mở; "advance": mở vì còn món chưa ghi tình trạng mà xe sắp rời điểm đi
  const [pickupOpen, setPickupOpen] = useState<"edit" | "advance" | null>(null);
  const beforeLeaving = stageIdx < FIELD_STAGE_ORDER.indexOf("MOVING");
  const settlementSent = !!live?.settlementSent && next?.stage === "HANDED_OVER";
  const waitFeeText = formatVND(live ? Number(live.wait?.estimatedFee ?? 0) : waitFee(order.flags.waitingMinutes));
  const advance = () => {
    if (!next) return;
    if (live && next.stage === "HANDED_OVER") {
      setHandoverOpen(true);
      return;
    }
    if (receivingStep) {
      if (!receipt.submit()) materialsRef.current?.scrollIntoView({ behavior: "smooth", block: "center" });
      return;
    }
    if (next.stage === "MOVING" && missingPickup(order.id).length > 0) {
      setPickupOpen("advance");
      return;
    }
    dispatch({ type: "ADVANCE_FIELD_STAGE", orderId: order.id, stage: next.stage });
  };
  const NextIcon = next
    ? STAGE_ICONS[next.stage as Exclude<FieldStage, "NOT_STARTED">]
    : CheckCircle2;
  const [incidentOpen, setIncidentOpen] = useState(false);
  const [incidentKind, setIncidentKind] = useState<VehicleIncidentKind>("ENGINE");
  const [incidentNote, setIncidentNote] = useState("");
  const [incidentTried, setIncidentTried] = useState(false);
  const incidentErr = incidentTried && !incidentNote.trim();
  const sendIncident = () => {
    setIncidentTried(true);
    if (!incidentNote.trim()) return;
    dispatch({ type: "REPORT_VEHICLE_INCIDENT", orderId: order.id, kind: incidentKind, note: incidentNote });
    setIncidentOpen(false);
  };
  // Trước khi xác nhận bước 2 (Bắt đầu làm): chỉ đường tới nơi đi để bốc hàng; sau đó: tới nơi đến.
  const headingToDestination = stageIdx >= FIELD_STAGE_ORDER.indexOf("WORKING");
  const navTarget = headingToDestination ? order.toAddress : order.fromAddress;

  return (
    <div className="space-y-3 pb-24 md:pb-0">
      <Link
        to={ROUTES.staff.jobs}
        className="-ml-1 inline-flex h-10 items-center gap-1.5 rounded-xl px-2 text-sm font-semibold text-slate-600 hover:bg-slate-100"
      >
        <ArrowLeft className="size-4" /> Tất cả lệnh việc
      </Link>

      {/* Header card */}
      <section className="overflow-hidden rounded-2xl bg-white ring-1 ring-slate-200">
        <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3">
          <span className="text-sm font-semibold tabular-nums">
            Lệnh #{order.id}
          </span>
          <StatusBadge status={order.status} />
        </div>
        <div className="p-4">
          <div className="mb-4"><CustomerInfo order={order} /></div>
          {vehicle && (
            <div className="mb-4 flex items-center gap-3">
              <div className="rounded-xl border-2 border-slate-900 bg-amber-50 px-3 py-1.5 font-mono text-xl font-bold tracking-wider tabular-nums">
                {vehicle.plateNumber}
              </div>
              <div className="text-xs text-slate-500">
                <p className="font-semibold text-slate-800">
                  Xe tải {String(vehicle.capacityTons).replace(".", ",")} tấn
                </p>
                <p className="tabular-nums">
                  {formatDateVN(order.scheduledDate)} · {order.timeSlot}
                </p>
              </div>
            </div>
          )}
          {vehicle && (
            <p className="-mt-2 mb-4 rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-600">
              <span className="font-semibold text-slate-800">Trang bị theo xe</span> (kiểm khi nhận xe, không qua kho):{" "}
              {VEHICLE_STANDARD_EQUIPMENT.map((e) => `${e.name} ×${e.quantity}`).join(", ")}
            </p>
          )}
          <div className="relative space-y-3 pl-6">
            <span className="absolute top-2 bottom-2 left-[7px] w-px border-l border-dashed border-slate-300" />
            <div className="relative">
              <span className="absolute top-1 -left-6 size-3.5 rounded-full border-2 border-slate-400 bg-white" />
              <p className="text-sm text-slate-600">{order.fromAddress}</p>
            </div>
            <div className="relative">
              <span className="absolute top-1 -left-6 size-3.5 rounded-full bg-brand" />
              <p className="text-sm font-semibold text-slate-900">
                {order.toAddress}
              </p>
            </div>
          </div>
          <div className="mt-4 grid grid-cols-2 gap-2">
            <a
              href={`tel:${order.phone.replace(/\s/g, "")}`}
              className="flex h-12 items-center justify-center gap-2 rounded-xl border border-slate-200 text-sm font-semibold text-slate-700 active:bg-slate-50"
            >
              <Phone className="size-4" /> Gọi khách
            </a>
            <a
              href={`https://www.google.com/maps/dir/?api=1&destination=${encodeURIComponent(navTarget)}`}
              target="_blank"
              rel="noreferrer"
              title={navTarget}
              className="flex h-12 items-center justify-center gap-2 rounded-xl border border-slate-200 text-sm font-semibold text-slate-700 active:bg-slate-50"
            >
              <Navigation className="size-4" /> Chỉ đường
            </a>
          </div>
        </div>
      </section>

      {locked && (
        <div
          className="rounded-2xl border-2 border-rose-300 bg-rose-50 p-4"
          role="alert"
        >
          <div className="flex items-start gap-3">
            <Lock className="mt-0.5 size-5 shrink-0 text-rose-600" />
            <div>
              <p className="text-sm font-semibold text-rose-900">
                Đang khóa luồng: chờ xử lý phát sinh hiện trường
              </p>
              <p className="mt-1 text-xs text-rose-700">
                {lockReason(order)}
              </p>
            </div>
          </div>
        </div>
      )}
      {order.flags.isVehicleIncident && (
        <div
          className="rounded-2xl border-2 border-rose-300 bg-rose-50 p-4 text-sm font-semibold text-rose-900"
          role="alert"
        >
          <Siren className="mr-2 inline size-4 text-rose-600" /> Đã báo sự cố xe
          — Điều phối đang điều xe thay thế.
        </div>
      )}

      {/* Progress */}
      <Block
        title="Tiến độ hiện trường"
        right={
          <span className="text-xs font-semibold text-slate-500 tabular-nums">
            {doneCount}/{stages.length}
          </span>
        }
      >
        <div className="mb-4 flex gap-1">
          {stages.map((s) => (
            <div
              key={s.stage}
              className={cx(
                "h-1.5 flex-1 rounded-full",
                isFieldStageDone(order, s.stage) ? "bg-brand" : "bg-slate-200",
              )}
            />
          ))}
        </div>
        <ul className="space-y-1.5">
          {stages.map((s) => {
            const Icon =
              STAGE_ICONS[s.stage as Exclude<FieldStage, "NOT_STARTED">];
            const done = isFieldStageDone(order, s.stage);
            const isNext = s.stage === next?.stage;
            return (
              <li
                key={s.stage}
                className={cx(
                  "flex h-11 items-center gap-3 rounded-xl px-3 text-sm",
                  done
                    ? "bg-emerald-50 font-semibold text-emerald-700"
                    : isNext
                      ? blocked
                        ? "bg-rose-50 font-semibold text-rose-600"
                        : "bg-orange-50 font-semibold text-brand"
                      : "text-slate-400",
                )}
              >
                {done ? (
                  <CheckCircle2 className="size-5" />
                ) : isNext && blocked ? (
                  <Lock className="size-5" />
                ) : (
                  <Icon className="size-5" />
                )}
                <span className="flex-1">{s.label}</span>
                {isNext && !blocked && (
                  <span className="text-[11px] font-semibold tracking-wide uppercase">
                    Tiếp theo
                  </span>
                )}
              </li>
            );
          })}
        </ul>
        {paused && (
          <p className="mt-3 rounded-lg bg-amber-50 p-2.5 text-center text-xs font-medium text-amber-800">
            Đang tạm dừng chờ khách — dừng đồng hồ chờ để tiếp tục.
          </p>
        )}
      </Block>

      <div ref={materialsRef} className="scroll-mt-4">
        <MaterialsBlock key={`${order.id}-${order.materials.status}`} order={order} receipt={receipt} />
      </div>

      <PickupBlock order={order} editable={active && !paused && !!live?.leader && beforeLeaving} onEdit={() => setPickupOpen("edit")} />

      {(order.surcharges.length > 0 || (active && order.fieldStage !== "HANDED_OVER")) && (
        <SurchargeBlock order={order} canReport={active && (live ? live.leader && canReportRevision(order) : order.fieldStage !== "HANDED_OVER")} />
      )}

      {/* Exceptions */}
      {active && order.fieldStage !== "HANDED_OVER" && (
        <Block title="Sự cố & chờ khách">
          <div className="grid gap-2">
            <div className="grid grid-cols-2 gap-2">
              <Button
                variant="danger"
                size="lg"
                icon={Siren}
                className="h-16 flex-col !gap-1 !text-xs leading-tight !whitespace-normal"
                disabled={order.flags.isVehicleIncident}
                onClick={() => setIncidentOpen(true)}
              >
                {order.flags.isVehicleIncident
                  ? "Đã báo sự cố"
                  : "Báo sự cố xe hỏng"}
              </Button>
              {paused ? (
                <Button
                  variant="dark"
                  size="lg"
                  icon={StopCircle}
                  className="h-16 flex-col !gap-1 !text-xs leading-tight !whitespace-normal"
                  onClick={() =>
                    dispatch({ type: "STOP_WAIT_TIMER", orderId: order.id })
                  }
                >
                  Dừng chờ ·{" "}
                  <span className="tabular-nums">
                    {order.flags.waitingMinutes}′ · {waitFeeText}
                  </span>
                </Button>
              ) : (
                <Button
                  variant="secondary"
                  size="lg"
                  icon={Timer}
                  className="h-16 flex-col !gap-1 !text-xs leading-tight !whitespace-normal"
                  onClick={() =>
                    dispatch({ type: "START_WAIT_TIMER", orderId: order.id })
                  }
                >
                  Bật đồng hồ chờ khách
                </Button>
              )}
            </div>
          </div>
        </Block>
      )}

      <Block title={`Đội ngũ (${crew.length})`} icon={UserRound}>
        <ul className="space-y-2.5">
          {crew.map((c) => {
            const a = order.crew.find((x) => x.staffId === c.id);
            const plate = state.resources.vehicles.find((v) => v.id === a?.vehicleId)?.plateNumber;
            return (
            <li key={c.id} className="flex items-center gap-3">
              <span className="grid size-9 place-items-center rounded-full bg-slate-100 text-xs font-bold text-slate-600">
                {c.name.split(" ").slice(-1)[0]?.[0]}
              </span>
              <div className="min-w-0 flex-1">
                <p className="flex items-center gap-1.5 truncate text-sm font-semibold">
                  {c.name}
                  {order.leaderId === c.id && <Badge tone="brand">Trưởng nhóm</Badge>}
                </p>
                <p className="text-xs text-slate-500">
                  <span className="tabular-nums">{c.code}</span>
                  {a && ` · ${TRIP_ROLE_LABEL[a.role]}`}
                  {plate && <span className="tabular-nums"> · {plate}</span>}
                </p>
              </div>
              <a
                href={`tel:${c.phone.replace(/\s/g, "")}`}
                className="grid size-9 place-items-center rounded-lg text-slate-400 hover:bg-slate-100"
                aria-label={`Gọi ${c.name}`}
              >
                <Phone className="size-4" />
              </a>
            </li>
            );
          })}
        </ul>
      </Block>

      {settlementSent && live?.settlementSent && (
        <div className="flex items-start gap-3 rounded-2xl bg-sky-50 p-4 text-sm text-sky-900">
          <CheckCircle2 className="mt-0.5 size-5 shrink-0 text-sky-600" />
          <p>
            <span className="font-semibold">Đã gửi quyết toán, chờ khách xác nhận</span> (báo giá v{live.settlementSent.version} ·{" "}
            <span className="tabular-nums">{formatVND(live.settlementSent.finalAmount)}</span>). Khách từ chối thì sửa lại và gửi lại.
          </p>
        </div>
      )}
      {/* Primary progress action */}
      {active && next && (
        <StickyActionBar className="md:!sticky md:bottom-4">
          <button
            type="button"
            disabled={paused || blocked}
            onClick={advance}
            className={cx(
              "flex h-14 w-full items-center justify-center gap-2.5 rounded-xl text-base font-bold transition-all active:scale-[0.98]",
              blocked
                ? "cursor-not-allowed border-2 border-dashed border-rose-300 bg-rose-50 text-rose-500"
                : "bg-brand text-white shadow-lg shadow-brand/25 disabled:bg-slate-200 disabled:text-slate-400 disabled:shadow-none",
            )}
          >
            {blocked ? (
              <Lock className="size-5" />
            ) : (
              <NextIcon className="size-5" />
            )}
            {blocked
              ? nextLocked
                ? revisionPending
                  ? "Khóa: chờ khách xác nhận phát sinh"
                  : "Khóa: chờ xử lý phát sinh"
                : materialBlock
                  ? "Khóa: chờ kho xuất vật tư"
                  : "Khóa: chờ xe thay thế"
              : receivingStep && receipt.shortage
                ? "Nhận vật tư (nhận thiếu)"
                : settlementSent
                  ? "Gửi lại quyết toán"
                  : live && next.stage === "HANDED_OVER"
                    ? "Bàn giao & gửi quyết toán"
                    : next.label}
          </button>
        </StickyActionBar>
      )}
      {/* Sau bàn giao: đội xe khai số vật tư đã dùng ở phiếu bên trên rồi mang dụng cụ & vật tư dư về kho — kho kiểm nhận trả để quyết toán. */}
      {needsToolReturn(order) && (
        <div className="flex items-start gap-3 rounded-2xl bg-amber-50 p-4 text-sm text-amber-900">
          <Warehouse className="mt-0.5 size-5 shrink-0 text-amber-600" />
          <p>
            <span className="font-semibold">Chưa quyết toán vật tư.</span> Khai số đã dùng trên phiếu vật tư, mang dụng cụ & vật tư dư về kho để thủ kho kiểm nhận.
          </p>
        </div>
      )}
      {!active && !needsToolReturn(order) && (
        <div className="flex items-center gap-3 rounded-2xl bg-emerald-50 p-4 text-sm font-semibold text-emerald-700">
          <CheckCircle2 className="size-5" />{" "}
          {FIELD_STAGE_LABEL[order.fieldStage]} — lệnh đã kết thúc.
        </div>
      )}
      {pickupOpen && (
        <PickupModal
          order={order}
          onClose={() => setPickupOpen(null)}
          onSaved={pickupOpen === "advance" ? () => dispatch({ type: "ADVANCE_FIELD_STAGE", orderId: order.id, stage: "MOVING" }) : undefined}
        />
      )}
      {handoverOpen && <HandoverModal order={order} onClose={() => setHandoverOpen(false)} />}
      <Modal
        open={incidentOpen}
        onClose={() => setIncidentOpen(false)}
        tone="danger"
        title="Báo sự cố xe"
        footer={
          <>
            <Button variant="secondary" onClick={() => setIncidentOpen(false)}>
              Hủy
            </Button>
            <Button variant="danger" icon={Siren} onClick={sendIncident}>
              Gửi Điều phối
            </Button>
          </>
        }
      >
        <div className="space-y-3">
          <Field label="Xe bị gì *">
            <Select value={incidentKind} onChange={(e) => setIncidentKind(e.target.value as VehicleIncidentKind)} className="text-base sm:text-sm">
              {(Object.keys(VEHICLE_INCIDENT_KINDS) as VehicleIncidentKind[]).map((k) => (
                <option key={k} value={k}>
                  {VEHICLE_INCIDENT_KINDS[k]}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Mô tả *" error={incidentErr ? "Mô tả tình trạng xe, vị trí và đồ đạc" : null}>
            <textarea
              value={incidentNote}
              onChange={(e) => setIncidentNote(e.target.value)}
              rows={4}
              placeholder="VD: Xe nổ lốp sau trên cầu Sài Gòn, đã tấp vào lề. Đồ đạc an toàn, cần xe thay thế."
              className={cx(
                "w-full rounded-xl border p-3 text-base focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none sm:text-sm",
                incidentErr ? "border-rose-400" : "border-slate-200",
              )}
            />
          </Field>
        </div>
      </Modal>
    </div>
  );
};
