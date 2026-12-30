import type { Metadata } from 'next';

export const metadata: Metadata = {
  title: 'Laundry requests — iclean',
  description: 'Post a laundry request and receive quotes from nearby providers.',
};

export default function RequestLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return children;
}