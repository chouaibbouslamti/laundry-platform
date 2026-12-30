import type { ProviderSummary } from './api';

const SERVICE_LABELS: Record<string, string> = {
  WASH_AND_FOLD: 'Wash & fold',
  WASH_AND_IRON: 'Wash & iron',
  IRONING_ONLY: 'Ironing',
  DRY_CLEAN: 'Dry cleaning',
};

export function serviceLabel(code: string, fallback?: string | null): string {
  return SERVICE_LABELS[code] ?? fallback ?? code;
}

export function formatMad(amount: number | null | undefined, currency?: string | null): string {
  if (amount === null || amount === undefined) {
    return '';
  }
  const value = Number(amount);
  const formatted = Number.isInteger(value) ? String(value) : value.toFixed(2);
  return `${formatted} ${currency ?? 'MAD'}`;
}

export function formatDistance(km: number | null | undefined): string | null {
  if (km === null || km === undefined) {
    return null;
  }
  if (km < 1) {
    return `${Math.round(km * 1000)} m`;
  }
  return `${km.toFixed(1)} km`;
}

export function providerCoordinates(
  provider: ProviderSummary,
): { lat: number; lng: number } | null {
  if (
    provider.latitude === null ||
    provider.longitude === null ||
    Number.isNaN(provider.latitude) ||
    Number.isNaN(provider.longitude)
  ) {
    return null;
  }
  return { lat: provider.latitude, lng: provider.longitude };
}
