import Link from 'next/link';

const navLinks = [
  { href: '/providers', label: 'Providers' },
  { href: '/request', label: 'New Request' },
  { href: '/quotations', label: 'Quotations' },
  { href: '/order', label: 'Track Order' },
  { href: '/custody', label: 'Custody' },
  { href: '/provider', label: 'Provider' },
  { href: '/admin', label: 'Admin' },
];

interface SiteHeaderProps {
  title?: string;
  tone?: 'light' | 'dark';
}

export function SiteHeader({ title, tone = 'light' }: SiteHeaderProps) {
  const isDark = tone === 'dark';
  return (
    <header
      className={
        isDark
          ? 'border-b border-white/10 bg-deep-ink/95 text-white'
          : 'border-b border-border bg-warm-ivory/90 text-deep-ink'
      }
    >
      <div className="container mx-auto flex flex-col gap-3 px-4 py-4 md:flex-row md:items-center md:justify-between">
        <div className="flex items-center justify-between gap-4">
          <Link href="/" className="font-display text-xl font-bold tracking-tight">
            Laundry <span className="text-burnt-copper">Platform</span>
          </Link>
          {title ? (
            <span
              className={
                isDark
                  ? 'text-sm font-medium text-white/70 md:hidden'
                  : 'text-sm font-medium text-deep-ink/60 md:hidden'
              }
            >
              {title}
            </span>
          ) : null}
        </div>

        <nav aria-label="Primary" className="flex items-center gap-1 overflow-x-auto text-sm">
          {navLinks.map((link) => (
            <Link
              key={link.href}
              href={link.href}
              className={
                isDark
                  ? 'whitespace-nowrap rounded-md px-3 py-1.5 text-white/70 transition-colors hover:bg-white/10 hover:text-white'
                  : 'whitespace-nowrap rounded-md px-3 py-1.5 text-deep-ink/70 transition-colors hover:bg-soft-paper hover:text-deep-ink'
              }
            >
              {link.label}
            </Link>
          ))}
          {title ? (
            <span
              className={
                isDark
                  ? 'ml-2 hidden whitespace-nowrap pl-2 text-sm font-medium text-white/80 md:inline'
                  : 'ml-2 hidden whitespace-nowrap border-l border-border pl-2 text-sm font-medium text-deep-ink/80 md:inline'
              }
            >
              {title}
            </span>
          ) : null}
        </nav>
      </div>
    </header>
  );
}
