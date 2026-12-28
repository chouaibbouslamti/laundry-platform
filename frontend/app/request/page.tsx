'use client';

import { useRef, useState, type DragEvent, type FormEvent } from 'react';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import { SiteHeader } from '@/components/site-header';

const services = [
  { value: 'wash-and-fold', label: 'Wash & Fold', price: '$1.29/kg' },
  { value: 'dry-clean', label: 'Dry Clean', price: '$1.79/kg' },
  { value: 'ironing-only', label: 'Ironing Only', price: '$0.89/item' },
];

export default function RequestCreationPage() {
  const [service, setService] = useState('wash-and-fold');
  const [garmentCount, setGarmentCount] = useState(5);
  const [notes, setNotes] = useState('');
  const [images, setImages] = useState<File[]>([]);
  const [submitted, setSubmitted] = useState(false);
  const [dragging, setDragging] = useState(false);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const selectedService = services.find((s) => s.value === service) ?? services[0];

  function addFiles(files: FileList | null) {
    if (!files || files.length === 0) return;
    setImages((prev) => [...prev, ...Array.from(files)].slice(0, 6));
  }

  function handleDrop(event: DragEvent<HTMLDivElement>) {
    event.preventDefault();
    setDragging(false);
    addFiles(event.dataTransfer.files);
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitted(true);
  }

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader />

      <section className="container mx-auto max-w-2xl px-4 py-12">
        <p className="eyebrow mb-3">New request</p>
        <h1 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
          Create a laundry request
        </h1>
        <p className="mt-4 leading-relaxed text-deep-ink/70">
          Tell us about your garments and we will match you with verified providers who can
          quote for the work.
        </p>

        {submitted ? (
          <div
            role="status"
            className="mt-8 rounded-lg border border-burnt-copper/30 bg-soft-paper p-6"
          >
            <p className="font-display text-2xl font-semibold">Request received</p>
            <p className="mt-2 text-sm leading-relaxed text-deep-ink/70">
              We have your {selectedService.label.toLowerCase()} request for {garmentCount}{' '}
              {garmentCount === 1 ? 'item' : 'items'}
              {images.length > 0 ? ` with ${images.length} reference ${images.length === 1 ? 'photo' : 'photos'}` : ''}.
              Verified providers will send quotations shortly.
            </p>
            <div className="mt-5 flex flex-col gap-3 sm:flex-row">
              <Button href="/quotations">View Quotations</Button>
              <Button
                variant="outline"
                onClick={() => {
                  setSubmitted(false);
                  setNotes('');
                  setImages([]);
                  setGarmentCount(5);
                  setService('wash-and-fold');
                }}
              >
                Start Another Request
              </Button>
            </div>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="mt-8 space-y-7">
            {/* Service selection */}
            <fieldset>
              <legend className="mb-2 text-sm font-medium text-deep-ink/70">Service type</legend>
              <div className="grid gap-2 sm:grid-cols-3">
                {services.map((s) => {
                  const active = service === s.value;
                  return (
                    <button
                      key={s.value}
                      type="button"
                      aria-pressed={active}
                      onClick={() => setService(s.value)}
                      className={`rounded-md border px-3 py-3 text-left transition-all duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-cinematic-amber ${
                        active
                          ? 'border-burnt-copper bg-burnt-copper text-white shadow-ambient'
                          : 'border-border bg-white/50 text-deep-ink hover:border-burnt-copper/50'
                      }`}
                    >
                      <span className="block text-sm font-semibold">{s.label}</span>
                      <span
                        className={`mt-1 block text-xs ${
                          active ? 'text-white/80' : 'text-deep-ink/50'
                        }`}
                      >
                        {s.price}
                      </span>
                    </button>
                  );
                })}
              </div>
            </fieldset>

            {/* Garment count */}
            <div>
              <label htmlFor="garment-count" className="mb-2 block text-sm font-medium text-deep-ink/70">
                Number of items
              </label>
              <Input
                id="garment-count"
                type="number"
                min={1}
                max={200}
                value={garmentCount}
                onChange={(e) => setGarmentCount(Math.max(1, parseInt(e.target.value, 10) || 1))}
              />
            </div>

            {/* Notes */}
            <div>
              <label htmlFor="notes" className="mb-2 block text-sm font-medium text-deep-ink/70">
                Special instructions
              </label>
              <textarea
                id="notes"
                rows={4}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="e.g. Gentle cycle, non-bio detergent, separate whites..."
                className="input-base min-h-[120px] resize-y"
              />
            </div>

            {/* Photo upload */}
            <div>
              <p className="mb-2 text-sm font-medium text-deep-ink/70">Garment photos</p>
              <input
                ref={fileInputRef}
                type="file"
                accept="image/*"
                multiple
                className="hidden"
                onChange={(e) => {
                  addFiles(e.target.files);
                  e.target.value = '';
                }}
              />
              <div
                onDragOver={(e) => {
                  e.preventDefault();
                  setDragging(true);
                }}
                onDragLeave={() => setDragging(false)}
                onDrop={handleDrop}
                className={`flex min-h-[180px] flex-col items-center justify-center rounded-md border-2 border-dashed p-6 text-center transition-colors ${
                  dragging
                    ? 'border-burnt-copper bg-soft-paper'
                    : 'border-border bg-white/40'
                }`}
              >
                <p className="text-sm text-deep-ink/60">
                  Drag &amp; drop images here, or
                </p>
                <button
                  type="button"
                  onClick={() => fileInputRef.current?.click()}
                  className="mt-2 text-sm font-semibold text-burnt-copper underline-offset-4 hover:underline"
                >
                  browse your files
                </button>
                <p className="mt-2 text-xs text-deep-ink/40">Up to 6 photos</p>
              </div>

              {images.length > 0 ? (
                <ul className="mt-3 space-y-2">
                  {images.map((file, index) => (
                    <li
                      key={`${file.name}-${index}`}
                      className="flex items-center justify-between gap-3 rounded-md border border-border bg-white/60 px-3 py-2 text-sm"
                    >
                      <span className="truncate">{file.name}</span>
                      <button
                        type="button"
                        onClick={() => setImages((prev) => prev.filter((_, i) => i !== index))}
                        className="shrink-0 text-xs font-semibold text-burnt-copper hover:text-deep-ink"
                        aria-label={`Remove ${file.name}`}
                      >
                        Remove
                      </button>
                    </li>
                  ))}
                </ul>
              ) : null}
            </div>

            <div>
              <Button type="submit" size="lg" className="w-full">
                Submit Request
              </Button>
              <p className="mt-3 text-center text-xs text-deep-ink/45">
                You will be able to compare quotations before anything is confirmed.
              </p>
            </div>
          </form>
        )}
      </section>
    </main>
  );
}
