import RoleGate from '@/components/auth/RoleGate';

export default function AdminPage() {
  return (
    <RoleGate require="admin" title="the admin area">
      <main className="flex min-h-[calc(100vh-4rem)] items-center justify-center px-4">
        <div className="rounded-3xl border border-white/10 bg-[#06141d]/60 px-8 py-10 text-center backdrop-blur-xl">
          <h1 className="text-3xl font-bold text-white">Admin</h1>
          <p className="mt-2 text-sm text-slate-300">
            Admin dashboard placeholder — the admin workspace will be built next.
          </p>
        </div>
      </main>
    </RoleGate>
  );
}
