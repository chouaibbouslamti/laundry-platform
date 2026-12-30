'use client';

import Link from 'next/link';
import { useEffect, useState } from 'react';
import { ApiError, providerApi, type ProviderOwnProfile, type ProviderPost } from '@/lib/api';
import { useAuth } from '@/lib/auth';
import { initialsForName } from '@/lib/posts';
import PostCard from '@/components/posts/PostCard';
import PostComposerModal from '@/components/posts/PostComposerModal';
import ProviderRequestList from '@/components/requests/ProviderRequestList';

const STATUS_LABELS: Record<string, string> = {
  DRAFT: 'Unverified',
  PENDING: 'Pending review',
  SUBMITTED: 'Pending review',
  IN_REVIEW: 'Pending review',
  VERIFIED: 'Verified',
  REJECTED: 'Unverified',
  SUSPENDED: 'Suspended',
};

export default function ProviderDashboard() {
  const { token } = useAuth();
  const [profile, setProfile] = useState<ProviderOwnProfile | null>(null);
  const [posts, setPosts] = useState<ProviderPost[]>([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [composerOpen, setComposerOpen] = useState(false);
  const [editingPost, setEditingPost] = useState<ProviderPost | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [activeTab, setActiveTab] = useState<'announcements' | 'requests'>('announcements');

  useEffect(() => {
    if (!token) {
      return;
    }
    let cancelled = false;
    setLoading(true);
    setLoadError(null);
    Promise.all([providerApi.myProfile(token), providerApi.myPosts(token)])
      .then(([ownProfile, ownPosts]) => {
        if (cancelled) {
          return;
        }
        setProfile(ownProfile);
        setPosts(ownPosts);
      })
      .catch((error: unknown) => {
        if (cancelled) {
          return;
        }
        setLoadError(
          error instanceof ApiError ? error.message : 'Could not load your provider dashboard.',
        );
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [token, reloadKey]);

  function openComposer(post: ProviderPost | null) {
    setActionError(null);
    setEditingPost(post);
    setComposerOpen(true);
  }

  function closeComposer() {
    setComposerOpen(false);
    setEditingPost(null);
  }

  function handleSaved(saved: ProviderPost, wasEdit: boolean) {
    setPosts((previous) =>
      wasEdit
        ? previous.map((post) => (post.id === saved.id ? saved : post))
        : [saved, ...previous],
    );
    setActionError(null);
  }

  async function handleDelete(post: ProviderPost) {
    if (!token) {
      return;
    }
    const confirmed = window.confirm(
      `Delete "${post.title}"? Its photos, comments and Clean stars will be removed too.`,
    );
    if (!confirmed) {
      return;
    }
    setDeletingId(post.id);
    setActionError(null);
    try {
      await providerApi.deletePost(token, post.id);
      setPosts((previous) => previous.filter((item) => item.id !== post.id));
    } catch (error) {
      setActionError(
        error instanceof ApiError ? error.message : 'Could not delete the post. Please try again.',
      );
    } finally {
      setDeletingId(null);
    }
  }

  const totalStars = posts.reduce((sum, post) => sum + post.starCount, 0);
  const profileHref = profile ? `/providers/view/?id=${profile.id}` : '/providers/';

  if (loading) {
    return (
      <main className="mx-auto w-full max-w-4xl px-4 pb-20 pt-8 sm:px-6">
        <div className="mt-8 space-y-4" aria-label="Loading dashboard">
          <div className="h-36 animate-pulse rounded-3xl border border-white/10 bg-white/[0.03]" />
          <div className="h-56 animate-pulse rounded-3xl border border-white/10 bg-white/[0.03]" />
        </div>
      </main>
    );
  }

  if (loadError) {
    return (
      <main className="mx-auto w-full max-w-4xl px-4 pb-20 pt-8 sm:px-6">
        <div
          role="alert"
          className="mt-8 rounded-2xl border border-rose-400/30 bg-rose-500/10 p-5 text-sm text-rose-200"
        >
          <p className="font-medium">{loadError}</p>
          <button
            type="button"
            onClick={() => setReloadKey((value) => value + 1)}
            className="mt-3 rounded-xl bg-white/10 px-3.5 py-2 text-xs font-semibold text-white transition hover:bg-white/15"
          >
            Try again
          </button>
        </div>
      </main>
    );
  }

  if (!profile) {
    return (
      <main className="mx-auto w-full max-w-4xl px-4 pb-20 pt-8 sm:px-6">
        <div className="mt-8 rounded-2xl border border-white/10 bg-[#06141d]/75 p-5 text-center">
          <p className="text-sm text-slate-300">Profile not found</p>
        </div>
      </main>
    );
  }

  return (
    <main className="mx-auto w-full max-w-4xl px-4 pb-20 pt-8 sm:px-6">
      <div className="flex flex-col gap-5 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <p className="text-xs font-semibold uppercase tracking-[0.25em] text-sky-300/90">
            Provider dashboard
          </p>
          <h1 className="mt-2 text-2xl font-bold text-white sm:text-3xl">
            {profile.businessName}
          </h1>
          <p className="mt-1.5 max-w-xl text-sm text-slate-300">
            Publish announcements with your services and prices. Clients see your posts in the public
            feed and on your provider profile.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Link
            href={profileHref}
            className="rounded-xl border border-white/10 bg-white/5 px-3.5 py-2.5 text-sm font-medium text-white transition hover:bg-white/10"
          >
            View public profile
          </Link>
          <button
            type="button"
            onClick={() => openComposer(null)}
            className="inline-flex items-center gap-1.5 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-2.5 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
          >
            <svg viewBox="0 0 20 20" fill="none" className="h-4 w-4" aria-hidden="true">
              <path
                d="M10 4.5v11M4.5 10h11"
                stroke="currentColor"
                strokeWidth="1.8"
                strokeLinecap="round"
              />
            </svg>
            New post
          </button>
        </div>
      </div>

      <div>
        <section className="mt-8 rounded-3xl border border-white/10 bg-[#06141d]/75 p-5 shadow-xl shadow-black/30 backdrop-blur-xl sm:p-6">
          <div className="flex flex-col gap-4 sm:flex-row sm:items-start sm:justify-between">
            <div className="flex min-w-0 items-start gap-3">
              <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-sky-400/25 to-blue-600/25 text-base font-bold text-sky-200 ring-1 ring-inset ring-white/10">
                {initialsForName(profile.businessName)}
              </div>
              <div className="min-w-0">
                <div className="flex flex-wrap items-center gap-2">
                  <h2 className="text-lg font-semibold text-white">{profile.businessName}</h2>
                  {profile.verified ? (
                    <span className="inline-flex items-center gap-1 rounded-full border border-sky-400/40 bg-sky-400/10 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-sky-200">
                      ✓ Verified
                    </span>
                  ) : (
                    <span className="inline-flex items-center rounded-full border border-amber-400/30 bg-amber-400/10 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-amber-200">
                      {STATUS_LABELS[profile.status] ?? 'Unverified'}
                    </span>
                  )}
                </div>
                <p className="mt-1 text-xs text-slate-400">
                  {profile.addressLine ? `${profile.addressLine}, ` : ''}
                  {profile.city}
                </p>
                {profile.description && (
                  <p className="mt-2 max-w-xl text-sm leading-relaxed text-slate-300">
                    {profile.description}
                  </p>
                )}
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
                Your business is not verified yet. You can still publish posts — they appear in
                the public feed with an <strong className="font-semibold">Unverified</strong>{' '}
                label until an admin verifies your business.
              </span>
            </div>
          )}
        </section>

        <div className="mt-6 border-t border-white/10 pt-6">
          <div className="flex gap-2 mb-4" role="tablist">
            <button
              role="tab"
              aria-selected={activeTab === 'announcements'}
              onClick={() => setActiveTab('announcements')}
              className={`px-4 py-2 rounded-xl text-sm font-semibold transition ${
                activeTab === 'announcements'
                  ? 'bg-sky-500/20 text-sky-200 border border-sky-400/30'
                  : 'text-slate-300 hover:bg-white/5'
              }`}
            >
              Announcements
            </button>
            <button
              role="tab"
              aria-selected={activeTab === 'requests'}
              onClick={() => setActiveTab('requests')}
              className={`px-4 py-2 rounded-xl text-sm font-semibold transition ${
                activeTab === 'requests'
                  ? 'bg-sky-500/20 text-sky-200 border border-sky-400/30'
                  : 'text-slate-300 hover:bg-white/5'
              }`}
            >
              Requests
            </button>
          </div>

          {activeTab === 'announcements' && (
            <section className="mt-4">
              <div className="mb-4 flex items-center justify-between gap-3">
                <h2 className="text-lg font-semibold text-white">Your announcements</h2>
                <span className="rounded-full border border-white/10 bg-white/[0.04] px-2.5 py-0.5 text-xs text-slate-300">
                  {posts.length} {posts.length === 1 ? 'post' : 'posts'}
                </span>
              </div>

              {actionError && (
                <div
                  role="alert"
                  className="mb-4 rounded-xl border border-rose-400/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
                >
                  {actionError}
                </div>
              )}

              {posts.length === 0 ? (
                <div className="rounded-3xl border border-dashed border-white/15 bg-[#06141d]/50 px-6 py-12 text-center backdrop-blur-xl">
                  <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-sky-400/10 text-sky-200 ring-1 ring-inset ring-sky-400/20">
                    <svg viewBox="0 0 20 20" fill="none" className="h-6 w-6" aria-hidden="true">
                      <path
                        d="M4 5.5h12M4 10h12M4 14.5h7"
                        stroke="currentColor"
                        strokeWidth="1.5"
                        strokeLinecap="round"
                      />
                    </svg>
                  </div>
                  <h3 className="mt-4 text-base font-semibold text-white">
                    You haven&apos;t posted any announcements yet
                  </h3>
                  <p className="mx-auto mt-1.5 max-w-md text-sm text-slate-300">
                    Tell clients about your services, prices, location and opening offers. Add a few
                    photos to stand out in the feed.
                  </p>
                  <button
                    type="button"
                    onClick={() => openComposer(null)}
                    className="mt-5 inline-flex rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-2.5 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
                  >
                    Create your first post
                  </button>
                </div>
              ) : (
                <div className="space-y-4">
                  {posts.map((post) => (
                    <PostCard
                      key={post.id}
                      post={post}
                      token={token}
                      onUpdated={(updated) =>
                        setPosts((previous) =>
                          previous.map((item) => (item.id === updated.id ? updated : item)),
                        )
                      }
                      onEdit={() => openComposer(post)}
                      onDelete={() => void handleDelete(post)}
                      deleting={deletingId === post.id}
                      hideProfileLink
                    />
                  ))}
                </div>
              )}
            </section>
          )}

          {activeTab === 'requests' && (
            <section className="mt-4">
              <ProviderRequestList />
            </section>
          )}
        </div>
      </div>

      <PostComposerModal
        open={composerOpen}
        token={token ?? ''}
        profile={profile}
        editing={editingPost}
        onClose={closeComposer}
        onSaved={handleSaved}
      />
    </main>
  );
}