import { type Board, type CardRelation, findCard } from '../model/board';
import { cardKey } from '../model/card-key';
import { mapCards } from '../model/map-cards';
import { mirrorRelation } from '../model/relation-mirror';

/** Um card de um quadro de demonstração. */
export interface DemoCardRef {
  readonly boardId: string;
  readonly cardId: string;
}

/** Dois cards de quadros diferentes que se relacionam, e quando a relação foi feita. */
export interface DemoLink {
  readonly at: string;
  readonly from: DemoCardRef;
  readonly to: DemoCardRef;
}

const COMPRAS = 'board-1';
const PESSOAS = 'board-2';
const ATENDIMENTO = 'board-3';

function compras(cardId: string): DemoCardRef {
  return { boardId: COMPRAS, cardId };
}

function pessoas(cardId: string): DemoCardRef {
  return { boardId: PESSOAS, cardId };
}

function atendimento(cardId: string): DemoCardRef {
  return { boardId: ATENDIMENTO, cardId };
}

/**
 * Como os quadros se ligam: as compras atendem às admissões e às reclamações, o patrimônio que uma compra registra
 * aparece na admissão e volta no desligamento, e as admissões nascem das reclamações. Todo card de demonstração
 * aparece em pelo menos uma relação.
 */
export const DEMO_LINKS: readonly DemoLink[] = [
  // Notebooks: o da designer remota, o envio que espera a compra e o que voltou com defeito no desligamento.
  {
    at: '2026-11-23T13:30:00.000Z',
    from: compras('card-1'),
    to: pessoas('card-3'),
  },
  {
    at: '2026-11-24T14:10:00.000Z',
    from: compras('card-1'),
    to: pessoas('card-8'),
  },
  {
    at: '2026-11-23T13:35:00.000Z',
    from: compras('card-1'),
    to: pessoas('card-6'),
  },
  {
    at: '2026-11-23T15:10:00.000Z',
    from: compras('card-3'),
    to: pessoas('card-3'),
  },
  // Analista financeiro novo: o notebook, com o patrimônio que vai no termo, as cadeiras e as cotações delas.
  {
    at: '2026-11-16T15:15:00.000Z',
    from: compras('card-11'),
    to: pessoas('card-2'),
  },
  {
    at: '2026-11-24T14:20:00.000Z',
    from: compras('card-2'),
    to: pessoas('card-2'),
  },
  {
    at: '2026-11-25T12:35:00.000Z',
    from: compras('card-13'),
    to: pessoas('card-2'),
  },
  // Termo de recebimento: o modelo saiu do guia de boas-vindas, e os blocos foram impressos por Compras.
  {
    at: '2026-11-16T16:15:00.000Z',
    from: compras('card-12'),
    to: pessoas('card-5'),
  },
  // Uniformes: a vendedora e o conferente; o relatório separa o custo das admissões.
  {
    at: '2026-10-27T13:05:00.000Z',
    from: compras('card-4'),
    to: pessoas('card-1'),
  },
  {
    at: '2026-11-27T18:10:00.000Z',
    from: compras('card-4'),
    to: pessoas('card-4'),
  },
  {
    at: '2026-11-03T17:05:00.000Z',
    from: compras('card-6'),
    to: pessoas('card-1'),
  },
  // Depósito novo: as estantes e o conferente contratado por causa das reclamações.
  {
    at: '2026-11-27T18:15:00.000Z',
    from: compras('card-9'),
    to: pessoas('card-4'),
  },
  {
    at: '2026-11-27T18:20:00.000Z',
    from: pessoas('card-4'),
    to: atendimento('card-1'),
  },
  {
    at: '2026-11-27T18:25:00.000Z',
    from: pessoas('card-4'),
    to: atendimento('card-2'),
  },
  // Entrega: tablets, caminhão, frete e embalagens respondem às reclamações.
  {
    at: '2026-11-02T13:25:00.000Z',
    from: compras('card-10'),
    to: atendimento('card-1'),
  },
  {
    at: '2026-11-21T14:30:00.000Z',
    from: compras('card-5'),
    to: atendimento('card-4'),
  },
  {
    at: '2026-11-21T14:35:00.000Z',
    from: compras('card-7'),
    to: atendimento('card-4'),
  },
  {
    at: '2026-11-11T15:40:00.000Z',
    from: compras('card-7'),
    to: atendimento('card-3'),
  },
  {
    at: '2026-11-27T19:00:00.000Z',
    from: compras('card-7'),
    to: atendimento('card-7'),
  },
  {
    at: '2026-11-27T19:05:00.000Z',
    from: compras('card-8'),
    to: atendimento('card-6'),
  },
  // O analista novo confere a cobrança; o guia ensina os cuidados com tecido; o trabalho de quem sai muda de mãos.
  {
    at: '2026-11-26T15:05:00.000Z',
    from: pessoas('card-2'),
    to: atendimento('card-5'),
  },
  {
    at: '2026-11-14T13:40:00.000Z',
    from: pessoas('card-5'),
    to: atendimento('card-8'),
  },
  {
    at: '2026-11-27T14:35:00.000Z',
    from: pessoas('card-7'),
    to: atendimento('card-7'),
  },
];

