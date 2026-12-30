import type { Metadata, Viewport } from 'next';
import 'leaflet/dist/leaflet.css';
import SiteHeader from '@/components/SiteHeader';
import { AuthProvider } from '@/lib/auth';
import './globals.css';

export const metadata: Metadata = {
  title: 'iclean · Laundry Platform',
  description: 'Trust-first laundry marketplace',
};

export const viewport: Viewport = {
  width: 'device-width',
  initialScale: 1,
  themeColor: '#0a1c26',
};

export default function RootLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <html lang="en">
      <body className="min-h-screen text-white antialiased">
        {/* Fixed platform background — every component renders on top of it */}
        <div className="platform-background" aria-hidden="true" />
        <AuthProvider>
          <div className="relative flex min-h-screen flex-col">
            <SiteHeader />
            <div className="flex-1">{children}</div>
          </div>
        </AuthProvider>
      </body>
    </html>
  );
}
