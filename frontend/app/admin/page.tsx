'use client';

import { useState } from 'react';
import { Button } from '@/components/ui/button';
import { Card } from '@/components/ui/card';
import { SiteHeader } from '@/components/site-header';

const tabs = [
  { id: 'verification', label: 'Verification queue' },
  { id: 'disputes', label: 'Disputes' },
  { id: 'ledger', label: 'Ledger' },
  { id: 'audit', label: 'Audit log' },
] as const;

type TabId = (typeof tabs)[number]['id'];

type QueueStatus = 'pending' | 'approved' | 'changes';
type DisputeStatus = 'open' | 'resolved';

const initialQueue = [
  {
    id: 'VQ-104',
    name: 'Harbor Steam Co.',
    location: 'Portland, OR',
    submitted: '2 hours ago',
    contact: 'Maya T.',
    docs: ['Business registration', 'Owner ID', 'Insurance certificate'],
  },
  {
    id: 'VQ-103',
    name: 'Crescent Cleaners',
    location: 'Seattle, WA',
    submitted: 'Yesterday',
    contact: 'Daniel K.',
    docs: ['Business registration', 'Owner ID'],
  },
  {
    id: 'VQ-102',
    name: 'Palm & Press',
    location: 'San Diego, CA',
    submitted: '2 days ago',
    contact: 'Sofia L.',
    docs: ['Business registration', 'Owner ID', 'Insurance certificate', 'Equipment list'],
  },
];

const initialDisputes = [
  {
    id: 'DSP-318',
    order: '#1001',
    customer: 'Amelia R.',
    provider: 'Laundry Elite',
    issue: 'Missing garment from return inventory',
    opened: 'Today',
  },
  {
    id: 'DSP-312',
    order: '#0988',
    customer: 'Jonas M.',
    provider: 'Coastal Care',
    issue: 'Delayed collection window',
    opened: 'Yesterday',
  },
  {
    id: 'DSP-304',
    order: '#0971',
    customer: 'Priya S.',
    provider: 'Silk & Sable',
    issue: 'Stain treatment not completed',
    opened: '3 days ago',
  },
];

const ledgerEntries = [
  { id: 'LED-9004', date: 'Today', account: 'Platform revenue', description: 'Commission — Order #1001', debit: '—', credit: '$4.38' },
  { id: 'LED-9003', date: 'Today', account: 'Provider receivable', description: 'Commission — Order #1001', debit: '$4.38', credit: '—' },
  { id: 'LED-9002', date: 'Today', account: 'Platform revenue', description: 'Commission — Order #0998', debit: '—', credit: '$2.86' },
  { id: 'LED-9001', date: 'Yesterday', account: 'Provider receivable', description: 'Commission — Order #0998', debit: '$2.86', credit: '—' },
];

const auditEvents = [
  { id: 'AUD-5521', time: '10:42', actor: 'Ops · Admin', category: 'Provider', action: 'Approved provider profile · Crescent Cleaners' },
  { id: 'AUD-5520', time: '10:18', actor: 'System', category: 'Custody', action: 'Locked custody revision · Order #1001' },
  { id: 'AUD-5519', time: '09:55', actor: 'Amelia R.', category: 'Booking', action: 'Accepted quotation QUO-117' },
  { id: 'AUD-5518', time: '09:31', actor: 'Jonas M.', category: 'Dispute', action: 'Opened dispute DSP-318' },
  { id: 'AUD-5517', time: '08:50', actor: 'Ops · Admin', category: 'Money', action: 'Published commission policy v3' },
];

const queueStatusStyles: Record<QueueStatus, string> = {
  pending: 'bg-cinematic-amber/25 text-deep-ink',
  approved: 'bg-success/10 text-success',
  changes: 'bg-error/10 text-error',
};

const queueStatusLabels: Record<QueueStatus, string> = {
  pending: 'Pending review',
  approved: 'Approved',
  changes: 'Changes requested',
};

const auditCategories = ['All', 'Provider', 'Custody', 'Booking', 'Dispute', 'Money'];

