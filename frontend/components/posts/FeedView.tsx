'use client';

import Link from 'next/link';
import { useCallback, useEffect, useState } from 'react';
import { ApiError, feedApi, type ProviderPost } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import PostCard from '@/components/posts/PostCard';

const PAGE_SIZE = 12;

export default function FeedView() {
  const { token, user, initializing } = useAuth();
  const [posts, setPosts] = useState<ProviderPost[]>([]);
  const [hasMore, setHasMore] = useState(false);
  const [loading, setLoading] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadFirstPage = useCallback(async (authToken: string | null) => {
    setLoading(true);
    setError(null);
    try {
      const result = await feedApi.list(authToken, PAGE_SIZE, 0);
      setPosts(result.posts);
      setHasMore(result.hasMore);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not load the feed.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (initializing) {
      return;
    }
    void loadFirstPage(token);
  }, [initializing, token, loadFirstPage]);

  async function loadMore() {
    if (loadingMore || !hasMore) {
      return;
    }
    setLoadingMore(true);
    setError(null);
    try {
      const result = await feedApi.list(token, PAGE_SIZE, posts.length);
      setPosts((previous) => {
        const known = new Set(previous.map((post) => post.id));
        return [...previous, ...result.posts.filter((post) => !known.has(post.id))];
      });
      setHasMore(result.hasMore);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not load more posts.');
    } finally {
      setLoadingMore(false);
    }
  }

  function handleUpdated(updated: ProviderPost) {
    setPosts((previous) =>
      previous.map((post) => (post.id === updated.id ? updated : post)),
    );
  }

  const isProvider = Boolean(user?.roles.includes('PROVIDER'));

  return (
    <main className="mx-auto w-full max-w-2xl px-4 pb-20 pt-8 sm:px-6">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.25em] text-sky-300/90">
            Public feed
          </p>
          <h1 className="mt-2 text-2xl font-bold text-white sm:text-3xl">
            Fresh from local laundry providers
          </h1>
          <p className="mt-2 text-sm leading-relaxed text-slate-300">
            Announcements, services and prices from providers around you. Tap the star to mark a
            post as <span className="font-semibold text-amber-200">Clean</span> and show your
            appreciation.
          </p>
        </div>
        {isProvider ? (
          <Link
            href="/provider/"
            className="inline-flex shrink-0 items-center justify-center rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-2.5 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
          >
            New post
          </Link>
        ) : !user && !initializing ? (
          <Link
            href="/login/"
            className="inline-flex shrink-0 items-center justify-center rounded-xl border border-white/10 bg-white/5 px-4 py-2.5 text-sm font-medium text-white transition hover:bg-white/10"
          >
            Provider? Sign in to post
          </Link>
        ) : null}
      </div>

      <div className="mt-8 space-y-4">
        {loading && (
          <>
            {[0, 1, 2].map((item) => (
              <div
                key={item}
                className="h-56 animate-pulse rounded-3xl border border-white/10 bg-[#06141d]/50"
                aria-hidden="true"
              />
            ))}
            <p className="sr-only">Loading feed…</p>
          </>
        )}

        {!loading && error && posts.length === 0 && (
          <div
            role="alert"
            className="rounded-3xl border border-rose-400/30 bg-rose-500/10 p-6 text-sm text-rose-200"
          >
            <p className="font-medium">{error}</p>
            <button
              type="button"
              onClick={() => void loadFirstPage(token)}
              className="mt-3 rounded-xl bg-white/10 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-white/15"
            >
              Try again
            </button>
          </div>
        )}

        {!loading && !error && posts.length === 0 && (
          <div className="rounded-3xl border border-dashed border-white/15 bg-[#06141d]/50 px-6 py-14 text-center backdrop-blur-xl">
            <h2 className="text-base font-semibold text-white">No announcements yet</h2>
            <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-300">
              Providers haven&apos;t shared any offers yet. In the meantime, discover verified
              laundry businesses near you.
            </p>
            <Link
              href="/providers/"
              className="mt-5 inline-flex rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-2.5 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
            >
              Find providers
            </Link>
          </div>
        )}

        {!loading &&
          posts.map((post) => (
            <PostCard key={post.id} post={post} token={token} onUpdated={handleUpdated} />
          ))}

        {!loading && posts.length > 0 && error && (
          <div
            role="alert"
            className="rounded-2xl border border-rose-400/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
          >
            {error}
          </div>
        )}

        {!loading && hasMore && (
          <div className="flex justify-center pt-2">
            <button
              type="button"
              onClick={() => void loadMore()}
              disabled={loadingMore}
              className="rounded-xl border border-white/10 bg-white/5 px-5 py-2.5 text-sm font-semibold text-white transition hover:bg-white/10 disabled:cursor-not-allowed disabled:opacity-50"
            >
              {loadingMore ? 'Loading…' : 'Load more posts'}
            </button>
          </div>
        )}
      </div>
    </main>
  );
}
