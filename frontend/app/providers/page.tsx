import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { useState } from 'react';

export default function ProvidersPage() {
  const [search, setSearch] = useState('');
  const [filter, setFilter] = useState('all');

  const providers = [
    {
      id: '1',
      name: 'Laundry Elite',
      location: 'Portland, OR',
      rating: 4.9,
      services: ['Wash & Fold', 'Dry Clean', 'Ironing'],
      priceFrom: '$1.29/kg',
      image: '/placeholder-provider-1.jpg',
    },
    {
      id: '2',
      name: 'Silk & Sable',
      location: 'Seattle, WA',
      rating: 4.8,
      services: ['Dry Clean', 'Delicate', 'Hand Wash'],
      priceFrom: '$1.79/kg',
      image: '/placeholder-provider-2.jpg',
    },
    {
      id: '3',
      name: 'Coastal Care',
      location: 'San Diego, CA',
      rating: 4.9,
      services: ['Wash & Fold', 'Delicate', 'Pickup & Delivery'],
      priceFrom: '$1.19/kg',
      image: '/placeholder-provider-3.jpg',
    },
  ];

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <nav className="bg-deep-ink/5 py-4 px-4 mb-8">
        <div className="container mx-auto flex items-center justify-between">
          <Link href="/" className="text-xl font-display font-bold text-deep-ink">
            Laundry Platform
          </Link>
          <div className="flex items-center gap-4">
            <Input
              placeholder="Search providers..."
              value={search}
              onValueChanged={(e) => setSearch(e.target.value)}
              placeholder="Search providers..."
            />
            <select
              value={filter}
              onChange={(e) => setFilter(e.target.value)}
              className="rounded-md border border-border py-2 px-3 text-sm"
            >
              <option value="all">All Providers</option>
              <option value="verified">Verified Only</option>
            </select>
          </div>
        </div>
      </nav>

      <section className="container mx-auto px-4 py-12">
        <h1 className="text-4xl md:text-5xl lg:text-6xl font-display font-bold text-deep-ink mb-6">
          Find Your Laundry Provider
        </h1>
        <p className="text-lg text-deep-ink/60 mb-12 leading-relaxed">
          Discover premium laundry providers in your area with exceptional care standards.
        </p>

        <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
          {providers.map((provider) => {
            const show = search
              ? provider.name.toLowerCase().includes(search.toLowerCase())
              : true;

            if (!show) return null;

            return (
              <Card key={provider.id} className="border-0 shadow-none">
                <CardHeader className="p-0">
                  <Image
                    src={`/placeholder-provider-${provider.id}.jpg`}
                    alt={provider.name}
                    width={400}
                    height={250}
                    className="aspect-square w-full h-auto rounded-t-md object-cover"
                  />
                </CardHeader>
                <CardContent className="p-6">
                  <h3 className="font-semibold text-deep-ink mb-1">{provider.name}</h3>
                  <p className="text-deep-ink/60 text-sm mb-2">{provider.location}</h3>
                  <p className="text-deep-ink/60 text-sm mb-3">
                    <strong>{provider.rating}★</strong> rating
                  </p>
                  <p className="text-deep-ink/60 text-sm mb-4">
                    {provider.services.join(', ')}
                  </p>
                  <p className="text-burnt-copper font-medium mb-4">
                    From {provider.priceFrom}
                  </p>
                  <Button
                    variant="outline"
                    className="w-full"
                  >
                    View Details
                  </Button>
                </CardContent>
              </Card>
            );
          })}
        </div>
      </section>
    </main>
  );
}