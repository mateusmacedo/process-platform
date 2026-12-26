import { CFormInput } from '@coreui/react';
import { useId } from 'react';

import type { BlockData, StartTrigger, TimerMode } from '../model/blocks';
import { type BlockField, FIELD_LABEL } from '../model/conversion';
import {
  DEFAULT_DURATION,
  DEFAULT_SCHEDULE,
  isDateTime,
} from '../model/fields';
import {
  tomorrowMorning,
  untilForInput,
  untilWithOffset,
} from '../model/timer-until';
import {
  Choice,
  type ChoiceOption,
  type FieldProps,
  RequiredDuration,
  TextField,
} from './field-controls';
import { OptionalDuration, ScheduleInput } from './time-inputs';

/** Campos de início e de evento, desenhados por `EventField`. */
export const EVENT_FIELDS = new Set<BlockField>([
  'trigger',
  'schedule',
  'triggerMessage',
  'deadline',
  'timerMode',
  'duration',
  'until',
]);

const TRIGGERS: readonly ChoiceOption<StartTrigger>[] = [
  { value: 'manual', label: 'Manual' },
  { value: 'message', label: 'Por mensagem' },
  { value: 'schedule', label: 'Por agendamento' },
];

const TIMER_MODES: readonly ChoiceOption<TimerMode>[] = [
  { value: 'duration', label: 'Por uma duração' },
  { value: 'until', label: 'Até data e horário' },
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

/** Trocar o modo do temporizador deixa só o dado do modo novo; a data nasce com o deslocamento do navegador. */
export function timerModePatch(timerMode: TimerMode): Partial<BlockData> {
  return timerMode === 'until'
    ? {
        timerMode,
        duration: undefined,
        until: untilWithOffset(tomorrowMorning()),
      }
    : { timerMode, duration: DEFAULT_DURATION, until: undefined };
}

function UntilField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  if (node.data.timerMode !== 'until') {
    return null;
  }
  return (
    <CFormInput
      id={id}
      type="datetime-local"
      label={FIELD_LABEL.until}
      className="mb-3"
      required
      value={untilForInput(node.data.until ?? '')}
      onChange={(event) => {
        if (isDateTime(event.target.value)) {
          update({ until: untilWithOffset(event.target.value) });
        }
      }}
    />
  );
}

function StartField(props: Readonly<FieldProps>) {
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

function TimerField(props: Readonly<FieldProps>) {
  const { field, node, update } = props;
  const { data } = node;
  if (field === 'timerMode') {
    return (
      <Choice
        label={FIELD_LABEL.timerMode}
        value={data.timerMode ?? 'duration'}
        options={TIMER_MODES}
        onChange={(timerMode) => update(timerModePatch(timerMode))}
      />
    );
  }
  if (field === 'until') {
    return <UntilField {...props} />;
  }
  return data.timerMode === 'until' ? null : (
    <RequiredDuration
      label={FIELD_LABEL.duration}
      value={data.duration}
      onChange={(duration) => update({ duration })}
    />
  );
}

/** Campos de início, espera e temporizador, cada um com o controle de relógio que o propósito pede. */
export function EventField(props: Readonly<FieldProps>) {
  const { field, node, update } = props;
  switch (field) {
    case 'trigger':
    case 'schedule':
    case 'triggerMessage':
      return <StartField {...props} />;
    case 'deadline':
      return (
        <OptionalDuration
          toggleLabel="Tem prazo (abre a saída Prazo expirado)"
          label={FIELD_LABEL.deadline}
          value={node.data.deadline}
          onChange={(deadline) => update({ deadline })}
        />
      );
    default:
      return <TimerField {...props} />;
  }
}
