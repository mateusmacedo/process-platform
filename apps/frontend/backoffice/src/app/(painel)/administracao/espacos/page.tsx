import type { Metadata } from 'next';

import { WorkspacesScreen } from './workspaces-screen';

export const metadata: Metadata = { title: 'Espaços de trabalho' };

export default function WorkspacesPage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <h1 className="h4">Espaços de trabalho</h1>
        <WorkspacesScreen />
      </div>
    </div>
  );
}
