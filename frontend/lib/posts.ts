import { API_BASE_URL, type ProviderOwnProfile } from './api';
import { formatMad } from './providers';

export const POST_SERVICE_OPTIONS = [
  { code: 'WASH_AND_FOLD', label: 'Wash & fold' },
  { code: 'WASH_AND_IRON', label: 'Wash & iron' },
  { code: 'DRY_CLEAN', label: 'Dry cleaning' },
  { code: 'IRONING_ONLY', label: 'Ironing' },
] as const;

export const POST_UNIT_LABELS: Record<string, string> = {
  PIECE: 'per piece',
  KG: 'per kg',
};

export const MAX_POST_PHOTOS = 4;

export function postImageUrl(url: string): string {
  if (/^https?:\/\//i.test(url)) {
    return url;
  }
  return `${API_BASE_URL}${url.startsWith('/') ? '' : '/'}${url}`;
}

export function initialsForName(name: string): string {
  const parts = name
    .replace(/[^a-zA-Z0-9\s]/g, ' ')
    .split(/\s+/)
    .filter(Boolean);
  if (parts.length === 0) {
    return 'IL';
  }
  if (parts.length === 1) {
    return parts[0].slice(0, 2).toUpperCase();
  }
  return (parts[0][0] + parts[1][0]).toUpperCase();
}

export function formatPostPrice(price: number | null | undefined, currency?: string | null): string {
  const formatted = formatMad(price, currency);
  return formatted ? formatted : '';
}

export function formatPostTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return '';
  }
  const diffMs = Date.now() - date.getTime();
  const minutes = Math.floor(diffMs / 60000);
  if (minutes < 1) {
    return 'just now';
  }
  if (minutes < 60) {
    return `${minutes}m ago`;
  }
  const hours = Math.floor(minutes / 60);
  if (hours < 24) {
    return `${hours}h ago`;
  }
  const days = Math.floor(hours / 24);
  if (days < 7) {
    return `${days}d ago`;
  }
  const sameYear = date.getFullYear() === new Date().getFullYear();
  return date.toLocaleDateString('en-GB', {
    day: 'numeric',
    month: 'short',
    year: sameYear ? undefined : 'numeric',
  });
}

export function commentRoleLabel(role: string): string {
  if (role === 'PROVIDER') {
    return 'Provider';
  }
  if (role === 'ADMIN') {
    return 'Admin';
  }
  return 'Customer';
}

/** Default location label for a new post, derived from the provider profile. */
export function defaultPostLocation(profile: ProviderOwnProfile | null): string {
  if (!profile) {
    return '';
  }
  const address = profile.addressLine?.trim();
  const city = profile.city?.trim();
  if (address && city && !address.toLowerCase().includes(city.toLowerCase())) {
    return `${address}, ${city}`;
  }
  return address || city || '';
}
