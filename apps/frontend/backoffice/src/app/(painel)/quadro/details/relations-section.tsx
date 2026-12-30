import { CButton } from '@coreui/react';
import { useId } from 'react';
import { usePanelHref } from '@/core/session/use-panel-href';
import type { BoardCommands } from '../board-commands';
import type { Announce } from '../board-notices';
import type { BoardCard } from '../model/board';
import type { CardRelation } from '../model/card-extras';
import { relationText } from '../model/relations';
import { ReadMore } from '../read-more';
import type { RelationsScope } from '../relations-scope';
import { RelationAddForm, type RelationChoice } from './relation-add-form';
import { useCardRelations } from './use-card-readings';

export interface RelationsSectionProps {
  readonly card: BoardCard;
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
 * Relações do card com cards de outros quadros. O serviço grava as duas pontas juntas, e a lista é lida à parte; a
 * recusa chega pelo aviso do quadro.
 */
export function RelationsSection({
  card,
  scope,
  commands,
  onAnnounce,
}: Readonly<RelationsSectionProps>) {
  const headingId = useId();
  const panelHref = usePanelHref();
  const { relations, pages } = useCardRelations(card);
  const takenKeys = new Set(
    relations.map((relation) => `${relation.boardId}/${relation.cardId}`),
  );

  function add(choice: RelationChoice): void {
    const relation: CardRelation = {
      boardId: choice.board.id,
      boardName: choice.board.name,
      cardId: choice.card.id,
      key: choice.card.key,
      title: choice.card.title,
    };
    commands.addRelation({ cardId: card.id, relation });
    onAnnounce?.(
      `${card.title} passou a se relacionar com ${relationText(relation)}.`,
    );
  }

  function remove(relation: CardRelation): void {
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
                <a
                  href={panelHref(relationHref(relation))}
                  className="flex-grow-1 small"
                >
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
      <RelationAddForm
        boards={scope.otherBoards}
        related={scope.related}
        takenKeys={takenKeys}
        onAdd={add}
      />
    </section>
  );
}
