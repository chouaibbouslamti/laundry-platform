'use client';

import { useCallback, useEffect, useState, type FormEvent } from 'react';
import { ApiError, requestApi, type ClientRequestWritePayload, type PostUnit } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { POST_SERVICE_OPTIONS } from '@/lib/posts';

const SERVICE_LABELS: Record<string, string> = {
  WASH_AND_FOLD: 'Wash & fold',
  WASH_AND_IRON: 'Wash & iron',
  DRY_CLEAN: 'Dry cleaning',
  IRONING_ONLY: 'Ironing',
};

const FIELD_CLASS =
  'w-full rounded-xl border border-white/10 bg-white/[0.04] px-3.5 py-2.5 text-sm text-white placeholder:text-slate-500 transition focus:border-sky-400/60 focus:outline-none focus:ring-2 focus:ring-sky-400/20';
const LABEL_CLASS = 'mb-1.5 block text-xs font-medium text-slate-300';

export default function ClientRequestForm() {
  const { token } = useAuth();
  const [serviceCode, setServiceCode] = useState('WASH_AND_FOLD');
  const [itemCount, setItemCount] = useState('');
  const [unit, setUnit] = useState<PostUnit>('PIECE');
  const [budgetPrice, setBudgetPrice] = useState('');
  const [pickupLocation, setPickupLocation] = useState('');
  const [pickupLat, setPickupLat] = useState<number | null>(null);
  const [pickupLng, setPickupLng] = useState<number | null>(null);
  const [readyBy, setReadyBy] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [geocoding, setGeocoding] = useState(false);

  // Auto-switch unit based on item count
  useEffect(() => {
    const count = parseInt(itemCount, 10);
    if (!isNaN(count)) {
      setUnit(count > 20 ? 'KG' : 'PIECE');
    }
  }, [itemCount]);

  async function geocodeAddress(address: string) {
    if (!address.trim()) return;
    setGeocoding(true);
    try {
      const res = await fetch(
        `https://nominatim.openstreetmap.org/search?format=json&q=${encodeURIComponent(address)}&limit=1&countrycodes=ma`,
      );
      const data = await res.json();
      if (data.length > 0) {
        setPickupLat(parseFloat(data[0].lat));
        setPickupLng(parseFloat(data[0].lon));
      }
    } catch {
      // Ignore geocoding errors
    } finally {
      setGeocoding(false);
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) return;
    setError(null);

    const count = parseInt(itemCount, 10);
    if (!count || count <= 0) {
      setError('Enter a valid number of items');
      return;
    }
    const price = parseFloat(budgetPrice.replace(',', '.'));
    if (isNaN(price) || price < 0) {
      setError('Enter a valid budget price');
      return;
    }
    if (!pickupLocation.trim()) {
      setError('Pickup location is required');
      return;
    }

    const payload: ClientRequestWritePayload = {
      serviceCode,
      itemCount: count,
      unit,
      budgetPrice: price,
      budgetCurrency: 'MAD',
      pickupLocation: pickupLocation.trim(),
      pickupLatitude: pickupLat,
      pickupLongitude: pickupLng,
      readyBy: readyBy || null,
    };

    setSubmitting(true);
    requestApi
      .create(token!, payload)
      .then(() => {
        setError(null);
      })
      .catch((err) => {
        setError(err instanceof ApiError ? err.message : 'Could not create request. Please try again.');
      })
      .finally(() => {
        setSubmitting(false);
      });
  }

  return (
    <section className="rounded-3xl border border-white/10 bg-[#06141d]/75 p-5 shadow-xl shadow-black/30 backdrop-blur-xl sm:p-6">
      <h2 className="text-lg font-semibold text-white">Create a laundry request</h2>
      <p className="mt-1 text-sm text-slate-300">
        Providers near you will see your request and send quotes. You choose the best offer.
      </p>

      {error && (
        <div
          role="alert"
          className="mt-4 rounded-xl border border-rose-400/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
        >
          {error}
        </div>
      )}

      <form onSubmit={handleSubmit} noValidate className="mt-5 space-y-5">
        <div>
          <label htmlFor="request-service" className={LABEL_CLASS}>
            Service type
          </label>
          <select
            id="request-service"
            value={serviceCode}
            onChange={(e) => setServiceCode(e.target.value)}
            className={FIELD_CLASS}
          >
            {POST_SERVICE_OPTIONS.map((opt) => (
              <option key={opt.code} value={opt.code} className="bg-[#06141d]">
                {opt.label}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label htmlFor="request-items" className={LABEL_CLASS}>
            Number of items <span className="text-rose-400">*</span>
          </label>
          <input
            id="request-items"
            type="number"
            inputMode="numeric"
            min="1"
            max="1000"
            value={itemCount}
            onChange={(e) => setItemCount(e.target.value)}
            placeholder="e.g. 15"
            className={FIELD_CLASS}
            required
          />
          <p className="mt-1 text-[11px] text-slate-500">
            {parseInt(itemCount, 10) > 20 ? 'Auto-switched to kg for bulk laundry' : 'Auto-switched to pieces'}
          </p>
        </div>

        <div>
          <label htmlFor="request-unit" className={LABEL_CLASS}>
            Unit
          </label>
          <select
            id="request-unit"
            value={unit}
            onChange={(e) => setUnit(e.target.value as PostUnit)}
            className={FIELD_CLASS}
          >
            <option value="PIECE" className="bg-[#06141d]">
              Per piece
            </option>
            <option value="KG" className="bg-[#06141d]">
              Per kg
            </option>
          </select>
        </div>

        <div>
          <label htmlFor="request-budget" className={LABEL_CLASS}>
            Your budget per {unit === 'KG' ? 'kg' : 'piece'} (MAD) <span className="text-rose-400">*</span>
          </label>
          <input
            id="request-budget"
            type="number"
            inputMode="decimal"
            min="0"
            step="0.01"
            max="100000"
            value={budgetPrice}
            onChange={(e) => setBudgetPrice(e.target.value)}
            placeholder="e.g. 20"
            className={FIELD_CLASS}
            required
          />
        </div>

        <div>
          <label htmlFor="request-location" className={LABEL_CLASS}>
            Pickup address <span className="text-rose-400">*</span>
          </label>
          <input
            id="request-location"
            type="text"
            value={pickupLocation}
            onChange={(e) => setPickupLocation(e.target.value)}
            onBlur={(e) => geocodeAddress(e.target.value)}
            maxLength={200}
            placeholder="Street, district, city"
            className={FIELD_CLASS}
            required
          />
          {(pickupLat !== null || pickupLng !== null) && (
            <p className="mt-1 text-[11px] text-sky-300">
              Location found: {pickupLat?.toFixed(4)}, {pickupLng?.toFixed(4)}
            </p>
          )}
        </div>

        <div>
          <label htmlFor="request-ready" className={LABEL_CLASS}>
            Ready by (optional)
          </label>
          <input
            id="request-ready"
            type="datetime-local"
            value={readyBy}
            onChange={(e) => setReadyBy(e.target.value)}
            className={FIELD_CLASS}
          />
        </div>

        <button
          type="submit"
          disabled={submitting}
          className="w-full rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-3 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500 disabled:cursor-not-allowed disabled:opacity-60"
        >
          {submitting ? 'Posting request…' : 'Post request'}
        </button>
      </form>

      <p className="mt-4 text-[11px] text-slate-500">
        Providers will see your request anonymously. You&apos;ll receive quotes with their price and delivery
        cost. Accept any quote to confirm the order.
      </p>
    </section>
  );
}