import { useState } from 'react';
import { Check, Copy, IdCard, Loader2, Mail, Pencil, Power, UserPlus, Users } from 'lucide-react';
import {
  Alert,
  Badge,
  Button,
  Card,
  cx,
  EmptyState,
  Field,
  Input,
  Modal,
  PageHeader,
  Select,
  Stat,
  Tabs,
} from '@/components/ui';
import {
  applyDraft,
  LicenseCell,
  StaffProfileFields,
  type StaffProfileDraft,
  StaffProfileModal,
  StaffSkillsCell,
} from '@/features/admin/components/StaffProfile';
import { EMAIL_REGEX, ROLE_LABEL } from '@/features/admin/constants';
import { isEmployee, useUserAdmin } from '@/features/admin/useUserAdmin';
import { errorMessage } from '@/services/httpClient';
import { licenseExpiringSoon, nextStaffCode, validateStaffProfile, WORK_STATUS_META } from '@/services/staff';
import { useApp } from '@/services/store/AppStore';
import type { StaffMember, StaffWorkStatus, UserAccount, UserRole } from '@/types';

const todayISO = () => new Date().toISOString().slice(0, 10);

const emptyProfile = (code: string): StaffProfileDraft => ({ code, skills: ['LOAD'], licenseClass: '', licenseExpiresAt: '', status: 'ACTIVE' });

const HIRE_DATE = { label: 'Ngày vào làm', hint: 'Vào làm giữa tháng thì lương tháng đó tính theo ngày công.' };

const LIVE_STATUSES: StaffWorkStatus[] = ['ACTIVE', 'RESIGNED'];

/** Hiện liên kết đặt mật khẩu khi máy chủ chưa gửi được thư. */
const SetupLinkModal = ({ email, link, onClose }: { email: string; link: string; onClose: () => void }) => {
  const [copied, setCopied] = useState(false);
  return (
    <Modal open onClose={onClose} title="Gửi liên kết này cho người dùng" footer={<Button onClick={onClose}>Xong</Button>}>
      <p>
        Máy chủ chưa cấu hình gửi email nên bạn cần tự gửi liên kết đặt mật khẩu cho <b>{email}</b>. Liên kết dùng một lần, hiệu lực 72 giờ và chỉ hiện ở đây.
      </p>
      <div className="mt-3 flex gap-2">
        <Input readOnly value={link} onFocus={(e) => e.target.select()} aria-label="Liên kết đặt mật khẩu" />
        <Button
          variant="secondary"
          icon={copied ? Check : Copy}
          onClick={() => {
            void navigator.clipboard.writeText(link).then(() => setCopied(true));
          }}
        >
          {copied ? 'Đã chép' : 'Chép'}
        </Button>
      </div>
    </Modal>
  );
};

