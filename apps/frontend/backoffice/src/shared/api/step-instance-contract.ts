import type { DataRow } from '@/shared/process/fields';
import {
  type InstanceItem,
  REPETITION_MODES,
  type StepInstance,
} from '@/shared/process/step-instance';
import {
  isDataItem,
  isDataRow,
  isPositiveInteger,
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';

/** A linha do grupo só com os valores preenchidos: o subcampo opcional em branco não tem o que mostrar. */
function toRow(value: UnknownRecord): DataRow | undefined {
  const filled = Object.fromEntries(
    Object.entries(value).filter(([, cell]) => cell !== null),
  );
  return isDataRow(filled) ? filled : undefined;
}

function toItem(value: unknown): InstanceItem | undefined {
  if (isDataItem(value)) {
    return value;
  }
  return isRecord(value) ? toRow(value) : undefined;
}

/**
 * Lê a instância (`repetition`) que a etapa aberta da simulação, a etapa em curso e o incidente do `run` e a tarefa do
 * `task` trazem; `undefined` na etapa que não se repete.
 *
 * WHY: a instância é só informativa. Fora do formato, ela fica de fora sem derrubar a etapa, a tarefa ou a página, e o
 * item que a tela não sabe ler sai sozinho.
 */
export function toStepInstance(value: unknown): StepInstance | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  const { loopCounter, instancesToGenerate } = value;
  const mode = knownOption({ value: value.mode, options: REPETITION_MODES });
  if (
    mode === undefined ||
    !isPositiveInteger(loopCounter) ||
    !isPositiveInteger(instancesToGenerate)
  ) {
    return undefined;
  }
  const item = toItem(value.item);
  return {
    mode,
    number: loopCounter,
    total: instancesToGenerate,
    ...(item === undefined ? {} : { item }),
  };
}
