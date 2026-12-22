import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { parseFields } from '@/shared/process/field-parsing';
import type { StepField } from '@/shared/process/fields';
import { stepRefOf } from '@/shared/process/step-marks';
import { isRecord } from '@/shared/process/stored-values';

/** Uma etapa do desenho da versão, pelo que a lista dos dados precisa: o nome escrito, o tipo do bloco e os campos. */
export interface VersionStep {
  readonly label: string;
  readonly kind: string;
  readonly fields: readonly StepField[];
}

interface CollectParams {
  readonly level: unknown;
  readonly scope?: string;
  readonly steps: Map<string, VersionStep>;
}

function textOf(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function collect({ level, scope, steps }: CollectParams): void {
  if (!isRecord(level) || !Array.isArray(level.nodes)) {
    return;
  }
  for (const node of level.nodes) {
    if (!isRecord(node) || typeof node.id !== 'string') {
      continue;
    }
    const data = isRecord(node.data) ? node.data : {};
    const stepRef = stepRefOf({ scope, id: node.id });
    steps.set(stepRef, {
      label: textOf(data.label),
      kind: textOf(node.type),
      fields: parseFields(data.fields) ?? [],
    });
    collect({ level: data.process, scope: stepRef, steps });
  }
}

/**
 * As etapas do desenho de uma versão publicada, pelo endereço (`<subprocesso>/<etapa>` dentro de um subprocesso), com
 * o nome, o tipo do bloco e os campos: é o que dá nome aos dados que o `run` devolve pelo endereço e pela chave.
 */
export function versionSteps(
  document: ProcessDocumentPayload,
): ReadonlyMap<string, VersionStep> {
  const steps = new Map<string, VersionStep>();
  collect({ level: document.graph, steps });
  return steps;
}