/** Um quadro de demonstração com o nome dele, que vai na cópia guardada em cada relação. */
export interface NamedBoard {
  readonly id: string;
  readonly name: string;
  readonly board: Board;
}

interface RelationToParams {
  readonly boards: ReadonlyMap<string, NamedBoard>;
  readonly ref: DemoCardRef;
}

/** O card apontado, como a outra ponta o guarda. */
function relationTo({ boards, ref }: RelationToParams): CardRelation {
  const named = boards.get(ref.boardId);
  const card = named
    ? findCard({ lanes: named.board.lanes, cardId: ref.cardId })?.card
    : undefined;
  if (named === undefined || card === undefined) {
    throw new Error(
      `A relação aponta ${ref.boardId}/${ref.cardId}, que não existe.`,
    );
  }
  return {
    boardId: named.id,
    boardName: named.name,
    cardId: card.id,
    key: cardKey({ card, prefix: named.board.config.keyPrefix }),
    title: card.title,
  };
}

interface AttachParams {
  readonly boards: Map<string, NamedBoard>;
  readonly owner: DemoCardRef;
  readonly relation: CardRelation;
  readonly at: string;
}

function attach({ boards, owner, relation, at }: AttachParams): void {
  const named = boards.get(owner.boardId);
  if (named === undefined) {
    throw new Error(`Não há quadro ${owner.boardId}.`);
  }
  const outcome = mirrorRelation({
    board: named.board,
    cardId: owner.cardId,
    relation,
    mode: 'add',
    at,
  });
  if (outcome.kind !== 'changed') {
    throw new Error(
      `A relação de ${owner.cardId} com ${relation.key} não valeu.`,
    );
  }
  boards.set(owner.boardId, { ...named, board: outcome.board });
}

/**
 * O quadro com o histórico de cada card em ordem de data. WHY: os roteiros de cada quadro rodam antes das relações,
 * então o registro de uma relação entraria depois de passos que aconteceram mais tarde; a tela mostra o histórico na
 * ordem gravada.
 */
function inDateOrder(board: Board): Board {
  const lanes = mapCards({
    lanes: board.lanes,
    update: (card) => {
      if (card.activity === undefined) {
        return card;
      }
      const activity = [...card.activity].sort((a, b) =>
        a.at.localeCompare(b.at),
      );
      return { ...card, activity };
    },
  });
  return { ...board, lanes };
}

/** Põe cada relação nos dois cards, como a tela grava, na ordem em que foram feitas. */
export function withDemoLinks(
  boards: readonly NamedBoard[],
): readonly NamedBoard[] {
  const byId = new Map(boards.map((named) => [named.id, named]));
  const ordered = [...DEMO_LINKS].sort((a, b) => a.at.localeCompare(b.at));
  for (const link of ordered) {
    const toFrom = relationTo({ boards: byId, ref: link.to });
    const toTo = relationTo({ boards: byId, ref: link.from });
    attach({ boards: byId, owner: link.from, relation: toFrom, at: link.at });
    attach({ boards: byId, owner: link.to, relation: toTo, at: link.at });
  }
  const linked: NamedBoard[] = [];
  for (const named of boards) {
    const current = byId.get(named.id) ?? named;
    linked.push({ ...current, board: inDateOrder(current.board) });
  }
  return linked;
}
