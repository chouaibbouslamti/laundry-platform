'use client';

import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { useEffect, useState, type FormEvent } from 'react';
import {
  ApiError,
  postApi,
  type PostComment,
  type ProviderPost,
} from '@/lib/api';
import {
  commentRoleLabel,
  formatPostPrice,
  formatPostTime,
  initialsForName,
  POST_UNIT_LABELS,
  postImageUrl,
} from '@/lib/posts';

interface PostCardProps {
  post: ProviderPost;
  token: string | null;
  onUpdated?: (post: ProviderPost) => void;
  onEdit?: (post: ProviderPost) => void;
  onDelete?: (post: ProviderPost) => void;
  deleting?: boolean;
  hideProfileLink?: boolean;
}

function roleBadgeClass(role: string): string {
  if (role === 'PROVIDER') {
    return 'border-sky-400/30 bg-sky-400/10 text-sky-200';
  }
  if (role === 'ADMIN') {
    return 'border-violet-400/30 bg-violet-400/10 text-violet-200';
  }
  return 'border-white/10 bg-white/5 text-slate-300';
}

export default function PostCard({
  post,
  token,
  onUpdated,
  onEdit,
  onDelete,
  deleting = false,
  hideProfileLink = false,
}: PostCardProps) {
  const router = useRouter();
  const [starBusy, setStarBusy] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);
  const [lightboxIndex, setLightboxIndex] = useState<number | null>(null);

  const [commentsOpen, setCommentsOpen] = useState(false);
  const [comments, setComments] = useState<PostComment[]>([]);
  const [commentsLoaded, setCommentsLoaded] = useState(false);
  const [commentsLoading, setCommentsLoading] = useState(false);
  const [commentText, setCommentText] = useState('');
  const [commentBusy, setCommentBusy] = useState(false);
  const [deletingCommentId, setDeletingCommentId] = useState<string | null>(null);
  const [commentError, setCommentError] = useState<string | null>(null);

  const profileHref = `/providers/view/?id=${post.providerId}`;

  function goToLogin() {
    const nextPath = `${window.location.pathname}${window.location.search}`;
    router.push(`/login/?next=${encodeURIComponent(nextPath)}`);
  }

  useEffect(() => {
    if (lightboxIndex === null) {
      return;
    }
    const handleKey = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setLightboxIndex(null);
      }
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [lightboxIndex]);

  async function toggleStar() {
    if (!token) {
      goToLogin();
      return;
    }
    if (starBusy) {
      return;
    }
    setStarBusy(true);
    setActionError(null);
    try {
      const result = post.starredByMe
        ? await postApi.unstar(post.id, token)
        : await postApi.star(post.id, token);
      onUpdated?.({ ...post, starredByMe: result.starred, starCount: result.starCount });
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        goToLogin();
        return;
      }
      setActionError(error instanceof ApiError ? error.message : 'Could not update Clean.');
    } finally {
      setStarBusy(false);
    }
  }

  async function loadComments() {
    setCommentsLoading(true);
    setCommentError(null);
    try {
      const list = await postApi.comments(post.id, token);
      setComments(list);
      setCommentsLoaded(true);
    } catch (error) {
      if (!(error instanceof ApiError && error.status === 401)) {
        setCommentError(
          error instanceof ApiError ? error.message : 'Could not load comments.',
        );
      }
    } finally {
      setCommentsLoading(false);
    }
  }

  function toggleComments() {
    const nextOpen = !commentsOpen;
    setCommentsOpen(nextOpen);
    if (nextOpen && !commentsLoaded && !commentsLoading) {
      void loadComments();
    }
  }

  async function submitComment(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!token) {
      goToLogin();
      return;
    }
    const body = commentText.trim();
    if (!body) {
      setCommentError('Write a comment first.');
      return;
    }
    if (commentBusy) {
      return;
    }
    setCommentBusy(true);
    setCommentError(null);
    try {
      const created = await postApi.addComment(post.id, body, token);
      setComments((previous) => [...previous, created]);
      setCommentText('');
      onUpdated?.({ ...post, commentCount: post.commentCount + 1 });
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        goToLogin();
        return;
      }
      setCommentError(
        error instanceof ApiError ? error.message : 'Could not post your comment.',
      );
    } finally {
      setCommentBusy(false);
    }
  }

  async function removeComment(commentId: string) {
    if (!token || deletingCommentId) {
      return;
    }
    setDeletingCommentId(commentId);
    setCommentError(null);
    try {
      await postApi.deleteComment(post.id, commentId, token);
      setComments((previous) => previous.filter((comment) => comment.id !== commentId));
      onUpdated?.({ ...post, commentCount: Math.max(0, post.commentCount - 1) });
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        goToLogin();
        return;
      }
      setCommentError(
        error instanceof ApiError ? error.message : 'Could not delete the comment.',
      );
    } finally {
      setDeletingCommentId(null);
    }
  }

  const imageCount = post.images.length;
  const lightboxImage = lightboxIndex !== null ? post.images[lightboxIndex] : null;

  return (
    <article className="rounded-3xl border border-white/10 bg-[#06141d]/75 p-4 shadow-xl shadow-black/30 backdrop-blur-xl transition hover:border-white/20 sm:p-5">
      <div className="flex items-start justify-between gap-3">
        <div className="flex min-w-0 items-start gap-3">
          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-gradient-to-br from-sky-400/25 to-blue-600/25 text-sm font-bold text-sky-200 ring-1 ring-inset ring-white/10">
            {initialsForName(post.providerBusinessName)}
          </div>
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
              {hideProfileLink ? (
                <span className="truncate text-sm font-semibold text-white">
                  {post.providerBusinessName}
                </span>
              ) : (
                <Link
                  href={profileHref}
                  className="truncate text-sm font-semibold text-white transition hover:text-sky-200 hover:underline"
                >
                  {post.providerBusinessName}
                </Link>
              )}
              {post.providerVerified ? (
                <span
                  className="inline-flex shrink-0 items-center gap-1 rounded-full border border-sky-400/40 bg-sky-400/10 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-sky-200"
                  title="This provider's business has been verified"
                >
                  ✓ Verified
                </span>
              ) : (
                <span
                  className="inline-flex shrink-0 items-center rounded-full border border-amber-400/30 bg-amber-400/10 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-amber-200"
                  title="This provider's business has not been verified yet"
                >
                  Unverified
                </span>
              )}
            </div>
            <p className="mt-0.5 flex flex-wrap items-center gap-x-1.5 text-xs text-slate-400">
              <span>{post.providerCity}</span>
              <span aria-hidden="true">·</span>
              <time dateTime={post.createdAt} title={new Date(post.createdAt).toLocaleString()}>
                {formatPostTime(post.createdAt)}
              </time>
            </p>
          </div>
        </div>

        {(onEdit || onDelete) && (
          <div className="flex shrink-0 items-center gap-1.5">
            {onEdit && (
              <button
                type="button"
                onClick={() => onEdit(post)}
                className="rounded-lg border border-white/10 bg-white/5 px-2.5 py-1.5 text-xs font-medium text-slate-200 transition hover:bg-white/10"
              >
                Edit
              </button>
            )}
            {onDelete && (
              <button
                type="button"
                onClick={() => onDelete(post)}
                disabled={deleting}
                className="rounded-lg border border-rose-400/20 bg-rose-500/5 px-2.5 py-1.5 text-xs font-medium text-rose-200 transition hover:border-rose-400/40 hover:bg-rose-500/15 disabled:cursor-not-allowed disabled:opacity-50"
              >
                {deleting ? 'Deleting…' : 'Delete'}
              </button>
            )}
          </div>
        )}
      </div>

      <h3 className="mt-4 text-lg font-semibold leading-snug text-white">{post.title}</h3>
      <p className="mt-1.5 whitespace-pre-line break-words text-sm leading-relaxed text-slate-300">
        {post.bio}
      </p>

      {imageCount > 0 && (
        <div
          className={`mt-4 grid gap-2 ${
            imageCount === 1
              ? 'grid-cols-1'
              : imageCount === 2
                ? 'grid-cols-2'
                : 'grid-cols-2 sm:grid-cols-3'
          }`}
        >
          {post.images.map((image, index) => (
            <button
              key={image.id}
              type="button"
              onClick={() => setLightboxIndex(index)}
              aria-label={`View photo ${index + 1} of ${imageCount}`}
              className={`group relative overflow-hidden rounded-2xl border border-white/10 bg-black/30 ${
                imageCount === 1
                  ? 'aspect-[16/10]'
                  : imageCount === 2
                    ? 'aspect-[4/3]'
                    : 'aspect-square'
              }`}
            >
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={postImageUrl(image.url)}
                alt={`${post.title} photo ${index + 1}`}
                loading="lazy"
                className="h-full w-full object-cover transition duration-300 group-hover:scale-[1.03]"
              />
              <span className="absolute inset-0 flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity duration-200 bg-black/30">
                <svg viewBox="0 0 24 24" fill="none" className="h-8 w-8 text-white" aria-hidden="true">
                  <circle cx="11" cy="11" r="8" stroke="currentColor" strokeWidth="1.5" />
                  <path d="M21 21l-4.35-4.35" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" />
                </svg>
              </span>
            </button>
          ))}
        </div>
      )}

      {post.services.length > 0 && (
        <div className="mt-4 flex flex-wrap gap-2">
          {post.services.map((service, index) => (
            <span
              key={`${service.label}-${index}`}
              className="inline-flex items-center gap-1.5 rounded-xl border border-sky-400/20 bg-sky-400/[0.07] px-3 py-1.5 text-xs text-slate-100"
            >
              <span>{service.label}</span>
              <span className="font-semibold text-sky-200">
                {formatPostPrice(service.price, service.currency)}
              </span>
              <span className="text-[11px] text-slate-400">
                {POST_UNIT_LABELS[service.unit] ?? service.unit.toLowerCase()}
              </span>
            </span>
          ))}
        </div>
      )}

      {post.pickup && (
        <div className="mt-3 inline-flex items-center gap-1.5 rounded-xl border border-emerald-400/30 bg-emerald-400/10 px-3 py-1.5 text-xs font-medium text-emerald-200">
          <svg viewBox="0 0 20 20" fill="none" className="h-3.5 w-3.5" aria-hidden="true">
            <path
              d="M5.5 10.5h9M5.5 10.5l-1.5 3h12l-1.5-3M10 7v6M10 7l3-3m-3 3l-3-3"
              stroke="currentColor"
              strokeWidth="1.5"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
          <span>Pickup available</span>
        </div>
      )}

      <p className="mt-3 flex items-start gap-1.5 text-xs text-slate-400">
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
        <span>{post.locationLabel}</span>
      </p>

      <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-white/5 pt-3">
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={() => void toggleStar()}
            disabled={starBusy}
            aria-pressed={post.starredByMe}
            aria-label={post.starredByMe ? 'Remove Clean' : 'Mark as Clean'}
            title={post.starredByMe ? 'Remove your Clean' : 'Mark this post as Clean'}
            className={`inline-flex items-center gap-1.5 rounded-xl border px-3 py-1.5 text-xs font-semibold transition disabled:cursor-not-allowed disabled:opacity-60 ${
              post.starredByMe
                ? 'border-amber-300/50 bg-amber-400/15 text-amber-200'
                : 'border-white/10 bg-white/[0.04] text-slate-200 hover:border-amber-300/40 hover:bg-amber-400/10 hover:text-amber-200'
            }`}
          >
            <svg viewBox="0 0 20 20" className="h-4 w-4" aria-hidden="true">
              <path
                d="M10 2.6l2.24 4.54 5.01.73-3.62 3.53.85 4.99L10 14.03l-4.48 2.36.85-4.99L2.75 7.87l5.01-.73L10 2.6z"
                fill={post.starredByMe ? 'currentColor' : 'none'}
                stroke="currentColor"
                strokeWidth="1.4"
                strokeLinejoin="round"
              />
            </svg>
            <span className="rounded-full bg-black/25 px-1.5 py-0.5 text-[11px] tabular-nums">
              {post.starCount}
            </span>
          </button>

          <button
            type="button"
            onClick={toggleComments}
            aria-expanded={commentsOpen}
            className={`inline-flex items-center gap-1.5 rounded-xl border px-3 py-1.5 text-xs font-semibold transition ${
              commentsOpen
                ? 'border-sky-400/40 bg-sky-400/10 text-sky-200'
                : 'border-white/10 bg-white/[0.04] text-slate-200 hover:border-sky-400/40 hover:bg-sky-400/10 hover:text-sky-200'
            }`}
          >
            <svg viewBox="0 0 20 20" fill="none" className="h-4 w-4" aria-hidden="true">
              <path
                d="M3.5 5.5A1.5 1.5 0 015 4h10a1.5 1.5 0 011.5 1.5v7A1.5 1.5 0 0115 14H9l-3.6 2.6a.4.4 0 01-.65-.32V14H5a1.5 1.5 0 01-1.5-1.5v-7z"
                stroke="currentColor"
                strokeWidth="1.4"
                strokeLinejoin="round"
              />
            </svg>
            <span className="rounded-full bg-black/25 px-1.5 py-0.5 text-[11px] tabular-nums">
              {post.commentCount}
            </span>
            <svg viewBox="0 0 20 20" fill="none" className="h-3.5 w-3.5 transition-transform" style={{ transform: commentsOpen ? 'rotate(180deg)' : 'rotate(0)' }} aria-hidden="true">
              <path d="M6 8l4 4 4-4" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
            </svg>
          </button>
        </div>

        {!hideProfileLink && (
          <Link
            href={profileHref}
            className="inline-flex items-center gap-1 text-xs font-semibold text-sky-300 transition hover:text-sky-200"
          >
            View profile
            <span aria-hidden="true">→</span>
          </Link>
        )}
      </div>

      {actionError && (
        <p role="alert" className="mt-2 text-xs text-rose-300">
          {actionError}
        </p>
      )}

      {commentsOpen && (
        <div className="mt-3 rounded-2xl border border-white/10 bg-black/20 p-3 sm:p-4">
          {commentsLoading && (
            <div className="space-y-3" aria-label="Loading comments">
              <span className="block h-4 w-2/3 animate-pulse rounded bg-white/5" />
              <span className="block h-4 w-1/2 animate-pulse rounded bg-white/5" />
            </div>
          )}

          {!commentsLoading && commentsLoaded && comments.length === 0 && (
            <p className="text-xs text-slate-400">
              No comments yet. Start the conversation below.
            </p>
          )}

          {comments.length > 0 && (
            <ul className="space-y-3">
              {comments.map((comment) => (
                <li key={comment.id} className="flex items-start gap-2.5">
                  <span className="mt-0.5 flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-white/5 text-[11px] font-bold text-sky-200 ring-1 ring-inset ring-white/10">
                    {initialsForName(comment.authorName)}
                  </span>
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-1.5">
                      <span className="text-xs font-semibold text-white">
                        {comment.authorName}
                      </span>
                      <span
                        className={`rounded-full border px-1.5 py-0.5 text-[10px] font-medium ${roleBadgeClass(
                          comment.authorRole,
                        )}`}
                      >
                        {commentRoleLabel(comment.authorRole)}
                      </span>
                      <span className="text-[11px] text-slate-500">
                        {formatPostTime(comment.createdAt)}
                      </span>
                      {comment.canDelete && token && (
                        <button
                          type="button"
                          onClick={() => void removeComment(comment.id)}
                          disabled={deletingCommentId === comment.id}
                          className="ml-auto text-[11px] font-medium text-rose-300/80 transition hover:text-rose-200 disabled:opacity-50"
                        >
                          {deletingCommentId === comment.id ? 'Deleting…' : 'Delete'}
                        </button>
                      )}
                    </div>
                    <p className="mt-1 whitespace-pre-line break-words text-sm leading-relaxed text-slate-200">
                      {comment.body}
                    </p>
                  </div>
                </li>
              ))}
            </ul>
          )}

          {commentError && (
            <p role="alert" className="mt-3 text-xs text-rose-300">
              {commentError}
            </p>
          )}

          {!commentsLoading && token ? (
            <form onSubmit={submitComment} className="mt-3 flex items-end gap-2">
              <label htmlFor={`comment-${post.id}`} className="sr-only">
                Add a comment
              </label>
              <textarea
                id={`comment-${post.id}`}
                value={commentText}
                onChange={(event) => setCommentText(event.target.value)}
                rows={2}
                maxLength={500}
                placeholder="Write a comment…"
                className="min-h-[42px] flex-1 resize-y rounded-xl border border-white/10 bg-white/[0.04] px-3 py-2 text-sm text-white placeholder:text-slate-500 transition focus:border-sky-400/60 focus:outline-none focus:ring-2 focus:ring-sky-400/20"
              />
              <button
                type="submit"
                disabled={commentBusy || !commentText.trim()}
                className="rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-4 py-2.5 text-xs font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500 disabled:cursor-not-allowed disabled:opacity-50"
              >
                {commentBusy ? 'Posting…' : 'Post'}
              </button>
            </form>
          ) : (
            !commentsLoading && (
              <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-white/10 bg-white/[0.03] px-3 py-2.5">
                <p className="text-xs text-slate-300">
                  Sign in to join the conversation and mark posts as Clean.
                </p>
                <button
                  type="button"
                  onClick={goToLogin}
                  className="rounded-lg bg-white/10 px-3 py-1.5 text-xs font-semibold text-white transition hover:bg-white/15"
                >
                  Sign in
                </button>
              </div>
            )
          )}
        </div>
      )}

      {lightboxImage && (
        <div
          className="fixed inset-0 z-[60] flex items-center justify-center bg-black/90 p-4 backdrop-blur-sm"
          role="dialog"
          aria-modal="true"
          aria-label="Photo preview"
          onClick={() => setLightboxIndex(null)}
        >
          <button
            type="button"
            onClick={() => setLightboxIndex(null)}
            aria-label="Close photo preview"
            className="absolute right-4 top-4 rounded-full border border-white/15 bg-white/10 p-2 text-white transition hover:bg-white/20"
          >
            <svg viewBox="0 0 20 20" fill="none" className="h-5 w-5" aria-hidden="true">
              <path
                d="M5 5l10 10M15 5L5 15"
                stroke="currentColor"
                strokeWidth="1.8"
                strokeLinecap="round"
              />
            </svg>
          </button>
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img
            src={postImageUrl(lightboxImage.url)}
            alt={`${post.title} photo`}
            className="max-h-[88vh] max-w-full rounded-2xl object-contain shadow-2xl"
            onClick={(event) => event.stopPropagation()}
          />
        </div>
      )}
    </article>
  );
}
