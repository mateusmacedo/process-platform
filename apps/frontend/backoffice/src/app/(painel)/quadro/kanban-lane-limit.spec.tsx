import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { renderBoard } from './board-screen-test-kit';
import {
  cardTitles,
  lane,
  laneCount,
  laneHeading,
  lanesBoard,
  openLaneMenu,
} from './lane-screen-test-kit';
import { createBoard } from './model/board-state';
import { openServiceCard } from './service-screen-test-kit';

function limitField(): Promise<HTMLElement> {
  return screen.findByRole('spinbutton', { name: 'Máximo de cards' });
}

function saveButton(): HTMLButtonElement {
  return screen.getByRole('button', { name: 'Salvar' }) as HTMLButtonElement;
}

async function typeLimit(value: string): Promise<void> {
  fireEvent.change(await limitField(), { target: { value } });
}

function save(): void {
  fireEvent.click(saveButton());
}

describe('ServiceKanbanBoard: limite de cards da coluna', () => {
  afterEach(() => localStorage.clear());

  it('define o limite, mostra a ocupação no contador e tira o limite', async () => {
    await renderBoard({ board: lanesBoard() });
    openLaneMenu({ laneName: 'A fazer', item: 'Limite de cards' });

    await typeLimit('0');
    expect(saveButton().disabled).toBe(true);
    await typeLimit('2');
    save();

    await waitFor(() => {
      expect(
        laneCount({ laneName: 'A fazer', text: '2 de 2 cards' }),
      ).not.toBeNull();
      expect(document.activeElement).toBe(laneHeading('A fazer'));
    });

    openLaneMenu({ laneName: 'A fazer', item: 'Limite de cards' });
    const again = await limitField();
    expect((again as HTMLInputElement).value).toBe('2');
    fireEvent.change(again, { target: { value: '' } });
    fireEvent.submit(again);
    await waitFor(() =>
      expect(
        laneCount({ laneName: 'A fazer', text: '2 cards' }),
      ).not.toBeNull(),
    );
  });

  it('destaca a coluna que já está acima do limite', async () => {
    await renderBoard({
      board: createBoard({
        lanes: [
          {
            id: 'todo',
            title: 'A fazer',
            wipLimit: 1,
            cards: [
              { id: 'a', title: 'Item A' },
              { id: 'b', title: 'Item B' },
            ],
          },
        ],
      }),
    });

    expect(
      laneCount({ laneName: 'A fazer', text: '2 de 1 cards, acima do limite' }),
    ).not.toBeNull();
  });

  it('mostra a recusa do serviço ao pôr o limite abaixo dos cards da coluna', async () => {
    await renderBoard({ board: lanesBoard() });
    openLaneMenu({ laneName: 'A fazer', item: 'Limite de cards' });

    await typeLimit('1');
    save();

    await waitFor(() => {
      expect(
        screen.getByText(
          'O limite não pode ficar abaixo do número de cartões que a coluna já tem.',
        ),
      ).toBeTruthy();
      expect(
        laneCount({ laneName: 'A fazer', text: '2 cards' }),
      ).not.toBeNull();
    });
  });

  it('bloqueia a coluna cheia: recusa o card pelo teclado e pelo painel e troca o adicionar por um aviso', async () => {
    await renderBoard({ board: lanesBoard() });
    openLaneMenu({ laneName: 'Em andamento', item: 'Limite de cards' });
    const strict = await screen.findByRole('checkbox', {
      name: 'Bloquear a entrada de cards com a coluna cheia',
    });
    expect((strict as HTMLInputElement).disabled).toBe(true);
    await typeLimit('1');
    fireEvent.click(strict);
    save();

    await waitFor(() => {
      expect(
        laneCount({
          laneName: 'Em andamento',
          text: '1 de 1 card, coluna cheia',
        }),
      ).not.toBeNull();
      expect(
        within(lane('Em andamento')).getByText(/Coluna cheia: 1 de 1 cards/),
      ).toBeTruthy();
      expect(
        within(lane('Em andamento')).queryByRole('button', {
          name: 'Adicionar card',
        }),
      ).toBeNull();
    });

    let handle = screen.getByRole('button', { name: 'Mover Item A' });
    fireEvent.click(handle);
    fireEvent.keyDown(handle, { key: 'ArrowRight' });
    handle = screen.getByRole('button', { name: 'Mover Item A' });
    fireEvent.click(handle);
    expect(cardTitles('Em andamento')).toEqual(['Item C']);

    const details = await openServiceCard('Item B');
    fireEvent.change(within(details).getByLabelText('Coluna'), {
      target: { value: 'doing' },
    });
    expect(
      await screen.findByText(
        'A coluna Em andamento está com 1 de 1 cards: o card continua onde está.',
      ),
    ).toBeTruthy();
    expect(cardTitles('Em andamento')).toEqual(['Item C']);

    openLaneMenu({ laneName: 'Em andamento', item: 'Limite de cards' });
    const again = await screen.findByRole('checkbox', {
      name: 'Bloquear a entrada de cards com a coluna cheia',
    });
    expect((again as HTMLInputElement).checked).toBe(true);
  });

  it('oferece o limite em toda coluna, menos na de conclusão', async () => {
    await renderBoard({
      board: createBoard({
        lanes: [
          {
            id: 'todo',
            title: 'A fazer',
            cards: [{ id: 'a', title: 'Item A' }],
          },
          { id: 'done', title: 'Concluído', cards: [] },
        ],
        config: { keyPrefix: 'QD', doneLaneId: 'done' },
      }),
    });
    fireEvent.click(
      screen.getByRole('button', { name: 'Ações da coluna Concluído' }),
    );
    expect(
      within(lane('Concluído')).queryByRole('button', {
        name: 'Limite de cards',
      }),
    ).toBeNull();

    fireEvent.click(
      screen.getByRole('button', { name: 'Ações da coluna A fazer' }),
    );
    expect(
      within(lane('A fazer')).getByRole('button', { name: 'Limite de cards' }),
    ).toBeTruthy();
  });

  it('cancela o limite sem mudar a coluna', async () => {
    await renderBoard({ board: lanesBoard() });
    openLaneMenu({ laneName: 'Em andamento', item: 'Limite de cards' });
    await typeLimit('3');
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => {
      expect(
        laneCount({ laneName: 'Em andamento', text: '1 card' }),
      ).not.toBeNull();
      expect(document.activeElement).toBe(laneHeading('Em andamento'));
    });
  });
});
