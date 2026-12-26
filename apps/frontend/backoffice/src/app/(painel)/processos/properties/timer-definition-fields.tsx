import { CFormFeedback, CFormInput } from '@coreui/react';
import { type ComponentType, useId, useState } from 'react';

import { CheckField } from '@/shared/ui/check-field';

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

const TIMER_ISSUES = [
  'timer-without-time',
  'timer-with-many-times',
  'repeated-timer-definition',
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

interface KindTexts {
  /** Quando a contagem começa, para quem usa os campos. */
  readonly fieldsHelp: string;
  readonly expressionHelp: string;
  readonly expressionExample: string;
}

const KIND_TEXTS: Readonly<Record<TimerKind, KindTexts>> = {
  duration: {
    fieldsHelp: 'A contagem começa quando a atividade começa.',
    expressionHelp:
      'Com os dados do que veio antes da atividade, a expressão dá uma duração em ISO 8601, como P2D para 2 dias ou PT4H para 4 horas.',
    expressionExample: '"P" + string(int(etapas.pedido.prazo)) + "D"',
  },
  date: {
    fieldsHelp:
      'O horário é o deste navegador. Se a data já passou quando a atividade começa, o evento dispara na hora.',
    expressionHelp:
      'Com os dados do que veio antes da atividade, a expressão dá uma data com horário em ISO 8601, como 2027-01-31T18:00:00-03:00.',
    expressionExample: 'etapas.pedido.vencimento + "T09:00:00-03:00"',
  },
  cycle: {
    fieldsHelp:
      'A primeira vez vem um intervalo depois do começo da atividade.',
    expressionHelp:
      'Com os dados do que veio antes da atividade, a expressão dá uma repetição em ISO 8601, como R3/P1D para a cada 1 dia, 3 vezes.',
    expressionExample: '"R/PT" + string(int(etapas.pedido.horas)) + "H"',
  },
};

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
  readonly time: TimerTime;
  readonly issue: ProcessIssue | undefined;
  readonly onType: (text: string) => void;
}

/** O tempo por escrito: a expressão ou o texto em ISO 8601 que os campos não dizem sem perda. */
function WrittenTime({ time, issue, onType }: Readonly<TimeInputProps>) {
  const { expressionHelp, expressionExample } = KIND_TEXTS[time.kind];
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
        {reading === null ? expressionHelp : `Dispara ${reading}.`}
      </p>
    </>
  );
}

function FilledTime({ time, issue, onType }: Readonly<TimeInputProps>) {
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
      <p className="form-text mb-2">{KIND_TEXTS[time.kind].fieldsHelp}</p>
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

/** Quando o evento de borda dispara por tempo: a data, a duração ou a repetição, uma só. */
export function TimerDefinitionFields({
  block,
  definition,
  label,
}: Readonly<TimerDefinitionFieldsProps>) {
  const { node, issues, commands } = block;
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
        label="Quando dispara"
        value={time?.kind}
        options={KIND_OPTIONS}
        placeholder={time === undefined ? 'Escolha quando dispara' : undefined}
        onChange={start}
      />
      {time === undefined ? (
        <p className="invalid-feedback d-block">
          {issue?.message ?? 'Escolha quando o evento dispara.'}
        </p>
      ) : (
        <TimeEditor
          key={time.kind}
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
