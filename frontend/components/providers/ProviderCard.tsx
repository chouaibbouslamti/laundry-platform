'use client';

import Link from 'next/link';
import type { ProviderSummary } from '@/lib/api';
import { formatDistance, formatMad, serviceLabel } from '@/lib/providers';

interface ProviderCardProps {
  provider: ProviderSummary;
  highlighted?: boolean;
  showDistance?: boolean;
  compact?: boolean;
  onSelect?: (id: string) => void;
}

function initialsOf(name: string): string {
  const parts = name
    .replace(/[^a-zA-Z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter(Boolean);
  if (parts.length === 0) {
    return 'IL';
  }
  if (parts.length === 1) {
    return parts[0].slice(0, 2).toUpperCase();
  }
  return (parts[0][0] + parts[1][0]).toUpperCase();
}

export default function ProviderCard({
  provider,
  highlighted = false,
  showDistance = false,
  compact = false,
  onSelect,
}: ProviderCardProps) {
  const distance = showDistance ? formatDistance(provider.distanceKm) : null;
  const startingPrice =
    provider.startingPrice !== null
      ? formatMad(provider.startingPrice, provider.currency)
      : null;

  return (
    <article
      id={`provider-card-${provider.id}`}
      onClick={() => onSelect?.(provider.id)}
      className={`rounded-2xl border bg-[#06141d]/75 p-4 shadow-xl shadow-black/30 backdrop-blur-xl transition sm:p-5 ${
        highlighted
          ? 'border-sky-400/70 ring-2 ring-sky-400/25'
          : 'border-white/10 hover:border-white/25'
      }`}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-sky-400/25 to-blue-600/25 text-sm font-bold text-sky-200 ring-1 ring-inset ring-white/10">
            {initialsOf(provider.businessName)}
          </div>
          <div className="min-w-0">
            <h3 className="truncate text-base font-semibold leading-snug text-white">
              {provider.businessName}
            </h3>
            <p className="mt-0.5 flex min-w-0 items-center gap-1 text-xs text-slate-400">
              <span className="shrink-0">{provider.city}</span>
              {provider.addressLine && (
                <>
                  <span aria-hidden="true">·</span>
                  <span className="truncate">{provider.addressLine}</span>
                </>
              )}
            </p>
          </div>
        </div>
        {distance && (
          <span className="shrink-0 rounded-full border border-sky-400/30 bg-sky-400/10 px-2.5 py-1 text-[11px] font-semibold text-sky-200">
            {distance}
          </span>
        )}
      </div>

      {!compact && provider.description && (
        <p className="mt-3 line-clamp-2 text-sm leading-relaxed text-slate-300">
          {provider.description}
        </p>
      )}

      {provider.services.length > 0 && (
        <div className="mt-3 flex flex-wrap gap-1.5">
          {provider.services.map((service) => (
            <span
              key={service.code}
              className="inline-flex items-center gap-1 rounded-full border border-white/10 bg-white/[0.04] px-2.5 py-1 text-[11px] text-slate-200"
            >
              {serviceLabel(service.code, service.name)}
              <span className="font-semibold text-sky-300">
                {formatMad(service.startingPrice, service.currency)}
              </span>
            </span>
          ))}
        </div>
      )}

      <div className="mt-4 flex items-center justify-between gap-3 border-t border-white/5 pt-4">
        {startingPrice ? (
          <p className="text-xs text-slate-300">
            From <span className="text-base font-bold text-white">{startingPrice}</span>
          </p>
        ) : (
          <p className="text-xs text-slate-400">Prices available on request</p>
        )}
        <div className="flex shrink-0 items-center gap-2">
          <Link
            href={`/providers/view/?id=${provider.id}`}
            onClick={(event) => event.stopPropagation()}
            className="inline-flex items-center rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-xs font-semibold text-white transition hover:bg-white/10"
          >
            View profile
          </Link>
          <Link
            href={`/request/?provider=${provider.id}`}
            onClick={(event) => event.stopPropagation()}
            className="inline-flex items-center rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-3.5 py-2 text-xs font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
          >
            Request pickup
          </Link>
        </div>
      </div>
    </article>
  );
}
