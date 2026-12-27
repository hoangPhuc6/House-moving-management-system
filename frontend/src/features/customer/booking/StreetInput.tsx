import { type KeyboardEvent, useId, useMemo, useRef, useState } from 'react';
import { Home, Loader2, MapPin, MapPinCheck } from 'lucide-react';
import { cx, Field, Input } from '@/components/ui';
import { placeApi } from '@/features/customer/services/placeApi';
import { useApiQuery, useDebounced } from '@/hooks/useApiQuery';
import type { AddressDetail } from '@/types';
import { HCM } from './constants';
import { wardOfCommune } from './geo';

const MIN_LENGTH = 3;

/**
 * Ô số nhà, tên đường có gợi ý từ bản đồ. Chọn một gợi ý thì điền luôn phường và tọa độ của địa chỉ đó.
 * Không chọn, hoặc bản đồ không trả lời, thì khách vẫn tự nhập như thường và km tính theo tâm phường.
 */
export const StreetInput = ({
  label,
  placeholder,
  error,
  value,
  onChange,
}: {
  label: string;
  placeholder: string;
  error: string | null;
  value: AddressDetail;
  onChange: (patch: Partial<AddressDetail>) => void;
}) => {
  const listId = useId();
  // Chữ khách đang gõ; null khi không cần gợi ý (chưa gõ, đã chọn, đã rời ô)
  const [typed, setTyped] = useState<string | null>(null);
  const [active, setActive] = useState(-1);
  const [locating, setLocating] = useState(false);
  // Tăng mỗi khi khách gõ hoặc chọn, để bỏ tọa độ trả về trễ của lựa chọn cũ
  const turn = useRef(0);

  const query = useDebounced((typed ?? '').trim(), 400);
  const enabled = typed !== null && query === typed.trim() && query.length >= MIN_LENGTH;
  const search = useApiQuery((s) => placeApi.suggest(query, s), [query], enabled);
  const options = useMemo(
    () =>
      (search.data ?? [])
        .flatMap((p) => {
          const ward = wardOfCommune(p.commune);
          return ward ? [{ ...p, ward }] : [];
        })
        // Phường khách đã chọn lên trước
        .sort((a, b) => Number(b.ward === value.ward) - Number(a.ward === value.ward))
        .slice(0, 6),
    [search.data, value.ward],
  );
  const open = enabled && !search.loading && !search.error && options.length > 0;

  const type = (street: string) => {
    turn.current += 1;
    setLocating(false);
    setActive(-1);
    setTyped(street);
    onChange({ street });
  };

  const choose = async (o: (typeof options)[number]) => {
    const mine = ++turn.current;
    const picked = { province: HCM, ward: o.ward, street: o.street };
    setTyped(null);
    setActive(-1);
    setLocating(true);
    // Chờ có tọa độ rồi mới điền, để chỉ phải tính km một lần. Không lấy được thì km tính theo tâm phường.
    const point = await placeApi.locate(o.placeId).then(({ lat, lng }) => ({ lat, lng }), () => undefined);
    if (turn.current !== mine) return;
    setLocating(false);
    onChange({ ...picked, point });
  };

  const onKeyDown = (e: KeyboardEvent<HTMLInputElement>) => {
    if (!open) return;
    if (e.key === 'ArrowDown' || e.key === 'ArrowUp') {
      e.preventDefault();
      const step = e.key === 'ArrowDown' ? 1 : -1;
      setActive((i) => (i < 0 && step < 0 ? options.length - 1 : (i + step + options.length) % options.length));
    } else if (e.key === 'Enter' && options[active]) {
      e.preventDefault();
      void choose(options[active]);
    } else if (e.key === 'Escape') {
      setTyped(null);
    }
  };

  const busy = locating || (enabled && search.loading);

  return (
    <div className="relative">
      <Field
        label={label}
        error={error}
        hint={
          value.point ? (
            <span className="inline-flex items-center gap-1 font-medium text-emerald-700">
              <MapPinCheck className="size-3.5" /> Đã định vị đúng địa chỉ này
            </span>
          ) : (
            'Gõ số nhà, tên đường rồi chọn trong danh sách gợi ý để tính đúng quãng đường'
          )
        }
      >
        <div className="relative">
          <Home className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-slate-400" />
          <Input
            role="combobox"
            aria-expanded={open}
            aria-controls={listId}
            aria-autocomplete="list"
            aria-activedescendant={open && active >= 0 ? `${listId}-${active}` : undefined}
            invalid={Boolean(error)}
            value={value.street}
            onChange={(e) => type(e.target.value)}
            onKeyDown={onKeyDown}
            onBlur={() => setTyped(null)}
            placeholder={placeholder}
            className="pr-10 pl-10 text-base sm:text-sm"
            autoComplete="off"
          />
          {busy && <Loader2 className="absolute top-1/2 right-3.5 size-4 -translate-y-1/2 animate-spin text-slate-400" />}
        </div>
      </Field>
      {open && (
        <ul
          id={listId}
          role="listbox"
          aria-label="Địa chỉ gợi ý"
          className="absolute top-[72px] right-0 left-0 z-20 max-h-72 overflow-y-auto rounded-xl border border-slate-200 bg-white py-1 shadow-lg"
        >
          {options.map((o, i) => (
            <li
              key={o.placeId}
              id={`${listId}-${i}`}
              role="option"
              aria-selected={i === active}
              // Giữ con trỏ trong ô để onBlur không đóng danh sách trước khi bấm xong
              onMouseDown={(e) => e.preventDefault()}
              onClick={() => void choose(o)}
              onMouseEnter={() => setActive(i)}
              className={cx('flex cursor-pointer items-start gap-2.5 px-3.5 py-2.5 text-sm', i === active && 'bg-orange-50')}
            >
              <MapPin className="mt-0.5 size-4 shrink-0 text-slate-400" />
              <span className="min-w-0">
                <span className="block font-semibold text-slate-900">{o.street}</span>
                <span className="block text-xs text-slate-500">{o.ward}, {HCM}</span>
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
};
