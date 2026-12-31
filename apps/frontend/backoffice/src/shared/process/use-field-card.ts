import { useEffect, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import { usePanelApi } from '@/shared/api/panel-api-context';

import { type CardText, cardTextOf } from './field-source';

export interface FieldCardParams {
  readonly workspaceId: string;
  readonly cardId: string;
}

export interface FieldCardReading {
  readonly settled: boolean;
  /** Sem permissão, sem cartão ou com a leitura recusada, não há texto. */
  readonly card?: CardText;
}

const SETTLED: FieldCardReading = { settled: true };

/** O texto do cartão da tarefa, para localizar nele os trechos usados. */
export function useFieldCard({
  workspaceId,
  cardId,
}: FieldCardParams): FieldCardReading {
  const { cards } = usePanelApi();
  const session = useOptionalSession();
  const readable =
    cardId !== '' && sessionAllows({ session, permission: 'boards:read' });
  const [reading, setReading] = useState<FieldCardReading>({ settled: false });

  useEffect(() => {
    if (!readable) {
      return;
    }
    let current = true;
    const settle = (next: FieldCardReading) => {
      if (current) {
        setReading(next);
      }
    };
    void cards.viewCard({ workspaceId, cardId }).then(
      (result) =>
        settle(
          result.ok
            ? { settled: true, card: cardTextOf(result.value) }
            : SETTLED,
        ),
      () => settle(SETTLED),
    );
    return () => {
      current = false;
    };
  }, [cards, workspaceId, cardId, readable]);

  return readable ? reading : SETTLED;
}
