import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import type { Board, CardRelation } from '../model/board';
import { cardOf, processBoard } from '../model/process-test-data';
import type { RelationsScope } from '../relations-scope';
import type { MirrorResult, RelatedBoards } from '../store/related-boards';
import { RelationsSection } from './relations-section';

const notebooks: CardRelation = {
  boardId: 'board-1',
  boardName: 'Compras',
  cardId: 'card-1',
  key: 'CMP-1',
  title: 'Notebooks',
};

function peopleBoard(relations?: readonly CardRelation[]): Board {
  return processBoard({
    todo: [{ id: 'a', title: 'Admissão da Marina', number: 3, relations }],
  });
}

interface SetupParams {
  readonly relations?: readonly CardRelation[];
  readonly mirror?: MirrorResult;
}

function setup(params: SetupParams = {}) {
  const board = peopleBoard(params.relations);
  const related: RelatedBoards = {
    cards: vi.fn(async () => ({
      ok: true as const,
      cards: [
        {
          id: 'card-1',
          key: 'CMP-1',
          title: 'Notebooks',
          laneTitle: 'Em aprovação',
        },
        {
          id: 'card-2',
          key: 'CMP-2',
          title: 'Cadeiras',
          laneTitle: 'Em compra',
        },
      ],
    })),
    mirror: vi.fn(async () => params.mirror ?? { ok: true as const }),
  };
  const scope: RelationsScope = {
    boardId: 'board-2',
    boardName: 'Pessoas',
    otherBoards: [{ id: 'board-1', name: 'Compras' }],
    related,
  };
  const commands = { addRelation: vi.fn(), removeRelation: vi.fn() };
  const onAnnounce = vi.fn();
  render(
    <RelationsSection
      card={cardOf({ board, cardId: 'a' })}
      board={board}
      scope={scope}
      commands={commands}
      onAnnounce={onAnnounce}
    />,
  );
  return { related, commands, onAnnounce };
}

async function chooseCard(title: string) {
  fireEvent.change(screen.getByLabelText('Outro quadro'), {
    target: { value: 'board-1' },
  });
  const cardSelect = await screen.findByLabelText('Card');
  const option = within(cardSelect).getByRole('option', {
    name: new RegExp(title),
  });
  fireEvent.change(cardSelect, {
    target: { value: (option as HTMLOptionElement).value },
  });
}

describe('RelationsSection', () => {
  it('grava a outra ponta antes da ponta deste quadro', async () => {
    const { related, commands, onAnnounce } = setup();

    await chooseCard('Notebooks');
    fireEvent.click(screen.getByRole('button', { name: 'Relacionar' }));

    await waitFor(() => expect(commands.addRelation).toHaveBeenCalled());
    expect(related.mirror).toHaveBeenCalledWith(
      expect.objectContaining({
        boardId: 'board-1',
        cardId: 'card-1',
        mode: 'add',
        relation: {
          boardId: 'board-2',
          boardName: 'Pessoas',
          cardId: 'a',
          key: 'QD-3',
          title: 'Admissão da Marina',
        },
      }),
    );
    expect(commands.addRelation).toHaveBeenCalledWith({
      cardId: 'a',
      relation: notebooks,
    });
    expect(onAnnounce).toHaveBeenCalledWith(
      'Admissão da Marina passou a se relacionar com CMP-1 Notebooks (Compras).',
    );
  });

  it('não grava a ponta deste quadro quando a outra falha, e mostra o motivo', async () => {
    const { commands } = setup({
      mirror: { ok: false, message: 'O outro quadro está fora do ar.' },
    });

    await chooseCard('Notebooks');
    fireEvent.click(screen.getByRole('button', { name: 'Relacionar' }));

    expect((await screen.findByRole('alert')).textContent).toBe(
      'O outro quadro está fora do ar.',
    );
    expect(commands.addRelation).not.toHaveBeenCalled();
  });

  it('mostra a relação como link para o card no quadro dele e tira das opções', async () => {
    setup({ relations: [notebooks] });

    const link = screen.getByRole('link', { name: /CMP-1 Notebooks/ });
    expect(link.getAttribute('href')).toBe('/quadro?quadro=board-1&card=CMP-1');

    fireEvent.change(screen.getByLabelText('Outro quadro'), {
      target: { value: 'board-1' },
    });
    const cardSelect = await screen.findByLabelText('Card');
    expect(
      within(cardSelect).queryByRole('option', { name: /Notebooks/ }),
    ).toBeNull();
  });

  it('desfaz a relação nos dois quadros', async () => {
    const { related, commands } = setup({ relations: [notebooks] });

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Desfazer a relação com CMP-1 Notebooks',
      }),
    );

    await waitFor(() =>
      expect(commands.removeRelation).toHaveBeenCalledWith({
        cardId: 'a',
        target: notebooks,
      }),
    );
    expect(related.mirror).toHaveBeenCalledWith(
      expect.objectContaining({ mode: 'remove', boardId: 'board-1' }),
    );
  });

  it('mantém a relação quando a outra ponta não pode ser tirada', async () => {
    const { commands } = setup({
      relations: [notebooks],
      mirror: { ok: false, message: 'Sem conexão.' },
    });

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Desfazer a relação com CMP-1 Notebooks',
      }),
    );

    expect((await screen.findByRole('alert')).textContent).toBe('Sem conexão.');
    expect(commands.removeRelation).not.toHaveBeenCalled();
  });

  it('avisa quando a leitura do outro quadro falha', async () => {
    const { related } = setup();
    vi.mocked(related.cards).mockResolvedValueOnce({
      ok: false,
      message: 'Não foi possível ler o outro quadro.',
    });

    fireEvent.change(screen.getByLabelText('Outro quadro'), {
      target: { value: 'board-1' },
    });

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Não foi possível ler o outro quadro.',
    );
  });
});
