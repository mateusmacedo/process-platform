/** As chaves de correlação que o processo calcula pelos dados dele, como o interpretador do `run` as mantém. */
import type { CorrelationKeyRecord, JsonObject, RunRecord } from './records';
import { type GraphNode, textOf } from './step-graph';

/** O único formato de vínculo que o `run` simulado calcula: a leitura de um dado de uma etapa do processo principal. */
const DATA_READING = /^etapas\.(\w+)\.(\w+)$/;

function recordsOf(value: unknown): readonly JsonObject[] {
  return Array.isArray(value) ? value : [];
}

export interface RunOnDocument {
  /** O desenho da versão publicada em que a execução corre. */
  readonly document: JsonObject;
  readonly run: RunRecord;
}

interface DataReading extends RunOnDocument {
  readonly dataPath: string;
}

/** O dado que o vínculo lê; `undefined` enquanto a etapa dele não o deixou. */
function dataAt({ document, run, dataPath }: DataReading): unknown {
  const [, stepKey, dataKey] = DATA_READING.exec(dataPath) ?? [];
  if (stepKey === undefined || dataKey === undefined) {
    throw new Error(
      `O e2e só calcula a leitura de um dado de uma etapa, e não "${dataPath}".`,
    );
  }
  const graph = (document.graph ?? {}) as JsonObject;
  const nodes = recordsOf(graph.nodes) as unknown as readonly GraphNode[];
  const step = nodes.find((node) => node.data.key === stepKey);
  if (step === undefined) {
    throw new Error(`O desenho do e2e não tem a etapa de chave "${stepKey}".`);
  }
  return run.data[step.id]?.values[dataKey];
}

interface KeyCalculation extends RunOnDocument {
  readonly key: JsonObject;
  readonly subscription: JsonObject;
  readonly properties: readonly JsonObject[];
}

/** NOTE: a chave a que falta um dado fica sem nenhum valor, com o nome das propriedades sem ele. */
function calculatedKey({
  key,
  subscription,
  properties,
  ...reading
}: KeyCalculation): CorrelationKeyRecord {
  const bindings = recordsOf(subscription.bindings);
  const values: Record<string, unknown> = {};
  const missing: string[] = [];
  for (const ref of key.correlationPropertyRefs as readonly string[]) {
    const binding = bindings.find(
      (candidate) => candidate.correlationPropertyRef === ref,
    );
    const dataPath = textOf(binding?.dataPath);
    const value = dataAt({ ...reading, dataPath });
    if (value === undefined || value === null || value === '') {
      const property = properties.find((candidate) => candidate.id === ref);
      missing.push(textOf(property?.name) || ref);
    } else {
      values[ref] = value;
    }
  }
  const id = String(key.id);
  return missing.length === 0
    ? { key: id, values, missing }
    : { key: id, values: {}, missing };
}

/** As chaves com assinatura, calculadas dos dados que a execução tem agora: vêm desde o início, com ou sem valor. */
export function calculatedKeysOf({
  document,
  run,
}: RunOnDocument): readonly CorrelationKeyRecord[] {
  const declarations = (document.declarations ?? {}) as JsonObject;
  const properties = recordsOf(declarations.correlationProperties);
  const keys = recordsOf(declarations.correlationKeys);
  const calculated: CorrelationKeyRecord[] = [];
  for (const subscription of recordsOf(declarations.correlationSubscriptions)) {
    const key = keys.find(({ id }) => id === subscription.correlationKeyRef);
    if (key !== undefined) {
      calculated.push(
        calculatedKey({ document, run, key, subscription, properties }),
      );
    }
  }
  return calculated;
}

/** As chaves da execução como o `run` as devolve: as que as mensagens preencheram e as calculadas pelos dados. */
export function correlationKeysOf(
  reading: RunOnDocument,
): readonly CorrelationKeyRecord[] {
  return [...(reading.run.correlationKeys ?? []), ...calculatedKeysOf(reading)];
}
