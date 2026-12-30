'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, useState, type FormEvent } from 'react';
import { ApiError } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { DEMO_PASSWORD, ROLES, landingForRoles } from '@/lib/roles';
import AuthShell from './AuthShell';
import { Field, PasswordField } from './Field';

export default function LoginForm() {
  const router = useRouter();
  const { login, user, initializing } = useAuth();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [nextPath, setNextPath] = useState<string | null>(null);

  // Honor a safe same-origin ?next=/path redirect (used when guests try to star/comment).
  useEffect(() => {
    const next = new URLSearchParams(window.location.search).get('next');
    if (next && next.startsWith('/') && !next.startsWith('//')) {
      setNextPath(next);
    }
  }, []);

  useEffect(() => {
    if (!initializing && user) {
      router.replace(nextPath ?? landingForRoles(user.roles));
    }
  }, [initializing, user, router, nextPath]);

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (submitting) {
      return;
    }
    setError(null);

    if (!email.trim() || !password) {
      setError('Email and password are required.');
      return;
    }

    setSubmitting(true);
    try {
      const nextUser = await login(email.trim(), password);
      router.push(nextPath ?? landingForRoles(nextUser.roles));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to sign in. Please try again.');
    } finally {
      setSubmitting(false);
    }
  }

  function fillDemo(demoEmail: string) {
    setEmail(demoEmail);
    setPassword(DEMO_PASSWORD);
    setError(null);
  }

  return (
    <AuthShell title="Welcome back" subtitle="Sign in to your iclean account">
      <form onSubmit={handleSubmit} noValidate className="space-y-5">
        {error && (
          <div
            role="alert"
            className="rounded-xl border border-rose-400/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
          >
            {error}
          </div>
        )}

        <Field
          label="Email"
          type="email"
          name="email"
          autoComplete="email"
          placeholder="you@example.com"
          value={email}
          onChange={(event) => setEmail(event.target.value)}
          required
        />

        <PasswordField
          label="Password"
          name="password"
          autoComplete="current-password"
          placeholder="Enter your password"
          value={password}
          onChange={(event) => setPassword(event.target.value)}
          required
        />

        <button
          type="submit"
          disabled={submitting}
          className="w-full rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-3 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500 disabled:cursor-not-allowed disabled:opacity-60"
        >
          {submitting ? 'Signing in…' : 'Sign in'}
        </button>
      </form>

      <div className="mt-8 border-t border-white/10 pt-6">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="text-xs font-semibold uppercase tracking-wider text-slate-300/80">
            Demo accounts · click to fill
          </p>
          <p className="text-[11px] text-slate-400">
            Password: <span className="font-mono text-sky-300">{DEMO_PASSWORD}</span>
          </p>
        </div>
        <div className="mt-3 grid gap-2 sm:grid-cols-2">
          {ROLES.map((role) => (
            <button
              key={role.code}
              type="button"
              onClick={() => fillDemo(role.demoEmail)}
              className="group flex items-center justify-between gap-2 rounded-xl border border-white/10 bg-white/[0.03] px-3 py-2.5 text-left transition hover:border-sky-400/40 hover:bg-sky-400/10"
            >
              <span className="min-w-0">
                <span className="block text-sm font-medium text-white">{role.label}</span>
                <span className="block truncate text-xs text-slate-400">{role.demoEmail}</span>
              </span>
              <span className="shrink-0 text-[11px] font-semibold uppercase tracking-wider text-sky-300 opacity-0 transition group-hover:opacity-100">
                Use
              </span>
            </button>
          ))}
        </div>
      </div>

      <p className="mt-6 text-center text-sm text-slate-300">
        New to iclean?{' '}
        <Link href="/register/" className="font-semibold text-sky-300 hover:text-sky-200">
          Create an account
        </Link>
      </p>
    </AuthShell>
  );
}
