import type { Metadata, Viewport } from 'next';
import type { ReactNode } from 'react';
import './globals.css';

export const metadata: Metadata = {
  title: {
    default: 'Laundry Platform — Premium Garment Care',
    template: '%s | Laundry Platform',
  },
  description:
    'Premium garment-care platform connecting customers with verified laundry providers. Pickup, evidence, custody and delivery in one place.',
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
      </body>
    </html>
  );
}
