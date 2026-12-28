'use client';

import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { SiteHeader } from '@/components/site-header';

const steps = ['Collection', 'Evidence', 'Confirmation', 'Lock'];

const inventory = [
  { name: 'White cotton shirts', count: 6, note: 'No visible stains' },
  { name: 'Wool trousers', count: 2, note: 'Light creasing at hem' },
  { name: 'Linen tablecloth', count: 1, note: 'Good condition' },
  { name: 'Silk scarves', count: 3, note: 'Hand wash only' },
];

const evidence = [
  { label: 'Sealed bag', detail: 'Seal intact · photo captured' },
  { label: 'Weight check', detail: '8.5 kg · scale reading recorded' },
  { label: 'Garment tags', detail: '12 tags verified against inventory' },
];

export default function CustodyPage() {
  const [stage, setStage] = useState(1);
  const [customerConfirmed, setCustomerConfirmed] = useState(false);
  const [providerConfirmed, setProviderConfirmed] = useState(false);

  const bothConfirmed = customerConfirmed && providerConfirmed;
  const locked = stage >= 3;

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader title="Custody Review" />

      <section className="container mx-auto px-4 py-10 md:py-12">
        <div className="mb-10 max-w-2xl">
          <p className="eyebrow mb-3">Custody review</p>
          <h1 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
            Every handover, documented
          </h1>
          <p className="mt-4 leading-relaxed text-deep-ink/70">
            Review the evidence and confirm custody before the bag is locked for care.
          </p>
        </div>

        {/* Progress timeline */}
        <ol className="mb-10 grid grid-cols-4 gap-3">
          {steps.map((step, index) => {
            const isDone = index < stage;
            const isCurrent = index === stage;
            return (
              <li key={step} className="flex flex-col items-center gap-2 text-center">
                <span
                  className={`flex h-8 w-8 items-center justify-center rounded-full text-sm font-bold ${
                    isDone
                      ? 'bg-deep-ink text-white'
                      : isCurrent
                        ? 'bg-cinematic-amber text-deep-ink'
                        : 'bg-soft-paper text-deep-ink/50'
                  }`}
                >
                  {isDone ? '✓' : index + 1}
                </span>
                <p
                  className={`text-xs sm:text-sm ${
                    isCurrent ? 'font-semibold text-deep-ink' : 'text-deep-ink/55'
                  }`}
                >
                  {step}
                </p>
              </li>
            );
          })}
        </ol>

        {/* Collection details */}
        <section className="border-t border-border py-8">
          <h2 className="mb-5 font-display text-2xl font-bold">Collection details</h2>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {[
              { label: 'Date', value: 'Today' },
              { label: 'Bag seal', value: 'ABC123XYZ' },
              { label: 'Weight', value: '8.5 kg' },
              { label: 'Temperature', value: '22°C' },
            ].map((item) => (
              <div key={item.label} className="rounded-lg bg-soft-paper p-4">
                <p className="text-xs uppercase tracking-wide text-deep-ink/50">{item.label}</p>
                <p className="mt-1 font-medium">{item.value}</p>
              </div>
            ))}
          </div>
        </section>

        {/* Evidence */}
        <section className="border-t border-border py-8">
          <h2 className="mb-5 font-display text-2xl font-bold">Evidence captured</h2>
          <div className="grid gap-4 sm:grid-cols-3">
            {evidence.map((item) => (
              <div
                key={item.label}
                className="rounded-lg border border-border bg-white/50 p-5"
              >
                <p className="font-display text-lg font-semibold">{item.label}</p>
                <p className="mt-1 text-sm text-deep-ink/60">{item.detail}</p>
              </div>
            ))}
          </div>
        </section>

        {/* Garment inventory */}
        <section className="border-t border-border py-8">
          <div className="mb-5 flex flex-wrap items-end justify-between gap-2">
            <h2 className="font-display text-2xl font-bold">Garment inventory</h2>
            <p className="text-sm text-deep-ink/55">12 items received · Quality check passed</p>
          </div>
          <ul className="divide-y divide-border border-y border-border">
            {inventory.map((item) => (
              <li key={item.name} className="flex flex-wrap items-center justify-between gap-2 py-3 text-sm">
                <span className="font-medium">{item.name}</span>
                <span className="text-deep-ink/55">
                  {item.count} pcs · {item.note}
                </span>
              </li>
            ))}
          </ul>
        </section>

        {/* Confirmation */}
        <section className="border-t border-border py-8">
          <h2 className="mb-5 font-display text-2xl font-bold">Confirmations</h2>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="rounded-lg bg-soft-paper p-5">
              <p className="text-sm text-deep-ink/55">Customer confirmation</p>
              <p className="mt-1 font-display text-xl font-semibold">
                {customerConfirmed ? 'Confirmed' : 'Pending'}
              </p>
              <Button
                className="mt-4 w-full"
                variant={customerConfirmed ? 'outline' : 'primary'}
                disabled={customerConfirmed || locked}
                onClick={() => {
                  setCustomerConfirmed(true);
                  if (providerConfirmed) setStage(2);
                }}
              >
                {customerConfirmed ? 'Confirmed' : 'Confirm as Customer'}
              </Button>
            </div>

            <div className="rounded-lg bg-soft-paper p-5">
              <p className="text-sm text-deep-ink/55">Provider confirmation</p>
              <p className="mt-1 font-display text-xl font-semibold">
                {providerConfirmed ? 'Confirmed' : 'Pending'}
              </p>
              <Button
                className="mt-4 w-full"
                variant={providerConfirmed ? 'outline' : 'primary'}
                disabled={providerConfirmed || locked}
                onClick={() => {
                  setProviderConfirmed(true);
                  if (customerConfirmed) setStage(2);
                }}
              >
                {providerConfirmed ? 'Confirmed' : 'Confirm as Provider'}
              </Button>
            </div>
          </div>

          <div className="mt-6 flex flex-col gap-3 sm:flex-row sm:items-center">
            <Button
              size="lg"
              disabled={!bothConfirmed || locked}
              onClick={() => setStage(3)}
            >
              {locked ? 'Custody Locked' : 'Lock Custody'}
            </Button>
            <p className="text-sm text-deep-ink/55">
              {locked
                ? 'Custody is locked. The bag can now move into care.'
                : bothConfirmed
                  ? 'Both sides confirmed. You can lock custody now.'
                  : 'Both customer and provider must confirm before locking.'}
            </p>
          </div>
        </section>
      </section>
    </main>
  );
}
