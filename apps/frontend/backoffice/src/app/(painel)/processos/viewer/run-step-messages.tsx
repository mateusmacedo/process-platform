import { CButton } from '@coreui/react';
import { useId } from 'react';

import {
  type MessageWait,
  MessageWaitFacts,
  messageWaitKey,
} from '@/shared/process/message-wait';

export interface RunStepMessagesProps {
  /** As mensagens que a etapa espera, por ela mesma e pelas bordas. */
  readonly waits: readonly MessageWait[];
  /** Abre o registro da mensagem; sem ele (sem permissão ou execução em cancelamento), o painel só informa a espera. */
  readonly onRegister?: (wait: MessageWait) => void;
}

/** Cada mensagem que a etapa espera, com quem a espera, o prazo e, para quem pode, o botão de registrá-la. */
export function RunStepMessages({
  waits,
  onRegister,
}: Readonly<RunStepMessagesProps>) {
  const titleId = useId();
  if (waits.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Mensagem
      </h4>
      <ul className="list-unstyled d-grid gap-2 small mb-0">
        {waits.map((wait) => (
          <li key={messageWaitKey(wait)}>
            <MessageWaitFacts wait={wait} className="mb-1" />
            {onRegister ? (
              <CButton
                size="sm"
                color="primary"
                variant="outline"
                aria-label={`Registrar mensagem ${wait.messageName}`}
                onClick={() => onRegister(wait)}
              >
                Registrar mensagem
              </CButton>
            ) : null}
          </li>
        ))}
      </ul>
    </section>
  );
}
