import type { Metadata } from 'next';

import { IncidentList } from './incident-list';

export const metadata: Metadata = { title: 'Intervenções' };

export default function ProcessIncidentsPage() {
  return (
    <div className="card mb-4 page-fill">
      <div className="card-body process-page__body">
        <h1 className="h4 mb-2">Intervenções</h1>
        <IncidentList />
      </div>
    </div>
  );
}
