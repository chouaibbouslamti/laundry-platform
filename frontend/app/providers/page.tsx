import type { Metadata } from 'next';
import ProviderDiscovery from '@/components/providers/ProviderDiscovery';

export const metadata: Metadata = {
  title: 'Find providers · iclean',
  description: 'Discover verified laundry providers near you or by city.',
};

export default function ProvidersPage() {
  return <ProviderDiscovery />;
}