export default function AdminConsolePage() {
  const [view, setView] = useState<TabId>('verification');
  const [queueStatuses, setQueueStatuses] = useState<Record<string, QueueStatus>>({});
  const [disputeStatuses, setDisputeStatuses] = useState<Record<string, DisputeStatus>>({});
  const [auditFilter, setAuditFilter] = useState('All');

  const visibleAudit =
    auditFilter === 'All' ? auditEvents : auditEvents.filter((event) => event.category === auditFilter);

  return (
    <main className="min-h-screen bg-warm-ivory text-deep-ink">
      <SiteHeader title="Admin Console" />

      <section className="container mx-auto px-4 py-10 md:py-12">
        <div className="mb-8 max-w-2xl">
          <p className="eyebrow mb-3">Operations</p>
          <h1 className="font-display text-4xl font-bold tracking-tight md:text-5xl">
            Admin console
          </h1>
          <p className="mt-4 leading-relaxed text-deep-ink/70">
            Review provider applications, resolve disputes, and keep the ledger and audit trail
            accountable.
          </p>
        </div>

        {/* Overview metrics */}
        <div className="mb-8 grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[
            { label: 'Listed providers', value: '24', note: '3 awaiting verification' },
            { label: 'Open disputes', value: '2', note: '1 older than 24h' },
            { label: 'Orders in custody', value: '9', note: 'Across 5 providers' },
            { label: 'Platform revenue', value: '$1,284.60', note: 'This month' },
          ].map((metric) => (
            <div key={metric.label} className="rounded-lg border border-border bg-white/60 p-5">
              <p className="text-xs uppercase tracking-wide text-deep-ink/50">{metric.label}</p>
              <p className="mt-2 font-display text-3xl font-semibold">{metric.value}</p>
              <p className="mt-1 text-xs text-deep-ink/50">{metric.note}</p>
            </div>
          ))}
        </div>

        {/* Tabs */}
        <div
          role="tablist"
          aria-label="Admin console sections"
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

        {/* Verification queue */}
        {view === 'verification' ? (
          <div className="space-y-4">
            {initialQueue.map((application) => {
              const status = queueStatuses[application.id] ?? 'pending';
              return (
                <Card key={application.id}>
                  <div className="flex flex-col gap-5 p-5 lg:flex-row lg:items-start lg:justify-between">
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <h2 className="font-display text-2xl font-semibold">{application.name}</h2>
                        <span
                          className={`rounded-md px-2 py-0.5 text-xs font-semibold ${queueStatusStyles[status]}`}
                        >
                          {queueStatusLabels[status]}
                        </span>
                      </div>
                      <p className="mt-1 text-sm text-deep-ink/55">
                        {application.id} · {application.location} · Contact {application.contact} ·{' '}
                        {application.submitted}
                      </p>
                      <ul className="mt-4 flex flex-wrap gap-2">
                        {application.docs.map((doc) => (
                          <li
                            key={doc}
                            className="rounded-md border border-border px-2 py-0.5 text-xs text-deep-ink/70"
                          >
                            {doc}
                          </li>
                        ))}
                      </ul>
                    </div>

                    <div className="flex shrink-0 flex-col gap-2 sm:flex-row lg:flex-col xl:flex-row">
                      <Button
                        size="sm"
                        disabled={status === 'approved'}
                        onClick={() =>
                          setQueueStatuses((prev) => ({ ...prev, [application.id]: 'approved' }))
                        }
                      >
                        {status === 'approved' ? 'Approved' : 'Approve'}
                      </Button>
                      <Button
                        size="sm"
                        variant="outline"
                        disabled={status === 'changes'}
                        onClick={() =>
                          setQueueStatuses((prev) => ({ ...prev, [application.id]: 'changes' }))
                        }
                      >
                        Request changes
                      </Button>
                    </div>
                  </div>
                </Card>
              );
            })}
          </div>
        ) : null}

        {/* Disputes */}
        {view === 'disputes' ? (
          <div className="space-y-4">
            {initialDisputes.map((dispute) => {
              const status = disputeStatuses[dispute.id] ?? 'open';
              return (
                <Card key={dispute.id}>
                  <div className="flex flex-col gap-4 p-5 sm:flex-row sm:items-start sm:justify-between">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <h2 className="font-display text-2xl font-semibold">{dispute.id}</h2>
                        <span
                          className={`rounded-md px-2 py-0.5 text-xs font-semibold ${
                            status === 'open'
                              ? 'bg-cinematic-amber/25 text-deep-ink'
                              : 'bg-success/10 text-success'
                          }`}
                        >
                          {status === 'open' ? 'Open' : 'Resolved'}
                        </span>
                      </div>
                      <p className="mt-1 text-sm text-deep-ink/55">
                        Order {dispute.order} · {dispute.customer} vs {dispute.provider} · Opened{' '}
                        {dispute.opened}
                      </p>
                      <p className="mt-3 text-sm text-deep-ink/80">{dispute.issue}</p>
                    </div>

                    <div className="shrink-0">
                      {status === 'open' ? (
                        <Button
                          size="sm"
                          onClick={() =>
                            setDisputeStatuses((prev) => ({ ...prev, [dispute.id]: 'resolved' }))
                          }
                        >
                          Mark resolved
                        </Button>
                      ) : (
                        <Button
                          size="sm"
                          variant="outline"
                          onClick={() =>
                            setDisputeStatuses((prev) => ({ ...prev, [dispute.id]: 'open' }))
                          }
                        >
                          Reopen
                        </Button>
                      )}
                    </div>
                  </div>
                </Card>
              );
            })}
          </div>
        ) : null}

        {/* Ledger */}
        {view === 'ledger' ? (
          <div>
            <div className="mb-6 grid gap-4 sm:grid-cols-3">
              <div className="rounded-lg bg-soft-paper p-5">
                <p className="text-xs uppercase tracking-wide text-deep-ink/50">Platform revenue</p>
                <p className="mt-2 font-display text-3xl font-semibold">$1,284.60</p>
              </div>
              <div className="rounded-lg bg-soft-paper p-5">
                <p className="text-xs uppercase tracking-wide text-deep-ink/50">
                  Provider receivables
                </p>
                <p className="mt-2 font-display text-3xl font-semibold">$3,912.40</p>
              </div>
              <div className="rounded-lg bg-soft-paper p-5">
                <p className="text-xs uppercase tracking-wide text-deep-ink/50">Ledger status</p>
                <p className="mt-2 font-display text-3xl font-semibold text-success">Balanced</p>
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full min-w-[680px] border-collapse text-left text-sm">
                <thead>
                  <tr className="border-b border-border text-xs uppercase tracking-wide text-deep-ink/50">
                    <th className="py-3 pr-4 font-medium">Entry</th>
                    <th className="py-3 pr-4 font-medium">Date</th>
                    <th className="py-3 pr-4 font-medium">Account</th>
                    <th className="py-3 pr-4 font-medium">Description</th>
                    <th className="py-3 pr-4 text-right font-medium">Debit</th>
                    <th className="py-3 text-right font-medium">Credit</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border">
                  {ledgerEntries.map((entry) => (
                    <tr key={entry.id}>
                      <td className="py-3 pr-4 font-medium">{entry.id}</td>
                      <td className="py-3 pr-4 text-deep-ink/60">{entry.date}</td>
                      <td className="py-3 pr-4 text-deep-ink/70">{entry.account}</td>
                      <td className="py-3 pr-4 text-deep-ink/60">{entry.description}</td>
                      <td className="py-3 pr-4 text-right tabular-nums">{entry.debit}</td>
                      <td className="py-3 text-right tabular-nums">{entry.credit}</td>
                    </tr>
                  ))}
                </tbody>
                <tfoot>
                  <tr className="border-t border-deep-ink/20 font-semibold">
                    <td className="pt-3 pr-4" colSpan={4}>
                      Totals shown
                    </td>
                    <td className="pt-3 pr-4 text-right tabular-nums">$7.24</td>
                    <td className="pt-3 text-right tabular-nums">$7.24</td>
                  </tr>
                </tfoot>
              </table>
            </div>
          </div>
        ) : null}

        {/* Audit log */}
        {view === 'audit' ? (
          <div>
            <div className="mb-5 flex flex-wrap items-center gap-3">
              <label htmlFor="audit-filter" className="text-sm text-deep-ink/60">
                Filter by category
              </label>
              <select
                id="audit-filter"
                value={auditFilter}
                onChange={(e) => setAuditFilter(e.target.value)}
                className="h-10 rounded-md border border-border bg-soft-paper px-3 text-sm text-deep-ink focus:border-transparent focus:outline-none focus:ring-2 focus:ring-cinematic-amber"
              >
                {auditCategories.map((category) => (
                  <option key={category} value={category}>
                    {category}
                  </option>
                ))}
              </select>
            </div>

            <ol className="divide-y divide-border border-y border-border">
              {visibleAudit.map((event) => (
                <li key={event.id} className="grid gap-1 py-4 sm:grid-cols-[80px_1fr_auto] sm:items-baseline sm:gap-4">
                  <span className="font-mono text-xs text-deep-ink/45">{event.time}</span>
                  <div>
                    <p className="text-sm font-medium">{event.action}</p>
                    <p className="mt-0.5 text-xs text-deep-ink/50">
                      {event.actor} · {event.id}
                    </p>
                  </div>
                  <span className="justify-self-start rounded-md bg-soft-paper px-2 py-0.5 text-xs font-medium text-deep-ink/65 sm:justify-self-end">
                    {event.category}
                  </span>
                </li>
              ))}
            </ol>

            {visibleAudit.length === 0 ? (
              <p className="py-8 text-sm text-deep-ink/55">No audit events in this category.</p>
            ) : null}
          </div>
        ) : null}
      </section>
    </main>
  );
}
