'use client';

import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { useEffect, useState } from 'react';
import {
  ApiError,
  providerApi,
  type ProviderPost,
  type ProviderPublicProfile,
} from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { initialsForName } from '@/lib/posts';
import PostCard from '@/components/posts/PostCard';

export default function ProviderProfileView() {
  const searchParams = useSearchParams();
  const providerId = searchParams.get('id')?.trim() ?? '';
  const { token, initializing } = useAuth();

  const [profile, setProfile] = useState<ProviderPublicProfile | null>(null);
  const [posts, setPosts] = useState<ProviderPost[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [notFound, setNotFound] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    if (initializing) {
      return;
    }
    if (!providerId) {
      setLoading(false);
      setNotFound(true);
      return;
    }
    let cancelled = false;
    setLoading(true);
    setError(null);
    setNotFound(false);
    Promise.all([
      providerApi.publicProfile(providerId, token),
      providerApi.providerPosts(providerId, token),
    ])
      .then(([publicProfile, providerPosts]) => {
        if (cancelled) {
          return;
        }
        setProfile(publicProfile);
        setPosts(providerPosts);
      })
      .catch((err: unknown) => {
        if (cancelled) {
          return;
        }
        if (err instanceof ApiError && (err.status === 404 || err.status === 400)) {
          setNotFound(true);
        } else {
          setError(err instanceof ApiError ? err.message : 'Could not load this provider.');
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [providerId, token, initializing, reloadKey]);

  function handleUpdated(updated: ProviderPost) {
    setPosts((previous) =>
      previous.map((post) => (post.id === updated.id ? updated : post)),
    );
  }

  const totalStars = posts.reduce((sum, post) => sum + post.starCount, 0);

  return (
    <main className="mx-auto w-full max-w-2xl px-4 pb-20 pt-8 sm:px-6">
      <Link
        href="/providers/"
        className="inline-flex items-center gap-1.5 text-xs font-semibold text-sky-300 transition hover:text-sky-200"
      >
        <span aria-hidden="true">←</span> Back to providers
      </Link>

      {loading && (
        <div className="mt-5 space-y-4" aria-label="Loading provider profile">
          <div className="h-48 animate-pulse rounded-3xl border border-white/10 bg-[#06141d]/50" />
          <div className="h-52 animate-pulse rounded-3xl border border-white/10 bg-[#06141d]/50" />
        </div>
      )}

      {!loading && notFound && (
        <div className="mt-5 rounded-3xl border border-white/10 bg-[#06141d]/75 px-6 py-14 text-center backdrop-blur-xl">
          <p className="text-xs font-semibold uppercase tracking-widest text-sky-300">
            Profile unavailable
          </p>
          <h1 className="mt-2 text-2xl font-bold text-white">Provider not found</h1>
          <p className="mx-auto mt-2 max-w-md text-sm text-slate-300">
            This provider profile doesn&apos;t exist or the link is incomplete. Browse all
            providers to find a laundry service near you.
          </p>
          <Link
            href="/providers/"
            className="mt-6 inline-flex rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-2.5 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
          >
            Browse providers
          </Link>
        </div>
      )}

      {!loading && !notFound && error && (
        <div
          role="alert"
          className="mt-5 rounded-3xl border border-rose-400/30 bg-rose-500/10 p-6 text-sm text-rose-200"
        >
          <p className="font-medium">{error}</p>
          <button
            type="button"
            onClick={() => setReloadKey((value) => value + 1)}
            className="mt-3 rounded-xl bg-white/10 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-white/15"
          >
            Try again
          </button>
        </div>
      )}

      {!loading && !notFound && !error && profile && (
        <>
          <section className="mt-5 rounded-3xl border border-white/10 bg-[#06141d]/75 p-5 shadow-xl shadow-black/30 backdrop-blur-xl sm:p-6">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
              <div className="flex min-w-0 items-start gap-3">
                <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-sky-400/25 to-blue-600/25 text-base font-bold text-sky-200 ring-1 ring-inset ring-white/10">
                  {initialsForName(profile.businessName)}
                </div>
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <h1 className="text-xl font-bold text-white sm:text-2xl">
                      {profile.businessName}
                    </h1>
                    {profile.verified ? (
                      <span
                        className="inline-flex items-center gap-1 rounded-full border border-sky-400/40 bg-sky-400/10 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-sky-200"
                        title="This provider's business has been verified"
                      >
                        ✓ Verified
                      </span>
                    ) : (
                      <span
                        className="inline-flex items-center rounded-full border border-amber-400/30 bg-amber-400/10 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-amber-200"
                        title="This provider's business has not been verified yet"
                      >
                        Unverified
                      </span>
                    )}
                  </div>
                  <p className="mt-1 flex items-start gap-1.5 text-xs text-slate-400">
                    <svg
                      viewBox="0 0 20 20"
                      fill="none"
                      className="mt-0.5 h-3.5 w-3.5 shrink-0 text-sky-300/80"
                      aria-hidden="true"
                    >
                      <path
                        d="M10 17s5.5-4.3 5.5-8.5a5.5 5.5 0 10-11 0C4.5 12.7 10 17 10 17z"
                        stroke="currentColor"
                        strokeWidth="1.4"
                      />
                      <circle cx="10" cy="8.4" r="1.9" stroke="currentColor" strokeWidth="1.4" />
                    </svg>
                    <span>
                      {profile.addressLine ? `${profile.addressLine}, ` : ''}
                      {profile.city}
                    </span>
                  </p>
                </div>
              </div>
              <dl className="flex shrink-0 gap-6 sm:text-right">
                <div>
                  <dt className="text-[11px] font-medium uppercase tracking-wider text-slate-400">
                    Posts
                  </dt>
                  <dd className="mt-0.5 text-2xl font-bold text-white">{posts.length}</dd>
                </div>
                <div>
                  <dt className="text-[11px] font-medium uppercase tracking-wider text-slate-400">
                    Clean stars
                  </dt>
                  <dd className="mt-0.5 text-2xl font-bold text-white">{totalStars}</dd>
                </div>
              </dl>
            </div>

            {profile.description && (
              <p className="mt-4 whitespace-pre-line text-sm leading-relaxed text-slate-300">
                {profile.description}
              </p>
            )}

            {!profile.verified && (
              <div className="mt-4 flex items-start gap-2.5 rounded-2xl border border-amber-400/25 bg-amber-400/10 px-4 py-3 text-xs leading-relaxed text-amber-100/90">
                <svg
                  viewBox="0 0 20 20"
                  fill="none"
                  className="mt-0.5 h-4 w-4 shrink-0 text-amber-300"
                  aria-hidden="true"
                >
                  <circle cx="10" cy="10" r="7.5" stroke="currentColor" strokeWidth="1.5" />
                  <path
                    d="M10 6.2v4.4M10 13.4h.01"
                    stroke="currentColor"
                    strokeWidth="1.7"
                    strokeLinecap="round"
                  />
                </svg>
                <span>
                  This provider&apos;s business has not been verified yet. Their announcements are
                  still visible so you can compare offers.
                </span>
              </div>
            )}

            <div className="mt-5 flex flex-wrap items-center gap-2 border-t border-white/5 pt-4">
              <Link
                href={`/request/?provider=${profile.id}`}
                className="inline-flex rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-2.5 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
              >
                Request pickup
              </Link>
              <Link
                href="/feed/"
                className="inline-flex rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 text-sm font-medium text-white transition hover:bg-white/10"
              >
                Browse the feed
              </Link>
            </div>
          </section>

          <section className="mt-8">
            <div className="mb-4 flex items-center justify-between gap-3">
              <h2 className="text-lg font-semibold text-white">Announcements</h2>
              <span className="rounded-full border border-white/10 bg-white/[0.04] px-2.5 py-0.5 text-xs text-slate-300">
                {posts.length} {posts.length === 1 ? 'post' : 'posts'}
              </span>
            </div>

            {posts.length === 0 ? (
              <div className="rounded-3xl border border-dashed border-white/15 bg-[#06141d]/50 px-6 py-12 text-center backdrop-blur-xl">
                <h3 className="text-base font-semibold text-white">No announcements yet</h3>
                <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-300">
                  {profile.businessName} hasn&apos;t published any offers yet. Come back later or
                  request a pickup to get a quote.
                </p>
              </div>
            ) : (
              <div className="space-y-4">
                {posts.map((post) => (
                  <PostCard
                    key={post.id}
                    post={post}
                    token={token}
                    onUpdated={handleUpdated}
                    hideProfileLink
                  />
                ))}
              </div>
            )}
          </section>
        </>
      )}
    </main>
  );
}
