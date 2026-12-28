import type { Metadata, Viewport } from 'next';
import type { ReactNode } from 'react';
import { PwaRegister } from '@/components/pwa-register';
import './globals.css';

export const metadata: Metadata = {
  title: {
    default: 'Laundry Platform — Premium Garment Care',
    template: '%s | Laundry Platform',
  },
  description:
    'Premium garment-care platform connecting customers with verified laundry providers. Pickup, evidence, custody and delivery in one place.',
  manifest: '/manifest.webmanifest',
  applicationName: 'Laundry Platform',
  appleWebApp: {
    capable: true,
    title: 'Laundry',
    statusBarStyle: 'black-translucent',
  },
  icons: {
    icon: [
      { url: '/icon.svg', type: 'image/svg+xml' },
      { url: '/icon-192.png', sizes: '192x192', type: 'image/png' },
      { url: '/icon-512.png', sizes: '512x512', type: 'image/png' },
    ],
    apple: [{ url: '/icon-192.png', sizes: '192x192', type: 'image/png' }],
  },
};

export const viewport: Viewport = {
  width: 'device-width',
  initialScale: 1,
  themeColor: '#111918',
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="en">
      <body className="min-h-screen bg-warm-ivory font-body text-deep-ink antialiased">
        {children}
        <PwaRegister />
      </body>
    </html>
  );
}
