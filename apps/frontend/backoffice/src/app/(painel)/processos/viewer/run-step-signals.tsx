import { CButton } from '@coreui/react';
import { useId } from 'react';

import type { RunSignalSubscription } from '@/shared/api/run-signals-contract';
import { type SignalWait, SignalWaitFacts } from '@/shared/process/signal-wait';

/** O que a etapa escuta, em uma frase: o sinal e, quando quem escuta é uma borda, o nome dela e se interrompe. */
function subscriptionText({
  signalName,
  exception,
}: RunSignalSubscription): string {
  const awaited =
    signalName === null
      ? 'Aguarda qualquer sinal'
      : `Aguarda o sinal "${signalName}"`;
  if (exception === null) {
    return `${awaited}.`;
  }
  const reach = exception.interrupting
    ? 'que interrompe a atividade'
    : 'sem interromper a atividade';
  return `${awaited} pela borda "${exception.name || 'sem nome'}", ${reach}.`;
}

function subscriptionKey({
  activationId,
  signalName,
  exception,
}: RunSignalSubscription): string {
  return JSON.stringify([activationId, exception?.id ?? null, signalName]);
}

export interface RunStepSignalsProps {
  /** As esperas por sinal em curso na etapa. */
  readonly waits: readonly SignalWait[];
  /** Os sinais que a etapa escuta, pela espera dela e pelas bordas. */
  readonly subscriptions: readonly RunSignalSubscription[];
  /** Abre o registro do sinal; sem ele (sem permissão ou execução em cancelamento), o painel só informa a espera. */
  readonly onRegister?: (wait: SignalWait) => void;
}

/**
 * O que a etapa espera de um sinal, o prazo e, para quem pode, o botão de registrá-lo; depois, cada sinal que ela
 * escuta, inclusive pelas bordas.
 */
export function RunStepSignals({
  waits,
  subscriptions,
  onRegister,
}: Readonly<RunStepSignalsProps>) {
  const titleId = useId();
  if (waits.length === 0 && subscriptions.length === 0) {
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
        {subscriptions.map((subscription) => (
          <li key={subscriptionKey(subscription)}>
            {subscriptionText(subscription)}
          </li>
        ))}
      </ul>
    </section>
  );
}
