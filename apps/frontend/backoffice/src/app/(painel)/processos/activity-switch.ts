import {
  type ActivityChoices,
  activityLabel,
  findActivity,
  keepsConnection,
} from './activity-choices';
import { activityChange } from './model/activity-inputs';
import type { BlockData } from './model/blocks';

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
