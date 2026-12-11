import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';

import {
  announcement,
  detailsPanel,
  renderBoard,
  showView,
} from './board-screen-test-kit';
import type { Board } from './model/board';
import { testBoard } from './model/board-test-data';
import { readingsDone, serviceSession } from './service-screen-test-kit';
import { SCREEN_BOARD_ID } from './store/board-seed-test-data';

/** Abre o card pelo botão com o título dele, na tabela da visão aberta, e o arquiva pelo painel. */
async function archiveFromTable(title: string): Promise<void> {
  fireEvent.click(
    within(screen.getByRole('table')).getByRole('button', { name: title }),
  );
  await screen.findByRole('dialog', { name: 'Detalhes do card' });
  await readingsDone();
  fireEvent.click(
    within(detailsPanel()).getByRole('button', { name: 'Arquivar card' }),
  );
}

/** Quadro com o card "Contrato" em andamento e dois cards a fazer. */
function stepsBoard(): Board {
  return testBoard({
    todo: [
      { id: 'proposta', title: 'Proposta' },
      { id: 'livre', title: 'Sem processo' },
    ],
    doing: [
      {
        id: 'contrato',
        title: 'Contrato',
        assigneeId: 'ana',
      },
    ],
  });
}

describe('ServiceKanbanBoard: foco depois de arquivar fora da visão em colunas', () => {
  afterEach(() => {
    localStorage.clear();
  });

  it('na visão "Etapas", leva o foco ao botão da visão, porque a coluna do card não está na tela', async () => {
    const session = serviceSession();
    await renderBoard({
      board: stepsBoard(),
      tasks: fakeTaskApi([
        fakeTask({ boardId: SCREEN_BOARD_ID, cardId: 'contrato' }),
      ]),
      session: {
        ...session,
        permissions: new Set([...session.permissions, 'tasks:read']),
      },
    });
    showView('Etapas');
    await screen.findByRole('table');

    await archiveFromTable('Contrato');

    await waitFor(() => {
      expect(announcement()).toBe('Card Contrato arquivado.');
      expect(document.activeElement).toBe(
        screen.getByRole('button', { name: 'Etapas' }),
      );
    });
  });

  it('na visão "Lista", leva o foco ao botão da visão', async () => {
    await renderBoard({ board: stepsBoard() });
    showView('Lista');

    await archiveFromTable('Contrato');

    await waitFor(() =>
      expect(document.activeElement).toBe(
        screen.getByRole('button', { name: 'Lista' }),
      ),
    );
  });
});
