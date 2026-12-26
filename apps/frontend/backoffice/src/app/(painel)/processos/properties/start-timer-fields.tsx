import { CFormInput, CFormSelect } from '@coreui/react';
import { type ComponentType, useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import type { TimerEventDefinition } from '../model/declarations';
import { DEFAULT_DURATION, isDateTime } from '../model/fields';
import {
  EVERY_MONTH,
  fitsStartFields,
  readStartCycle,
  type StartCycle,
  type StartTime,
  type StartTimerKind,
  startingStartTime,
  startTime,
  timeZoneOptions,
  writeStartCycle,
} from '../model/start-timer';
import { readableTime, withTimerTime } from '../model/timer-definition';
import { tomorrowMorning } from '../model/timer-until';
import { applyStep, type EventBlock } from './event-block';
import { itemIssue } from './expression-input';
import { Choice, type ChoiceOption } from './field-controls';
import { RepetitionLimit } from './repetition-limit';
import { TimeEditor, type TimeFieldProps } from './time-editor';
import { DurationInput } from './time-inputs';
import { START_TIMER_TEXTS } from './timer-texts';

const TIME_ISSUES = [
  'timer-without-time',
  'timer-with-many-times',
  'timer-duration-not-allowed',
  'timer-not-iso',
  'timer-expression',
  'timer-cycle-without-repetition',
  'timer-cycle-too-short',
];

const ZONE_ISSUES = ['timer-unknown-zone'];

const KIND_OPTIONS: readonly ChoiceOption<StartTimerKind>[] = [
  { value: 'cycle', label: 'De tempos em tempos' },
  { value: 'date', label: 'Uma vez, numa data e horário' },
];

interface MomentInputProps {
  readonly label: string;
  readonly value: string;
  readonly onChange: (moment: string) => void;
}

/** Um horário do relógio do fuso escolhido, gravado sem o deslocamento. */
function MomentInput({ label, value, onChange }: Readonly<MomentInputProps>) {
  const id = useId();
  return (
    <CFormInput
      id={id}
      type="datetime-local"
      label={label}
      className="mb-3"
      required
      value={value}
      onChange={(event) => {
        if (isDateTime(event.target.value)) {
          onChange(event.target.value);
        }
      }}
    />
  );
}

function DateField({ text, onType }: Readonly<TimeFieldProps>) {
  return <MomentInput label="Data e horário" value={text} onChange={onType} />;
}

type Rhythm = 'interval' | typeof EVERY_MONTH;

const RHYTHMS: readonly ChoiceOption<Rhythm>[] = [
  { value: 'interval', label: 'A cada intervalo' },
  { value: EVERY_MONTH, label: 'Todo mês, no mesmo dia' },
];

function CycleField({ text, onType }: Readonly<TimeFieldProps>) {
  const firstId = useId();
  const cycle = readStartCycle(text) ?? { every: DEFAULT_DURATION };
  const { first, every, times }: StartCycle = cycle;
  const write = (change: Partial<StartCycle>) =>
    onType(writeStartCycle({ ...cycle, ...change }));
  return (
    <>
      <CheckField
        id={firstId}
        className="mb-2"
        label="Começar numa data e horário"
        checked={first !== undefined}
        onChange={(checked) =>
          write({ first: checked ? tomorrowMorning() : undefined })
        }
      />
      {first === undefined ? (
        <p className="form-text">
          A contagem começa quando o vínculo é ativado.
        </p>
      ) : (
        <MomentInput
          label="Primeira vez"
          value={first}
          onChange={(moment) => write({ first: moment })}
        />
      )}
      <Choice
        label="Repetição"
        value={every === EVERY_MONTH ? EVERY_MONTH : 'interval'}
        options={RHYTHMS}
        onChange={(rhythm) =>
          write({
            every: rhythm === EVERY_MONTH ? EVERY_MONTH : DEFAULT_DURATION,
          })
        }
      />
      {every === EVERY_MONTH ? null : (
        <DurationInput
          label="Intervalo"
          value={every}
          onChange={(interval) => write({ every: interval })}
        />
      )}
      <RepetitionLimit
        times={times}
        onChange={(count) => write({ times: count })}
      />
    </>
  );
}

const FIELDS_BY_KIND: Readonly<
  Record<StartTimerKind, ComponentType<TimeFieldProps>>
> = {
  date: DateField,
  cycle: CycleField,
};

interface StartTimerProps {
  readonly block: EventBlock;
  readonly definition: TimerEventDefinition;
}

/** As definições do bloco com esta trocada. */
function withTimer({ block, definition }: StartTimerProps) {
  return {
    eventDefinitions: block.node.data.eventDefinitions?.map((item) =>
      item.id === definition.id ? definition : item,
    ),
  };
}

const NO_ZONE = 'UTC';

/** O fuso em que se leem os horários sem deslocamento; sem ele, o serviço os lê em UTC. */
function TimeZoneField({ block, definition }: Readonly<StartTimerProps>) {
  const id = useId();
  const noteId = useId();
  const { node, issues } = block;
  const zone = definition.timeZone ?? NO_ZONE;
  const issue = itemIssue({
    issues,
    codes: ZONE_ISSUES,
    nodeId: node.id,
    itemId: definition.id,
  });
  return (
    <div className="mb-3">
      <CFormSelect
        id={id}
        label="Fuso horário"
        value={zone}
        invalid={issue !== undefined}
        aria-invalid={issue ? true : undefined}
        aria-describedby={noteId}
        onChange={(event) =>
          applyStep(
            block,
            withTimer({
              block,
              definition: { ...definition, timeZone: event.target.value },
            }),
          )
        }
      >
        {timeZoneOptions(zone).map((name) => (
          <option key={name} value={name}>
            {name}
          </option>
        ))}
      </CFormSelect>
      <div
        id={noteId}
        className={issue ? 'invalid-feedback d-block' : 'form-text'}
      >
        {issue?.message ??
          'Os horários acima são deste fuso, inclusive quando o horário de verão muda.'}
      </div>
    </div>
  );
}

export interface StartTimerFieldsProps extends StartTimerProps {
  readonly label: string;
}

/** Quando o processo começa sozinho: a data ou a repetição, no fuso escolhido. */
export function StartTimerFields({
  block,
  definition,
  label,
}: Readonly<StartTimerFieldsProps>) {
  const { node, issues, commands } = block;
  const time = startTime(definition);
  const issue = itemIssue({
    issues,
    codes: TIME_ISSUES,
    nodeId: node.id,
    itemId: definition.id,
  });

  const patchOf = (next: StartTime) =>
    withTimer({ block, definition: withTimerTime(definition, next) });
  const start = (kind: StartTimerKind) =>
    applyStep(block, patchOf(startingStartTime(kind)));

  return (
    <fieldset>
      <legend className="small fw-semibold mb-1">{label}</legend>
      <Choice
        label={START_TIMER_TEXTS.choice}
        value={time?.kind}
        options={KIND_OPTIONS}
        placeholder={time === undefined ? 'Escolha o tempo' : undefined}
        onChange={start}
      />
      {time === undefined ? (
        <p className="invalid-feedback d-block">
          {issue?.message ?? START_TIMER_TEXTS.missing}
        </p>
      ) : (
        <>
          <TimeEditor
            key={time.kind}
            texts={START_TIMER_TEXTS.kinds[time.kind]}
            text={time.text}
            Field={FIELDS_BY_KIND[time.kind]}
            fits={fitsStartFields(time)}
            reading={readableTime(time, definition.timeZone)}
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
          <TimeZoneField block={block} definition={definition} />
        </>
      )}
    </fieldset>
  );
}
