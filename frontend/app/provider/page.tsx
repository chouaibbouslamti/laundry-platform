'use client';

import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { SiteHeader } from '@/components/site-header';

const tabs = [
  { id: 'requests', label: 'Requests' },
  { id: 'quotations', label: 'Quotations' },
  { id: 'active', label: 'Active Orders' },
  { id: 'completed', label: 'Completed Orders' },
] as const;

type TabId = (typeof tabs)[number]['id'];
type RequestStatus = 'new' | 'accepted' | 'declined';

const initialRequests = [
  { id: 'REQ-2041', title: 'Wash & Fold — 8.5 kg', customer: 'Amelia R.', time: '2 hours ago', status: 'new' as RequestStatus },
  { id: 'REQ-2038', title: 'Dry Clean — 4 garments', customer: 'Jonas M.', time: 'Yesterday', status: 'new' as RequestStatus },
  { id: 'REQ-2033', title: 'Ironing Only — 12 items', customer: 'Priya S.', time: '3 days ago', status: 'new' as RequestStatus },
];

const quotations = [
  { id: 'QUO-118', request: 'REQ-2041', amount: '$10.97', status: 'Awaiting customer' },
  { id: 'QUO-117', request: 'REQ-2038', amount: '$7.16', status: 'Accepted' },
  { id: 'QUO-112', request: 'REQ-2029', amount: '$18.40', status: 'Expired' },
];

const activeOrders = [
  { id: 'ORD-1001', customer: 'Amelia R.', service: 'Wash & Fold', stage: 'Custody locked', due: 'Tomorrow' },
  { id: 'ORD-0998', customer: 'Jonas M.', service: 'Dry Clean', stage: 'In care', due: 'Fri' },
  { id: 'ORD-0994', customer: 'Priya S.', service: 'Ironing Only', stage: 'Ready for return', due: 'Today' },
];

const completedOrders = [
  { id: 'ORD-0981', customer: 'Amelia R.', service: 'Wash & Fold', total: '$12.40', rating: 5 },
  { id: 'ORD-0977', customer: 'Jonas M.', service: 'Dry Clean', total: '$14.32', rating: 4 },
];

const statusStyles: Record<RequestStatus, string> = {
  new: 'bg-cinematic-amber/20 text-deep-ink',
  accepted: 'bg-success/10 text-success',
  declined: 'bg-error/10 text-error',
};

