import { CFormInput } from '@coreui/react';
import { type ComponentType, useId } from 'react';

import { kindOf } from '../model/block-specs';
import type { TimerEventDefinition } from '../model/declarations';
import { DEFAULT_DURATION, isDateTime } from '../model/fields';
import {
  momentForInput,
  readDurationFields,
  writeDuration,
} from '../model/iso-time';
import {
  type CycleFields,
  fitsFields,
  readableTime,
  readCycleFields,
  startingTime,
  type TimerKind,
  type TimerTime,
  timerTime,
  withTimerTime,
  writeCycle,
} from '../model/timer-definition';
import { untilWithOffset } from '../model/timer-until';
import { applyStep, type EventBlock } from './event-block';
import { itemIssue } from './expression-input';
import { Choice, type ChoiceOption } from './field-controls';
import { RepetitionLimit } from './repetition-limit';
import { TimeEditor, type TimeFieldProps } from './time-editor';
import { DurationInput } from './time-inputs';
import { BOUNDARY_TIMER_TEXTS, FLOW_TIMER_TEXTS } from './timer-texts';

const TIMER_ISSUES = [
  'timer-without-time',
  'timer-with-many-times',
  'repeated-timer-definition',
  'timer-with-other-events',
  'conflicting-timer-field',
  'timer-not-iso',
  'timer-expression',
  'timer-cycle-without-repetition',
  'timer-cycle-too-short',
  'timer-cycle-interrupting',
  'timer-zone-not-allowed',
  'repeated-boundary-declaration',
  'event-definition-not-allowed',
];

const KIND_OPTIONS: readonly ChoiceOption<TimerKind>[] = [
  { value: 'duration', label: 'Depois de uma duração' },
  { value: 'date', label: 'Numa data e horário' },
  { value: 'cycle', label: 'A cada intervalo' },
];

function DurationField({ text, onType }: Readonly<TimeFieldProps>) {
  return (
    <DurationInput
      label="Duração"
      value={readDurationFields(text) ?? DEFAULT_DURATION}
      onChange={(duration) => onType(writeDuration(duration))}
    />
  );
}

function DateField({ text, onType }: Readonly<TimeFieldProps>) {
  const id = useId();
  return (
    <CFormInput
      id={id}
      type="datetime-local"
      label="Data e horário"
      className="mb-3"
      required
      value={momentForInput(text)}
      onChange={(event) => {
        if (isDateTime(event.target.value)) {
          onType(untilWithOffset(event.target.value));
        }
      }}
    />
  );
}

function CycleField({ text, onType }: Readonly<TimeFieldProps>) {
  const fields: CycleFields = readCycleFields(text) ?? {
    every: DEFAULT_DURATION,
  };
  const { every, times } = fields;
  const write = (change: Partial<CycleFields>) =>
    onType(writeCycle({ ...fields, ...change }));
  return (
    <>
      <DurationInput
        label="Intervalo"
        value={every}
        onChange={(interval) => write({ every: interval })}
      />
      <RepetitionLimit
        times={times}
        onChange={(count) => write({ times: count })}
      />
    </>
  );
}

const FIELDS_BY_KIND: Readonly<
  Record<TimerKind, ComponentType<TimeFieldProps>>
> = {
  duration: DurationField,
  date: DateField,
  cycle: CycleField,
};

export interface TimerDefinitionFieldsProps {
  readonly block: EventBlock;
  readonly definition: TimerEventDefinition;
  readonly label: string;
}

/** WHY: só o Início lê o fuso; o que um documento importado traz em outro evento é erro e sai na primeira mudança. */
function withoutTimeZone({
  timeZone: _zone,
  ...definition
}: TimerEventDefinition): TimerEventDefinition {
  return definition;
}

/** Quando o evento de tempo vence, na borda ou no meio do fluxo: a data, a duração ou a repetição, uma só. */
export function TimerDefinitionFields({
  block,
  definition,
  label,
}: Readonly<TimerDefinitionFieldsProps>) {
  const { node, issues, commands } = block;
  const texts =
    kindOf(node) === 'exception' ? BOUNDARY_TIMER_TEXTS : FLOW_TIMER_TEXTS;
  const time = timerTime(definition);
  const issue = itemIssue({
    issues,
    codes: TIMER_ISSUES,
    nodeId: node.id,
    itemId: definition.id,
  });

  const patchOf = (next: TimerTime) => ({
    eventDefinitions: node.data.eventDefinitions?.map((item) =>
      item.id === definition.id
        ? withTimerTime(withoutTimeZone(definition), next)
        : item,
    ),
  });
  const start = (kind: TimerKind) =>
    applyStep(block, patchOf(startingTime(kind)));

  return (
    <fieldset>
      <legend className="small fw-semibold mb-1">{label}</legend>
      <Choice
        label={texts.choice}
        value={time?.kind}
        options={KIND_OPTIONS}
        placeholder={time === undefined ? 'Escolha o tempo' : undefined}
        onChange={start}
      />
      {time === undefined ? (
        <p className="invalid-feedback d-block">
          {issue?.message ?? texts.missing}
        </p>
      ) : (
        <TimeEditor
          key={time.kind}
          texts={texts.kinds[time.kind]}
          text={time.text}
          Field={FIELDS_BY_KIND[time.kind]}
          fits={fitsFields(time)}
          reading={readableTime(time)}
          issue={issue}
          onRestart={() => start(time.kind)}
          onType={(text) =>
            commands.updateBlock({
              nodeId: node.id,
              patch: patchOf({ kind: time.kind, text }),
              typing: `${definition.id}.time`,
            })
          }
        />
      )}
    </fieldset>
  );
}
