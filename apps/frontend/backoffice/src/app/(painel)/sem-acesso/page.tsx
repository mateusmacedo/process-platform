import type { Metadata } from 'next';

import { NoAccessMessage } from './no-access-message';

export const metadata: Metadata = { title: 'Sem acesso' };

/** Destino de quem não tem workspace e de quem abriu uma área que o workspace ativo não libera. */
export default function NoAccessPage() {
  return (
    <div className="card mb-4">
      <div className="card-body text-center py-5">
        <NoAccessMessage />
      </div>
    </div>
  );
}
