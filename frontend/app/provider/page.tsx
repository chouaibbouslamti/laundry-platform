import RoleGate from '@/components/auth/RoleGate';
import ProviderDashboard from '@/components/provider/ProviderDashboard';

export default function ProviderDashboardPage() {
  return (
    <RoleGate require="provider" title="the provider workspace">
      <ProviderDashboard />
    </RoleGate>
  );
}
