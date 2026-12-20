import type { Metadata } from 'next';
import { MigrationWizard } from './migration-wizard';

export const metadata: Metadata = { title: 'Migração de execuções' };

export default function ProcessMigrationsPage() {
  return (
    <div className="card mb-4 page-fill">
      <div className="card-body process-page__body">
        <h1 className="h4 mb-2">Migração de execuções</h1>
        <MigrationWizard />
      </div>
    </div>
  );
}
