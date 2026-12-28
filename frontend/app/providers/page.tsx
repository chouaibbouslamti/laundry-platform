'use client';

import Image from 'next/image';
import { useMemo, useState } from 'react';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { SiteHeader } from '@/components/site-header';
import { providers } from '@/lib/providers';

export default function ProvidersPage() {
  const [search, setSearch] = useState('');
  const [filter, setFilter] = useState('all');

  const filteredProviders = useMemo(() => {
    const query = search.trim().toLowerCase();

    return providers.filter((provider) => {
      const matchesSearch =
        !query ||
        [provider.name, provider.location, provider.tagline, ...provider.services.map((s) => s.name)]
          .join(' ')
          .toLowerCase()
          .includes(query);

      const matchesFilter = filter === 'all' || provider.verified;

      return matchesSearch && matchesFilter;
    });
  }, [search, filter]);

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader />

      <section className="container mx-auto px-4 py-12">
        <div className="mb-10 max-w-2xl">
          <p className="eyebrow mb-3">Provider directory</p>
          <h1 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
            Find your laundry provider
          </h1>
          <p className="mt-4 text-lg leading-relaxed text-deep-ink/70">
            Discover premium laundry providers in your area with exceptional care standards.
          </p>
        </div>

        <div className="mb-8 flex flex-col gap-3 sm:flex-row sm:items-center">
          <div className="w-full sm:max-w-sm">
            <label htmlFor="provider-search" className="sr-only">
              Search providers
            </label>
            <Input
              id="provider-search"
              placeholder="Search by name, city, or service..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
            />
          </div>

          <label htmlFor="provider-filter" className="sr-only">
            Filter providers
          </label>
          <select
            id="provider-filter"
            value={filter}
            onChange={(e) => setFilter(e.target.value)}
            className="h-10 rounded-md border border-border bg-soft-paper px-3 text-sm text-deep-ink focus:border-transparent focus:outline-none focus:ring-2 focus:ring-cinematic-amber"
          >
            <option value="all">All Providers</option>
            <option value="verified">Verified Only</option>
          </select>

          <p className="text-sm text-deep-ink/50 sm:ml-auto">
            {filteredProviders.length} {filteredProviders.length === 1 ? 'provider' : 'providers'}
          </p>
        </div>

        {filteredProviders.length === 0 ? (
          <div className="rounded-lg border border-dashed border-border p-12 text-center">
            <p className="font-display text-2xl font-semibold">No providers found</p>
            <p className="mt-2 text-sm text-deep-ink/60">
              Try a different search term or clear the filter.
            </p>
            <button
              type="button"
              onClick={() => {
                setSearch('');
                setFilter('all');
              }}
              className="mt-4 text-sm font-semibold text-burnt-copper hover:text-deep-ink"
            >
              Clear filters
            </button>
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {filteredProviders.map((provider) => (
              <Card key={provider.id} className="group flex flex-col">
                <div className="relative h-48 overflow-hidden bg-deep-ink">
                  <Image
                    src={provider.image}
                    alt={provider.name}
                    fill
                    className="object-cover transition-transform duration-500 group-hover:scale-[1.03]"
                  />
                  {provider.verified ? (
                    <span className="absolute left-3 top-3 rounded-md bg-warm-ivory/95 px-2.5 py-1 text-xs font-semibold text-deep-ink">
                      Verified
                    </span>
                  ) : null}
                </div>

                <div className="flex flex-1 flex-col p-5">
                  <div className="flex items-start justify-between gap-3">
                    <div>
                      <h2 className="font-display text-2xl font-semibold">{provider.name}</h2>
                      <p className="mt-1 text-sm text-deep-ink/55">{provider.location}</p>
                    </div>
                    <span className="shrink-0 rounded-md bg-soft-paper px-2 py-1 text-sm font-semibold">
                      {provider.rating.toFixed(1)} ★
                    </span>
                  </div>

                  <p className="mt-3 text-sm leading-relaxed text-deep-ink/70">{provider.tagline}</p>

                  <ul className="mt-4 flex flex-wrap gap-2">
                    {provider.services.map((service) => (
                      <li
                        key={service.name}
                        className="rounded-md border border-border px-2 py-0.5 text-xs text-deep-ink/70"
                      >
                        {service.name}
                      </li>
                    ))}
                  </ul>

                  <div className="mt-5 flex items-center justify-between border-t border-border pt-4">
                    <p className="text-sm font-medium text-burnt-copper">From {provider.priceFrom}</p>
                    <Button href={`/providers/${provider.id}`} variant="outline" size="sm">
                      View Details
                    </Button>
                  </div>
                </div>
              </Card>
            ))}
          </div>
        )}
      </section>
    </main>
  );
}
