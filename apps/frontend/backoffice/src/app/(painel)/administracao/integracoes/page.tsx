import type { Metadata } from 'next';

import { IntegrationsScreen } from './integrations-screen';

export const metadata: Metadata = { title: 'Integrações' };

export default function IntegrationsPage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <h1 className="h4">Integrações</h1>
        <h2 className="h6 text-body-secondary">Webhooks</h2>
        <IntegrationsScreen />
      </div>
    </div>
  );
}
