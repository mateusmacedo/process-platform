import { CButton } from '@coreui/react';
import { useId } from 'react';

import { type SignalWait, SignalWaitFacts } from '@/shared/process/signal-wait';

export interface RunStepSignalsProps {
  /** As esperas por sinal em curso na etapa. */
  readonly waits: readonly SignalWait[];
  /** Abre o registro do sinal; sem ele (sem permissão ou execução em cancelamento), o painel só informa a espera. */
  readonly onRegister?: (wait: SignalWait) => void;
}

/** O que a etapa espera de um sinal, o prazo e, para quem pode, o botão de registrá-lo. */
export function RunStepSignals({
  waits,
  onRegister,
}: Readonly<RunStepSignalsProps>) {
  const titleId = useId();
  if (waits.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Sinal
      </h4>
      <ul className="list-unstyled d-grid gap-2 small mb-0">
        {waits.map((wait) => (
          <li key={wait.activationId}>
            <SignalWaitFacts wait={wait} className="mb-1" />
            {onRegister ? (
              <CButton
                size="sm"
                color="primary"
                variant="outline"
                onClick={() => onRegister(wait)}
              >
                Registrar sinal
              </CButton>
            ) : null}
          </li>
        ))}
      </ul>
    </section>
  );
}
