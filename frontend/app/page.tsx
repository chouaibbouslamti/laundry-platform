import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { Avatar } from '@/components/ui/avatar';

export default function HomePage() {
  return (
    <main className="min-h-screen">
      {/* Hero Section */}
      <section className="bg-deep-ink py-24 px-4 sm:py-32 lg:py-48">
        <div className="container mx-auto text-center">
          <h1 className="text-5xl md:text-6xl lg:text-7xl font-display font-bold text-white mb-6 tracking-tight">
            <span className="relative">
              <span className="block">Laundry</span>
              <span className="block text-cinematic-amber">Platform</span>
            </span>
          </h1>
          <p className="text-xl md:text-2xl lg:text-3xl text-white/60 max-w-2xl mx-auto mb-8 leading-relaxed">
            Premium garment-care platform connecting customers with verified providers.
            Experience exceptional care from pickup to return.
          </p>
          <div className="grid grid-cols-2 gap-6 md:grid-cols-4 justify-center">
            <Button variant="primary" className="py-3 px-6">
              Find a Provider
            </Button>
            <Button variant="outline" className="py-3 px-6">
              How It Works
            </Button>
          </div>
        </div>
      </section>

      {/* Services Section - Light Background */}
      <section className="bg-warm-ivory py-16 px-4 sm:py-24 lg:py-32">
        <div className="container mx-auto">
          <h2 className="text-4xl md:text-5xl lg:text-6xl font-display font-bold text-deep-ink mb-6">
            Discover Services
          </h2>
          <p className="text-lg text-deep-ink/70 mb-8 leading-relaxed">
            Choose from premium garment-care services tailored to your needs.
            From gentle wash-and-fold to specialized dry cleaning, we have the
            right solution for every fabric.
          </p>
          <div className="grid grid-cols-2 gap-6 md:grid-cols-3">
            <Card>
              <CardHeader className="p-4">
                <h3 className="font-semibold text-deep-ink">Wash &amp; Fold</h3>
              </CardHeader>
              <CardContent className="p-4">
                <p className="text-deep-ink/70 text-sm">Cleaned, dried, and folded by weight</p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="p-4">
                <h3 className="font-semibold text-deep-ink">Dry Clean</h3>
              </CardHeader>
              <CardContent className="p-4">
                <p className="text-deep-ink/70 text-sm">Specialized dry cleaning for delicate fabrics</p>
              </CardContent>
            </Card>
            <Card>
              <CardHeader className="p-4">
                <h3 className="font-semibold text-deep-ink">Ironing Only</h3>
              </CardHeader>
              <CardContent className="p-4">
                <p className="text-deep-ink/70 text-sm">Professional pressing and finishing</p>
              </CardContent>
            </Card>
          </div>
        </div>
      </section>

      {/* Trust Section - Dark Background */}
      <section className="bg-deep-ink py-16 px-4 sm:py-24 lg:py-32">
        <div className="container mx-auto">
          <h2 className="text-4xl md:text-5xl lg:text-6xl font-display font-bold text-white mb-6">
            Why Customers Trust Us
          </h2>
          <p className="text-white/60 mb-8 max-w-2xl leading-relaxed">
            We believe in transparent, premium care. Every garment receives
            exceptional attention from qualified providers who understand
            fabric care intricacies.
          </p>
          <div className="grid grid-cols-3 gap-6 md:grid-cols-3">
            <div className="p-6 text-center">
              <div className="w-12 h-12 bg-burnt-copper rounded-lg mb-4 flex items-center justify-center">
                <svg className="w-6 h-6 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                  <path strokeLinecap="round" strokeLinejoin="round" d="M12 6v6l4 4" />
                </svg>
              </div>
              <p className="text-white/60 text-sm">Verified Providers</p>
            </div>
            <div className="p-6 text-center">
              <div className="w-12 h-12 bg-cinematic-amber rounded-lg mb-4 flex items-center justify-center">
                <svg className="w-6 h-6 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                  <path strokeLinecap="round" strokeLinejoin="round" d="M12 6v6l4 4" />
                </svg>
              </div>
              <p className="text-white/60 text-sm">Premium Care</p>
            </div>
            <div className="p-6 text-center">
              <div className="w-12 h-12 bg-mist-sage rounded-lg mb-4 flex items-center justify-center">
                <svg className="w-6 h-6 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                  <path strokeLinecap="round" strokeLinejoin="round" d="M12 6v6l4 4" />
                </svg>
              </div>
              <p className="text-white/60 text-sm">Satisfaction Guaranteed</p>
            </div>
          </div>
        </div>
      </section>

      {/* Final Call to Action - Dark Background */}
      <section className="bg-deep-ink py-24 px-4 sm:py-32 lg:py-48">
        <div className="container mx-auto text-center">
          <h2 className="text-5xl md:text-6xl lg:text-7xl font-display font-bold text-white mb-6">
            Start Your Journey
          </h2>
          <p className="text-white/60 mb-8 max-w-2xl mx-auto leading-relaxed">
            Experience premium garment care like never before. Your clothes deserve
            exceptional treatment from qualified professionals.
          </p>
          <div className="grid grid-cols-2 gap-6 md:grid-cols-4 justify-center">
            <Button variant="primary" className="py-3 px-8">
              Get Started
            </Button>
          </div>
        </div>
      </section>
    </main>
  );
}