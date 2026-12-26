import { openIncident } from './incidents';
import type { FieldRecord, IncidentRecord } from './records';
import { fieldsOf } from './step-forms';
import { nodeAt } from './step-graph';
import { documentOf } from './task-opening';
import type { ExecutionWorld } from './world';

/** O script de um bloco que não deu os resultados. */
export interface StoppedScript {
  readonly runId: string;
  /** A ativação que o roteiro deixou parada no bloco do script. */
  readonly activationId: string;
  /** O motivo, como o motor o dá. */
  readonly reason: string;
}

export interface StoppedScriptParams extends StoppedScript {
  readonly world: ExecutionWorld;
}

const SCRIPT_ERROR = 'script_error';

/** O resultado de um script é sempre obrigatório; a caixa de marcação vale também desmarcada. */
function asResult(field: FieldRecord): FieldRecord {
  return { ...field, required: field.type !== 'checkbox' };
}

/**
 * O incidente do script que falhou: a causa é a da etapa automática, com o código `script_error`, e o formulário do
 * `confirm` tem os resultados que o bloco declara.
 */
export function stopScript({
  world,
  runId,
  activationId,
  reason,
}: StoppedScriptParams): IncidentRecord {
  const run = world.run(runId);
  const activation = run.activations.find(
    (candidate) => candidate.activationId === activationId,
  );
  if (activation === undefined) {
    throw new Error(`A execução ${runId} não tem a ativação ${activationId}.`);
  }
  const { node } = nodeAt({
    document: documentOf({ world, run }),
    step: activation.step,
  });
  return openIncident({
    world,
    run,
    activation,
    cause: 'activity-failed',
    detail: { code: SCRIPT_ERROR, message: reason },
    form: {
      resolution: 'complete',
      choices: [],
      fields: fieldsOf(node).map(asResult),
      initialValues: {},
    },
  });
}