export default function ProviderDashboardPage() {
  const [view, setView] = useState<TabId>('requests');
  const [requestStatuses, setRequestStatuses] = useState<Record<string, RequestStatus>>({});

  function setRequestStatus(id: string, status: RequestStatus) {
    setRequestStatuses((prev) => ({ ...prev, [id]: status }));
  }

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader title="Provider Dashboard" />

      <section className="container mx-auto px-4 py-10 md:py-12">
        <div className="mb-8 flex flex-col gap-5 md:flex-row md:items-end md:justify-between">
          <div>
            <p className="eyebrow mb-3">Provider workspace</p>
            <h1 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
              Laundry Elite
            </h1>
            <p className="mt-2 text-sm text-deep-ink/60">
              Manage incoming requests, quotations, and active orders.
            </p>
          </div>
        </div>

        {/* Tabs */}
        <div
          role="tablist"
          aria-label="Provider dashboard sections"
          className="mb-8 flex gap-1 overflow-x-auto border-b border-border"
        >
          {tabs.map((tab) => {
            const active = view === tab.id;
            return (
              <button
                key={tab.id}
                role="tab"
                aria-selected={active}
                type="button"
                onClick={() => setView(tab.id)}
                className={`whitespace-nowrap border-b-2 px-4 py-2.5 text-sm font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-cinematic-amber ${
                  active
                    ? 'border-burnt-copper text-deep-ink'
                    : 'border-transparent text-deep-ink/55 hover:text-deep-ink'
                }`}
              >
                {tab.label}
              </button>
            );
          })}
        </div>

        {view === 'requests' ? (
          <div className="space-y-4">
            {initialRequests.map((request) => {
              const status = requestStatuses[request.id] ?? request.status;
              return (
                <Card key={request.id}>
                  <div className="flex flex-col gap-4 p-5 sm:flex-row sm:items-center sm:justify-between">
                    <div className="flex items-start gap-4">
                      <span
                        className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-md text-sm font-bold text-white ${
                          status === 'new'
                            ? 'bg-burnt-copper'
                            : status === 'accepted'
                              ? 'bg-deep-ink'
                              : 'bg-deep-ink/30'
                        }`}
                      >
                        {request.customer.charAt(0)}
                      </span>
                      <div>
                        <div className="flex flex-wrap items-center gap-2">
                          <h2 className="font-display text-xl font-semibold">{request.title}</h2>
                          <span
                            className={`rounded-md px-2 py-0.5 text-xs font-semibold ${statusStyles[status]}`}
                          >
                            {status === 'new' ? 'New' : status === 'accepted' ? 'Accepted' : 'Declined'}
                          </span>
                        </div>
                        <p className="mt-1 text-sm text-deep-ink/55">
                          {request.id} · {request.customer} · {request.time}
                        </p>
                      </div>
                    </div>

                    {status === 'new' ? (
                      <div className="flex shrink-0 gap-2">
                        <Button
                          size="sm"
                          onClick={() => setRequestStatus(request.id, 'accepted')}
                        >
                          Accept
                        </Button>
                        <Button
                          size="sm"
                          variant="ghost"
                          onClick={() => setRequestStatus(request.id, 'declined')}
                        >
                          Decline
                        </Button>
                      </div>
                    ) : (
                      <Button
                        size="sm"
                        variant="outline"
                        onClick={() => setRequestStatus(request.id, 'new')}
                      >
                        Reopen
                      </Button>
                    )}
                  </div>
                </Card>
              );
            })}
          </div>
        ) : null}

        {view === 'quotations' ? (
          <div className="overflow-x-auto">
            <table className="w-full min-w-[560px] border-collapse text-left text-sm">
              <thead>
                <tr className="border-b border-border text-xs uppercase tracking-wide text-deep-ink/50">
                  <th className="py-3 pr-4 font-medium">Quotation</th>
                  <th className="py-3 pr-4 font-medium">Request</th>
                  <th className="py-3 pr-4 font-medium">Amount</th>
                  <th className="py-3 font-medium">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border">
                {quotations.map((q) => (
                  <tr key={q.id}>
                    <td className="py-3 pr-4 font-medium">{q.id}</td>
                    <td className="py-3 pr-4 text-deep-ink/65">{q.request}</td>
                    <td className="py-3 pr-4 font-semibold text-burnt-copper">{q.amount}</td>
                    <td className="py-3 text-deep-ink/65">{q.status}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}

        {view === 'active' ? (
          <div className="grid gap-4 md:grid-cols-3">
            {activeOrders.map((order) => (
              <Card key={order.id} className="p-5">
                <p className="text-xs uppercase tracking-wide text-deep-ink/45">{order.id}</p>
                <h2 className="mt-2 font-display text-xl font-semibold">{order.customer}</h2>
                <p className="mt-1 text-sm text-deep-ink/60">{order.service}</p>
                <div className="mt-4 border-t border-border pt-3 text-sm">
                  <p className="font-medium">{order.stage}</p>
                  <p className="mt-1 text-deep-ink/50">Due {order.due}</p>
                </div>
              </Card>
            ))}
          </div>
        ) : null}

        {view === 'completed' ? (
          <div className="grid gap-4 md:grid-cols-2">
            {completedOrders.map((order) => (
              <Card key={order.id} className="p-5">
                <div className="flex items-start justify-between gap-4">
                  <div>
                    <p className="text-xs uppercase tracking-wide text-deep-ink/45">{order.id}</p>
                    <h2 className="mt-2 font-display text-xl font-semibold">{order.customer}</h2>
                    <p className="mt-1 text-sm text-deep-ink/60">{order.service}</p>
                  </div>
                  <div className="text-right">
                    <p className="font-semibold text-burnt-copper">{order.total}</p>
                    <p className="mt-1 text-sm text-deep-ink/55">{order.rating} ★</p>
                  </div>
                </div>
              </Card>
            ))}
          </div>
        ) : null}
      </section>
    </main>
  );
}
