'use client';

import Link from 'next/link';
import { useAuth } from '@/lib/auth';
import { isAdminRole, landingForRoles, primaryRole, roleLabel } from '@/lib/roles';

export default function HomeActions() {
  const { user, initializing } = useAuth();
  const primary = user ? primaryRole(user.roles) : null;
  const cta =
    primary === 'CUSTOMER'
      ? 'Find a provider near you'
      : primary && isAdminRole(primary)
        ? 'Open admin console'
        : 'Open provider dashboard';

  if (initializing) {
    return <div className="h-12 w-60 animate-pulse rounded-2xl bg-white/5" />;
  }

  if (user) {
    return (
      <div className="flex flex-col items-center gap-3">
        <p className="text-sm text-slate-300">
          Signed in as <span className="font-medium text-white">{user.displayName}</span> ·{' '}
          <span className="text-sky-300">{roleLabel(primaryRole(user.roles))}</span>
        </p>
        <Link
          href={landingForRoles(user.roles)}
          className="inline-flex items-center rounded-2xl bg-gradient-to-r from-sky-500 to-blue-600 px-6 py-3 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
        >
          {cta}
        </Link>
      </div>
    );
  }

  return (
    <div className="flex flex-wrap items-center justify-center gap-3">
      <Link
        href="/login/"
        className="inline-flex items-center rounded-2xl border border-white/15 bg-white/5 px-6 py-3 text-sm font-semibold text-white backdrop-blur transition hover:bg-white/10"
      >
        Sign in
      </Link>
      <Link
        href="/register/"
        className="inline-flex items-center rounded-2xl bg-gradient-to-r from-sky-500 to-blue-600 px-6 py-3 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
      >
        Create an account
      </Link>
    </div>
  );
}
