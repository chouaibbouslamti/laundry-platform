import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { SiteHeader } from '@/components/site-header';

const services = [
  {
    number: '01',
    name: 'Wash & Fold',
    price: 'from $1.19/kg',
    description: 'Everyday laundry cleaned, dried, and folded by weight with careful sorting.',
  },
  {
    number: '02',
    name: 'Dry Clean',
    price: 'from $1.79/kg',
    description: 'Specialised care for tailored pieces, wool, silk, and delicate fabrics.',
  },
  {
    number: '03',
    name: 'Ironing Only',
    price: 'from $0.89/item',
    description: 'Professional pressing and finishing for a crisp, ready-to-wear result.',
  },
];

const steps = [
  { number: '01', title: 'Create a request', body: 'Tell us what needs care and upload photos of the garments.' },
  { number: '02', title: 'Compare quotations', body: 'Verified providers respond with transparent pricing and conditions.' },
  { number: '03', title: 'Track custody', body: 'Follow every handover with sealed bags, inventory, and evidence.' },
  { number: '04', title: 'Confirm the return', body: 'Both sides confirm the order is complete before it closes.' },
];

const trustPoints = [
  {
    title: 'Verified providers',
    body: 'Every partner is reviewed before joining the platform, so you know who is handling your clothes.',
  },
  {
    title: 'Documented custody',
    body: 'Sealed bags, garment counts, and timestamped evidence protect both customers and providers.',
  },
  {
    title: 'Clear pricing',
    body: 'Compare quotations side by side. No hidden fees, no surprises at return.',
  },
];

export default function HomePage() {
  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader tone="dark" />

      {/* Hero */}
      <section className="relative overflow-hidden bg-deep-ink text-white">
        <div className="container mx-auto grid items-center gap-12 px-4 py-16 md:grid-cols-2 md:py-24 lg:py-32">
          <div>
            <p className="eyebrow mb-5 animate-fade-up text-cinematic-amber">
              Garment care, considered
            </p>
            <h1 className="animate-fade-up font-display text-5xl font-bold leading-[1.05] tracking-tight [animation-delay:80ms] sm:text-6xl lg:text-7xl">
              Laundry,
              <span className="block text-cinematic-amber">elevated.</span>
            </h1>
            <p className="mt-6 max-w-xl animate-fade-up text-lg leading-relaxed text-white/70 [animation-delay:160ms]">
              A premium garment-care platform connecting customers with verified providers.
              From pickup to return, every step is documented, transparent, and handled with care.
            </p>
            <div className="mt-8 flex animate-fade-up flex-col gap-3 [animation-delay:240ms] sm:flex-row">
              <Button href="/providers" size="lg">
                Find a Provider
              </Button>
              <Button
                href="#how-it-works"
                size="lg"
                variant="outline"
                className="border-white/25 text-white hover:border-cinematic-amber hover:text-cinematic-amber"
              >
                How It Works
              </Button>
            </div>
          </div>

          <div className="relative aspect-[4/5] animate-fade-in overflow-hidden rounded-lg border border-white/10 shadow-rich [animation-delay:120ms]">
            <Image
              src="/hero-editorial.svg"
              alt="Folded garments in ivory, sage, and copper tones"
              fill
              priority
              className="object-cover"
            />
          </div>
        </div>
      </section>

      {/* Services */}
      <section id="services" className="scroll-mt-20 bg-warm-ivory px-4 py-16 sm:py-24">
        <div className="container mx-auto">
          <div className="mb-12 max-w-2xl">
            <p className="eyebrow mb-3">Services</p>
            <h2 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
              Care for every fabric
            </h2>
            <p className="mt-4 text-lg leading-relaxed text-deep-ink/70">
              Choose the service that fits your wardrobe. Each provider sets clear pricing and
              turnaround before you commit.
            </p>
          </div>

          <div className="grid gap-6 md:grid-cols-3">
            {services.map((service) => (
              <Card key={service.number} className="flex flex-col bg-white/60">
                <div className="p-6">
                  <div className="mb-6 flex items-center justify-between">
                    <span className="font-display text-3xl font-semibold text-burnt-copper">
                      {service.number}
                    </span>
                    <span className="text-sm font-medium text-deep-ink/50">{service.price}</span>
                  </div>
                  <h3 className="font-display text-2xl font-semibold">{service.name}</h3>
                  <p className="mt-3 text-sm leading-relaxed text-deep-ink/70">
                    {service.description}
                  </p>
                  <Link
                    href="/request"
                    className="mt-6 inline-flex items-center gap-2 text-sm font-semibold text-burnt-copper transition-colors hover:text-deep-ink"
                  >
                    Request this service
                    <span aria-hidden="true">→</span>
                  </Link>
                </div>
              </Card>
            ))}
          </div>
        </div>
      </section>

      {/* How it works */}
      <section id="how-it-works" className="scroll-mt-20 bg-midnight-teal px-4 py-16 text-warm-ivory sm:py-24">
        <div className="container mx-auto">
          <div className="mb-12 max-w-2xl">
            <p className="eyebrow mb-3 text-cinematic-amber">How it works</p>
            <h2 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
              Four steps, zero guesswork
            </h2>
          </div>

          <ol className="grid gap-px overflow-hidden rounded-lg border border-white/10 bg-white/10 sm:grid-cols-2 lg:grid-cols-4">
            {steps.map((step) => (
              <li key={step.number} className="bg-midnight-teal p-6">
                <span className="font-display text-4xl font-semibold text-cinematic-amber">
                  {step.number}
                </span>
                <h3 className="mt-4 font-display text-xl font-semibold text-white">{step.title}</h3>
                <p className="mt-2 text-sm leading-relaxed text-white/65">{step.body}</p>
              </li>
            ))}
          </ol>
        </div>
      </section>

      {/* Trust */}
      <section className="bg-warm-ivory px-4 py-16 sm:py-24">
        <div className="container mx-auto">
          <div className="grid gap-12 lg:grid-cols-[0.9fr_1.1fr] lg:items-start">
            <div>
              <p className="eyebrow mb-3">Why it works</p>
              <h2 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
                Trust, built into every handover
              </h2>
              <p className="mt-4 max-w-md leading-relaxed text-deep-ink/70">
                Laundry involves trust. Our workflow records who has your garments, what condition
                they are in, and what happens next.
              </p>
              <div className="mt-8">
                <Button href="/custody" variant="outline">
                  See how custody works
                </Button>
              </div>
            </div>

            <div className="divide-y divide-border border-y border-border">
              {trustPoints.map((point) => (
                <div key={point.title} className="grid gap-2 py-6 sm:grid-cols-[200px_1fr] sm:gap-6">
                  <h3 className="font-display text-xl font-semibold text-deep-ink">{point.title}</h3>
                  <p className="text-sm leading-relaxed text-deep-ink/70">{point.body}</p>
                </div>
              ))}
            </div>
          </div>
        </div>
      </section>

      {/* CTA */}
      <section className="bg-deep-ink px-4 py-16 text-white sm:py-24">
        <div className="container mx-auto flex flex-col items-start justify-between gap-8 rounded-lg border border-white/10 bg-white/[0.03] p-8 md:flex-row md:items-center md:p-12">
          <div>
            <p className="eyebrow mb-3 text-cinematic-amber">Ready when you are</p>
            <h2 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
              Start your first request
            </h2>
            <p className="mt-3 max-w-lg leading-relaxed text-white/65">
              Create a request in a minute and receive quotations from verified providers near you.
            </p>
          </div>
          <Button href="/request" size="lg" className="shrink-0">
            Create a Request
          </Button>
        </div>
      </section>
    </main>
  );
}
