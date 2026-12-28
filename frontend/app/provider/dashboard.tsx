import Image from 'next/image';
import Link from 'next/link';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader } from '@/components/ui/card';
import { useState } from 'react';

export default function ProviderDashboard() {
  const [view, setView] = useState('requests');

  const requests = [
    { id: '1', status: 'new', title: 'Linen Service Request', time: '2 hours ago' },
    { id: '2', status: 'accepted', title: 'Premium Dry Clean', time: 'Yesterday' },
    { id: '3', status: 'active', title: 'Wash & Fold Order', time: '3 days ago' },
  ];

  const tabs = ['Requests', 'Quotations', 'Active Orders', 'Completed Orders'];

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <nav className="bg-deep-ink/5 py-4 px-4 mb-6">
        <div className="container mx-auto flex items-center justify-between">
          <Link href="/" className="text-xl font-display font-bold text-deep-ink">
            Laundry Platform
          </Link>
          <div className="flex gap-2">
            {tabs.map((tab) => (
              <Button
                variant={view === tab ? 'primary' : 'outline'}
                key={tab}
                onClick={() => setView(tab)}
              >
                {tab}
              </Button>
            ))}
          </div>
        </div>
      </nav>

      <section className="container mx-auto px-4 py-8">
        {view === 'requests' && (
          <div className="space-y-4">
            {requests.map((req) => (
              <Card key={req.id} className="border-y border-border">
                <CardHeader className="p-3 border-b border-border">
                  <div className="flex items-start gap-3">
                    <div className="w-8 h-8 rounded-md bg-${req.status === 'new' ? 'burnt-copper' : 'deeper-ink'} text-white text-sm flex items-center justify-center">
                      {req.status.charAt(0)}
                    </div>
                    <div>
                      <h3 className="font-medium text-deep-ink">{req.title}</h1>
                      <p className="text-deep-ink/60 text-sm">{req.time}</p>
                    </div>
                  </div>
                </CardHeader>
                <CardContent className="p-4">
                  <p className="text-deep-ink/60 text-sm">{req.id}</p>
                </CardContent>
              </Card>
            ))}
          </div>
        )}
      </section>
    </main>
  );
}