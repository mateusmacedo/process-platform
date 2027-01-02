import {
  type ActivityChoices,
  activityLabel,
  findActivity,
  keepsConnection,
  propertyFieldType,
} from './activity-choices';
import type { ActivitySource } from './description/model/offered-data';
import { activityChange } from './model/activity-inputs';
import type { BlockData } from './model/blocks';
import type { Declarations } from './model/declarations';
import { blockActivities } from './model/operation-activity';

export interface ActivitySwitchParams {
  readonly data: BlockData;
  /** A atividade escolhida, como o bloco a grava. */
  readonly id: string;
  readonly choices: ActivityChoices;
}

/**
 * O que muda no bloco ao escolher uma atividade, pelo seletor dela ou pelo da operação: a conexão e as expressões ficam
 * só quando servem à nova. `undefined` enquanto o catálogo não chega ou quando a atividade não está nele.
 */
export function activitySwitch(
  params: ActivitySwitchParams,
): Partial<BlockData> | undefined {
  const { data, id, choices } = params;
  if (choices.activities.kind !== 'ready') {
    return undefined;
  }
  const activities = choices.activities.value;
  const next = findActivity({ activities, id });
  if (next === undefined) {
    return undefined;
  }
  const keepConnection = keepsConnection({
    choices,
    connectionId: data.connectionId,
    previous: findActivity({ activities, id: data.activityType }),
    next,
  });
  const inputKeys = new Set(next.input.map((property) => property.name));
  return activityChange({ data, activityType: id, keepConnection, inputKeys });
}

/** O nome de cada atividade pelo id dela; nenhum enquanto o catálogo não chega. */
export interface BlockChoicesParams {
  readonly choices: ActivityChoices;
  readonly declarations: Declarations;
  readonly data: BlockData;
}

/** As escolhas do bloco: o catálogo com a atividade guiada moldada pela operação escolhida nele. */
export function blockChoices({
  choices,
  declarations,
  data,
}: BlockChoicesParams): ActivityChoices {
  const { activities } = choices;
  if (activities.kind !== 'ready') {
    return choices;
  }
  const value = blockActivities({
    activities: activities.value,
    current: data.activityType,
    declarations,
    operationRef: data.operationRef,
  });
  return { ...choices, activities: { kind: 'ready', value } };
}

export function activityNameOf({
  activities,
}: ActivityChoices): (id: string) => string | undefined {
  if (activities.kind !== 'ready') {
    return () => undefined;
  }
  return (id) => {
    const activity = findActivity({ activities: activities.value, id });
    return activity && activityLabel(activity);
  };
}

/** O que a montagem de uma proposta lê do catálogo de atividades. */
export function activitySource(choices: ActivityChoices): ActivitySource {
  const { activities } = choices;
  const find = (id: string | undefined) =>
    activities.kind === 'ready'
      ? findActivity({ activities: activities.value, id })
      : undefined;
  return {
    switchTo: (data, id) => activitySwitch({ data, id, choices }),
    inputType: (id, key) => {
      const input = find(id)?.input.find((property) => property.name === key);
      return input && propertyFieldType(input);
    },
  };
}
