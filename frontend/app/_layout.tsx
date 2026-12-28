import './globals.css';
import type { ReactNode } from 'react';

export default function RootLayout({
  children,
}: {
  children: ReactNode;
}) {
  return (
    <html lang="en">
      <body className="bg-warm-ivory text-deep-ink antialiased">
        {children}
      </body>
    </html>
  );
}