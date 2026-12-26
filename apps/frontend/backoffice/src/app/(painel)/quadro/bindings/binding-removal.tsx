import { CButton } from '@coreui/react';
import { useId } from 'react';

import type { BindingData } from '@/shared/api/binding-contract';
import type { BindingTriggerKind } from '@/shared/api/binding-trigger-contract';
import type { OnBoard } from '@/shared/api/board-routes';

import { useBindingRemoval } from './use-binding-removal';

/** O que deixa de começar o processo. */
const STOPS_TEXT: Readonly<Record<BindingTriggerKind, string>> = {
  column: 'O cartão que uma pessoa puser na coluna de início deixa',
  event: 'O tempo, os sinais e as mensagens dos Inícios deixam',
};

export interface BindingRemovalProps {
  readonly on: OnBoard;
  readonly binding: BindingData;
  /** A remoção gravou, com a versão inativa que o serviço devolveu. */
  readonly onRemoved: (removed: BindingData) => void;
  readonly onCancel: () => void;
  /** O vínculo mudou em outro lugar (`412`) depois que a tela o leu. */
  readonly onStale: () => void;
}

/**
 * A confirmação de "Remover" dentro do próprio vínculo, sem abrir outra janela sobre a de configuração do quadro: diz o
 * que acontece, grava com o botão de confirmação e mostra a recusa do serviço ali mesmo.
 */
export function BindingRemoval({
  on,
  binding,
  onRemoved,
  onCancel,
  onStale,
}: Readonly<BindingRemovalProps>) {
  const questionId = useId();
  const removal = useBindingRemoval({ on, onStale });

  async function confirm() {
    const removed = await removal.remove(binding);
    if (removed !== null) {
      onRemoved(removed);
    }
  }

  return (
    <fieldset
      aria-labelledby={questionId}
      className="border-top mt-2 pt-2"
      disabled={removal.busy}
    >
      <p id={questionId} className="mb-1">
        Remover este vínculo? {STOPS_TEXT[binding.trigger.kind]} de começar o
        processo, e as colunas deixam de ser protegidas por ele. Os cartões que
        já seguem o processo continuam na versão em que começaram.
      </p>
      {removal.failure ? (
        <p role="alert" className="text-danger mb-1">
          O vínculo não foi removido. {removal.failure}
        </p>
      ) : null}
      <div className="d-flex gap-2">
        <CButton
          type="button"
          color="danger"
          size="sm"
          onClick={() => void confirm()}
        >
          {removal.busy ? 'Removendo…' : 'Remover vínculo'}
        </CButton>
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={onCancel}
        >
          Cancelar
        </CButton>
      </div>
    </fieldset>
  );
}
