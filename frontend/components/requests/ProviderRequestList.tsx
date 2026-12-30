'use client';

import { useCallback, useEffect, useState } from 'react';
import { ApiError, providerQuoteApi, type ClientRequest, type ProviderQuotePayload } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { formatMad, serviceLabel } from '@/lib/providers';

export default function ProviderRequestList() {
  const { token } = useAuth();
  const [requests, setRequests] = useState<ClientRequest[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [offset, setOffset] = useState(0);
  const [hasMore, setHasMore] = useState(false);
  const [quotingId, setQuotingId] = useState<string | null>(null);
  const [quotePrice, setQuotePrice] = useState('');
  const [quoteNote, setQuoteNote] = useState('');
  const [quoteError, setQuoteError] = useState<string | null>(null);
  const [quoteBusy, setQuoteBusy] = useState(false);

  const loadRequests = useCallback(async (page = 0) => {
    if (!token) return;
    try {
      setLoading(page === 0);
      setError(null);
      const data = await providerQuoteApi.nearby(token, undefined, undefined, 10, page * 10);
      setRequests((prev) => (page === 0 ? data : [...prev, ...data]));
      setHasMore(data.length === 10);
      setOffset(page + 1);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not load requests.');
    } finally {
      setLoading(false);
    }
  }, [token]);

  useEffect(() => {
    loadRequests(0);
  }, [loadRequests]);

  function handleQuote(request: ClientRequest) {
    setQuotingId(request.id);
    setQuotePrice('');
    setQuoteNote('');
    setQuoteError(null);
  }

  async function submitQuote(request: ClientRequest) {
    if (!token || quoteBusy) return;
    const price = parseFloat(quotePrice.replace(',', '.'));
    if (isNaN(price) || price < 0) {
      setQuoteError('Enter a valid price');
      return;
    }
    setQuoteBusy(true);
    setQuoteError(null);
    try {
      const payload: ProviderQuotePayload = {
        quotedPrice: price,
        quotedCurrency: 'MAD',
        note: quoteNote.trim() || undefined,
      };
      await providerQuoteApi.quote(request.id, payload, token);
      setQuotingId(null);
      loadRequests(0);
    } catch (err) {
      setQuoteError(err instanceof ApiError ? err.message : 'Could not send quote.');
    } finally {
      setQuoteBusy(false);
    }
  }

  return (
    <section className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <h2 className="text-lg font-semibold text-white">Open requests near you</h2>
        <span className="rounded-full border border-white/10 bg-white/[0.04] px-2.5 py-0.5 text-xs text-slate-300">
          {requests.length} {requests.length === 1 ? 'request' : 'requests'}
        </span>
      </div>

      {loading && requests.length === 0 && (
        <div className="h-48 animate-pulse rounded-3xl border border-white/10 bg-[#06141d]/50" />
      )}

      {!loading && error && requests.length === 0 && (
        <div
          role="alert"
          className="rounded-3xl border border-rose-400/30 bg-rose-500/10 p-5 text-sm text-rose-200"
        >
          <p className="font-medium">{error}</p>
          <button
            type="button"
            onClick={() => loadRequests(0)}
            className="mt-3 rounded-xl bg-white/10 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-white/15"
          >
            Try again
          </button>
        </div>
      )}

      {!loading && !error && requests.length === 0 && (
        <div className="rounded-3xl border border-dashed border-white/15 bg-[#06141d]/50 px-6 py-12 text-center backdrop-blur-xl">
          <h3 className="text-base font-semibold text-white">No open requests nearby</h3>
          <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-300">
            When clients post requests in your area, they&apos;ll appear here. Enable location to see
            distance.
          </p>
        </div>
      )}

      <div className="space-y-3">
        {requests.map((req) => (
          <RequestCard
            key={req.id}
            request={req}
            isQuoting={quotingId === req.id}
            quotePrice={quotePrice}
            setQuotePrice={setQuotePrice}
            quoteNote={quoteNote}
            setQuoteNote={setQuoteNote}
            quoteError={quoteError}
            quoteBusy={quoteBusy}
            onQuote={() => handleQuote(req)}
            onSubmitQuote={() => submitQuote(req)}
            onCancelQuote={() => setQuotingId(null)}
          />
        ))}
      </div>

      {hasMore && (
        <div className="flex justify-center pt-2">
          <button
            type="button"
            onClick={() => loadRequests(offset)}
            disabled={loading}
            className="rounded-xl border border-white/10 bg-white/5 px-5 py-2.5 text-sm font-semibold text-white transition hover:bg-white/10 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {loading ? 'Loading…' : 'Load more'}
          </button>
        </div>
      )}
    </section>
  );
}

interface RequestCardProps {
  request: ClientRequest;
  isQuoting: boolean;
  quotePrice: string;
  setQuotePrice: (v: string) => void;
  quoteNote: string;
  setQuoteNote: (v: string) => void;
  quoteError: string | null;
  quoteBusy: boolean;
  onQuote: () => void;
  onSubmitQuote: () => void;
  onCancelQuote: () => void;
}

function RequestCard({
  request,
  isQuoting,
  quotePrice,
  setQuotePrice,
  quoteNote,
  setQuoteNote,
  quoteError,
  quoteBusy,
  onQuote,
  onSubmitQuote,
  onCancelQuote,
}: RequestCardProps) {
  const serviceLabelText = serviceLabel(request.serviceCode);
  const unitLabel = request.unit === 'KG' ? 'per kg' : 'per piece';

  if (isQuoting) {
    return (
      <div className="rounded-2xl border border-sky-400/30 bg-sky-400/5 p-4">
        <div className="mb-3 flex items-center gap-2 text-sm">
          <span className="text-sky-200">{serviceLabelText}</span>
          <span className="text-slate-400">{request.itemCount} {unitLabel}</span>
          <span className="text-sky-200">Client budget: {formatMad(request.budgetPrice, request.budgetCurrency)}/{unitLabel}</span>
        </div>
        <div className="grid gap-3 sm:grid-cols-2">
          <div>
            <label htmlFor={`quote-price-${request.id}`} className={LABEL_CLASS}>
              Your price per {request.unit === 'KG' ? 'kg' : 'piece'} (MAD)
            </label>
            <input
              id={`quote-price-${request.id}`}
              type="number"
              inputMode="decimal"
              min="0"
              step="0.01"
              max="100000"
              value={quotePrice}
              onChange={(e) => setQuotePrice(e.target.value)}
              placeholder="e.g. 25"
              className={FIELD_CLASS}
              autoFocus
            />
          </div>
          <div>
            <label htmlFor={`quote-note-${request.id}`} className={LABEL_CLASS}>
              Note (optional)
            </label>
            <input
              id={`quote-note-${request.id}`}
              type="text"
              value={quoteNote}
              onChange={(e) => setQuoteNote(e.target.value)}
              maxLength={200}
              placeholder="e.g. Includes fabric softener"
              className={FIELD_CLASS}
            />
          </div>
        </div>
        {quoteError && <p className="mt-2 text-xs text-rose-300">{quoteError}</p>}
        <div className="mt-3 flex gap-2">
          <button
            type="button"
            onClick={onSubmitQuote}
            disabled={quoteBusy}
            className="flex-1 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-3 py-2 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500 disabled:cursor-not-allowed disabled:opacity-60"
          >
            {quoteBusy ? 'Sending…' : 'Send quote'}
          </button>
          <button
            type="button"
            onClick={onCancelQuote}
            className="flex-1 rounded-xl border border-white/10 bg-white/5 px-3 py-2 text-sm font-medium text-white transition hover:bg-white/10"
          >
            Cancel
          </button>
        </div>
      </div>
    );
  }

  return (
    <article className="rounded-2xl border border-white/10 bg-[#06141d]/75 p-4 shadow-xl shadow-black/30 backdrop-blur-xl transition hover:border-white/20">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-2">
            <span className="inline-flex items-center gap-1.5 rounded-xl border border-sky-400/20 bg-sky-400/[0.07] px-3 py-1.5 text-xs text-slate-100">
              <span>{serviceLabelText}</span>
              <span className="font-semibold text-sky-200">
                {formatMad(request.budgetPrice, request.budgetCurrency)}
              </span>
              <span className="text-[11px] text-slate-400">{unitLabel}</span>
            </span>
            <span className="rounded-full border border-white/10 bg-white/[0.04] px-2.5 py-0.5 text-[11px] font-medium text-slate-300">
              {request.itemCount} items
            </span>
          </div>
          <p className="mt-2 flex flex-wrap items-center gap-1.5 text-xs text-slate-400">
            <span>📍 {request.pickupLocation}</span>
            {request.distanceKm !== null && (
              <>
                <span aria-hidden="true">·</span>
                <span>{request.distanceKm.toFixed(1)} km</span>
              </>
            )}
            {request.readyBy && (
              <>
                <span aria-hidden="true">·</span>
                <span>Ready by {new Date(request.readyBy).toLocaleDateString()}</span>
              </>
            )}
          </p>
        </div>
        <button
          type="button"
          onClick={onQuote}
          className="shrink-0 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-2 text-xs font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
        >
          Quote
        </button>
      </div>
    </article>
  );
}

const FIELD_CLASS =
  'w-full rounded-xl border border-white/10 bg-white/[0.04] px-3.5 py-2.5 text-sm text-white placeholder:text-slate-500 transition focus:border-sky-400/60 focus:outline-none focus:ring-2 focus:ring-sky-400/20';
const LABEL_CLASS = 'mb-1.5 block text-xs font-medium text-slate-300';