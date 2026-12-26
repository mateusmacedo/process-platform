import type { RepetitionMode } from './step-instance';

/** Como as instâncias abrem, com as palavras da tela. */
export const REPETITION_MODE_TEXT: Readonly<Record<RepetitionMode, string>> = {
  parallel: 'ao mesmo tempo',
  sequential: 'uma de cada vez',
};

export interface RepetitionStart {
  readonly mode: RepetitionMode;
  /** Quantas instâncias a origem deu; com zero, a etapa conclui na hora. */
  readonly instances: number;
}

/** O começo da etapa que se repete, sem o nome dela: "abre 3 instâncias ao mesmo tempo". */
export function repetitionStartText({
  mode,
  instances,
}: RepetitionStart): string {
  if (instances === 0) {
    return 'nenhuma instância para abrir, e o processo segue';
  }
  if (instances === 1) {
    return 'abre 1 instância';
  }
  const separator = mode === 'sequential' ? ', ' : ' ';
  return `abre ${instances} instâncias${separator}${REPETITION_MODE_TEXT[mode]}`;
}

export interface RepetitionCounts {
  /** As instâncias que chegaram a abrir. */
  readonly created: number;
  readonly completed: number;
  /** As que saíram sem resposta. */
  readonly terminated: number;
}

export interface RepetitionEnd extends RepetitionCounts {
  /** O que encerrou a etapa; o motivo que o painel não conhece fica de fora do texto. */
  readonly ending: string;
}

/** O motivo com que o serviço retira o que a condição de conclusão dispensou. */
export const COMPLETION_CONDITION = 'completion_condition';

/** A tarefa que a condição de conclusão dispensou, na linha do tempo e no histórico da tarefa. */
export const DISMISSED_TASK_TEXT =
  'Tarefa dispensada: a condição de conclusão encerrou a etapa';

const ENDING_TEXT: Readonly<Record<string, string>> = {
  all_instances: 'todas as instâncias terminaram',
  [COMPLETION_CONDITION]: 'a condição de conclusão encerrou a etapa',
  interrupted: 'a etapa foi interrompida',
  path_ended: 'o caminho da etapa terminou',
};

interface CountTextParams {
  readonly count: number;
  readonly one: string;
  readonly many: string;
}

function countText({ count, one, many }: CountTextParams): string {
  return `${count} ${count === 1 ? one : many}`;
}

/** Quantas concluíram e quantas saíram sem resposta: só a condição de conclusão dispensa; o resto retira. */
export function repetitionCountsText({
  created,
  completed,
  terminated,
  ending,
}: RepetitionEnd): string {
  if (created === 0) {
    return 'nenhuma instância aberta';
  }
  const done = countText({
    count: completed,
    one: 'concluída',
    many: 'concluídas',
  });
  if (terminated === 0) {
    return done;
  }
  const words =
    ending === COMPLETION_CONDITION
      ? { one: 'dispensada', many: 'dispensadas' }
      : { one: 'retirada', many: 'retiradas' };
  return `${done} e ${countText({ count: terminated, ...words })}`;
}

/** O fim da etapa que se repete, sem o nome dela: o que a encerrou e quantas instâncias ficaram de cada jeito. */
export function repetitionEndText(end: RepetitionEnd): string {
  const reason = ENDING_TEXT[end.ending] ?? 'a repetição terminou';
  return `${reason}: ${repetitionCountsText(end)}`;
}

/** A condição de conclusão que falhou não para a etapa: ela espera todas as instâncias. */
export function repetitionProblemText(message: string): string {
  const text = 'a condição de conclusão não se calculou e valeu como falsa';
  return message === '' ? text : `${text}: ${message}`;
}
