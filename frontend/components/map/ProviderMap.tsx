'use client';

import L from 'leaflet';
import { useEffect, useRef } from 'react';
import type { ProviderSummary } from '@/lib/api';
import { formatMad, providerCoordinates } from '@/lib/providers';

interface ProviderMapProps {
  providers: ProviderSummary[];
  userLocation: { lat: number; lng: number } | null;
  selectedId: string | null;
  onSelect: (id: string) => void;
}

const DEFAULT_CENTER: [number, number] = [33.5731, -7.5898];

function escapeHtml(value: string): string {
  return value.replace(/[&<>"']/g, (char) => {
    switch (char) {
      case '&':
        return '&amp;';
      case '<':
        return '&lt;';
      case '>':
        return '&gt;';
      case '"':
        return '&quot;';
      default:
        return '&#39;';
    }
  });
}

function pricePinIcon(label: string, selected: boolean): L.DivIcon {
  return L.divIcon({
    className: 'provider-pin-wrapper',
    html: `<div class="provider-pin${selected ? ' provider-pin-selected' : ''}"><span>${escapeHtml(label)}</span></div>`,
    iconSize: [0, 0],
    iconAnchor: [0, 0],
  });
}

export default function ProviderMap({
  providers,
  userLocation,
  selectedId,
  onSelect,
}: ProviderMapProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<L.Map | null>(null);
  const markersRef = useRef<L.LayerGroup | null>(null);
  const onSelectRef = useRef(onSelect);
  onSelectRef.current = onSelect;

  useEffect(() => {
    if (!containerRef.current || mapRef.current) {
      return;
    }
    const map = L.map(containerRef.current, {
      zoomControl: true,
      attributionControl: true,
      scrollWheelZoom: false,
    }).setView(DEFAULT_CENTER, 12);
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution:
        '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map);
    markersRef.current = L.layerGroup().addTo(map);
    mapRef.current = map;
    const resizeTimer = window.setTimeout(() => map.invalidateSize(), 120);
    return () => {
      window.clearTimeout(resizeTimer);
      map.remove();
      mapRef.current = null;
      markersRef.current = null;
    };
  }, []);

  useEffect(() => {
    const map = mapRef.current;
    const layer = markersRef.current;
    if (!map || !layer) {
      return;
    }
    layer.clearLayers();

    if (userLocation) {
      L.marker([userLocation.lat, userLocation.lng], {
        icon: L.divIcon({
          className: 'user-pin-wrapper',
          html: '<span class="user-pin"></span>',
          iconSize: [18, 18],
          iconAnchor: [9, 9],
        }),
        interactive: false,
        zIndexOffset: 300,
        title: 'Your location',
      }).addTo(layer);
    }

    providers.forEach((provider) => {
      const coords = providerCoordinates(provider);
      if (!coords) {
        return;
      }
      const label =
        provider.startingPrice !== null
          ? `from ${formatMad(provider.startingPrice, provider.currency)}`
          : provider.businessName.slice(0, 18);
      const marker = L.marker([coords.lat, coords.lng], {
        icon: pricePinIcon(label, provider.id === selectedId),
        title: provider.businessName,
        zIndexOffset: provider.id === selectedId ? 500 : 0,
      });
      marker.on('click', () => onSelectRef.current(provider.id));
      marker.addTo(layer);
    });
  }, [providers, userLocation, selectedId]);

  useEffect(() => {
    const map = mapRef.current;
    if (!map) {
      return;
    }
    const points: [number, number][] = [];
    if (userLocation) {
      points.push([userLocation.lat, userLocation.lng]);
    }
    providers.forEach((provider) => {
      const coords = providerCoordinates(provider);
      if (coords) {
        points.push([coords.lat, coords.lng]);
      }
    });
    if (points.length === 0) {
      map.setView(DEFAULT_CENTER, 11);
    } else if (points.length === 1) {
      map.setView(points[0], 13);
    } else {
      map.fitBounds(L.latLngBounds(points), { padding: [48, 48], maxZoom: 14 });
    }
  }, [providers, userLocation]);

  return (
    <div
      ref={containerRef}
      className="h-[420px] w-full overflow-hidden rounded-3xl border border-white/10 bg-[#0a1c26] shadow-2xl shadow-black/40 sm:h-[480px]"
      aria-label="Map of providers"
    />
  );
}
