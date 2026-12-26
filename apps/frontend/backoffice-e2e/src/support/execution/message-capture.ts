/** A carga da mensagem que a tarefa de recebimento guarda nos dados da execução, como o `run` a guarda. */
import type { ActivationRecord, JsonObject, StepValue } from './records';
import { saveStepData } from './step-data';
import { nodeAt, textOf } from './step-graph';
import { documentOf } from './task-opening';
import type { ExecutionWorld } from './world';

const KEY_SEPARATOR = '.';

/** A chave com que o bloco guarda a carga; vazia no bloco que não a guarda. */
export function captureKeyOf(data: JsonObject): string {
  return textOf(data.outputKey).trim();
}

export interface CapturedField {
  readonly captureKey: string;
  /** O campo da raiz da carga. */
  readonly field: string;
}

/** O nome do dado de um campo da carga: a chave da captura e o campo da raiz. */
export function capturedDataKey({ captureKey, field }: CapturedField): string {
  return `${captureKey}${KEY_SEPARATOR}${field}`;
}

export interface MessageCapture {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly activation: ActivationRecord;
  readonly values: JsonObject;
}

/**
 * Guarda cada campo da raiz da carga nos dados da etapa, inteiro: o objeto e a lista vão como vieram.
 *
 * NOTE: a captura da espera por evento e a da borda não são simuladas.
 */
export function captureMessage({
  world,
  runId,
  activation,
  values,
}: MessageCapture): void {
  const run = world.run(runId);
  const { step } = activation;
  const { node } = nodeAt({ document: documentOf({ world, run }), step });
  const captureKey = captureKeyOf(node.data);
  const fields = Object.entries(values);
  if (
    node.type !== 'receive-task' ||
    captureKey === '' ||
    fields.length === 0
  ) {
    return;
  }
  const captured: Record<string, StepValue> = {};
  for (const [field, value] of fields) {
    captured[capturedDataKey({ captureKey, field })] = value as StepValue;
  }
  saveStepData({
    world,
    run,
    step,
    stepData: { values: captured, exit: null, note: null, inputs: {} },
  });
}
