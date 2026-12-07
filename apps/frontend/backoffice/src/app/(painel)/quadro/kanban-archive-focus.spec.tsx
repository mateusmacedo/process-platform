import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  announcement,
  detailsPanel,
  renderBoard,
  showView,
} from './board-screen-test-kit';
import { STEPS_NOW, stepsBoard } from './pending-steps-test-data';
import { settle } from './service-screen-test-kit';

/** Abre o card pelo botão com o título dele, na tabela da visão aberta, e o arquiva pelo painel. */
async function archiveFromTable(title: string): Promise<void> {
  fireEvent.click(
    within(screen.getByRole('table')).getByRole('button', { name: title }),
  );
  await settle();
  fireEvent.click(
    within(detailsPanel()).getByRole('button', { name: 'Arquivar card' }),
  );
  await settle();
}

describe('ServiceKanbanBoard: foco depois de arquivar fora da visão em colunas', () => {
  beforeEach(() => {
    // NOTE: só o relógio é simulado, para a etapa atrasada não depender do dia em que o teste roda.
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(STEPS_NOW));
  });

  afterEach(() => {
    vi.useRealTimers();
    localStorage.clear();
  });

  it('na visão "Etapas", leva o foco ao botão da visão, porque a coluna do card não está na tela', async () => {
    await renderBoard(stepsBoard());
    showView('Etapas');

    await archiveFromTable('Contrato');

    expect(announcement()).toBe('Card Contrato arquivado.');
    await waitFor(() =>
      expect(document.activeElement).toBe(
        screen.getByRole('button', { name: 'Etapas' }),
      ),
    );
  });

  it('na visão "Lista", leva o foco ao botão da visão', async () => {
    await renderBoard(stepsBoard());
    showView('Lista');

    await archiveFromTable('Contrato');

    await waitFor(() =>
      expect(document.activeElement).toBe(
        screen.getByRole('button', { name: 'Lista' }),
      ),
    );
  });
});
