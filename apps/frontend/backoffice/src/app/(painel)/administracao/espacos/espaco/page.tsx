import type { Metadata } from 'next';
import { Suspense } from 'react';

import { LoadingState } from '@/shared/ui/states';

import { WorkspaceScreen } from './workspace-screen';

export const metadata: Metadata = { title: 'Espaço de trabalho' };

/**
 * WHY: o espaço vem na query (`?id=`), e não num segmento `[id]`, como o card do quadro (`?card=`). Com segmento
 * dinâmico, o `usePathname()` do menu lateral não se resolve na pré-renderização e o build falha; com a query, a rota
 * é estática, e só a leitura do `id` espera a requisição, dentro deste `<Suspense>`.
 */
export default function WorkspacePage() {
  return (
    <div className="card mb-4">
      <div className="card-body">
        <Suspense
          fallback={<LoadingState label="Carregando o espaço de trabalho…" />}
        >
          <WorkspaceScreen />
        </Suspense>
      </div>
    </div>
  );
}
