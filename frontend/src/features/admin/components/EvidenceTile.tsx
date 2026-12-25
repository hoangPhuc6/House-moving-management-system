import { useState } from 'react';
import { Camera, Play } from 'lucide-react';
import { cx } from '@/components/ui';
import type { EvidenceMedia } from '@/types';

export const EvidenceTile = ({ m }: { m: EvidenceMedia }) => {
  // Đường dẫn có hạn: hết hạn thì quay về khung mặc định thay vì ảnh vỡ
  const [brokenUrl, setBrokenUrl] = useState<string | null>(null);
  const url = m.url === brokenUrl ? null : m.url;
  return (
    <figure className="overflow-hidden rounded-xl border border-slate-200 bg-white">
      <div
        className={cx(
          "relative grid aspect-[4/3] place-items-center",
          m.tone === "danger"
            ? "bg-gradient-to-br from-rose-100 to-rose-200"
            : m.tone === "warning"
              ? "bg-gradient-to-br from-amber-100 to-amber-200"
              : "bg-gradient-to-br from-slate-100 to-slate-200",
        )}
      >
        {url ? (
          m.kind === "VIDEO" ? (
            <video
              src={url}
              controls
              preload="metadata"
              onError={() => setBrokenUrl(url)}
              className="absolute inset-0 size-full object-cover"
            />
          ) : (
            <a href={url} target="_blank" rel="noreferrer" className="absolute inset-0">
              <img src={url} alt={m.caption} loading="lazy" onError={() => setBrokenUrl(url)} className="size-full object-cover" />
            </a>
          )
        ) : m.kind === "VIDEO" ? (
          <span className="grid size-11 place-items-center rounded-full bg-slate-900/80 text-white">
            <Play className="size-5" />
          </span>
        ) : (
          <Camera
            className={cx(
              "size-8",
              m.tone === "danger"
                ? "text-rose-400"
                : m.tone === "warning"
                  ? "text-amber-500"
                  : "text-slate-400",
            )}
          />
        )}
        <span className="pointer-events-none absolute top-2 left-2 rounded bg-slate-900/70 px-1.5 py-0.5 text-[10px] font-semibold text-white">
          {m.kind === "VIDEO" ? "VIDEO" : "ẢNH"}
        </span>
      </div>
      <figcaption className="p-2.5 text-xs font-medium text-slate-700">
        {m.caption}
        <span className="mt-0.5 block font-normal text-slate-500 tabular-nums">{m.takenAt}</span>
      </figcaption>
    </figure>
  );
};
