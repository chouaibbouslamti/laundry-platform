import type { Metadata } from 'next';
import { Suspense } from 'react';
import ProviderProfileView from '@/components/providers/ProviderProfileView';

export const metadata: Metadata = {
  title: 'Provider profile — iclean',
  description: 'Browse a laundry provider profile and their latest announcements.',
};

function ProfileFallback() {
  return (
    <main className="mx-auto w-full max-w-2xl px-4 pb-20 pt-8 sm:px-6">
      <div className="h-48 animate-pulse rounded-3xl border border-white/10 bg-[#06141d]/50" />
      <p className="sr-only">Loading provider profile…</p>
    </main>
  );
}

export default function ProviderProfilePage() {
  return (
    <Suspense fallback={<ProfileFallback />}>
      <ProviderProfileView />
    </Suspense>
  );
}
