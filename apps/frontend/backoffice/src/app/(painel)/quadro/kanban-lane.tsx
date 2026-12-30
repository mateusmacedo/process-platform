import { cilChevronRight } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { type DragEvent, type ReactNode, useId } from 'react';

import { InlineAddForm } from './inline-add-form';
import {
  CardCount,
  KanbanLaneHeader,
  type LaneHeaderActions,
} from './kanban-lane-header';
import { LanePageState } from './lane-page-state';
import { type BoardLane, laneCardCount } from './model/board';
import { isFull, isOverLimit } from './model/lanes';

/** Estado visual da coluna durante o arraste e o movimento pelo teclado. */
export interface LaneMoveState {
  /** Coluna sendo arrastada pelo mouse ou pelo toque. */
  readonly dragging: boolean;
  /** Coluna pega pelo teclado. */
  readonly grabbed: boolean;
  /** Linha de inserção de coluna à esquerda desta. */
  readonly dropBefore: boolean;
  /** Linha de inserção de coluna à direita desta, quando ela é a última. */
  readonly dropAfter: boolean;
  /** Linha de inserção de card depois do último card. */
  readonly cardDropAtEnd: boolean;
  /** Coluna recolhida numa faixa estreita, que ainda recebe cards arrastados. */
  readonly collapsed: boolean;
}

export interface NewCard {
  readonly laneId: string;
  readonly title: string;
}

export interface KanbanLaneProps {
  readonly lane: BoardLane;
  /** Posição da coluna no quadro, lida pelo arraste de colunas. */
  readonly index: number;
  readonly moveState: LaneMoveState;
  readonly canRemove: boolean;
  readonly canHide: boolean;
  /** A coluna oferece limite de cards: toda coluna, menos a de conclusão. */
  readonly canLimit: boolean;
  readonly instructionsId: string;
  readonly headerActions: LaneHeaderActions;
  readonly onDragOver: (event: DragEvent<HTMLElement>, lane: BoardLane) => void;
  readonly onDragLeave: (event: DragEvent<HTMLElement>, laneId: string) => void;
  readonly onDrop: (event: DragEvent<HTMLElement>, lane: BoardLane) => void;
  readonly onAddCard: (card: NewCard) => void;
  /** Só no quadro do serviço: lê a página seguinte dos cards da coluna, ou de novo a primeira, depois da falha. */
  readonly onLoadMore?: (laneId: string) => void;
  /** Os cards da coluna, já na ordem da tela. */
  readonly children: ReactNode;
}

interface LaneClassNameParams {
  readonly lane: BoardLane;
  readonly moveState: LaneMoveState;
}

function laneClassName(params: LaneClassNameParams): string {
  const { lane, moveState } = params;
  const classes = ['card', 'kanban-lane', 'bg-body-tertiary'];
  if (isOverLimit(lane)) {
    classes.push('kanban-lane--over-limit');
  }
  if (moveState.dragging) {
    classes.push('kanban-lane--dragging');
  }
  if (moveState.grabbed) {
    classes.push('kanban-lane--grabbed');
  }
  if (moveState.dropBefore) {
    classes.push('kanban-lane--drop-before');
  }
  if (moveState.dropAfter) {
    classes.push('kanban-lane--drop-after');
  }
  if (moveState.collapsed) {
    classes.push('kanban-lane--collapsed');
  }
  if (lane.locked) {
    classes.push('kanban-lane--locked');
  }
  if (moveState.collapsed && moveState.cardDropAtEnd) {
    classes.push('kanban-lane--drop-target');
  }
  return classes.join(' ');
}

