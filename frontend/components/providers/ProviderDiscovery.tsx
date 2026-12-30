'use client';

import dynamic from 'next/dynamic';
import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import ProviderCard from '@/components/providers/ProviderCard';
import {
  ApiError,
  providerApi,
  type ProviderSearchParams,
  type ProviderSummary,
} from '@/lib/api';
import type { LatLng } from '@/components/map/LocationPicker';

const ProviderMap = dynamic(() => import('@/components/map/ProviderMap'), {
  ssr: false,
  loading: () => (
    <div className="h-[420px] w-full animate-pulse rounded-3xl border border-white/10 bg-white/[0.03] sm:h-[480px]" />
  ),
});

type SearchMode = 'all' | 'near' | 'city';
type GeoState = 'idle' | 'requesting' | 'granted' | 'denied' | 'unavailable';

interface SearchState {
  mode: SearchMode;
  city?: string;
  location?: LatLng;
  radiusKm: number;
}

const RADIUS_OPTIONS = [10, 25, 50];
const DEFAULT_RADIUS = 25;

export default function ProviderDiscovery() {
  const [search, setSearch] = useState<SearchState>({ mode: 'all', radiusKm: DEFAULT_RADIUS });
  const [providers, setProviders] = useState<ProviderSummary[]>([]);
  const [cities, setCities] = useState<string[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [cityInput, setCityInput] = useState('');
  const [view, setView] = useState<'list' | 'map'>('list');
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [userLocation, setUserLocation] = useState<LatLng | null>(null);
  const [geoState, setGeoState] = useState<GeoState>('idle');
  const [geoMessage, setGeoMessage] = useState<string | null>(null);
  const [activeRadius, setActiveRadius] = useState(DEFAULT_RADIUS);
  const autoLocatedRef = useRef(false);
  const radiusRef = useRef(DEFAULT_RADIUS);
  const geoRequestRef = useRef(0);
  radiusRef.current = activeRadius;

  useEffect(() => {
    let active = true;
    providerApi
      .cities()
      .then((list) => {
        if (active) {
          setCities(list);
        }
      })
      .catch(() => {
        // City shortcuts are optional; the search bar still works.
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    setSelectedId(null);

    const params: ProviderSearchParams = {};
    if (search.mode === 'near' && search.location) {
      params.lat = search.location.lat;
      params.lng = search.location.lng;
      params.radiusKm = search.radiusKm;
    } else if (search.mode === 'city' && search.city) {
      params.city = search.city;
    }

    providerApi
      .search(params)
      .then((list) => {
        if (cancelled) {
          return;
        }
        setProviders(list);
        setLoading(false);
      })
      .catch((err: unknown) => {
        if (cancelled) {
          return;
        }
        setProviders([]);
        setError(
          err instanceof ApiError
            ? err.message
            : 'Unable to load providers right now. Please try again.',
        );
        setLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [search]);

  const invalidateGeoRequest = useCallback(() => {
    geoRequestRef.current += 1;
    setGeoState((current) => (current === 'requesting' ? 'idle' : current));
  }, []);

  const locate = useCallback((options?: { silent?: boolean }) => {
    if (typeof navigator === 'undefined' || !('geolocation' in navigator)) {
      setGeoState('unavailable');
      if (!options?.silent) {
        setGeoMessage('Geolocation is not available in this browser — search by city instead.');
      }
      return;
    }
    const requestId = geoRequestRef.current + 1;
    geoRequestRef.current = requestId;
    setGeoState('requesting');
    setGeoMessage(null);
    let settled = false;
    // Some browsers leave the permission prompt unanswered, so guard with our own deadline.
    const fallbackTimer = window.setTimeout(() => {
      if (settled || requestId !== geoRequestRef.current) {
        return;
      }
      settled = true;
      setGeoState('unavailable');
      setGeoMessage(
        'Still waiting for location permission. Allow location in your browser or search by city.',
      );
    }, 12000);
    navigator.geolocation.getCurrentPosition(
      (position) => {
        if (settled || requestId !== geoRequestRef.current) {
          return;
        }
        settled = true;
        window.clearTimeout(fallbackTimer);
        const next: LatLng = {
          lat: Number(position.coords.latitude.toFixed(6)),
          lng: Number(position.coords.longitude.toFixed(6)),
        };
        setUserLocation(next);
        setGeoState('granted');
        setGeoMessage(null);
        setCityInput('');
        setSearch({ mode: 'near', location: next, radiusKm: radiusRef.current });
      },
      (geoError) => {
        if (settled || requestId !== geoRequestRef.current) {
          return;
        }
        settled = true;
        window.clearTimeout(fallbackTimer);
        const denied = geoError.code === 1;
        setGeoState(denied ? 'denied' : 'unavailable');
        if (!options?.silent || denied) {
          setGeoMessage(
            denied
              ? 'Location permission was denied. Allow location access or search by city to see providers.'
              : 'We could not determine your live location. Search by city to see providers.',
          );
        }
      },
      { enableHighAccuracy: false, timeout: 8000, maximumAge: 120000 },
    );
  }, []);

  useEffect(() => {
    if (autoLocatedRef.current) {
      return;
    }
    autoLocatedRef.current = true;
    locate({ silent: true });
  }, [locate]);

  const submitCity = useCallback(
    (rawCity: string) => {
      invalidateGeoRequest();
      const trimmed = rawCity.trim();
      if (!trimmed) {
        setSearch({ mode: 'all', radiusKm: radiusRef.current });
        return;
      }
      setCityInput(trimmed);
      setSearch({ mode: 'city', city: trimmed, radiusKm: radiusRef.current });
    },
    [invalidateGeoRequest],
  );

  function handleCityForm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    submitCity(cityInput);
  }

  function clearSearch() {
    invalidateGeoRequest();
    setCityInput('');
    setSearch({ mode: 'all', radiusKm: activeRadius });
  }

  function handleRadiusChange(nextRadius: number) {
    setActiveRadius(nextRadius);
    if (search.mode === 'near' && userLocation) {
      setSearch({ mode: 'near', location: userLocation, radiusKm: nextRadius });
    }
  }

  function handleNearMe() {
    if (userLocation && geoState === 'granted') {
      setCityInput('');
      setSearch({ mode: 'near', location: userLocation, radiusKm: activeRadius });
      setGeoMessage(null);
    } else {
      locate();
    }
  }

  function handleSelectProvider(id: string) {
    setSelectedId(id);
    if (view === 'map') {
      const card = document.getElementById(`provider-card-${id}`);
      card?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }
  }

  const showDistance = search.mode === 'near';
  const resultSummary = useMemo(() => {
    if (loading) {
      return 'Searching for providers…';
    }
    const count = providers.length;
    const noun = count === 1 ? 'provider' : 'providers';
    if (search.mode === 'near') {
      return `${count} ${noun} within ${search.radiusKm} km of your location`;
    }
    if (search.mode === 'city' && search.city) {
      return `${count} ${noun} in ${search.city}`;
    }
    return `${count} verified ${noun} across Morocco`;
  }, [loading, providers.length, search]);

  const isFiltered = search.mode !== 'all';

  return (
    <main className="mx-auto w-full max-w-6xl px-4 pb-16 pt-8 sm:px-6">
      <section className="rounded-3xl border border-white/10 bg-[#06141d]/70 p-5 shadow-2xl shadow-black/40 backdrop-blur-2xl sm:p-8">
        <p className="text-xs font-semibold uppercase tracking-widest text-sky-300">
          Client discovery
        </p>
        <div className="mt-1 flex flex-col gap-2 sm:flex-row sm:items-end sm:justify-between">
          <div>
            <h1 className="text-2xl font-bold text-white sm:text-3xl">
              Find a laundry near you
            </h1>
            <p className="mt-1 text-sm text-slate-300">
              Search by city or share your live location to discover trusted providers around you.
            </p>
          </div>
        </div>

        <div className="mt-6 flex flex-col gap-3 lg:flex-row">
          <form onSubmit={handleCityForm} className="flex min-w-0 flex-1 gap-2" role="search">
            <label htmlFor="provider-city-search" className="sr-only">
              Search providers by city
            </label>
            <div className="relative min-w-0 flex-1">
              <svg
                aria-hidden="true"
                viewBox="0 0 24 24"
                fill="none"
                className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400"
              >
                <circle cx="11" cy="11" r="7" stroke="currentColor" strokeWidth="2" />
                <path
                  d="m16.5 16.5 4 4"
                  stroke="currentColor"
                  strokeWidth="2"
                  strokeLinecap="round"
                />
              </svg>
              <input
                id="provider-city-search"
                type="search"
                value={cityInput}
                onChange={(event) => setCityInput(event.target.value)}
                placeholder="Search by city, e.g. Casablanca, Rabat…"
                className="w-full rounded-xl border border-white/10 bg-white/[0.04] py-3 pl-10 pr-3 text-sm text-white placeholder:text-slate-500 focus:border-sky-400/70 focus:outline-none focus:ring-2 focus:ring-sky-400/20"
              />
            </div>
            <button
              type="submit"
              className="shrink-0 rounded-xl bg-gradient-to-r from-sky-500 to-blue-600 px-5 py-3 text-sm font-semibold text-white shadow-lg shadow-sky-500/20 transition hover:from-sky-400 hover:to-blue-500"
            >
              Search
            </button>
          </form>

          <div className="flex shrink-0 gap-2">
            <button
              type="button"
              onClick={handleNearMe}
              disabled={geoState === 'requesting'}
              className="inline-flex flex-1 items-center justify-center gap-2 rounded-xl border border-sky-400/35 bg-sky-400/10 px-4 py-3 text-sm font-semibold text-sky-100 transition hover:bg-sky-400/20 disabled:cursor-wait disabled:opacity-60 lg:flex-none"
            >
              <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" className="h-4 w-4">
                <circle cx="12" cy="12" r="3" stroke="currentColor" strokeWidth="2" />
                <circle cx="12" cy="12" r="7.5" stroke="currentColor" strokeWidth="1.8" />
                <path
                  d="M12 2v2.5M12 19.5V22M2 12h2.5M19.5 12H22"
                  stroke="currentColor"
                  strokeWidth="1.8"
                  strokeLinecap="round"
                />
              </svg>
              {geoState === 'requesting' ? 'Locating…' : 'Near me'}
            </button>
          </div>
        </div>

        <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
          {cities.length > 0 && (
            <>
              <span className="text-slate-400">Popular cities:</span>
              {cities.map((city) => {
                const active = search.mode === 'city' && search.city?.toLowerCase() === city.toLowerCase();
                return (
                  <button
                    key={city}
                    type="button"
                    onClick={() => submitCity(city)}
                    className={`rounded-full border px-3 py-1 font-medium transition ${
                      active
                        ? 'border-sky-400/70 bg-sky-400/15 text-sky-100'
                        : 'border-white/10 bg-white/[0.03] text-slate-300 hover:border-white/25 hover:text-white'
                    }`}
                  >
                    {city}
                  </button>
                );
              })}
            </>
          )}
          {isFiltered && (
            <button
              type="button"
              onClick={clearSearch}
              className="rounded-full border border-white/10 px-3 py-1 font-medium text-slate-300 transition hover:border-white/25 hover:text-white"
            >
              Clear filters
            </button>
          )}
        </div>

        {geoMessage && (
          <p
            role="status"
            className="mt-3 rounded-xl border border-amber-400/25 bg-amber-400/10 px-3.5 py-2.5 text-xs text-amber-100"
          >
            {geoMessage}
          </p>
        )}

        {search.mode === 'near' && (
          <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
            <span className="text-slate-400">Search radius:</span>
            {RADIUS_OPTIONS.map((radius) => (
              <button
                key={radius}
                type="button"
                onClick={() => handleRadiusChange(radius)}
                aria-pressed={search.radiusKm === radius}
                className={`rounded-full border px-3 py-1 font-medium transition ${
                  search.radiusKm === radius
                    ? 'border-sky-400/70 bg-sky-400/15 text-sky-100'
                    : 'border-white/10 bg-white/[0.03] text-slate-300 hover:border-white/25 hover:text-white'
                }`}
              >
                {radius} km
              </button>
            ))}
          </div>
        )}
      </section>

      <div className="mt-6 flex flex-wrap items-center justify-between gap-3">
        <p aria-live="polite" className="text-sm text-slate-300">
          {resultSummary}
        </p>
        <div
          className="inline-flex rounded-xl border border-white/10 bg-white/[0.03] p-1"
          role="group"
          aria-label="Results view"
        >
          <button
            type="button"
            onClick={() => setView('list')}
            aria-pressed={view === 'list'}
            className={`rounded-lg px-3.5 py-1.5 text-xs font-semibold transition ${
              view === 'list' ? 'bg-white/15 text-white' : 'text-slate-300 hover:text-white'
            }`}
          >
            List
          </button>
          <button
            type="button"
            onClick={() => setView('map')}
            aria-pressed={view === 'map'}
            className={`rounded-lg px-3.5 py-1.5 text-xs font-semibold transition ${
              view === 'map' ? 'bg-white/15 text-white' : 'text-slate-300 hover:text-white'
            }`}
          >
            Map
          </button>
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="mt-4 rounded-2xl border border-rose-400/30 bg-rose-500/10 px-4 py-3 text-sm text-rose-200"
        >
          {error}
        </div>
      )}

      {loading ? (
        <div className="mt-4 grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {[0, 1, 2].map((item) => (
            <div
              key={item}
              className="h-56 animate-pulse rounded-2xl border border-white/10 bg-white/[0.03]"
            />
          ))}
        </div>
      ) : providers.length === 0 && !error ? (
        <div className="mt-4 rounded-3xl border border-dashed border-white/15 bg-[#06141d]/60 p-10 text-center backdrop-blur-xl">
          <p className="text-base font-semibold text-white">No providers found</p>
          <p className="mt-1 text-sm text-slate-300">
            {search.mode === 'near'
              ? `No listable providers within ${search.radiusKm} km of your location yet.`
              : search.mode === 'city' && search.city
                ? `No listable providers in "${search.city}" yet.`
                : 'No providers are listed right now.'}
          </p>
          <div className="mt-4 flex flex-wrap justify-center gap-2">
            {search.mode === 'near' && (
              <button
                type="button"
                onClick={() => handleRadiusChange(50)}
                className="rounded-xl border border-sky-400/35 bg-sky-400/10 px-4 py-2 text-sm font-semibold text-sky-100 transition hover:bg-sky-400/20"
              >
                Widen to 50 km
              </button>
            )}
            {isFiltered && (
              <button
                type="button"
                onClick={clearSearch}
                className="rounded-xl border border-white/15 bg-white/5 px-4 py-2 text-sm font-semibold text-white transition hover:bg-white/10"
              >
                Show all providers
              </button>
            )}
          </div>
        </div>
      ) : view === 'map' ? (
        <div className="mt-4 grid gap-4 lg:grid-cols-[1.45fr_1fr]">
          <div className="lg:sticky lg:top-20 lg:self-start">
            <ProviderMap
              providers={providers}
              userLocation={search.mode === 'near' ? userLocation : null}
              selectedId={selectedId}
              onSelect={handleSelectProvider}
            />
          </div>
          <div className="flex flex-col gap-3 lg:max-h-[480px] lg:overflow-y-auto lg:pr-1">
            {providers.map((provider) => (
              <ProviderCard
                key={provider.id}
                provider={provider}
                compact
                showDistance={showDistance}
                highlighted={provider.id === selectedId}
                onSelect={handleSelectProvider}
              />
            ))}
          </div>
        </div>
      ) : (
        <div className="mt-4 grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
          {providers.map((provider) => (
            <ProviderCard
              key={provider.id}
              provider={provider}
              showDistance={showDistance}
            />
          ))}
        </div>
      )}
    </main>
  );
}
