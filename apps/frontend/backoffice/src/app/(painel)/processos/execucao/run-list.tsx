'use client';

import Link from 'next/link';

import { BOARD_HREF } from '@/shared/process/run-view-store';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { IncompleteNotice } from '../incomplete-notice';
import { RunListTable } from './run-list-table';
import { useBoardRuns } from './use-board-runs';

/**
 * Lista das execuções em andamento dos cards de todos os quadros. Enquanto lê, mostra o carregamento; quando a leitura
 * falha, oferece a nova tentativa, salvo quando ler de novo não muda nada (sem a API do painel), em que só diz o
 * motivo; e sem nenhuma execução, diz como começar uma.
 */
export function RunList() {
  const { reading, retry, canRetry } = useBoardRuns();

  if (reading.kind === 'pending') {
    return <LoadingState label="Carregando as execuções…" rows={3} />;
  }
  if (reading.kind === 'failed' && !canRetry) {
    return <EmptyState message={reading.message} />;
  }
  if (reading.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar as execuções."
        detail={reading.message}
        onRetry={retry}
      />
    );
  }
  return (
    // WHY: a página ocupa a altura da janela; a lista comprida rola aqui dentro, e não empurra o rodapé.
    <div className="overflow-auto">
      {reading.unreadBoards.length > 0 && (
        <IncompleteNotice boards={reading.unreadBoards} onRetry={retry} />
      )}
      {reading.runs.length === 0 ? (
        <EmptyState message="Nenhuma execução em andamento.">
          <p className="small mb-2">
            Para começar uma, abra um card do quadro e inicie um processo nele.
          </p>
          <Link className="btn btn-outline-primary" href={BOARD_HREF}>
            Ir para o quadro
          </Link>
        </EmptyState>
      ) : (
        <RunListTable runs={reading.runs} />
      )}
    </div>
  );
}
