import { CButton } from '@coreui/react';
import { useId, useState } from 'react';
import type { BoardCommands } from '../board-commands';
import type { Announce } from '../board-notices';
import type { Board, BoardCard, CardRelation } from '../model/board';
import { cardKey } from '../model/card-key';
import { relationText } from '../model/relations';
import { ReadMore } from '../read-more';
import type { RelationsScope } from '../relations-scope';
import { RelationAddForm, type RelationChoice } from './relation-add-form';
import { useCardRelations } from './use-card-readings';

export interface RelationsSectionProps {
  readonly card: BoardCard;
  readonly board: Board;
  readonly scope: RelationsScope;
  readonly commands: Pick<BoardCommands, 'addRelation' | 'removeRelation'>;
  /** Diz ao leitor de tela o que mudou; sem ele, a seção muda em silêncio. */
  readonly onAnnounce?: Announce;
}

/** Endereço do card no quadro dele; abre a página com o quadro e o card. */
function relationHref(relation: CardRelation): string {
  const params = new URLSearchParams({
    quadro: relation.boardId,
    card: relation.key,
  });
  return `/quadro?${params.toString()}`;
}

/**
 * Relações do card com cards de outros quadros. Cada relação fica gravada nos dois cards: no navegador, a ponta do
 * outro quadro é gravada primeiro e, só se der certo, a deste; no serviço, as duas juntas, e a lista é lida à parte.
 */
export function RelationsSection({
  card,
  board,
  scope,
  commands,
  onAnnounce,
}: Readonly<RelationsSectionProps>) {
  const headingId = useId();
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const [refusal, setRefusal] = useState<string | null>(null);
  const { relations, pages } = useCardRelations(card);
  const takenKeys = new Set(
    relations.map((relation) => `${relation.boardId}/${relation.cardId}`),
  );
  /** Este card visto do outro quadro: é a relação que o card escolhido recebe. */
  const self: CardRelation = {
    boardId: scope.boardId,
    boardName: scope.boardName,
    cardId: card.id,
    key: cardKey({ card, prefix: board.config.keyPrefix }),
    title: card.title,
  };

  async function add(choice: RelationChoice): Promise<string | undefined> {
    const relation: CardRelation = {
      boardId: choice.board.id,
      boardName: choice.board.name,
      cardId: choice.card.id,
      key: choice.card.key,
      title: choice.card.title,
    };
    const mirrored = await scope.related.mirror({
      boardId: relation.boardId,
      cardId: relation.cardId,
      relation: self,
      mode: 'add',
      at: new Date().toISOString(),
    });
    if (!mirrored.ok) {
      return mirrored.message;
    }
    commands.addRelation({ cardId: card.id, relation });
    onAnnounce?.(
      `${card.title} passou a se relacionar com ${relationText(relation)}.`,
    );
    return undefined;
  }

  async function remove(relation: CardRelation) {
    const key = `${relation.boardId}/${relation.cardId}`;
    setBusyKey(key);
    setRefusal(null);
    const mirrored = await scope.related.mirror({
      boardId: relation.boardId,
      cardId: relation.cardId,
      relation: self,
      mode: 'remove',
      at: new Date().toISOString(),
    });
    setBusyKey(null);
    if (!mirrored.ok) {
      setRefusal(mirrored.message);
      return;
    }
    commands.removeRelation({ cardId: card.id, target: relation });
    onAnnounce?.(
      `${card.title} deixou de se relacionar com ${relationText(relation)}.`,
    );
  }

  return (
    <section aria-labelledby={headingId}>
      <h3 id={headingId} className="h6">
        Relações com outros quadros
      </h3>
      {relations.length > 0 ? (
        <ul
          aria-labelledby={headingId}
          className="list-unstyled d-grid gap-1 mb-2"
        >
          {relations.map((relation) => {
            const key = `${relation.boardId}/${relation.cardId}`;
            return (
              <li key={key} className="d-flex align-items-center gap-2">
                <a href={relationHref(relation)} className="flex-grow-1 small">
                  <span className="fw-semibold">{relation.key}</span>{' '}
                  {relation.title}
                  <span className="text-body-secondary">
                    {' '}
                    · {relation.boardName}
                    {relation.archived ? ' (arquivado)' : ''}
                  </span>
                </a>
                <CButton
                  type="button"
                  color="secondary"
                  variant="ghost"
                  size="sm"
                  disabled={busyKey === key}
                  aria-label={`Desfazer a relação com ${relation.key} ${relation.title}`}
                  onClick={() => remove(relation)}
                >
                  Desfazer
                </CButton>
              </li>
            );
          })}
        </ul>
      ) : null}
      {relations.length === 0 && pages?.phase.kind !== 'loading' ? (
        <p className="small text-body-secondary mb-2">
          Nenhuma relação com cards de outros quadros.
        </p>
      ) : null}
      {pages ? (
        <ReadMore
          pages={pages}
          loadingLabel="Carregando as relações…"
          moreLabel="Carregar mais relações"
          retryLabel="Ler as relações de novo"
        />
      ) : null}
      {refusal ? (
        <p role="alert" className="small text-danger mb-2">
          {refusal}
        </p>
      ) : null}
      <RelationAddForm
        boards={scope.otherBoards}
        related={scope.related}
        takenKeys={takenKeys}
        onAdd={add}
      />
    </section>
  );
}
