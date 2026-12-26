import { CFormFeedback, CFormInput } from '@coreui/react';
import { type ComponentType, useId, useState } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { kindOf } from '../model/block-specs';
import type { TimerEventDefinition } from '../model/declarations';
import { DEFAULT_DURATION, isDateTime } from '../model/fields';
import {
  momentForInput,
  readDurationFields,
  writeDuration,
} from '../model/iso-time';
import type { ProcessIssue } from '../model/issues';
import {
  type CycleFields,
  fitsFields,
  MAX_CYCLE_TIMES,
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
import { ExpressionInput, itemIssue } from './expression-input';
import { Choice, type ChoiceOption } from './field-controls';
import { DurationInput } from './time-inputs';
import {
  BOUNDARY_TIMER_TEXTS,
  FLOW_TIMER_TEXTS,
  type TimerTexts,
} from './timer-texts';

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
  'repeated-boundary-declaration',
  'event-definition-not-allowed',
];

const KIND_OPTIONS: readonly ChoiceOption<TimerKind>[] = [
  { value: 'duration', label: 'Depois de uma duração' },
  { value: 'date', label: 'Numa data e horário' },
  { value: 'cycle', label: 'A cada intervalo' },
];

interface TimeFieldProps {
  readonly text: string;
  readonly onType: (text: string) => void;
}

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

function readTimes(text: string): number | null {
  const times = /^\d{1,6}$/.test(text) ? Number(text) : 0;
  return times >= 1 ? times : null;
}

interface TimesInputProps {
  readonly value: number;
  readonly onChange: (times: number) => void;
}

/** O total de vezes da repetição; o que ainda não é um número válido fica só no campo. */
function TimesInput({ value, onChange }: Readonly<TimesInputProps>) {
  const id = useId();
  const feedbackId = useId();
  const [draft, setDraft] = useState<string | null>(null);
  const invalid = draft !== null;
  return (
    <div className="mb-3">
      <CFormInput
        id={id}
        type="number"
        inputMode="numeric"
        label="Número de vezes"
        min={1}
        max={MAX_CYCLE_TIMES}
        step={1}
        value={draft ?? String(value)}
        invalid={invalid}
        aria-describedby={invalid ? feedbackId : undefined}
        onChange={(event) => {
          const times = readTimes(event.target.value);
          setDraft(times === null ? event.target.value : null);
          if (times !== null) {
            onChange(times);
          }
        }}
        onBlur={() => setDraft(null)}
      />
      {invalid ? (
        <CFormFeedback invalid id={feedbackId} className="d-block">
          Use um número inteiro de 1 a {MAX_CYCLE_TIMES}.
        </CFormFeedback>
      ) : null}
    </div>
  );
}

const STARTING_TIMES = 3;

function CycleField({ text, onType }: Readonly<TimeFieldProps>) {
  const limitId = useId();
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
      <CheckField
        id={limitId}
        className="mb-2"
        label="Parar depois de um número de vezes"
        checked={times !== undefined}
        onChange={(checked) =>
          write({ times: checked ? STARTING_TIMES : undefined })
        }
      />
      {times === undefined ? null : (
        <TimesInput
          value={times}
          onChange={(count) => write({ times: count })}
        />
      )}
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

interface TimeInputProps {
  readonly texts: TimerTexts;
  readonly time: TimerTime;
  readonly issue: ProcessIssue | undefined;
  readonly onType: (text: string) => void;
}

/** O tempo por escrito: a expressão ou o texto em ISO 8601 que os campos não dizem sem perda. */
function WrittenTime({ texts, time, issue, onType }: Readonly<TimeInputProps>) {
  const { lead, expressionHelp, expressionExample } = texts.kinds[time.kind];
  const reading = readableTime(time);
  return (
    <>
      <ExpressionInput
        name="Expressão do tempo"
        label="Expressão do tempo"
        value={time.text}
        placeholder={expressionExample}
        issue={issue}
        onChange={onType}
      />
      <p className="form-text mb-2">
        {reading === null ? expressionHelp : `${lead} ${reading}.`}
      </p>
    </>
  );
}

function FilledTime({ texts, time, issue, onType }: Readonly<TimeInputProps>) {
  const TimeField = FIELDS_BY_KIND[time.kind];
  return (
    <>
      <TimeField text={time.text} onType={onType} />
      {issue === undefined ? null : (
        <div
          className={
            issue.severity === 'error'
              ? 'invalid-feedback d-block mb-2'
              : 'form-text mb-2'
          }
        >
          {issue.message}
        </div>
      )}
      <p className="form-text mb-2">{texts.kinds[time.kind].fieldsHelp}</p>
    </>
  );
}

interface TimeEditorProps extends TimeInputProps {
  /** Volta ao tempo com que os campos começam, quando a expressão não cabe neles. */
  readonly onRestart: () => void;
}

/**
 * O tempo em campos ou por escrito.
 *
 * NOTE: a escolha de escrever fica só na tela. O documento guarda um texto só, e os campos reaparecem quando ele cabe
 * neles.
 */
function TimeEditor({
  texts,
  time,
  issue,
  onType,
  onRestart,
}: Readonly<TimeEditorProps>) {
  const writtenId = useId();
  const [writing, setWriting] = useState(false);
  const written = writing || !fitsFields(time);
  const TimeInput = written ? WrittenTime : FilledTime;

  function toggle(checked: boolean) {
    setWriting(checked);
    if (!checked && !fitsFields(time)) {
      onRestart();
    }
  }

  return (
    <>
      <TimeInput
        texts={texts}
        time={time}
        issue={issue}
        onType={(text) => {
          setWriting(written);
          onType(text);
        }}
      />
      <CheckField
        id={writtenId}
        label="Escrever uma expressão"
        checked={written}
        onChange={toggle}
      />
    </>
  );
}

export interface TimerDefinitionFieldsProps {
  readonly block: EventBlock;
  readonly definition: TimerEventDefinition;
  readonly label: string;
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
      item.id === definition.id ? withTimerTime(definition, next) : item,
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
          texts={texts}
          time={time}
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
