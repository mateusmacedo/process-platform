import type { Metadata } from 'next';

import { PartnersScreen } from './partners-screen';

export const metadata: Metadata = { title: 'Parceiros' };

export default function PartnersPage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <h1 className="h4">Parceiros</h1>
        <p className="text-body-secondary">
          As empresas e os papéis de fora do espaço com que os processos
          conversam.
        </p>
        <PartnersScreen />
      </div>
    </div>
  );
}
