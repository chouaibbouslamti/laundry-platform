'use client';

import { useCallback, useEffect, useState } from 'react';
import { ApiError, requestApi, type ClientRequest, type ProviderQuote } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { formatMad, serviceLabel } from '@/lib/providers';

export default function MyRequestsView() {
  const { token } = useAuth();
  const [requests, setRequests] = useState<ClientRequest[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const loadRequests = useCallback(async () => {
    if (!token) return;
    try {
      setLoading(true);
      setError(null);
      const data = await requestApi.myRequests(token);
      setRequests(data);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not load your requests.');
    } finally {
      setLoading(false);
    }
  }, [token]);

  useEffect(() => {
    loadRequests();
  }, [loadRequests]);

  async function handleAccept(requestId: string, quoteId: string) {
    if (!token) return;
    try {
      setError(null);
      const updated = await requestApi.acceptQuote(requestId, quoteId, token);
      setRequests((prev) => prev.map((r) => (r.id === requestId ? updated : r)));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not accept quote.');
    }
  }

  async function handleDecline(requestId: string, quoteId: string) {
    if (!token) return;
    try {
      setError(null);
      const updated = await requestApi.declineQuote(requestId, quoteId, token);
      setRequests((prev) => prev.map((r) => (r.id === requestId ? updated : r)));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not decline quote.');
    }
  }

  function getStatusColor(status: string) {
    switch (status) {
      case 'OPEN':
        return 'text-sky-300 bg-sky-400/10 border-sky-400/30';
      case 'QUOTED':
        return 'text-amber-300 bg-amber-400/10 border-amber-400/30';
      case 'ACCEPTED':
        return 'text-emerald-300 bg-emerald-400/10 border-emerald-400/30';
      case 'EXPIRED':
      case 'CANCELLED':
        return 'text-slate-400 bg-white/5 border-white/10';
      default:
        return 'text-white bg-white/5 border-white/10';
    }
  }

  return (
    <section className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <h2 className="text-lg font-semibold text-white">Your requests</h2>
        <span className="rounded-full border border-white/10 bg-white/[0.04] px-2.5 py-0.5 text-xs text-slate-300">
          {requests.length} {requests.length === 1 ? 'request' : 'requests'}
        </span>
      </div>

      {loading && (
        <div className="h-48 animate-pulse rounded-3xl border border-white/10 bg-[#06141d]/50" />
      )}

      {!loading && error && (
        <div
          role="alert"
          className="rounded-3xl border border-rose-400/30 bg-rose-500/10 p-5 text-sm text-rose-200"
        >
          <p className="font-medium">{error}</p>
          <button
            type="button"
            onClick={loadRequests}
            className="mt-3 rounded-xl bg-white/10 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-white/15"
          >
            Try again
          </button>
        </div>
      )}

      {!loading && !error && requests.length === 0 && (
        <div className="rounded-3xl border border-dashed border-white/15 bg-[#06141d]/50 px-6 py-12 text-center backdrop-blur-xl">
          <h3 className="text-base font-semibold text-white">No requests yet</h3>
          <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-300">
            Post a request and providers will send you quotes.
          </p>
        </div>
      )}

      <div className="space-y-3">
        {requests.map((req) => (
          <MyRequestCard
            key={req.id}
            request={req}
            statusColor={getStatusColor(req.status)}
            onAccept={handleAccept}
            onDecline={handleDecline}
          />
        ))}
      </div>
    </section>
  );
}

interface MyRequestCardProps {
  request: ClientRequest;
  statusColor: string;
  onAccept: (requestId: string, quoteId: string) => void;
  onDecline: (requestId: string, quoteId: string) => void;
}

function MyRequestCard({ request, statusColor, onAccept, onDecline }: MyRequestCardProps) {
  const serviceLabelText = serviceLabel(request.serviceCode);
  const unitLabel = request.unit === 'KG' ? 'per kg' : 'per piece';
  const pendingQuotes = request.quotes.filter((q) => q.status === 'PENDING');
  const acceptedQuote = request.quotes.find((q) => q.status === 'ACCEPTED');
  const declinedQuotes = request.quotes.filter((q) => q.status === 'DECLINED');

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
            <span className={`rounded-full border px-2 py-0.5 text-[11px] font-medium ${statusColor}`}>
              {request.status}
            </span>
          </div>
          <p className="mt-2 flex flex-wrap items-center gap-1.5 text-xs text-slate-400">
            <span>📍 {request.pickupLocation}</span>
            {request.distanceKm !== null && (
              <>
                <span aria-hidden="true">·</span>
                <span>{request.distanceKm.toFixed(1)} km from provider</span>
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
      </div>

      {request.quotes.length > 0 && (
        <div className="mt-4 space-y-2">
          {pendingQuotes.map((quote) => (
            <QuoteCard
              key={quote.id}
              quote={quote}
              request={request}
              onAccept={() => onAccept(request.id, quote.id)}
              onDecline={() => onDecline(request.id, quote.id)}
            />
          ))}
          {acceptedQuote && (
            <div className="rounded-xl border border-emerald-400/30 bg-emerald-400/5 p-3">
              <p className="text-xs font-medium text-emerald-200">
                ✓ Accepted quote from {acceptedQuote.providerBusinessName}
              </p>
              <p className="mt-1 text-sm text-emerald-300">
                Total: {formatMad(acceptedQuote.quotedPrice * request.itemCount + acceptedQuote.deliveryPrice, acceptedQuote.quotedCurrency)}
              </p>
              {acceptedQuote.note && (
                <p className="mt-1 text-xs text-emerald-300/80">Note: {acceptedQuote.note}</p>
              )}
            </div>
          )}
          {declinedQuotes.length > 0 && (
            <div className="rounded-xl border border-slate-500/30 bg-white/5 p-3">
              <p className="text-xs font-medium text-slate-400">
                Declined: {declinedQuotes.map((q) => q.providerBusinessName).join(', ')}
              </p>
            </div>
          )}
        </div>
      )}
    </article>
  );
}

interface QuoteCardProps {
  quote: ProviderQuote;
  request: ClientRequest;
  onAccept: () => void;
  onDecline: () => void;
}

function QuoteCard({ quote, request, onAccept, onDecline }: QuoteCardProps) {
  const totalService = quote.quotedPrice * request.itemCount;
  const totalWithDelivery = totalService + quote.deliveryPrice;

  return (
    <div className="rounded-xl border border-amber-400/30 bg-amber-400/5 p-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0 flex-1">
          <p className="text-xs font-medium text-amber-200">
            Quote from <span className="text-white">{quote.providerBusinessName}</span>
            {quote.providerVerified && <span className="ml-1 text-emerald-300">✓ Verified</span>}
          </p>
          <p className="mt-1 text-sm text-amber-300">
            Service: {formatMad(totalService, quote.quotedCurrency)}
            {quote.deliveryPrice > 0 && (
              <>
                <span className="text-slate-400"> + Delivery: </span>
                {formatMad(quote.deliveryPrice, quote.deliveryCurrency)}
              </>
            )}
            = <span className="font-semibold">{formatMad(totalWithDelivery, quote.quotedCurrency)}</span>
          </p>
          {quote.note && (
            <p className="mt-1 text-xs text-amber-300/80">Note: {quote.note}</p>
          )}
        </div>
        <div className="flex shrink-0 gap-2">
          <button
            type="button"
            onClick={onAccept}
            className="rounded-xl bg-emerald-500/20 border border-emerald-400/40 px-3 py-1.5 text-xs font-semibold text-emerald-200 transition hover:bg-emerald-500/30"
          >
            Accept
          </button>
          <button
            type="button"
            onClick={onDecline}
            className="rounded-xl border border-rose-400/30 bg-rose-500/10 px-3 py-1.5 text-xs font-medium text-rose-200 transition hover:bg-rose-500/20"
          >
            Decline
          </button>
        </div>
      </div>
    </div>
  );
}