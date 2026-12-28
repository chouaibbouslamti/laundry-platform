import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader } from '@/components/ui/card';
import { useState } from 'react';

export default function CustodyPage() {
  const [step, setStep] = useState(1);
  const steps = [
    { name: 'Collection', completed: true },
    { name: 'Evidence', current: true },
    { name: 'Confirmation', completed: false },
    { name: 'Lock', completed: false },
  ];

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <nav className="bg-deep-ink/5 py-4 px-4 mb-6">
        <div className="container mx-auto flex items-center justify-between">
          <Link href="/" className="text-xl font-display font-bold text-deep-ink">
            Laundry Platform
          </Link>
          <h1 className="text-xl font-medium text-deep-ink">
            Custody Review
          </h1>
        </div>
      </nav>

      <section className="container mx-auto px-4 py-8">
        {/* Progress Timeline */}
        <div className="mb-8">
          <div className="grid grid-cols-4 gap-2">
            {steps.map((step, index) => {
              const isCurrent = index === 1;
              const isCompleted = step.completed;
              return (
                <div key={index} className="col-span-1 flex flex-col items-center gap-1">
                  <div
                    className={`w-6 h-6 rounded-full flex items-center justify-center text-sm font-bold ${
                      isCurrent
                        ? 'bg-cinematic-amber text-deep-ink'
                        : isCompleted
                          ? 'bg-deep-ink text-white'
                          : 'bg-soft-paper text-deep-ink/60'}
                    >
                      {steps.findIndex((s) => s.name === step.name) + 1}
                    </div>
                    <p className="text-xs text-center text-deep-ink/60">{step.name}</p>
                  </div>
                </div>
              )}
            </div>
          </div>
        </section>

        {/* Collection Details */}
        <section className="pt-8 pb-6 border-t border-border">
          <h2 className="text-2xl font-display font-bold text-deep-ink mb-4">
            Collection Details
          </h2>
          
          <div className="grid grid-cols-2 gap-4">
            <div className="p-4 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm">Date</p>
              <p className="text-deep-ink font-medium">Today</p>
            </div>
            <div className="p-4 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm">Bag Seal</p>
              <p className="text-deep-ink font-medium">ABC123XYZ</p>
            </div>
          </div>
          
          <div className="grid grid-cols-2 gap-4 pt-4">
            <div className="p-4 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm">Weight</p>
              <p className="text-deep-ink font-medium">8.5kg</p>
            </div>
            <div className="p-4 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm">Temperature</p>
              <p className="text-deep-ink font-medium">22°C</p>
            </div>
          </div>
        </section>

        {/* Inventory Items */}
        <section className="pt-8 pb-6 border-t border-border">
          <h2 className="text-2xl font-display font-bold text-deep-ink mb-6">
            Garment Inventory
          </h2>
          
          <div className="grid grid-cols-2 gap-4">
            <div className="p-4 rounded-lg bg-soft-paper text-center">
              <svg className="w-6 h-6 mx-auto mb-2 text-deep-ink" fill="currentColor" viewBox="0 0 24 24">
                <path d="M10 4H6a2 2 0 00-2 2v12a2 2 0 002 2h12a2 2 0 002-2v-4h-2v6a2 2 0 002 2h6a2 2 0 002-2v-4h-6V4h-2v6a2 2 0 002 2h6V4H10zM14 4a2 2 0 012 2v6h2V4h-2V4H14zM14 9v9a2 2 0 01-2 2h-6V9H14zM10 16a2 2 0 012 2v2h2V16H10zM18 16a2 2 0 012 2v2h2V16H18z"/>
              </svg>
              <p className="text-deep-ink/60 text-sm">Items Received</p>
              <p className="text-deep-ink font-medium">12</p>
            </div>
            <div className="p-4 rounded-lg bg-soft-paper text-center">
              <svg className="w-6 h-6 mx-auto mb-2 text-deep-ink" fill="currentColor" viewBox="0 0 24 24">
                <path d="M17 3H7a2 2 0 00-2 2v10a2 2 0 002 2h4a2 2 0 002-2H7v12a2 2 0 002 2h6a2 2 0 002-2H19v-4h-2V2h4zM7 23H5a2 2 0 01-2-2V5a2 2 0 012-2h10a2 2 0 012 2v4h2V5h-2V23h2z"/>
              </svg>
              <p className="text-deep-ink/60 text-sm">Quality Checked</p>
              <p className="text-deep-ink font-medium">Passed</p>
            </div>
          </div>
        </section>

        {/* Confirmation Section */}
        <section className="pt-8 pb-6 border-t border-border">
          <h2 className="text-2xl font-display font-bold text-deep-ink mb-6">
            Confirmations
          </h2>
          
          <div className="grid grid-cols-2 gap-4">
            <div className="p-4 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm">Customer Confirmation</p>
              <p className="text-deep-ink font-medium pending">Pending</p>
            </div>
            <div className="p-4 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm">Provider Confirmation</p>
              <p className="text-deep-ink font-medium pending">Pending</p>
            </div>
          </div>
          
          <div className="mt-6">
            <Button variant="primary" className="w-full">
              Confirm Provider
            </Button>
          </div>
        </section>
      </section>
    </main>
  );
}