'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useState } from 'react';
import { useAuth } from '@/lib/auth';
import { isAdminRole, landingForRoles, primaryRole, roleLabel } from '@/lib/roles';

export default function SiteHeader() {
  const { user, initializing, logout } = useAuth();
  const router = useRouter();
  const [signingOut, setSigningOut] = useState(false);

  async function handleLogout() {
    setSigningOut(true);
    try {
      await logout();
      router.push('/');
    } finally {
      setSigningOut(false);
    }
  }

  return (
    <header className="sticky top-0 z-40 border-b border-white/10 bg-[#040d13]/60 backdrop-blur-xl">
      <div className="mx-auto flex h-16 max-w-6xl items-center justify-between gap-4 px-4 sm:px-6">
        <Link href="/" className="flex shrink-0 items-center gap-3" aria-label="iclean home">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/iclean/logo-white.png" alt="iclean" className="h-8 w-auto" />
        </Link>

        <nav className="hidden items-center gap-1 text-sm text-slate-300 sm:flex">
          <Link
            href="/feed/"
            className="rounded-lg px-3 py-2 transition hover:bg-white/5 hover:text-white"
          >
            Feed
          </Link>
          <Link
            href="/providers/"
            className="rounded-lg px-3 py-2 transition hover:bg-white/5 hover:text-white"
          >
            Providers
          </Link>
          <Link
            href="/request/"
            className="rounded-lg px-3 py-2 transition hover:bg-white/5 hover:text-white"
          >
            Request pickup
          </Link>
        </nav>

        <div className="flex items-center gap-2 sm:gap-3">
          {initializing ? (
            <span className="h-9 w-24 animate-pulse rounded-xl bg-white/5" />
          ) : user ? (
            <>
              <div className="hidden text-right sm:block">
                <p className="text-sm font-medium leading-tight text-white">
                  {user.displayName}
                </p>
                <p className="text-xs text-sky-300/90">{roleLabel(primaryRole(user.roles))}</p>
              </div>
              <Link
                href={landingForRoles(user.roles)}
                className="rounded-xl border border-white/10 bg-white/5 px-3.5 py-2 text-sm font-medium text-white transition hover:bg-white/10"
              >
                {user.roles.includes('CUSTOMER')
                  ? 'Find providers'
                  : user.roles.some(isAdminRole)
                    ? 'Admin console'
                    : 'Provider dashboard'}
              </Link>
              <button
                type="button"
                onClick={handleLogout}
                disabled={signingOut}
                className="rounded-xl px-3 py-2 text-sm font-medium text-slate-300 transition hover:bg-white/5 hover:text-white disabled:opacity-50"
              >
                {signingOut ? 'Signing out…' : 'Sign out'}
              </button>
            </>
          ) : (
            <>
              <Link
                href="/login/"
                className="rounded-xl px-3.5 py-2 text-sm font-medium text-slate-200 transition hover:bg-white/5 hover:text-white"
              >
                Sign in
              </Link>
              <Link
                href="/register/"
                className="rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-3.5 py-2 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
              >
                Create account
              </Link>
            </>
          )}
        </div>
      </div>
    </header>
  );
}
