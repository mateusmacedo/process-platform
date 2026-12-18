import type { Metadata } from 'next';
import { Suspense } from 'react';

import { LoadingState } from '@/shared/ui/states';

import { AutomationsScreen } from './automations-screen';

export const metadata: Metadata = { title: 'Automações' };

export default function AutomationsPage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <h1 className="h4">Automações</h1>
        <Suspense fallback={<LoadingState label="Carregando as automações…" />}>
          <AutomationsScreen />
        </Suspense>
      </div>
    </div>
  );
}
