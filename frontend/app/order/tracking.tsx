import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader } from '@/components/ui/card';
import { useState } from 'react';

export default function OrderTrackingPage() {
  const [step, setStep] = useState(1);
  const steps = [
    { name: 'Request', completed: true },
    { name: 'Quotation', completed: true },
    { name: 'Order Created', completed: true },
    { name: 'Custody', current: true },
    { name: 'Confirmation', completed: false },
    { name: 'Completion', completed: false },
  ];

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <nav className="bg-deep-ink/5 py-4 px-4 mb-6">
        <div className="container mx-auto flex items-center justify-between">
          <Link href="/" className="text-xl font-display font-bold text-deep-ink">
            Laundry Platform
          </Link>
          <h1 className="text-xl font-medium text-deep-ink">
            Order #1001
          </h1>
        </div>
      </nav>

      <section className="container mx-auto px-4 py-8">
        {/* Progress Timeline */}
        <div className="mb-8">
          <div className="grid grid-cols-6 gap-2">
            {steps.map((step, index) => {
              const isCurrent = index === 3;
              const isCompleted = step.completed;
              return (
                <div key={index} className="col-span-1 flex flex-col items-center gap-2">
                  <div
                    className={`w-8 h-8 rounded-full flex items-center justify-center ${
                      isCurrent
                        ? 'bg-cinematic-amber text-deep-ink font-bold'
                        : isCompleted
                          ? 'bg-deep-ink text-white font-bold'
                          : 'bg-soft-paper text-deep-ink/60'}
                    >
                      {index + 1}
                    </div>
                  </div>
                  <div className={`col-span-5 border-b ${
                    isCompleted || isCurrent
                      ? 'border-b-burnt-copper'
                      : 'border-border opacity-50'}
                    h-1 ${!isCurrent && index > 0 && 'hidden'}
                  </div>
                  <p className="text-xs mt-1 text-center text-deep-ink/60">
                    {step.name}
                  </p>
                </div>
              )}
            </div>
          </div>
        </section>

        {/* Custody Status Section */}
        <section className="pt-8 pb-6 border-t border-border">
          <h2 className="text-2xl font-display font-bold text-deep-ink mb-6">
            Custody Status
          </h2>
          
          <div className="grid grid-cols-2 gap-4">
            <div className="p-6 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm mb-3">Collection Date</p>
              <p className="text-deep-ink font-medium">Today</p>
            </div>
            <div className="p-6 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm mb-3">Bag Seal</p>
              <p className="text-deep-ink font-medium">ABC123XYZ</p>
            </div>
          </div>
        </section>

        {/* Inventory Section */}
        <section className="pt-8 pb-6 border-t border-border">
          <h2 className="text-2xl font-display font-bold text-deep-ink mb-6">
            Garment Inventory
          </h2>
          
          <div className="grid grid-cols-2 gap-4">
            <div className="p-4 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm">Items Received</p>
              <p className="text-deep-ink font-medium">12</p>
            </div>
            <div className="p-4 rounded-lg bg-soft-paper">
              <p className="text-deep-ink/60 text-sm">Quality Check</p>
              <p className="text-deep-ink font-medium">Passed</p>
            </div>
          </div>
        </section>

        {/* Confirmation Actions */}
        <section className="pt-8 border-t border-border">
          <h2 className="text-2xl font-display font-bold text-deep-ink mb-6">
            Confirmations
          </h2>
          
          <div className="grid grid-cols-2 gap-4">
            <div>
              <p className="text-deep-ink/60 text-sm">Customer Confirmation</p>
              <p className="text-deep-ink font-medium pending">Pending</p>
            </div>
            <div>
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