// WHY: a coluna inteira recebe o drop, inclusive o cabeçalho e o espaço vazio abaixo do último card.
export function KanbanLane({
  lane,
  index,
  moveState,
  canRemove,
  canHide,
  canLimit,
  instructionsId,
  headerActions,
  onDragOver,
  onDragLeave,
  onDrop,
  onAddCard,
  onLoadMore,
  children,
}: Readonly<KanbanLaneProps>) {
  const titleId = useId();

  return (
    <section
      className={laneClassName({ lane, moveState })}
      aria-labelledby={titleId}
      data-lane-index={index}
      onDragOver={(event) => onDragOver(event, lane)}
      onDragLeave={(event) => onDragLeave(event, lane.id)}
      onDrop={(event) => onDrop(event, lane)}
    >
      {moveState.collapsed ? (
        <div className="kanban-lane__strip d-flex flex-column align-items-center gap-2 py-2">
          <button
            type="button"
            className="btn btn-sm btn-ghost-secondary"
            aria-label={`Expandir a coluna ${lane.title}`}
            aria-expanded={false}
            onClick={() => headerActions.onToggleCollapse(lane.id)}
          >
            <CIcon icon={cilChevronRight} aria-hidden="true" />
          </button>
          <CardCount lane={lane} />
          <h2
            id={titleId}
            tabIndex={-1}
            data-lane-title={lane.id}
            className="h6 mb-0 kanban-lane__strip-title"
          >
            {lane.title}
          </h2>
        </div>
      ) : (
        <LaneContent
          lane={lane}
          titleId={titleId}
          moveState={moveState}
          canRemove={canRemove}
          canHide={canHide}
          canLimit={canLimit}
          instructionsId={instructionsId}
          headerActions={headerActions}
          onAddCard={onAddCard}
          onLoadMore={onLoadMore}
        >
          {children}
        </LaneContent>
      )}
    </section>
  );
}

interface LaneContentProps
  extends Omit<
    KanbanLaneProps,
    'index' | 'onDragOver' | 'onDragLeave' | 'onDrop'
  > {
  /** Id do título, que dá nome à coluna. */
  readonly titleId: string;
}

/** Cabeçalho, cards e inclusão de card da coluna expandida. */
function LaneContent({
  lane,
  titleId,
  moveState,
  canRemove,
  canHide,
  canLimit,
  instructionsId,
  headerActions,
  onAddCard,
  onLoadMore,
  children,
}: Readonly<LaneContentProps>) {
  const count = lane.cards.length;
  const emptyLane = count === 0 && lane.page?.kind !== 'loading';
  return (
    <>
      <KanbanLaneHeader
        lane={lane}
        titleId={titleId}
        grabbed={moveState.grabbed}
        canRemove={canRemove}
        canHide={canHide}
        canLimit={canLimit}
        instructionsId={instructionsId}
        actions={headerActions}
      />
      <div
        className={`card-body kanban-lane__body p-2${moveState.cardDropAtEnd ? ' kanban-lane__body--drop-end' : ''}`}
      >
        {count > 0 ? <ul className="list-unstyled mb-0">{children}</ul> : null}
        {emptyLane && lane.page?.kind !== 'failed' ? (
          <p className="small text-body-secondary text-center mb-0 py-3">
            Nenhum card nesta coluna.
          </p>
        ) : null}
        {lane.page && onLoadMore ? (
          <LanePageState
            page={lane.page}
            laneTitle={lane.title}
            onLoadMore={() => onLoadMore(lane.id)}
          />
        ) : null}
      </div>
      <div className="card-footer border-0 bg-transparent p-2 pt-0">
        {lane.locked ? (
          <p className="small text-body-secondary text-center mb-0">
            Coluna bloqueada: libere para mover ou criar cards.
          </p>
        ) : null}
        {!lane.locked && isFull(lane) ? (
          <p className="small text-body-secondary text-center mb-0">
            {`Coluna cheia: ${laneCardCount(lane)} de ${lane.wipLimit} cards. Tire um card daqui para trazer ou criar outro.`}
          </p>
        ) : null}
        {lane.locked || isFull(lane) ? null : (
          <InlineAddForm
            createsCard
            buttonLabel="Adicionar card"
            inputLabel={`Título do novo card em ${lane.title}`}
            keepOpen
            onAdd={(title) => onAddCard({ laneId: lane.id, title })}
          />
        )}
      </div>
    </>
  );
}
