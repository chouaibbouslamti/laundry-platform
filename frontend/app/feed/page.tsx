import type { Metadata } from 'next';
import FeedView from '@/components/posts/FeedView';

export const metadata: Metadata = {
  title: 'Provider feed — iclean',
  description: 'Laundry announcements, services and prices from providers near you.',
};

export default function FeedPage() {
  return <FeedView />;
}
