interface Props {
  params: Promise<{ id: string }>;
}

export async function generateStaticParams() {
  return [{ id: '1' }, { id: '2' }, { id: '3' }];
}

export default async function ProviderDetailPage({ params }: Props) {
  const { id } = await params;
  return (
    <main className="min-h-screen flex items-center justify-center">
      <h1 className="text-3xl font-bold text-gray-900">Provider {id}</h1>
    </main>
  );
}