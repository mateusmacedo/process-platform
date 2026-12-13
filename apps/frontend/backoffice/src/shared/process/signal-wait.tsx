import type { RunActivation } from '@/shared/api/run-contract';

import { ProcessMoment } from './process-moment';

/** A etapa que espera um sinal: qual ativação o recebe, o evento esperado (quando o nó o define) e o prazo. */
export interface SignalWait {
  readonly activationId: string;
  readonly eventName?: string;
  readonly dueAt?: string;
}

/** A espera por sinal da ativação; `null` quando ela não espera sinal ou o serviço não informou o identificador dela. */
export function signalWaitOf(activation: RunActivation): SignalWait | null {
  if (activation.waiting !== 'signal' || activation.activationId === '') {
    return null;
  }
  return {
    activationId: activation.activationId,
    eventName: activation.eventName,
    dueAt: activation.dueAt,
  };
}

/** O que a etapa espera, em uma frase: o evento ou, quando o nó não o define, um sinal. */
export function signalWaitText(wait: SignalWait): string {
  return wait.eventName === undefined
    ? 'Espera um sinal.'
    : `Espera o evento "${wait.eventName}".`;
}

export interface SignalWaitFactsProps {
  readonly wait: SignalWait;
  readonly className?: string;
}

/** O que a etapa espera e, quando o nó tem prazo, até quando. */
export function SignalWaitFacts({
  wait,
  className,
}: Readonly<SignalWaitFactsProps>) {
  return (
    <p className={className}>
      {signalWaitText(wait)}
      {wait.dueAt === undefined ? null : (
        <>
          {' Prazo: '}
          <ProcessMoment at={wait.dueAt} />
        </>
      )}
    </p>
  );
}
