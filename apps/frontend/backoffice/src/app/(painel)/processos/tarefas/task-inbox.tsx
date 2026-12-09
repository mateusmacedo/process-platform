'use client';

import Link from 'next/link';

import { collectTasks } from '@/shared/process/board-tasks';
import { BOARD_HREF } from '@/shared/process/run-view-store';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { IncompleteNotice } from '../incomplete-notice';
import { useBoardsReading } from '../use-boards-reading';
import { TaskList } from './task-list';

/**
 * Caixa de tarefas: as etapas que esperam uma pessoa nos cards de todos os quadros. Enquanto lê, mostra o
 * carregamento; quando a leitura falha, oferece a nova tentativa; e sem nenhuma tarefa, diz de onde elas vêm.
 *
 * WHY: a página ocupa a altura da janela; a lista comprida rola dentro do contêiner e não empurra o rodapé.
 */
export function TaskInbox() {
  const { reading, retry } = useBoardsReading(collectTasks);

  if (reading.kind === 'pending') {
    return <LoadingState label="Carregando as tarefas…" rows={3} />;
  }
  if (reading.kind === 'failed') {
    return (
      <ErrorState
        message="Não foi possível carregar as tarefas."
        detail={reading.message}
        onRetry={retry}
      />
    );
  }
  return (
    <div className="overflow-auto">
      {reading.unreadBoards.length > 0 && (
        <IncompleteNotice boards={reading.unreadBoards} onRetry={retry} />
      )}
      {reading.tasks.length === 0 ? (
        <EmptyState message="Nenhuma tarefa esperando.">
          <p className="small mb-2">
            As tarefas aparecem aqui quando um card do quadro segue um processo
            e chega a uma etapa que pede ação.
          </p>
          <Link className="btn btn-outline-primary" href={BOARD_HREF}>
            Ir para o quadro
          </Link>
        </EmptyState>
      ) : (
        <TaskList tasks={reading.tasks} />
      )}
    </div>
  );
}
