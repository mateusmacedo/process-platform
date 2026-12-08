import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  announcement,
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
  showView,
} from './board-screen-test-kit';
import type { Board } from './model/board';
import { processBoard } from './model/process-test-data';
import { readingsDone } from './service-screen-test-kit';

/** Beta é bloqueado por Alfa; Gama e Delta estão soltos; Fim já está na coluna de conclusão. */
function board(): Board {
  return processBoard({
    todo: [
      { id: 'alfa', title: 'Alfa' },
      { id: 'beta', title: 'Beta', blockedBy: ['alfa'] },
    ],
    doing: [
      { id: 'gama', title: 'Gama' },
      { id: 'delta', title: 'Delta' },
    ],
    done: [{ id: 'fim', title: 'Fim' }],
  });
}

function dependencies(): HTMLElement {
  return within(detailsPanel()).getByRole('region', { name: 'Dependências' });
}

function listItems(name: string): string[] {
  const list = within(dependencies()).getByRole('list', { name });
  return within(list)
    .getAllByRole('listitem')
    .map((item) => item.textContent ?? '');
}

function newBlocker(): HTMLSelectElement {
  return within(dependencies()).getByLabelText(
    'Novo bloqueador',
  ) as HTMLSelectElement;
}

function titleField(): HTMLInputElement {
  return within(detailsPanel()).getByLabelText('Título') as HTMLInputElement;
}

function laneField(): HTMLSelectElement {
  return within(detailsPanel()).getByLabelText('Coluna') as HTMLSelectElement;
}

async function openDetailsOf(title: string): Promise<void> {
  openCard(title);
  await waitFor(() => expect(titleField().value).toBe(title));
  await readingsDone();
}

function addBlocker(cardId: string): void {
  fireEvent.change(newBlocker(), { target: { value: cardId } });
  fireEvent.click(
    within(dependencies()).getByRole('button', {
      name: 'Adicionar bloqueador',
    }),
  );
}

async function moveOpenCardTo(laneId: string): Promise<void> {
  fireEvent.change(laneField(), { target: { value: laneId } });
  await waitFor(() => expect(laneField().value).toBe(laneId));
}

describe('ServiceKanbanBoard: dependências entre cards', () => {
  afterEach(() => localStorage.clear());

  it('marca com o selo "Bloqueado" o card com bloqueador pendente, no quadro e na lista', async () => {
    await renderBoard({ board: board() });

    expect(within(cardItem('Beta')).getByText('Bloqueado')).toBeTruthy();
    expect(within(cardItem('Alfa')).queryByText('Bloqueado')).toBeNull();

    showView('Lista');
    const rows = within(screen.getByRole('table')).getAllByRole('row');
    const blocked = rows.filter((row) => within(row).queryByText('Bloqueado'));
    expect(blocked).toHaveLength(1);
    expect(
      within(blocked[0]).getByRole('button', { name: 'Beta' }),
    ).toBeTruthy();
  });

  it('adiciona um bloqueador pelo painel, anuncia e marca o card', async () => {
    const service = await renderBoard({ board: board() });
    await openDetailsOf('Gama');
    expect(within(dependencies()).getByText('Nenhum bloqueador.')).toBeTruthy();

    addBlocker('alfa');

    await waitFor(() => {
      expect(listItems('Bloqueado por')).toEqual(['Alfa (A fazer) Pendente']);
      expect(announcement()).toBe('Card Alfa passou a bloquear Gama.');
      expect(within(cardItem('Gama')).getByText('Bloqueado')).toBeTruthy();
      expect(newBlocker().value).toBe('');
      expect(service.calls.map((call) => call.method)).toContain(
        'chooseBlocker',
      );
    });
  });

  it('mostra em "Bloqueia" os cards que dependem do card e abre cada um pelo link', async () => {
    await renderBoard({ board: board() });
    await openDetailsOf('Alfa');

    expect(listItems('Bloqueia')).toEqual(['Beta (A fazer)']);
    fireEvent.click(
      within(dependencies()).getByRole('button', { name: 'Beta' }),
    );

    await waitFor(() => {
      expect(titleField().value).toBe('Beta');
      expect(listItems('Bloqueado por')).toEqual(['Alfa (A fazer) Pendente']);
    });
  });

  it('não oferece como bloqueador o próprio card nem o que fecharia um ciclo', async () => {
    await renderBoard({ board: board() });
    await openDetailsOf('Alfa');

    const options = Array.from(newBlocker().options, (option) => option.text);
    expect(options).toEqual([
      'Escolha um card',
      'Gama (Em andamento)',
      'Delta (Em andamento)',
      'Fim (Concluído)',
    ]);
  });

  it('tira o selo, no quadro e na lista, quando o bloqueador chega à coluna de conclusão e mostra a situação dele', async () => {
    await renderBoard({ board: board() });
    await openDetailsOf('Alfa');

    await moveOpenCardTo('done');

    await waitFor(() =>
      expect(within(cardItem('Beta')).queryByText('Bloqueado')).toBeNull(),
    );
    await openDetailsOf('Beta');
    await waitFor(() =>
      expect(listItems('Bloqueado por')).toEqual([
        'Alfa (Concluído) Concluído',
      ]),
    );

    showView('Lista');
    expect(
      within(screen.getByRole('table')).queryByText('Bloqueado'),
    ).toBeNull();
  });

  it('remove o bloqueador pelo painel, anuncia e leva o foco ao campo', async () => {
    await renderBoard({ board: board() });
    await openDetailsOf('Beta');

    fireEvent.click(
      within(dependencies()).getByRole('button', {
        name: 'Remover o bloqueador Alfa',
      }),
    );

    await waitFor(() => {
      expect(
        within(dependencies()).getByText('Nenhum bloqueador.'),
      ).toBeTruthy();
      expect(announcement()).toBe('Card Alfa deixou de bloquear Beta.');
      expect(document.activeElement).toBe(newBlocker());
      expect(within(cardItem('Beta')).queryByText('Bloqueado')).toBeNull();
    });
  });

  it('leva o foco ao título da lista quando o último card possível vira bloqueador', async () => {
    await renderBoard({
      board: processBoard({
        todo: [
          { id: 'um', title: 'Um' },
          { id: 'dois', title: 'Dois' },
        ],
      }),
    });
    await openDetailsOf('Um');

    addBlocker('dois');

    await waitFor(() => {
      expect(
        within(dependencies()).getByText(
          'Nenhum outro card pode bloquear este.',
        ),
      ).toBeTruthy();
      expect(
        within(dependencies()).queryByLabelText('Novo bloqueador'),
      ).toBeNull();
      expect(document.activeElement).toBe(
        within(dependencies()).getByRole('heading', { name: 'Bloqueado por' }),
      );
    });
  });
});
