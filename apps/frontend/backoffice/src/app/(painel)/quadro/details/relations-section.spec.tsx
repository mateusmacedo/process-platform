import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { BoardReadingsProvider } from '../board-readings-context';
import type { CardRelation } from '../model/card-extras';
import { cardOf, processBoard } from '../model/process-test-data';
import { FIRST_READINGS } from '../reading-versions';
import type { RelationsScope } from '../relations-scope';
import type { BoardReadings } from '../store/board-store';
import type { RelatedBoards } from '../store/related-boards';
import { RelationsSection } from './relations-section';

const notebooks: CardRelation = {
  boardId: 'board-1',
  boardName: 'Compras',
  cardId: 'card-1',
  key: 'CMP-1',
  title: 'Notebooks',
};

interface SetupParams {
  /** As relações que o serviço devolve para o card. */
  readonly relations?: readonly CardRelation[];
  /** A outra ponta foi arquivada. */
  readonly archived?: boolean;
}

interface Setup {
  readonly related: RelatedBoards;
  readonly commands: {
    readonly addRelation: ReturnType<typeof vi.fn>;
    readonly removeRelation: ReturnType<typeof vi.fn>;
  };
  readonly onAnnounce: ReturnType<typeof vi.fn>;
}

/** As leituras do quadro com só as relações do card, como o serviço as devolve. */
interface ReadingsWithParams {
  readonly relations: readonly CardRelation[];
  readonly archived: boolean;
}

function readingsWith({
  relations,
  archived,
}: ReadingsWithParams): BoardReadings {
  const views = relations.map((relation) => ({ ...relation, archived }));
  const partial: Pick<BoardReadings, 'relations'> = {
    relations: async () => ({ ok: true, value: views }),
  };
  return partial as BoardReadings;
}

async function setup(params: SetupParams = {}): Promise<Setup> {
  const board = processBoard({
    todo: [{ id: 'a', title: 'Admissão da Marina', number: 3 }],
  });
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
  };
  const scope: RelationsScope = {
    boardId: 'board-2',
    boardName: 'Pessoas',
    otherBoards: [{ id: 'board-1', name: 'Compras' }],
    related,
  };
  const commands = { addRelation: vi.fn(), removeRelation: vi.fn() };
  const onAnnounce = vi.fn();
  const readings = readingsWith({
    relations: params.relations ?? [],
    archived: params.archived ?? false,
  });
  render(
    <BoardReadingsProvider scope={{ readings, versions: FIRST_READINGS }}>
      <RelationsSection
        card={cardOf({ board, cardId: 'a' })}
        scope={scope}
        commands={commands}
        onAnnounce={onAnnounce}
      />
    </BoardReadingsProvider>,
  );
  await screen.findByRole('heading', { name: 'Relações com outros quadros' });
  return { related, commands, onAnnounce };
}

async function chooseCard(title: string): Promise<void> {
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
  it('relaciona pelo comando, sem gravar o outro quadro, e anuncia', async () => {
    const { commands, onAnnounce } = await setup();

    await chooseCard('Notebooks');
    fireEvent.click(screen.getByRole('button', { name: 'Relacionar' }));

    await waitFor(() =>
      expect(commands.addRelation).toHaveBeenCalledWith({
        cardId: 'a',
        relation: notebooks,
      }),
    );
    expect(onAnnounce).toHaveBeenCalledWith(
      'Admissão da Marina passou a se relacionar com CMP-1 Notebooks (Compras).',
    );
  });

  it('mostra a relação lida do serviço como link para o card no quadro dele e tira das opções', async () => {
    await setup({ relations: [notebooks] });

    const link = await screen.findByRole('link', { name: /CMP-1 Notebooks/ });
    expect(link.getAttribute('href')).toBe('/quadro?quadro=board-1&card=CMP-1');

    fireEvent.change(screen.getByLabelText('Outro quadro'), {
      target: { value: 'board-1' },
    });
    const cardSelect = await screen.findByLabelText('Card');
    expect(
      within(cardSelect).queryByRole('option', { name: /Notebooks/ }),
    ).toBeNull();
  });

  it('desfaz a relação pelo comando', async () => {
    const { commands, onAnnounce } = await setup({ relations: [notebooks] });

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Desfazer a relação com CMP-1 Notebooks',
      }),
    );

    expect(commands.removeRelation).toHaveBeenCalledWith({
      cardId: 'a',
      target: { ...notebooks, archived: false },
    });
    expect(onAnnounce).toHaveBeenCalledWith(
      'Admissão da Marina deixou de se relacionar com CMP-1 Notebooks (Compras).',
    );
  });

  it('avisa quando a leitura do outro quadro falha', async () => {
    const { related } = await setup();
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

  it('fora do quadro do serviço, não tem relações para ler', () => {
    const board = processBoard({
      todo: [{ id: 'a', title: 'Admissão da Marina', number: 3 }],
    });
    const related: RelatedBoards = {
      cards: async () => ({ ok: true, cards: [] }),
    };
    render(
      <RelationsSection
        card={cardOf({ board, cardId: 'a' })}
        scope={{
          boardId: 'board-2',
          boardName: 'Pessoas',
          otherBoards: [],
          related,
        }}
        commands={{ addRelation: vi.fn(), removeRelation: vi.fn() }}
      />,
    );

    expect(
      screen.getByText('Nenhuma relação com cards de outros quadros.'),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Carregar mais relações' }),
    ).toBeNull();
  });

  it('marca a outra ponta arquivada', async () => {
    await setup({ relations: [notebooks], archived: true });

    expect(
      (await screen.findByRole('link', { name: /CMP-1 Notebooks/ }))
        .textContent,
    ).toContain('Compras (arquivado)');
  });
});
