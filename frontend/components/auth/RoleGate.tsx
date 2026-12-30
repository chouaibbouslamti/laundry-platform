'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, type ReactNode } from 'react';
import { useAuth } from '@/lib/auth';
import { isAdminRole, landingForRoles } from '@/lib/roles';

interface RoleGateProps {
  require: 'admin' | 'provider' | 'customer';
  title: string;
  children: ReactNode;
}

export default function RoleGate({ require, title, children }: RoleGateProps) {
  const { user, initializing } = useAuth();
  const router = useRouter();

  useEffect(() => {
    if (!initializing && !user) {
      router.replace('/login/');
    }
  }, [initializing, user, router]);

  if (initializing) {
    return (
      <div className="flex min-h-[60vh] items-center justify-center text-sm text-slate-300">
        Loading your session…
      </div>
    );
  }

  if (!user) {
    return (
      <div className="flex min-h-[60vh] items-center justify-center text-sm text-slate-300">
        Redirecting to sign in…
      </div>
    );
  }

  const allowed =
    require === 'admin'
      ? user.roles.some(isAdminRole)
      : require === 'provider'
        ? user.roles.includes('PROVIDER')
        : user.roles.includes('CUSTOMER');

  if (!allowed) {
    return (
      <div className="mx-auto flex min-h-[60vh] max-w-md items-center justify-center px-4 text-center">
        <div className="w-full rounded-3xl border border-white/10 bg-[#06141d]/70 p-8 shadow-2xl shadow-black/40 backdrop-blur-2xl">
          <p className="text-xs font-semibold uppercase tracking-widest text-sky-300">
            Access restricted
          </p>
          <h1 className="mt-2 text-2xl font-bold text-white">
            You don&apos;t have access to {title}
          </h1>
          <p className="mt-2 text-sm text-slate-300">
            Your account role is not allowed on this page.
          </p>
          <Link
            href={landingForRoles(user.roles)}
            className="mt-6 inline-flex rounded-xl bg-white/10 px-4 py-2.5 text-sm font-semibold text-white transition hover:bg-white/15"
          >
            Go to my dashboard
          </Link>
        </div>
      </div>
    );
  }

  return <>{children}</>;
}
