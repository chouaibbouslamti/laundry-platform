import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader } from '@/components/ui/card';
import { useParams } from 'next/navigation';

export default function ProviderDetailsPage() {
  const { id } = useParams();
  
  // Mock provider data
  const provider = {
    id: id || '1',
    name: 'Laundry Elite',
    tagline: 'Premium garment care since 2010',
    location: 'Portland, OR',
    rating: 4.9,
    bio: 'Specializing in premium fabric care with over 15 years of experience. Our team treats every garment with the utmost care and attention to detail.',
    services: [
      { name: 'Wash & Fold', price: '$1.29/kg', description: 'Cleaned, dried, and folded by weight' },
      { name: 'Dry Clean', price: '$1.79/kg', description: 'Specialized dry cleaning for delicate fabrics' },
      { name: 'Ironing Only', price: '$0.89/item', description: 'Professional pressing and finishing' },
    ],
    image: '/placeholder-provider-1.jpg',
  };

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <nav className="bg-deep-ink/5 py-4 px-4 mb-6">
        <div className="container mx-auto flex items-center justify-between">
          <Link href="/providers" className="text-xl font-display font-bold text-deep-ink">
            Back to Providers
          </Link>
          <div>
            <h1 className="text-xl font-medium text-deep-ink">
              {provider.name}
            </h1>
          </div>
        </div>
      </nav>

      <div className="container mx-auto px-4 max-w-4xl">
        <div className="grid lg:grid-cols-2 gap-8">
          {/* Provider Image Section */}
          <div>
            <Image
              src={provider.image}
              alt={provider.name}
              width={600}
              height={400}
              className="rounded-lg object-cover shadow-rich"
              loading="lazy"
            />
          </div>

          {/* Provider Info Section */}
          <div>
            <h2 className="text-3xl md:text-4xl font-display font-bold text-deep-ink mb-4">
              {provider.name}
            </h1>
            <p className="text-burnt-copper mb-6">{provider.tagline}</p>
            
            <div className="mb-6">
              <p className="text-deep-ink/60 mb-2">Location</p>
              <p className="text-deep-ink">{provider.location}</p>
            </div>
            
            <div className="mb-6">
              <p className="text-deep-ink/60 mb-2">Rating</p>
              <div className="flex items-center gap-2">
                <svg className="w-5 h-5 text-yellow-500 stroke-current" fill="none" viewBox="0 0 24 24">
                  <path strokeLinecap="round" strokeLinejoin="round" d="M12 6v6l4 4" />
                </svg>
                <span className="text-deep-ink">4.9</span>
              </div>
            </div>
            
            <div className="mt-8 pt-6 border-t border-border">
              <p className="text-deep-ink/60 mb-4">{provider.bio}</p>
              <Button 
                variant="primary" 
                className="w-full"
              >
                Request a Quote
              </Button>
            </div>
          </div>
        </div>
      </div>
    </main>
  );
}