/** Sửa họ tên, số điện thoại của một tài khoản. */
const EditInfoModal = ({ user, onSave, onClose }: { user: UserAccount; onSave: (name: string, phone: string, hireDate: string) => Promise<void>; onClose: () => void }) => {
  const [name, setName] = useState(user.name);
  const [phone, setPhone] = useState(user.phone);
  const [hireDate, setHireDate] = useState(user.hireDate ?? '');
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  return (
    <Modal
      open
      onClose={onClose}
      title={`Sửa thông tin — ${user.email}`}
      footer={
        <>
          <Button variant="secondary" onClick={onClose}>Hủy</Button>
          <Button
            disabled={!name.trim() || saving}
            onClick={() => {
              setSaving(true);
              setError(null);
              onSave(name.trim(), phone.trim(), hireDate)
                .catch((e: unknown) => setError(errorMessage(e)))
                .finally(() => setSaving(false));
            }}
          >
            {saving ? 'Đang lưu…' : 'Lưu'}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <Field label="Họ và tên"><Input value={name} onChange={(e) => setName(e.target.value)} /></Field>
        <Field label="Số điện thoại"><Input inputMode="tel" value={phone} onChange={(e) => setPhone(e.target.value)} /></Field>
        {isEmployee(user.role) && (
          <Field label={HIRE_DATE.label} hint={HIRE_DATE.hint}><Input type="date" value={hireDate} onChange={(e) => setHireDate(e.target.value)} /></Field>
        )}
        {error && <Alert tone="danger" title={error} />}
      </div>
    </Modal>
  );
};

type Confirm = { kind: 'role'; user: UserAccount; role: UserRole } | { kind: 'lock'; user: UserAccount };

export const UsersModule = ({ query }: { query: string }) => {
  const { dispatch } = useApp();
  const admin = useUserAdmin();
  const { live, users, staff, staffCodes } = admin;
  const [adding, setAdding] = useState(false);
  const [draft, setDraft] = useState({ name: '', email: '', phone: '', role: 'STAFF' as UserRole, hireDate: todayISO() });
  const [profileDraft, setProfileDraft] = useState<StaffProfileDraft>(() => emptyProfile(nextStaffCode(staffCodes)));
  const [editing, setEditing] = useState<string | null>(null);
  const [editingInfo, setEditingInfo] = useState<UserAccount | null>(null);
  const [confirm, setConfirm] = useState<Confirm | null>(null);
  const [link, setLink] = useState<{ email: string; link: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [tab, setTab] = useState<'accounts' | 'staff'>('accounts');

  const ok = (message: string) => dispatch({ type: 'PUSH_TOAST', tone: 'success', message });
  const run = async (job: () => Promise<void>, onError: (m: string) => void) => {
    setBusy(true);
    try {
      await job();
    } catch (e) {
      onError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  };
  const toastError = (message: string) => dispatch({ type: 'PUSH_TOAST', tone: 'danger', message });
  const isSelf = (u: UserAccount) => admin.selfEmail?.toLowerCase() === u.email.toLowerCase();
  const hit = (...fields: string[]) => !query.trim() || fields.join(' ').toLowerCase().includes(query.trim().toLowerCase());
  const list = users.filter((u) => hit(u.name, u.email, u.phone));
  const STATUS_RANK = { ACTIVE: 0, ON_LEAVE: 1, RESIGNED: 2 } as const;
  const staffList = staff
    .filter((s) => hit(s.name, s.code, s.phone))
    .sort((a, b) => STATUS_RANK[a.status] - STATUS_RANK[b.status] || a.code.localeCompare(b.code));
  const dup = users.some((u) => u.email.toLowerCase() === draft.email.trim().toLowerCase());
  const emailError = !draft.email ? null : !EMAIL_REGEX.test(draft.email.trim()) ? 'Email không hợp lệ' : dup ? 'Email này đã được sử dụng' : null;

  // Tài khoản STAFF tạo kèm hồ sơ nhân viên → có ngay trong danh sách gán đội.
  const newProfile: StaffMember = applyDraft(
    { id: '', code: '', name: draft.name.trim(), phone: draft.phone.trim(), userId: null, skills: [], license: null, status: 'ACTIVE' },
    profileDraft,
  );
  const codeTaken = staffCodes.includes(newProfile.code) ? `Mã ${newProfile.code} đã được dùng.` : null;
  const profileError = draft.role === 'STAFF' ? (validateStaffProfile({ ...newProfile, name: draft.name.trim() || '—' }, staff) ?? codeTaken) : null;
  const valid = !!draft.name.trim() && EMAIL_REGEX.test(draft.email.trim()) && !dup && !profileError;

  const today = todayISO();
  const activeStaff = staff.filter((s) => s.status === 'ACTIVE');
  const licenseAlerts = activeStaff.filter((s) => s.license && (s.license.expiresAt < today || licenseExpiringSoon(s, today)));
  const editingStaff = staff.find((s) => s.id === editing);

  const openAdd = () => {
    setFormError(null);
    setDraft({ name: '', email: '', phone: '', role: 'STAFF', hireDate: todayISO() });
    setProfileDraft(emptyProfile(nextStaffCode(staffCodes)));
    setAdding(true);
  };

  const create = () => {
    if (!valid) return;
    setFormError(null);
    void run(async () => {
      const email = draft.email.trim();
      const r = await admin.create({ name: draft.name.trim(), email, phone: draft.phone.trim(), role: draft.role, profile: draft.role === 'STAFF' ? newProfile : null, hireDate: isEmployee(draft.role) ? draft.hireDate : undefined });
      ok(r.message);
      setAdding(false);
      if (r.setupLink) setLink({ email, link: r.setupLink });
    }, setFormError);
  };

  const applyConfirm = () => {
    if (!confirm) return;
    void run(async () => {
      if (confirm.kind === 'lock') {
        ok(await admin.toggleLock(confirm.user));
      } else {
        const r = await admin.changeRole(confirm.user, confirm.role);
        ok(r.message);
        if (r.openProfileOf) setEditing(r.openProfileOf);
      }
      setConfirm(null);
    }, setFormError);
  };
  const ask = (c: Confirm) => {
    setFormError(null);
    setConfirm(c);
  };

  const sendLink = (u: UserAccount) =>
    void run(async () => {
      const r = await admin.sendPasswordLink(u);
      ok(r.message);
      if (r.setupLink) setLink({ email: u.email, link: r.setupLink });
    }, toastError);

  if (admin.loading) return <p className="flex items-center gap-2 text-sm text-slate-500"><Loader2 className="size-4 animate-spin" /> Đang tải tài khoản…</p>;
  if (admin.error) {
    return (
      <Alert tone="danger" title="Không tải được danh sách tài khoản" action={<Button size="sm" variant="secondary" onClick={admin.reload}>Thử lại</Button>}>
        {errorMessage(admin.error)}
      </Alert>
    );
  }

  return (
    <>
      <PageHeader eyebrow="Hệ thống" title="Tài khoản & phân quyền" actions={<Button icon={UserPlus} onClick={openAdd}>Tạo tài khoản</Button>} />
      <div className="mb-4 grid grid-cols-2 gap-4 xl:grid-cols-4">
        <Stat label="Tổng tài khoản" value={users.length} icon={Users} />
        <Stat label="Nhân viên đang làm" value={activeStaff.length} icon={IdCard} tone="info" hint={`${activeStaff.filter((s) => s.skills.includes('DRIVE')).length} lái xe · ${activeStaff.filter((s) => s.skills.includes('LOAD')).length} bốc xếp`} />
        <Stat
          label="Bằng lái cần gia hạn"
          value={licenseAlerts.length}
          icon={IdCard}
          tone={licenseAlerts.length ? 'warning' : 'success'}
          hint={licenseAlerts.map((s) => s.name).join(', ') || 'Không có bằng sắp hết hạn trong 30 ngày'}
        />
        <Stat label="Đang bị khóa" value={users.filter((u) => u.locked).length} icon={Power} tone="danger" hint={`${users.filter((u) => !u.emailVerified).length} chưa xác thực email`} />
      </div>
      <Tabs
        className="mb-4"
        value={tab}
        onChange={setTab}
        tabs={[
          { id: 'accounts', label: `Tài khoản (${users.length})` },
          { id: 'staff', label: `Nhân sự vận hành (${staff.filter((s) => s.status !== 'RESIGNED').length})` },
        ]}
      />

      {tab === 'accounts' && (
        <Card padded={false}>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[760px] text-sm">
              <thead>
                <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <th className="px-6 py-3">Người dùng</th>
                  <th className="px-3 py-3">Vai trò</th>
                  <th className="px-3 py-3">Trạng thái</th>
                  <th className="px-6 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {list.length === 0 && <tr><td colSpan={4} className="p-6"><EmptyState icon={Users} title="Không tìm thấy người dùng" /></td></tr>}
                {list.map((u) => (
                  <tr key={u.id} className={cx(u.locked && 'bg-slate-50/60 text-slate-500')}>
                    <td className="px-6 py-3">
                      <p className="font-semibold text-slate-900">{u.name}</p>
                      <p className="text-xs whitespace-nowrap text-slate-500">{u.staffCode && <span className="tabular-nums">{u.staffCode} · </span>}{u.email}{u.phone && <> · <span className="tabular-nums">{u.phone}</span></>}</p>
                    </td>
                    <td className="px-3 py-3">
                      <select
                        value={u.role}
                        disabled={isSelf(u)}
                        title={isSelf(u) ? 'Không tự đổi vai trò của chính mình' : undefined}
                        onChange={(e) => ask({ kind: 'role', user: u, role: e.target.value as UserRole })}
                        aria-label={`Vai trò của ${u.name}`}
                        className="h-9 w-40 rounded-lg border border-slate-200 bg-white px-2.5 text-sm text-slate-800 focus:border-brand focus:ring-4 focus:ring-brand/10 focus:outline-none disabled:bg-slate-50 disabled:text-slate-500"
                      >
                        {(Object.keys(ROLE_LABEL) as UserRole[]).map((r) => <option key={r} value={r}>{ROLE_LABEL[r]}</option>)}
                      </select>
                    </td>
                    <td className="px-3 py-3">
                      {/* Một trạng thái duy nhất, ưu tiên điều cần xử lý. */}
                      {u.locked ? <Badge tone="danger" dot>Đã khóa</Badge> : !u.emailVerified ? <Badge tone="warning" dot>Chưa xác thực email</Badge> : <Badge tone="success" dot>Hoạt động</Badge>}
                    </td>
                    <td className="px-6 py-3">
                      <div className="flex justify-end gap-1">
                        {live && <Button size="sm" variant="ghost" icon={Pencil} onClick={() => setEditingInfo(u)}>Sửa</Button>}
                        {!u.locked && (live ? !isSelf(u) : !u.emailVerified) && (
                          <Button size="sm" variant="ghost" icon={Mail} disabled={busy} onClick={() => sendLink(u)}>{live ? 'Gửi link mật khẩu' : 'Gửi lại'}</Button>
                        )}
                        {!isSelf(u) && <Button size="sm" variant="ghost" icon={Power} onClick={() => ask({ kind: 'lock', user: u })}>{u.locked ? 'Mở khóa' : 'Khóa'}</Button>}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      {tab === 'staff' && (
        <Card padded={false}>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[820px] text-sm">
              <thead>
                <tr className="border-b border-slate-100 bg-slate-50/60 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <th className="px-6 py-3">Nhân viên</th>
                  <th className="px-3 py-3">Kỹ năng</th>
                  <th className="px-3 py-3">Bằng lái</th>
                  <th className="px-3 py-3">Tình trạng</th>
                  <th className="px-6 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {staffList.length === 0 && <tr><td colSpan={5} className="p-6"><EmptyState icon={IdCard} title="Không tìm thấy nhân viên" /></td></tr>}
                {staffList.map((s) => (
                  <tr key={s.id} className={cx(s.status !== 'ACTIVE' && 'text-slate-500')}>
                    <td className="px-6 py-3">
                      <p className="font-semibold text-slate-900">{s.name}</p>
                      <p className="text-xs text-slate-500 tabular-nums">{s.code} · {s.phone}</p>
                    </td>
                    <td className="px-3 py-3"><StaffSkillsCell staff={s} /></td>
                    <td className="px-3 py-3 whitespace-nowrap"><LicenseCell staff={s} /></td>
                    <td className="px-3 py-3"><Badge tone={WORK_STATUS_META[s.status].tone} dot>{WORK_STATUS_META[s.status].label}</Badge></td>
                    <td className="px-6 py-3 text-right">
                      <Button size="sm" variant="ghost" icon={Pencil} onClick={() => setEditing(s.id)}>Sửa hồ sơ</Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}
      <Alert tone="info" className="mt-4">Mật khẩu được mã hóa phía máy chủ — giao diện này không bao giờ hiển thị mật khẩu. Tài khoản mới nhận email đặt mật khẩu lần đầu.</Alert>

      <Modal
        open={adding}
        onClose={() => setAdding(false)}
        title="Tạo tài khoản"
        size={draft.role === 'STAFF' ? 'lg' : 'md'}
        footer={<><Button variant="secondary" onClick={() => setAdding(false)}>Hủy</Button><Button disabled={!valid || busy} onClick={create}>{busy ? 'Đang tạo…' : 'Tạo'}</Button></>}
      >
        <div className="space-y-4">
          <Field label="Họ và tên"><Input value={draft.name} onChange={(e) => setDraft({ ...draft, name: e.target.value })} /></Field>
          <Field label="Email" error={emailError}><Input type="email" value={draft.email} onChange={(e) => setDraft({ ...draft, email: e.target.value })} invalid={!!emailError} /></Field>
          <div className="grid grid-cols-2 gap-3">
            <Field label="Số điện thoại"><Input value={draft.phone} onChange={(e) => setDraft({ ...draft, phone: e.target.value })} /></Field>
            <Field label="Vai trò">
              <Select value={draft.role} onChange={(e) => setDraft({ ...draft, role: e.target.value as UserRole })}>
                {(Object.keys(ROLE_LABEL) as UserRole[]).map((r) => <option key={r} value={r}>{ROLE_LABEL[r]}</option>)}
              </Select>
            </Field>
          </div>
          {live && isEmployee(draft.role) && (
            <Field label={HIRE_DATE.label} hint={HIRE_DATE.hint}><Input type="date" value={draft.hireDate} onChange={(e) => setDraft({ ...draft, hireDate: e.target.value })} /></Field>
          )}
          {formError && <Alert tone="danger" title={formError} />}
          {draft.role === 'STAFF' && (
            <div className="rounded-xl border border-slate-200 p-4">
              <p className="mb-3 text-sm font-semibold text-slate-800">Hồ sơ nhân viên</p>
              <StaffProfileFields value={profileDraft} onChange={setProfileDraft} showStatus={false} />
              {profileError && draft.name.trim() && <Alert tone="warning" className="mt-3">{profileError}</Alert>}
            </div>
          )}
        </div>
      </Modal>

      {editingStaff && (
        <StaffProfileModal
          key={editingStaff.id}
          staff={editingStaff}
          all={staff}
          statuses={live ? LIVE_STATUSES : undefined}
          onSave={async (next) => {
            ok(await admin.saveProfile(next));
            setEditing(null);
          }}
          onClose={() => setEditing(null)}
        />
      )}
      {editingInfo && (
        <EditInfoModal
          user={editingInfo}
          onSave={async (name, phone, hireDate) => {
            ok(await admin.saveInfo(editingInfo, name, phone, hireDate));
            setEditingInfo(null);
          }}
          onClose={() => setEditingInfo(null)}
        />
      )}
      {link && <SetupLinkModal email={link.email} link={link.link} onClose={() => setLink(null)} />}
      {confirm && (
        <Modal
          open
          onClose={() => setConfirm(null)}
          tone="warning"
          title={confirm.kind === 'role' ? `Đổi vai trò của ${confirm.user.name}?` : `${confirm.user.locked ? 'Mở khóa' : 'Khóa'} tài khoản ${confirm.user.name}?`}
          footer={<><Button variant="secondary" onClick={() => setConfirm(null)}>Hủy</Button><Button disabled={busy} onClick={applyConfirm}>{busy ? 'Đang lưu…' : 'Đồng ý'}</Button></>}
        >
          <p>
            {confirm.kind === 'role'
              ? `${ROLE_LABEL[confirm.user.role]} → ${ROLE_LABEL[confirm.role]}. Người này phải đăng nhập lại.${isEmployee(confirm.user.role) && !isEmployee(confirm.role) ? ' Hồ sơ nhân viên chuyển sang nghỉ việc.' : ''}`
              : confirm.user.locked
                ? 'Người này đăng nhập lại được ngay.'
                : 'Người này bị đăng xuất và không đăng nhập được cho tới khi mở khóa.'}
          </p>
          {formError && <Alert tone="danger" className="mt-3" title={formError} />}
        </Modal>
      )}
    </>
  );
};
