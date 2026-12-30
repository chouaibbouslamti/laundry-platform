'use client';

import RoleGate from '@/components/auth/RoleGate';
import ClientRequestForm from '@/components/requests/ClientRequestForm';
import MyRequestsView from '@/components/requests/MyRequestsView';

export default function RequestPage() {
  return (
    <RoleGate require="customer" title="the requests page">
      <main className="mx-auto w-full max-w-2xl px-4 pb-20 pt-8 sm:px-6">
        <div className="mb-8">
          <p className="text-xs font-semibold uppercase tracking-[0.25em] text-sky-300/90">
            Laundry requests
          </p>
          <h1 className="mt-2 text-2xl font-bold text-white sm:text-3xl">
            Get quotes from nearby providers
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-slate-300">
            Tell providers what you need, where to pick up, and your budget. You&apos;ll receive quotes with
            their price and delivery cost. Accept the best offer.
          </p>
        </div>

        <ClientRequestForm />

        <MyRequestsView />
      </main>
    </RoleGate>
  );
}