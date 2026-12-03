import { CButton, CFormSelect } from '@coreui/react';
import { type SubmitEvent, useEffect, useId, useState } from 'react';
import type { RelatedCard } from '../model/relation-mirror';
import type { WorkspaceBoard } from '../model/workspace';
import type { RelatedBoards } from '../store/related-boards';

/** O card escolhido e o quadro dele. */
export interface RelationChoice {
  readonly board: WorkspaceBoard;
  readonly card: RelatedCard;
}

export interface RelationAddFormProps {
  readonly boards: readonly WorkspaceBoard[];
  readonly related: RelatedBoards;
  /** Cards que já se relacionam com o card aberto, como `<id do quadro>/<id do card>`; ficam fora da lista. */
  readonly takenKeys: ReadonlySet<string>;
  /** Devolve o motivo da recusa, ou `undefined` quando as duas pontas foram gravadas. */
  readonly onAdd: (choice: RelationChoice) => Promise<string | undefined>;
}

type CardsState =
  | { readonly kind: 'idle' }
  | { readonly kind: 'loading' }
  | { readonly kind: 'ready'; readonly cards: readonly RelatedCard[] }
  | { readonly kind: 'failed'; readonly message: string };

/** Escolhe um quadro, depois um card dele, e grava a relação nos dois cards. */
export function RelationAddForm({
  boards,
  related,
  takenKeys,
  onAdd,
}: Readonly<RelationAddFormProps>) {
  const boardSelectId = useId();
  const cardSelectId = useId();
  const [boardId, setBoardId] = useState('');
  const [cardId, setCardId] = useState('');
  const [cards, setCards] = useState<CardsState>({ kind: 'idle' });
  const [busy, setBusy] = useState(false);
  const [refusal, setRefusal] = useState<string | null>(null);

  useEffect(() => {
    if (boardId === '') {
      setCards({ kind: 'idle' });
      return;
    }
    let current = true;
    setCards({ kind: 'loading' });
    void related.cards(boardId).then((read) => {
      if (current) {
        setCards(
          read.ok
            ? { kind: 'ready', cards: read.cards }
            : { kind: 'failed', message: read.message },
        );
      }
    });
    return () => {
      current = false;
    };
  }, [boardId, related]);

  const board = boards.find((item) => item.id === boardId);
  const options =
    cards.kind === 'ready'
      ? cards.cards.filter((card) => !takenKeys.has(`${boardId}/${card.id}`))
      : [];
  const chosen = options.find((card) => card.id === cardId);

  async function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!board || !chosen) {
      return;
    }
    setBusy(true);
    const reason = await onAdd({ board, card: chosen });
    setBusy(false);
    setRefusal(reason ?? null);
    if (reason === undefined) {
      setCardId('');
    }
  }

  if (boards.length === 0) {
    return (
      <p className="small text-body-secondary mb-0">
        Não há outro quadro para relacionar.
      </p>
    );
  }

  return (
    <form onSubmit={submit} className="d-grid gap-2">
      <CFormSelect
        id={boardSelectId}
        size="sm"
        label="Outro quadro"
        value={boardId}
        onChange={(event) => {
          setBoardId(event.target.value);
          setCardId('');
          setRefusal(null);
        }}
      >
        <option value="">Escolha um quadro</option>
        {boards.map((item) => (
          <option key={item.id} value={item.id}>
            {item.name}
          </option>
        ))}
      </CFormSelect>
      {cards.kind === 'loading' ? (
        <p className="small text-body-secondary mb-0">Lendo os cards…</p>
      ) : null}
      {cards.kind === 'failed' ? (
        <p role="alert" className="small text-danger mb-0">
          {cards.message}
        </p>
      ) : null}
      {cards.kind === 'ready' ? (
        <div className="d-flex align-items-end gap-2">
          <div className="flex-grow-1">
            <CFormSelect
              id={cardSelectId}
              size="sm"
              label="Card"
              value={chosen?.id ?? ''}
              onChange={(event) => {
                setCardId(event.target.value);
                setRefusal(null);
              }}
            >
              <option value="">Escolha um card</option>
              {options.map((card) => (
                <option key={card.id} value={card.id}>
                  {card.key} {card.title} ({card.laneTitle})
                </option>
              ))}
            </CFormSelect>
          </div>
          <CButton
            type="submit"
            color="primary"
            size="sm"
            disabled={!chosen || busy}
          >
            Relacionar
          </CButton>
        </div>
      ) : null}
      {refusal ? (
        <p role="alert" className="small text-danger mb-0">
          {refusal}
        </p>
      ) : null}
    </form>
  );
}
