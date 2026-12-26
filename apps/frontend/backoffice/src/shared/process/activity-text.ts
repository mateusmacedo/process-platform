import type {
  RunActivation,
  RunData,
  TimelineEntry,
} from '@/shared/api/run-contract';

import { isFilledText } from './stored-values';

/** O título da etapa de atividade quando o `run` não diz qual é a atividade. */
export const AUTOMATIC_ACTIVITY_TITLE = 'Atividade automática';

/** A atividade automática que uma etapa executa agora, para o painel do bloco no diagrama. */
export interface ActivityWait {
  readonly activationId: string;
  readonly title: string;
}

/** As etapas da execução que esperam uma atividade automática terminar. */
export function activityActivations(run: RunData): RunActivation[] {
  return run.activations.filter((item) => item.waiting === 'activity');
}

/** O título da atividade que a etapa executa. */
export function activityTitleOf(activation: RunActivation): string {
  return activation.activityTitle ?? AUTOMATIC_ACTIVITY_TITLE;
}

/** A espera da etapa de atividade, como o painel do bloco a mostra. */
export function activityWaitOf(activation: RunActivation): ActivityWait {
  return {
    activationId: activation.activationId,
    title: activityTitleOf(activation),
  };
}

/** O que a etapa de atividade faz agora, em uma frase curta. */
export function activityWaitText(wait: ActivityWait): string {
  return `Executando: ${wait.title}`;
}

/** O que a etapa de atividade faz agora, a partir da ativação que o `run` devolve. */
export function activityRunningText(activation: RunActivation): string {
  return activityWaitText(activityWaitOf(activation));
}

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

/** O fato de atividade iniciada: o título e, entre parênteses, a conexão, quando o fato os traz. */
export function activityStartedText(entry: TimelineEntry): string {
  const title = textOf(entry.body.activityTitle);
  const connection = textOf(entry.body.connectionName);
  if (title === '' && connection === '') {
    return 'Atividade iniciada';
  }
  if (title === '') {
    return `Atividade iniciada (${connection})`;
  }
  if (connection === '') {
    return `Atividade iniciada: ${title}`;
  }
  return `Atividade iniciada: ${title} (${connection})`;
}

/** O fato de atividade concluída, com o resumo do efeito quando o fato o traz. */
export function activityCompletedText(entry: TimelineEntry): string {
  const summary = textOf(entry.body.summary);
  return summary === ''
    ? 'Atividade concluída'
    : `Atividade concluída: ${summary}`;
}

const ACTIVITY_WITHDRAWALS: Readonly<Record<string, string>> = {
  interrupted: 'Atividade interrompida',
  path_ended: 'Atividade retirada: a etapa saiu por outro caminho',
  terminated:
    'Atividade retirada: um Fim com término encerrou o que ainda estava aberto',
};

/** O fato de atividade retirada pelo motivo; o motivo que o painel não conhece diz só que ela foi retirada. */
export function activityWithdrawnText(entry: TimelineEntry): string {
  return (
    ACTIVITY_WITHDRAWALS[textOf(entry.body.reason)] ?? 'Atividade retirada'
  );
}
