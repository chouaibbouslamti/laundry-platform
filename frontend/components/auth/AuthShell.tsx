import type { ReactNode } from 'react';

interface AuthShellProps {
  title: string;
  subtitle: string;
  wide?: boolean;
  children: ReactNode;
}

export default function AuthShell({ title, subtitle, wide, children }: AuthShellProps) {
  return (
    <main className="flex min-h-[calc(100vh-4rem)] items-start justify-center px-4 py-10 sm:items-center sm:py-14">
      <div
        className={`w-full ${wide ? 'max-w-2xl' : 'max-w-lg'} rounded-3xl border border-white/10 bg-[#06141d]/70 p-6 shadow-2xl shadow-black/50 backdrop-blur-2xl sm:p-8`}
      >
        <div className="mb-6 flex flex-col items-center text-center">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src="/iclean/logo-white.png" alt="iclean" className="h-9 w-auto" />
          <h1 className="mt-5 text-2xl font-bold tracking-tight text-white sm:text-3xl">
            {title}
          </h1>
          <p className="mt-2 text-sm text-slate-300">{subtitle}</p>
        </div>
        {children}
      </div>
    </main>
  );
}
