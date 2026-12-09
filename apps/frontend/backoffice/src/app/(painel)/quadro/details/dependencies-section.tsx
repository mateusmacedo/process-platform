import { useId, useRef } from 'react';
import { flushSync } from 'react-dom';

import type { BoardCommands } from '../board-commands';
import type { Announce } from '../board-notices';
import { type Board, type BoardCard, findCard } from '../model/board';
import {
  blockedCardsOf,
  blockerCandidates,
  blockersOf,
  pendingBlockers,
} from '../model/dependencies';
import { doneLaneOf } from '../model/done-lane';
import { BlockerAddForm, type BlockerCandidate } from './blocker-add-form';
import { BlockerList, type BlockerRow } from './blocker-list';

export interface DependenciesSectionProps {
  readonly card: BoardCard;
  readonly board: Board;
  readonly commands: Pick<BoardCommands, 'addBlocker' | 'removeBlocker'>;
  readonly onOpenCard: (cardId: string) => void;
  /** Diz ao leitor de tela o que mudou; sem ele, a seção muda em silêncio. */
  readonly onAnnounce?: Announce;
}

interface DependencyViewsParams {
  readonly board: Board;
  readonly cardId: string;
}

/** Um card que este bloqueia, com o título da coluna em que está. */
interface BlockedView {
  readonly card: BoardCard;
  readonly laneTitle: string | undefined;
}

interface DependencyViews {
  readonly blockers: readonly BlockerRow[];
  readonly candidates: readonly BlockerCandidate[];
  readonly blocked: readonly BlockedView[];
}

/** Os bloqueadores do card, os cards que podem bloqueá-lo e os que ele bloqueia, cada um com a coluna em que está. */
function dependencyViews({
  board,
  cardId,
}: DependencyViewsParams): DependencyViews {
  const { lanes } = board;
  const laneTitleOf = (otherId: string) =>
    findCard({ lanes, cardId: otherId })?.lane.title;
  const pendingIds = new Set(
    pendingBlockers({ board, cardId }).map((blocker) => blocker.id),
  );
  const blockers = blockersOf({ lanes, cardId }).map((blocker) => ({
    card: blocker,
    laneTitle: laneTitleOf(blocker.id),
    pending: pendingIds.has(blocker.id),
  }));
  const candidates = blockerCandidates({ lanes, cardId }).map((candidate) => ({
    card: candidate,
    laneTitle: laneTitleOf(candidate.id),
  }));
  const blocked = blockedCardsOf({ lanes, cardId }).map((other) => ({
    card: other,
    laneTitle: laneTitleOf(other.id),
  }));
  return { blockers, candidates, blocked };
}

interface BlockedListProps {
  readonly blocked: readonly BlockedView[];
  readonly onOpenCard: (cardId: string) => void;
}

/** Os cards que este card bloqueia, só para leitura. */
function BlockedList({ blocked, onOpenCard }: Readonly<BlockedListProps>) {
  const blockedId = useId();
  return (
    <>
      <h4 id={blockedId} className="small fw-semibold mt-3 mb-1">
        Bloqueia
      </h4>
      {blocked.length > 0 ? (
        <ul
          aria-labelledby={blockedId}
          className="list-unstyled d-grid gap-1 mb-0"
        >
          {blocked.map(({ card: other, laneTitle }) => (
            <li key={other.id}>
              <button
                type="button"
                className="btn btn-link p-0 text-start align-baseline"
                onClick={() => onOpenCard(other.id)}
              >
                {other.title}
              </button>{' '}
              <span className="small text-body-secondary">({laneTitle})</span>
            </li>
          ))}
        </ul>
      ) : (
        <p className="small text-body-secondary mb-0">
          Este card não bloqueia nenhum outro.
        </p>
      )}
    </>
  );
}

/**
 * Dependências do card: os cards que o bloqueiam, com a coluna e a situação de cada um, o campo para adicionar mais
 * um e, só para leitura, os cards que ele bloqueia.
 *
 * WHY: depois de uma mudança (`focusAfterChange`), o controle em foco pode sair da tela: o botão do bloqueador
 * removido, ou o campo quando o último card possível vira bloqueador. O foco vai para o campo e, sem ele, para o título
 * da lista; só depois que a seção é redesenhada dá para saber qual dos dois está na tela.
 */
export function DependenciesSection({
  card,
  board,
  commands,
  onOpenCard,
  onAnnounce,
}: Readonly<DependenciesSectionProps>) {
  const headingId = useId();
  const blockersId = useId();
  const selectRef = useRef<HTMLSelectElement>(null);
  const blockersRef = useRef<HTMLHeadingElement>(null);
  const cardId = card.id;

  const { blockers, candidates, blocked } = dependencyViews({ board, cardId });

  function focusAfterChange() {
    const target = selectRef.current ?? blockersRef.current;
    target?.focus();
  }

  async function add(blocker: BoardCard): Promise<string | undefined> {
    const pending = flushSync(() =>
      commands.addBlocker({ cardId, blockerId: blocker.id }),
    );
    const refusal = await pending;
    if (refusal === undefined) {
      onAnnounce?.(`Card ${blocker.title} passou a bloquear ${card.title}.`);
      focusAfterChange();
    }
    return refusal;
  }

  function remove(blocker: BoardCard) {
    flushSync(() => commands.removeBlocker({ cardId, blockerId: blocker.id }));
    onAnnounce?.(`Card ${blocker.title} deixou de bloquear ${card.title}.`);
    focusAfterChange();
  }

  return (
    <section aria-labelledby={headingId}>
      <h3 id={headingId} className="h6">
        Dependências
      </h3>
      <h4
        ref={blockersRef}
        id={blockersId}
        className="small fw-semibold mb-1"
        tabIndex={-1}
      >
        Bloqueado por
      </h4>
      {blockers.length > 0 && !doneLaneOf(board) ? (
        <p className="small text-body-secondary mb-1">
          O quadro não tem coluna de conclusão: todo bloqueador conta como
          pendente.
        </p>
      ) : null}
      <BlockerList
        labelledBy={blockersId}
        blockers={blockers}
        onOpenCard={onOpenCard}
        onRemove={remove}
      />
      <BlockerAddForm
        candidates={candidates}
        selectRef={selectRef}
        onAdd={add}
      />
      <BlockedList blocked={blocked} onOpenCard={onOpenCard} />
    </section>
  );
}
