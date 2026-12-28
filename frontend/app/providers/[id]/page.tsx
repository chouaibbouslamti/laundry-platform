import type { Metadata } from 'next';
import Image from 'next/image';
import Link from 'next/link';
import { notFound } from 'next/navigation';
import { Button } from '@/components/ui/button';
import { SiteHeader } from '@/components/site-header';
import { getProvider, providers } from '@/lib/providers';

interface ProviderPageProps {
  params: { id: string };
}

export function generateStaticParams() {
  return providers.map((provider) => ({ id: provider.id }));
}

export function generateMetadata({ params }: ProviderPageProps): Metadata {
  const provider = getProvider(params.id);

  if (!provider) {
    return { title: 'Provider not found' };
  }

  return {
    title: provider.name,
    description: provider.tagline,
  };
}

export default function ProviderDetailsPage({ params }: ProviderPageProps) {
  const provider = getProvider(params.id);

  if (!provider) {
    notFound();
  }

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader title={provider.name} />

      <section className="container mx-auto px-4 py-10 md:py-14">
        <Link
          href="/providers"
          className="inline-flex items-center gap-2 text-sm font-medium text-deep-ink/60 transition-colors hover:text-deep-ink"
        >
          <span aria-hidden="true">←</span> Back to providers
        </Link>

        <div className="mt-8 grid gap-10 lg:grid-cols-[1.05fr_0.95fr] lg:items-start">
          <div className="relative aspect-[4/3] overflow-hidden rounded-lg border border-border bg-deep-ink shadow-rich">
            <Image
              src={provider.image}
              alt={provider.name}
              fill
              priority
              className="object-cover"
            />
            {provider.verified ? (
              <span className="absolute left-4 top-4 rounded-md bg-warm-ivory/95 px-3 py-1 text-xs font-semibold text-deep-ink">
                Verified provider
              </span>
            ) : null}
          </div>

          <div>
            <p className="eyebrow mb-3">{provider.location}</p>
            <h1 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
              {provider.name}
            </h1>
            <p className="mt-3 text-lg text-burnt-copper">{provider.tagline}</p>

            <div className="mt-6 flex flex-wrap items-center gap-x-6 gap-y-2 border-y border-border py-4 text-sm">
              <p>
                <span className="text-deep-ink/55">Rating </span>
                <span className="font-semibold">{provider.rating.toFixed(1)} ★</span>
              </p>
              <p>
                <span className="text-deep-ink/55">From </span>
                <span className="font-semibold text-burnt-copper">{provider.priceFrom}</span>
              </p>
              <p>
                <span className="text-deep-ink/55">Services </span>
                <span className="font-semibold">{provider.services.length}</span>
              </p>
            </div>

            <p className="mt-5 leading-relaxed text-deep-ink/70">{provider.bio}</p>

            <div className="mt-8 flex flex-col gap-3 sm:flex-row">
              <Button href="/request" size="lg" className="w-full sm:w-auto">
                Request a Quote
              </Button>
              <Button href="/providers" variant="outline" size="lg" className="w-full sm:w-auto">
                Compare Providers
              </Button>
            </div>
          </div>
        </div>

        <div className="mt-14 border-t border-border pt-10">
          <div className="mb-6 flex items-end justify-between gap-4">
            <div>
              <p className="eyebrow mb-2">Services & pricing</p>
              <h2 className="font-display text-3xl font-bold tracking-tight">What they offer</h2>
            </div>
          </div>

          <ul className="divide-y divide-border border-y border-border">
            {provider.services.map((service, index) => (
              <li
                key={service.name}
                className="grid gap-2 py-5 sm:grid-cols-[48px_1fr_auto] sm:items-center sm:gap-6"
              >
                <span className="font-display text-xl font-semibold text-burnt-copper">
                  {String(index + 1).padStart(2, '0')}
                </span>
                <div>
                  <h3 className="font-display text-xl font-semibold">{service.name}</h3>
                  <p className="mt-1 text-sm text-deep-ink/65">{service.description}</p>
                </div>
                <p className="text-sm font-semibold text-deep-ink sm:text-right">{service.price}</p>
              </li>
            ))}
          </ul>
        </div>
      </section>
    </main>
  );
}
