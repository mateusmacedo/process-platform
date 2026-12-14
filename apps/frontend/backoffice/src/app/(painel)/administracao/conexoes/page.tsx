import type { Metadata } from 'next';

import { ConnectionsScreen } from './connections-screen';

export const metadata: Metadata = { title: 'Conexões' };

export default function ConnectionsPage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <h1 className="h4">Conexões</h1>
        <ConnectionsScreen />
      </div>
    </div>
  );
}
