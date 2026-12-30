'use client';

import L from 'leaflet';
import { useEffect, useRef, useState } from 'react';

export interface LatLng {
  lat: number;
  lng: number;
}

interface LocationPickerProps {
  value: LatLng | null;
  onChange: (value: LatLng) => void;
  error?: string;
}

const DEFAULT_CENTER: [number, number] = [33.5731, -7.5898];

function pinIcon(): L.DivIcon {
  return L.divIcon({
    className: 'pick-pin-wrapper',
    html: '<div class="pick-pin"><span></span></div>',
    iconSize: [36, 44],
    iconAnchor: [18, 42],
  });
}

export default function LocationPicker({ value, onChange, error }: LocationPickerProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const markerRef = useRef<L.Marker | null>(null);
  const onChangeRef = useRef(onChange);
  onChangeRef.current = onChange;
  const [locating, setLocating] = useState(false);
  const [geoMessage, setGeoMessage] = useState<string | null>(null);

  useEffect(() => {
    if (!containerRef.current || mapRef.current) {
      return;
    }
    const map = L.map(containerRef.current, {
      scrollWheelZoom: false,
      attributionControl: true,
    }).setView(value ? [value.lat, value.lng] : DEFAULT_CENTER, value ? 13 : 11);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution:
        '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map);
    map.on('click', (event: L.LeafletMouseEvent) => {
      onChangeRef.current({
        lat: Number(event.latlng.lat.toFixed(6)),
        lng: Number(event.latlng.lng.toFixed(6)),
      });
    });
    mapRef.current = map;
    const resizeTimer = window.setTimeout(() => map.invalidateSize(), 120);
    return () => {
      window.clearTimeout(resizeTimer);
      map.remove();
      mapRef.current = null;
      markerRef.current = null;
    };
    // The initial map centre only uses the first value; later updates are synced below.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) {
      return;
    }
    if (!value) {
      markerRef.current?.remove();
      markerRef.current = null;
      return;
    }
    if (!markerRef.current) {
      const marker = L.marker([value.lat, value.lng], {
        icon: pinIcon(),
        draggable: true,
        title: 'Drag to adjust your business location',
      }).addTo(map);
      marker.on('dragend', () => {
        const position = marker.getLatLng();
        onChangeRef.current({
          lat: Number(position.lat.toFixed(6)),
          lng: Number(position.lng.toFixed(6)),
        });
      });
      markerRef.current = marker;
    } else {
      markerRef.current.setLatLng([value.lat, value.lng]);
    }
  }, [value]);

  function useMyLocation() {
    setGeoMessage(null);
    if (typeof navigator === 'undefined' || !('geolocation' in navigator)) {
      setGeoMessage('Geolocation is not available in this browser — click the map instead.');
      return;
    }
    setLocating(true);
    navigator.geolocation.getCurrentPosition(
      (position) => {
        setLocating(false);
        const next = {
          lat: Number(position.coords.latitude.toFixed(6)),
          lng: Number(position.coords.longitude.toFixed(6)),
        };
        onChangeRef.current(next);
        mapRef.current?.flyTo([next.lat, next.lng], 14);
      },
      (geoError) => {
        setLocating(false);
        setGeoMessage(
          geoError.code === 1
            ? 'Location permission denied — click the map to place the pin.'
            : 'Could not determine your location — click the map instead.',
        );
      },
      { enableHighAccuracy: false, timeout: 8000, maximumAge: 60000 },
    );
  }

  return (
    <div>
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <p className="text-xs text-slate-400">
          Click on the map or drag the pin to your exact business address.
        </p>
        <button
          type="button"
          onClick={useMyLocation}
          disabled={locating}
          className="inline-flex items-center gap-1.5 rounded-lg border border-sky-400/30 bg-sky-400/10 px-3 py-1.5 text-xs font-semibold text-sky-200 transition hover:bg-sky-400/20 disabled:opacity-60"
        >
          {locating ? 'Locating…' : 'Use my current location'}
        </button>
      </div>
      <div
        ref={containerRef}
        className={`h-64 w-full overflow-hidden rounded-2xl border bg-[#0a1c26] ${
          error ? 'border-rose-400/60' : 'border-white/10'
        }`}
        aria-label="Business location map"
      />
      <div className="mt-2 flex items-center justify-between gap-2 text-xs">
        {value ? (
          <span className="font-mono text-sky-200">
            {value.lat.toFixed(5)}, {value.lng.toFixed(5)}
          </span>
        ) : (
          <span className="text-slate-400">
            No location selected yet — click the map to place the pin.
          </span>
        )}
      </div>
      {(error || geoMessage) && (
        <p className="mt-1.5 text-xs text-rose-300">{error ?? geoMessage}</p>
      )}
    </div>
  );
}
