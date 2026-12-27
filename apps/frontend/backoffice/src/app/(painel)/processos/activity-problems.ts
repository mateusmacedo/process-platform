import type { ActivityType } from '@/shared/api/activity-type-contract';

import {
  type ActivityChoices,
  acceptsActivity,
  findActivity,
} from './activity-choices';
import { inputExpression } from './model/activity-inputs';
import type { BlockData, BlockKind } from './model/blocks';
import { hasOperationOf } from './model/operation-in-force';

export const MISSING_ACTIVITY = 'Escolha a atividade que o bloco executa.';
export const MISSING_SEND =
  'Escolha a mensagem que o bloco envia ou a atividade que ele executa.';
export const MISSING_OPERATION_ACTIVITY =
  'Escolha a atividade que chama a operação do serviço.';
export const UNBOUND_ACTIVITY =
  'Esta atividade chama a operação de um contrato importado. Escolha a operação do serviço.';
export const UNKNOWN_ACTIVITY =
  'Esta atividade não está no catálogo. Escolha outra.';
export const MESSAGE_ONLY =
  'O envio de mensagem só aceita uma atividade de mensagem. Escolha outra.';
export const MISSING_CONNECTION = 'Escolha a conexão que a atividade usa.';
export const UNKNOWN_CONNECTION =
  'Esta conexão não está mais no espaço. Escolha outra.';
export const WRONG_CONNECTION_TYPE =
  'Esta conexão não é do tipo que a atividade usa. Escolha outra.';
export const MISSING_INPUT = 'Campo obrigatório: escreva a expressão.';

export interface ActivityProblemsParams {
  readonly kind: BlockKind;
  readonly data: BlockData;
  readonly choices: ActivityChoices;
}

/**
 * O que falta no bloco de atividade, para o aviso junto de cada controle. Cada texto é `null` quando não há o que
 * apontar ou quando a leitura de que ele depende ainda não chegou; quem recusa de verdade é a publicação no `process`.
 */
export interface ActivityProblems {
  /** A atividade gravada, quando o catálogo chegou e ela está nele. */
  readonly activity: ActivityType | undefined;
  readonly activityProblem: string | null;
  readonly connectionProblem: string | null;
  /** Os campos obrigatórios da entrada que ainda não têm expressão. */
  readonly missingInputs: ReadonlySet<string>;
}

interface MissingActivityParams {
  readonly kind: BlockKind;
  readonly callsOperation: boolean;
}

function missingActivity(params: MissingActivityParams): string {
  if (params.callsOperation) {
    return MISSING_OPERATION_ACTIVITY;
  }
  return params.kind === 'send-message' ? MISSING_SEND : MISSING_ACTIVITY;
}

interface ActivityReadingParams extends MissingActivityParams {
  readonly id: string | undefined;
  readonly choices: ActivityChoices;
}

interface ActivityReading {
  readonly activity: ActivityType | undefined;
  readonly problem: string | null;
}

function readActivity(params: ActivityReadingParams): ActivityReading {
  const { kind, callsOperation, id, choices } = params;
  if (id === undefined || id.trim() === '') {
    return { activity: undefined, problem: missingActivity(params) };
  }
  if (choices.activities.kind !== 'ready') {
    return { activity: undefined, problem: null };
  }
  const activity = findActivity({ activities: choices.activities.value, id });
  if (activity === undefined) {
    return { activity: undefined, problem: UNKNOWN_ACTIVITY };
  }
  if (activity.unbound) {
    return { activity: undefined, problem: UNBOUND_ACTIVITY };
  }
  const accepted = acceptsActivity({ kind, activity, callsOperation });
  return { activity, problem: accepted ? null : MESSAGE_ONLY };
}

interface ConnectionProblemParams {
  readonly activity: ActivityType;
  readonly connectionId: string | undefined;
  readonly choices: ActivityChoices;
}

function connectionProblem(params: ConnectionProblemParams): string | null {
  const { activity, connectionId, choices } = params;
  if (connectionId === undefined || connectionId.trim() === '') {
    return MISSING_CONNECTION;
  }
  if (choices.connections.kind !== 'ready') {
    return null;
  }
  const connection = choices.connections.value.find(
    (candidate) => candidate.connectionId === connectionId,
  );
  if (connection === undefined) {
    return UNKNOWN_CONNECTION;
  }
  return connection.type === activity.connectionType
    ? null
    : WRONG_CONNECTION_TYPE;
}

interface MissingInputsParams {
  readonly activity: ActivityType;
  readonly data: BlockData;
}

function missingInputs(params: MissingInputsParams): ReadonlySet<string> {
  const { activity, data } = params;
  const missing = new Set<string>();
  for (const property of activity.input) {
    const expression = inputExpression({ data, key: property.name });
    if (property.required && expression.trim() === '') {
      missing.add(property.name);
    }
  }
  return missing;
}

export function activityProblems(
  params: ActivityProblemsParams,
): ActivityProblems {
  const { kind, data, choices } = params;
  const callsOperation = hasOperationOf({
    node: { type: kind, data },
    origin: 'declared',
  });
  const reading = readActivity({
    kind,
    callsOperation,
    id: data.activityType,
    choices,
  });
  const { activity } = reading;
  if (activity === undefined) {
    return {
      activity,
      activityProblem: reading.problem,
      connectionProblem: null,
      missingInputs: new Set(),
    };
  }
  return {
    activity,
    activityProblem: reading.problem,
    connectionProblem: connectionProblem({
      activity,
      connectionId: data.connectionId,
      choices,
    }),
    missingInputs: missingInputs({ activity, data }),
  };
}
