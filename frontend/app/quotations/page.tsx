import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader } from '@/components/ui/card';
import { useState } from 'react';

export default function QuotationsPage() {
  const [quotations] = useState([
    {
      id: '1',
      provider: 'Laundry Elite',
      providerImage: '/placeholder-provider-1.jpg',
      services: ['Wash & Fold', 'Dry Clean'],
      price: '$1.29/kg',
      validUntil: '2025-01-15',
      conditions: 'Valid for 7 days from receipt',
    },
    {
      id: '2',
      provider: 'Silk & Sable',
      providerImage: '/placeholder-provider-2.jpg',
      services: ['Dry Clean', 'Delicate'],
      price: '$1.79/kg',
      validUntil: '2025-01-20',
      conditions: 'Valid for 10 days from receipt',
    },
  ]);

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <nav className="bg-deep-ink/5 py-4 px-4 mb-6">
        <div className="container mx-auto flex items-center justify-between">
          <Link href="/" className="text-xl font-display font-bold text-deep-ink">
            Laundry Platform
          </Link>
          <h1 className="text-xl font-medium text-deep-ink">
            Your Quotations
          </h1>
        </div>
      </nav>

      <section className="container mx-auto px-4 py-8">
        <h2 className="text-3xl md:text-4xl font-display font-bold text-deep-ink mb-6">
          Your Active Quotations
        </h2>
        
        {quotations.length === 0 && (
          <p className="text-deep-ink/60 text-lg">
            No active quotations found.
          </p>
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {quotations.map((q) => (
            <Card key={q.id} className="border-y border-border">
              <CardHeader className="p-4 border-b border-border">
                <div className="flex items-start gap-3">
                  <Image
                    src={q.providerImage}
                    alt={q.provider}
                    width={60}
                    height={60}
                    className="rounded-lg object-cover flex-shrink-0"
                  />
                  <div>
                    <h3 className="font-semibold text-deep-ink">{q.provider}</h1>
                    <p className="text-deep-ink/60 text-sm">{q.services.join(', ')}</p>
                  </div>
                </div>
              </CardHeader>
              <CardContent className="p-4">
                <p className="text-burnt-copper font-medium mb-2">
                  {q.price}
                </p>
                <p className="text-deep-ink/60 text-sm mb-3">
                  {q.conditions}
                </p>
                <div className="mt-4">
                  <Button
                    variant="outline"
                    className="w-full"
                  >
                    Accept Quotation
                  </Button>
                  <Button
                    variant="ghost"
                    className="w-full mt-2"
                  >
                    Reject
                  </Button>
                </div>
              </CardContent>
            </Card>
          ))}
        </div>
      </section>
    </main>
  );
}