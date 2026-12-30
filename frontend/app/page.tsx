import HomeActions from '@/components/HomeActions';

export default function HomePage() {
  return (
    <main className="mx-auto flex min-h-[calc(100vh-4rem)] max-w-4xl flex-col items-center justify-center px-4 py-16 text-center">
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src="/iclean/logo-white.png" alt="iclean" className="h-12 w-auto sm:h-14" />
      <p className="mt-8 text-xs font-semibold uppercase tracking-[0.25em] text-sky-300/90">
        Trust-first laundry marketplace
      </p>
      <h1 className="mt-4 max-w-2xl text-4xl font-bold leading-tight tracking-tight text-white sm:text-5xl">
        Fresh laundry, handled with trust.
      </h1>
      <p className="mt-4 max-w-xl text-base leading-relaxed text-slate-300">
        Request a pickup, compare verified laundry providers and follow every garment from pickup to
        delivery.
      </p>
      <div className="mt-10">
        <HomeActions />
      </div>
    </main>
  );
}
