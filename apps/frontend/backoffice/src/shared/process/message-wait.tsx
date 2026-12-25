import type { RunData } from '@/shared/api/run-contract';
import type { RunStepException } from '@/shared/api/run-signals-contract';

import { ProcessMoment } from './process-moment';

/** Uma mensagem que uma etapa espera agora, por ela mesma ou por uma borda presa a ela. */
export interface MessageWait {
  readonly activationId: string;
  /** O endereço da etapa no desenho, com os subprocessos separados por `/`. */
  readonly step: string;
  readonly stepName: string;
  readonly messageName: string;
  /** A borda que espera; `null` quando quem espera é a própria etapa. */
  readonly exception: RunStepException | null;
  /** O prazo da espera da própria etapa, quando ela tem um. */
  readonly dueAt?: string;
}

/** As mensagens que a execução espera, na ordem do serviço, com o prazo das que são da própria etapa. */
export function messageWaitsOf(run: RunData): readonly MessageWait[] {
  const dueAts = new Map<string, string | undefined>();
  for (const activation of run.activations) {
    if (activation.waiting === 'message') {
      dueAts.set(activation.activationId, activation.dueAt);
    }
  }
  return run.messageSubscriptions.map((subscription) => ({
    ...subscription,
    dueAt:
      subscription.exception === null
        ? dueAts.get(subscription.activationId)
        : undefined,
  }));
}

/** A identidade da espera: a etapa pode esperar mais de uma mensagem, e a mesma mensagem por mais de uma borda. */
export function messageWaitKey(wait: MessageWait): string {
  const { activationId, exception, messageName } = wait;
  return JSON.stringify([activationId, exception?.id ?? null, messageName]);
}

/** O que se espera, em uma frase: a mensagem e, quando quem espera é uma borda, o nome dela e se interrompe. */
export function messageWaitText({
  messageName,
  exception,
}: MessageWait): string {
  const awaited = `Aguarda a mensagem "${messageName}"`;
  if (exception === null) {
    return `${awaited}.`;
  }
  const reach = exception.interrupting
    ? 'que interrompe a atividade'
    : 'sem interromper a atividade';
  return `${awaited} pela borda "${exception.name || 'sem nome'}", ${reach}.`;
}

export interface MessageWaitFactsProps {
  readonly wait: MessageWait;
  readonly className?: string;
}

/** O que a etapa espera e, quando a espera tem prazo, até quando. */
export function MessageWaitFacts({
  wait,
  className,
}: Readonly<MessageWaitFactsProps>) {
  return (
    <p className={className}>
      {messageWaitText(wait)}
      {wait.dueAt === undefined ? null : (
        <>
          {' Prazo: '}
          <ProcessMoment at={wait.dueAt} />
        </>
      )}
    </p>
  );
}
