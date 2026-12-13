'use client';

import { CButton, CSpinner } from '@coreui/react';
import { useRef, useState } from 'react';

import { boardErrorCode, boardErrorMessage } from '@/shared/api/board-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';

const NOT_EXPIRED = 'capacity_wait_not_expired';
const RETRIED_TEXT = 'Espera por vaga de volta à fila, com prazo novo.';

export interface CapacityRetryProps {
  readonly cardId: string;
  readonly workspaceId: string;
  /** Relê o card no quadro, que passa a mostrar a espera como o `board` a guarda. */
  readonly reread: (cardId: string) => void;
  /** O `board` pôs a espera de volta na fila; a seção avisa com `text`. */
  readonly onRetried: (text: string) => void;
}

/**
 * "Tentar de novo" da espera por vaga vencida, para quem tem `boards:update`: o `board` devolve a espera ao fim da
 * fila da coluna, com prazo novo, e o quadro relê o card. O pedido leva a chave da intenção, repetida se a pessoa
 * tentar de novo depois de uma falha. Se a espera já não está vencida, o card da tela está atrasado e é relido.
 */
export function CapacityRetry({
  cardId,
  workspaceId,
  reread,
  onRetried,
}: Readonly<CapacityRetryProps>) {
  const { cards } = usePanelApi();
  const intentKey = useRef<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [retried, setRetried] = useState(false);
  const [problem, setProblem] = useState<string | null>(null);

  async function retry() {
    intentKey.current ??= crypto.randomUUID();
    setBusy(true);
    setProblem(null);
    const result = await cards.retryCapacityWait({
      workspaceId,
      cardId,
      idempotencyKey: intentKey.current,
    });
    setBusy(false);
    if (!result.ok) {
      setProblem(boardErrorMessage(result.error));
      if (boardErrorCode(result.error) === NOT_EXPIRED) {
        intentKey.current = null;
        reread(cardId);
      }
      return;
    }
    intentKey.current = null;
    setRetried(true);
    reread(cardId);
    onRetried(RETRIED_TEXT);
  }

  if (retried) {
    return (
      <output className="d-block small text-body-secondary">
        {RETRIED_TEXT} Lendo o cartão de novo…
      </output>
    );
  }
  return (
    <div className="d-grid gap-2">
      <div>
        <CButton
          size="sm"
          color="primary"
          variant="outline"
          disabled={busy}
          onClick={() => void retry()}
        >
          {busy ? (
            <CSpinner aria-hidden="true" className="me-2" size="sm" />
          ) : null}
          Tentar de novo
        </CButton>
      </div>
      {busy ? (
        <output className="d-block small text-body-secondary">
          Enviando a nova tentativa…
        </output>
      ) : null}
      {problem ? (
        <p role="alert" className="small text-danger mb-0">
          {problem}
        </p>
      ) : null}
    </div>
  );
}
