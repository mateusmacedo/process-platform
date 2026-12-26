import type { JsonObject } from '../execution/records';
import { nodeAt, textOf } from '../execution/step-graph';
import type { TaskInWorld } from '../execution/task-candidates';
import { documentOf } from '../execution/task-opening';
import { taskContextOf } from './task-context';

/** Os blocos cuja tarefa leva o assunto, as instruções e os dados do processo; os outros levam só o nome da etapa. */
const BRIEFED_KINDS = new Set(['human-task', 'approval']);

/** A tarefa abriu com o que o processo tem a dizer dela; a de compensação e a de antes dessa entrega, não. */
export function isBriefed({ world, task }: TaskInWorld): boolean {
  const { legacy = false } = taskContextOf({ world, taskId: task.taskId });
  const compensates = task.description !== undefined;
  return BRIEFED_KINDS.has(task.nodeKind) && !compensates && !legacy;
}

function writtenOrNull(value: unknown): string | null {
  const text = textOf(value).trim();
  return text === '' ? null : text;
}

/**
 * O assunto, as instruções e o resultado esperado, como o `task` os devolve em toda resposta com tarefa.
 *
 * NOTE: o assunto do bloco é uma expressão (CEL), que o falso não avalia: o texto calculado vem de `giveTaskContext`.
 */
export function taskBriefOf({ world, task }: TaskInWorld): JsonObject {
  if (!isBriefed({ world, task })) {
    return {
      subject: task.stepName,
      instructions: task.instructions ?? null,
      expectedResult: null,
    };
  }
  const { subject } = taskContextOf({ world, taskId: task.taskId });
  const document = documentOf({ world, run: world.run(task.runId) });
  const { data } = nodeAt({ document, step: task.step }).node;
  return {
    subject: subject ?? task.stepName,
    instructions: writtenOrNull(data.instructions),
    expectedResult: writtenOrNull(data.expectedResult),
  };
}
