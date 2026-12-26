import {
  optionalText,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import {
  type TaskProcessData,
  toTaskProcessData,
} from './task-process-data-contract';

/** O que orienta quem vai resolver a tarefa, como o `task` o devolve. */
export interface TaskBrief {
  /** Do que a tarefa trata, calculado pelo processo quando ela abriu; sem o cálculo, o nome da etapa. */
  readonly subject: string;
  /** As instruções que o desenho dá a quem executa a etapa. */
  readonly instructions?: string;
  /** O resultado que o desenho espera da etapa. */
  readonly expectedResult?: string;
  /** Os dados do processo; só vêm no detalhe da tarefa, e nunca nas listas nem na resposta de um comando. */
  readonly processData?: TaskProcessData;
}

export interface TaskBriefParams {
  readonly value: UnknownRecord;
  /** O nome da etapa, que vale como assunto da tarefa sem um. */
  readonly stepName: string;
}

/** Lê o que orienta quem vai resolver a tarefa; o que falta ou sai do formato fica de fora. */
export function toTaskBrief({ value, stepName }: TaskBriefParams): TaskBrief {
  return {
    subject: optionalText(value.subject) ?? stepName,
    instructions: optionalText(value.instructions),
    expectedResult: optionalText(value.expectedResult),
    processData: toTaskProcessData(value.processData),
  };
}
