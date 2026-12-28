'use client';

import Image from 'next/image';
import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { SiteHeader } from '@/components/site-header';

type QuoteStatus = 'pending' | 'accepted' | 'rejected';

interface Quotation {
  id: string;
  provider: string;
  providerImage: string;
  services: string[];
  price: string;
  validUntil: string;
  conditions: string;
}

const quotations: Quotation[] = [
  {
    id: '1',
    provider: 'Laundry Elite',
    providerImage: '/placeholder-provider-1.svg',
    services: ['Wash & Fold', 'Dry Clean'],
    price: '$1.29/kg',
    validUntil: '2026-01-15',
    conditions: 'Valid for 7 days from receipt. Includes pickup and delivery.',
  },
  {
    id: '2',
    provider: 'Silk & Sable',
    providerImage: '/placeholder-provider-2.svg',
    services: ['Dry Clean', 'Delicate'],
    price: '$1.79/kg',
    validUntil: '2026-01-20',
    conditions: 'Valid for 10 days from receipt. Hand-finished delicates included.',
  },
];

const statusLabels: Record<QuoteStatus, string> = {
  pending: 'Awaiting your decision',
  accepted: 'Accepted',
  rejected: 'Declined',
};

const statusStyles: Record<QuoteStatus, string> = {
  pending: 'bg-soft-paper text-deep-ink/70',
  accepted: 'bg-success/10 text-success',
  rejected: 'bg-error/10 text-error',
};

export default function QuotationsPage() {
  const [statuses, setStatuses] = useState<Record<string, QuoteStatus>>({});

  const getStatus = (id: string): QuoteStatus => statuses[id] ?? 'pending';

  function updateStatus(id: string, status: QuoteStatus) {
    setStatuses((prev) => ({ ...prev, [id]: status }));
  }

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader title="Your Quotations" />

      <section className="container mx-auto px-4 py-12">
        <div className="mb-10 max-w-2xl">
          <p className="eyebrow mb-3">Quotations</p>
          <h1 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
            Compare your quotations
          </h1>
          <p className="mt-4 leading-relaxed text-deep-ink/70">
            Review the price, scope, and conditions from each provider before accepting. Nothing is
            confirmed until you choose.
          </p>
        </div>

        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          {quotations.map((quotation) => {
            const status = getStatus(quotation.id);

            return (
              <Card key={quotation.id} className="flex flex-col">
                <div className="flex items-start gap-4 border-b border-border p-5">
                  <Image
                    src={quotation.providerImage}
                    alt={quotation.provider}
                    width={64}
                    height={64}
                    className="h-16 w-16 shrink-0 rounded-md object-cover"
                  />
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <h2 className="font-display text-2xl font-semibold">{quotation.provider}</h2>
                      <span
                        className={`rounded-md px-2.5 py-1 text-xs font-semibold ${statusStyles[status]}`}
                      >
                        {statusLabels[status]}
                      </span>
                    </div>
                    <p className="mt-1 text-sm text-deep-ink/55">
                      {quotation.services.join(' · ')}
                    </p>
                  </div>
                </div>

                <div className="flex flex-1 flex-col p-5">
                  <div className="flex items-baseline justify-between gap-4">
                    <p className="font-display text-3xl font-semibold text-burnt-copper">
                      {quotation.price}
                    </p>
                    <p className="text-xs text-deep-ink/50">Valid until {quotation.validUntil}</p>
                  </div>

                  <p className="mt-4 text-sm leading-relaxed text-deep-ink/70">
                    {quotation.conditions}
                  </p>

                  <div className="mt-6 flex flex-col gap-2 sm:flex-row">
                    {status === 'pending' ? (
                      <>
                        <Button
                          className="flex-1"
                          onClick={() => updateStatus(quotation.id, 'accepted')}
                        >
                          Accept Quotation
                        </Button>
                        <Button
                          variant="ghost"
                          className="flex-1"
                          onClick={() => updateStatus(quotation.id, 'rejected')}
                        >
                          Decline
                        </Button>
                      </>
                    ) : null}

                    {status === 'accepted' ? (
                      <Button href="/order" variant="outline" className="flex-1">
                        Track Order
                      </Button>
                    ) : null}

                    {status === 'rejected' ? (
                      <Button
                        variant="outline"
                        className="flex-1"
                        onClick={() => updateStatus(quotation.id, 'pending')}
                      >
                        Reconsider
                      </Button>
                    ) : null}
                  </div>
                </div>
              </Card>
            );
          })}
        </div>
      </section>
    </main>
  );
}
