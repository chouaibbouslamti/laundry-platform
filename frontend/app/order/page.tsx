'use client';

import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { SiteHeader } from '@/components/site-header';

const baseSteps = [
  { name: 'Request' },
  { name: 'Quotation' },
  { name: 'Order Created' },
  { name: 'Custody' },
  { name: 'Confirmation' },
  { name: 'Completion' },
];

const inventory = [
  { name: 'Cotton shirts', count: 5, condition: 'Good' },
  { name: 'Trousers', count: 3, condition: 'Good' },
  { name: 'Linen napkins', count: 4, condition: 'Light wear' },
];

export default function OrderTrackingPage() {
  const [customerConfirmed, setCustomerConfirmed] = useState(false);
  const [providerConfirmed, setProviderConfirmed] = useState(false);

  const bothConfirmed = customerConfirmed && providerConfirmed;

  const stepStates = [
    'done',
    'done',
    'done',
    'current',
    bothConfirmed ? 'done' : customerConfirmed ? 'current' : 'upcoming',
    bothConfirmed ? 'current' : 'upcoming',
  ];

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader title="Order #1001" />

      <section className="container mx-auto px-4 py-10 md:py-12">
        <div className="mb-10 max-w-2xl">
          <p className="eyebrow mb-3">Order tracking</p>
          <h1 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
            Order #1001
          </h1>
          <p className="mt-4 leading-relaxed text-deep-ink/70">
            Wash &amp; Fold with Laundry Elite. Follow each handover from collection to final
            confirmation.
          </p>
        </div>

        {/* Progress timeline */}
        <ol className="mb-12 grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-6">
          {baseSteps.map((step, index) => {
            const state = stepStates[index];
            const circle =
              state === 'done'
                ? 'bg-deep-ink text-white'
                : state === 'current'
                  ? 'bg-cinematic-amber text-deep-ink'
                  : 'bg-soft-paper text-deep-ink/50';
            const label =
              state === 'upcoming' ? 'text-deep-ink/45' : 'text-deep-ink/75 font-medium';

            return (
              <li key={step.name} className="flex items-start gap-3">
                <span
                  className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-sm font-bold ${circle}`}
                >
                  {index + 1}
                </span>
                <div>
                  <p className={`text-sm ${label}`}>{step.name}</p>
                  {state === 'current' ? (
                    <p className="mt-0.5 text-xs text-burnt-copper">In progress</p>
                  ) : null}
                </div>
              </li>
            );
          })}
        </ol>

        {/* Custody status */}
        <section className="border-t border-border pt-8">
          <h2 className="mb-5 font-display text-2xl font-bold">Custody status</h2>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {[
              { label: 'Collection date', value: 'Today' },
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

        {/* Inventory */}
        <section className="mt-10 border-t border-border pt-8">
          <div className="mb-5 flex flex-wrap items-end justify-between gap-2">
            <h2 className="font-display text-2xl font-bold">Garment inventory</h2>
            <p className="text-sm text-deep-ink/55">12 items received · Quality check passed</p>
          </div>
          <ul className="divide-y divide-border border-y border-border">
            {inventory.map((item) => (
              <li key={item.name} className="flex items-center justify-between gap-4 py-3 text-sm">
                <span className="font-medium">{item.name}</span>
                <span className="text-deep-ink/55">
                  {item.count} pcs · {item.condition}
                </span>
              </li>
            ))}
          </ul>
        </section>

        {/* Confirmations */}
        <section className="mt-10 border-t border-border pt-8">
          <h2 className="mb-5 font-display text-2xl font-bold">Confirmations</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <div className="rounded-lg border border-border bg-white/50 p-5">
              <p className="text-sm text-deep-ink/55">Customer confirmation</p>
              <p className="mt-1 font-display text-xl font-semibold">
                {customerConfirmed ? 'Confirmed' : 'Pending'}
              </p>
              <Button
                className="mt-4 w-full"
                variant={customerConfirmed ? 'outline' : 'primary'}
                disabled={customerConfirmed}
                onClick={() => setCustomerConfirmed(true)}
              >
                {customerConfirmed ? 'Handover confirmed' : 'Confirm Provider'}
              </Button>
            </div>

            <div className="rounded-lg border border-border bg-white/50 p-5">
              <p className="text-sm text-deep-ink/55">Provider confirmation</p>
              <p className="mt-1 font-display text-xl font-semibold">
                {providerConfirmed ? 'Confirmed' : 'Pending'}
              </p>
              <Button
                className="mt-4 w-full"
                variant={providerConfirmed ? 'outline' : 'primary'}
                disabled={providerConfirmed}
                onClick={() => setProviderConfirmed(true)}
              >
                {providerConfirmed ? 'Receipt confirmed' : 'Provider: Confirm Receipt'}
              </Button>
            </div>
          </div>

          {bothConfirmed ? (
            <p
              role="status"
              className="mt-4 rounded-md bg-success/10 px-4 py-3 text-sm font-medium text-success"
            >
              Both sides confirmed. Custody is locked and your order is ready for completion.
            </p>
          ) : null}
        </section>
      </section>
    </main>
  );
}
