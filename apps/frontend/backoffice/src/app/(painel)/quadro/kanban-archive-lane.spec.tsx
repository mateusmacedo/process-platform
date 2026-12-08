import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  announcement,
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import { cardTitles, lane } from './lane-screen-test-kit';
import { laneStateBoard, menuItem } from './lane-state-test-kit';
import { readingsDone } from './service-screen-test-kit';

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

async function archiveFromPanel(title: string): Promise<void> {
  openCard(title);
  await screen.findByRole('dialog', { name: 'Detalhes do card' });
  await readingsDone();
  fireEvent.click(
    within(detailsPanel()).getByRole('button', { name: 'Arquivar card' }),
  );
  await within(lane('Arquivados')).findByRole('button', {
    name: `Ver ${title}, arquivado`,
  });
}

/** A coluna de arquivados destaca a faixa sob o card arrastado; o destaque não tem papel nem rótulo para o leitor de tela. */
function isDropTarget(element: HTMLElement): boolean {
  return element.className.includes('kanban-lane--drop-target');
}

describe('ServiceKanbanBoard: coluna de arquivados', () => {
  afterEach(() => localStorage.clear());

  it('mostra o arquivado na coluna e abre só para leitura, com restaurar', async () => {
    await renderBoard({ board: laneStateBoard() });
    expect(
      within(lane('Arquivados')).getByText(/Nenhum card arquivado/),
    ).toBeTruthy();

    await archiveFromPanel('Item A');

    expect(within(lane('Arquivados')).getByText('QD-1')).toBeTruthy();
    fireEvent.click(
      within(lane('Arquivados')).getByRole('button', {
        name: 'Ver Item A, arquivado',
      }),
    );
    const view = await screen.findByRole('dialog', {
      name: 'Card arquivado QD-1',
    });
    expect(await within(view).findByText('Descrição do A')).toBeTruthy();
    expect(within(view).queryByRole('textbox')).toBeNull();

    fireEvent.click(within(view).getByRole('button', { name: 'Restaurar' }));

    await waitFor(() => {
      expect(cardTitles('A fazer')).toEqual(['Item A', 'Item B']);
      expect(announcement()).toBe('Card Item A restaurado.');
    });
  });

  it('arquiva o card solto na coluna de arquivados', async () => {
    await renderBoard({ board: laneStateBoard() });
    const archive = lane('Arquivados');

    fireDrag({ kind: 'dragStart', element: cardItem('Item C') });
    expect(fireDrag({ kind: 'dragOver', element: archive })).toBe(false);
    expect(isDropTarget(archive)).toBe(true);
    fireDrag({ kind: 'dragLeave', element: archive, relatedTarget: null });
    expect(isDropTarget(archive)).toBe(false);
    fireDrag({ kind: 'dragOver', element: archive });
    fireDrag({ kind: 'drop', element: archive });

    await waitFor(() => {
      expect(cardTitles('Em andamento')).toEqual([]);
      expect(within(lane('Arquivados')).getByText('Item C')).toBeTruthy();
      expect(announcement()).toBe('Card Item C arquivado.');
    });
    expect(fireDrag({ kind: 'dragOver', element: lane('Arquivados') })).toBe(
      true,
    );
    fireDrag({ kind: 'drop', element: lane('Arquivados') });
  });

  it('não restaura o card numa coluna bloqueada, e a visão dele oferece restaurar', async () => {
    await renderBoard({ board: laneStateBoard() });
    await archiveFromPanel('Item C');
    fireEvent.click(
      menuItem({ laneName: 'Em andamento', item: 'Bloquear coluna' }),
    );
    await waitFor(() =>
      expect(announcement()).toBe('Coluna Em andamento bloqueada.'),
    );

    fireEvent.click(button('Arquivados (1)'));
    const list = await screen.findByRole('dialog', {
      name: 'Cards arquivados',
    });
    fireEvent.click(
      within(list).getByRole('button', { name: 'Restaurar Item C' }),
    );
    expect(
      await screen.findByText(
        'A coluna Em andamento está bloqueada: libere a coluna para restaurar o card nela.',
      ),
    ).toBeTruthy();
    expect(cardTitles('Em andamento')).toEqual([]);

    fireEvent.click(within(list).getByRole('button', { name: 'Ver Item C' }));
    const view = await screen.findByRole('dialog', {
      name: 'Card arquivado QD-3',
    });
    expect(
      await within(view).findByRole('button', { name: 'Restaurar' }),
    ).toBeTruthy();
  });

  it('oculta a coluna de arquivados e mostra de novo pela barra', async () => {
    await renderBoard({ board: laneStateBoard() });

    fireEvent.click(button('Ocultar a coluna Arquivados'));

    await waitFor(() => {
      expect(screen.queryByRole('region', { name: 'Arquivados' })).toBeNull();
      expect(announcement()).toBe('Coluna Arquivados oculta.');
    });
    fireEvent.click(button('Colunas ocultas (1)'));
    fireEvent.click(button('Mostrar Arquivados'));
    expect(
      await screen.findByRole('region', { name: 'Arquivados' }),
    ).toBeTruthy();
  });
});
