import type { TaskData } from './task-contract';

/** A tarefa como as listas e as respostas dos comandos a trazem: os dados do processo só vêm no detalhe. */
export function withoutProcessData(task: TaskData): TaskData {
  return { ...task, processData: undefined };
}
