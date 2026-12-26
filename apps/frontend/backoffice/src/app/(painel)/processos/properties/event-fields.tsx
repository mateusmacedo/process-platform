import type { BlockData, StartTrigger } from '../model/blocks';
import { type BlockField, FIELD_LABEL } from '../model/conversion';
import { DEFAULT_SCHEDULE } from '../model/fields';
import {
  Choice,
  type ChoiceOption,
  type FieldProps,
  TextField,
} from './field-controls';
import { ScheduleInput } from './time-inputs';

/** Campos do início, desenhados por `EventField`. */
export const EVENT_FIELDS = new Set<BlockField>([
  'trigger',
  'schedule',
  'triggerMessage',
]);

const TRIGGERS: readonly ChoiceOption<StartTrigger>[] = [
  { value: 'manual', label: 'Manual' },
  { value: 'message', label: 'Por mensagem' },
  { value: 'schedule', label: 'Por agendamento' },
];

/** Trocar o gatilho grava junto o dado que ele pede e apaga o do gatilho anterior. */
export function triggerPatch(trigger: StartTrigger): Partial<BlockData> {
  switch (trigger) {
    case 'schedule':
      return { trigger, schedule: DEFAULT_SCHEDULE, triggerMessage: undefined };
    case 'message':
      return { trigger, schedule: undefined, triggerMessage: '' };
    case 'manual':
      return { trigger, schedule: undefined, triggerMessage: undefined };
  }
}

/** Campos do início, cada um com o controle que o propósito pede. */
export function EventField(props: Readonly<FieldProps>) {
  const { field, node, update } = props;
  const { data } = node;
  if (field === 'trigger') {
    return (
      <Choice
        label={FIELD_LABEL.trigger}
        value={data.trigger ?? 'manual'}
        options={TRIGGERS}
        onChange={(trigger) => update(triggerPatch(trigger))}
      />
    );
  }
  if (field === 'schedule') {
    return data.trigger === 'schedule' ? (
      <ScheduleInput
        value={data.schedule ?? DEFAULT_SCHEDULE}
        onChange={(schedule) => update({ schedule })}
      />
    ) : null;
  }
  return data.trigger === 'message' ? <TextField {...props} /> : null;
}
