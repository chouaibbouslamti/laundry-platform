import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { useState } from 'react';

export default function RequestCreationPage() {
  const [service, setService] = useState('wash-and-fold');
  const [garmentCount, setGarmentCount] = useState(5);
  const [notes, setNotes] = useState('');
  const [images, setImages] = useState<File[]>([]);

  const services = [
    { value: 'wash-and-fold', label: 'Wash & Fold', price: '$1.29/kg' },
    { value: 'dry-clean', label: 'Dry Clean', price: '$1.79/kg' },
    { value: 'ironing-only', label: 'Ironing Only', price: '$0.89/item' },
  ];

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <nav className="bg-deep-ink/5 py-4 px-4 mb-6">
        <div className="container mx-auto flex items-center justify-between">
          <Link href="/" className="text-xl font-display font-bold text-deep-ink">
            Laundry Platform
          </Link>
          <Button variant="outline" size="sm">
            Back Home
          </Button>
        </div>
      </nav>

      <section className="container mx-auto px-4 py-12 max-w-2xl">
        <h1 className="text-3xl md:text-4xl font-display font-bold text-deep-ink mb-6">
          Create Laundry Request
        </h1>
        <p className="text-deep-ink/60 mb-8 leading-relaxed">
          Tell us about your laundry needs and we'll match you with the best provider.
        </p>

        <form className="space-y-6">
          {/* Service Selection */}
          <div>
            <p className="text-deep-ink/60 text-sm mb-2">Service Type</p>
            <div className="grid grid-cols-2 gap-2">
              {services.map((s) => (
                <div
                  key={service}
                  className={`rounded-md border border-border ${
                    service === s.value
                      ? 'bg-burnt-copper text-white'
                      : 'hover:bg-water-mist hover:text-deep-ink'
                  }`}
                >
                  <label
                    className="flex items-center justify-between px-3 py-2 cursor-pointer"
                  >
                    <span>{s.label}</span>
                    <span className="text-xs text-deep-ink/60">
                      {s.price}
                    </span>
                  </label>
                </div>
              ))}
            </div>
          </div>

          {/* Garment Information */}
          <div>
            <p className="text-deep-ink/60 text-sm mb-2">Number of Items</p>
            <Input
              type="number"
              value={garmentCount}
              onChange={(e) => setGarmentCount(parseInt(e.target.value) || 1)}
              min="1"
              placeholder="5"
              className="w-full"
            />
          </div>

          {/* Notes */}
          <div>
            <p className="text-deep-ink/60 text-sm mb-2">Special Instructions</p>
            <Input
              placeholder="e.g. Gentle cycle, specific detergents..."
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              className="h-24 resize-none"
            />
          </div>

          {/* Photo Upload */}
          <div>
            <p className="text-deep-ink/60 text-sm mb-2">Garment Photos</p>
            <div className="border-2 border-border rounded-md p-6 min-h-[200px]">
              <p className="text-deep-ink/40 text-center py-8">
                Drag & drop images or browse
              </p>
            </div>
            <Button
              variant="outline"
              className="mt-4 w-full"
              style={{ marginTop: '1rem' }}
            >
              Upload Photos
            </Button>
          </div>

          {/* Submission */}
          <div>
            <Button variant="primary" className="w-full">
              Submit Request
            </Button>
          </div>
        </form>
      </section>
    </main>
  );
}