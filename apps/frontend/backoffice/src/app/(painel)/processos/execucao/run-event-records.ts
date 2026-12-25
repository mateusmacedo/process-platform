/**
 * Os erros, as escalações, os sinais e as mensagens da linha do tempo como registros do painel do diagrama: o lançado, a
 * escalação sem captura e a atividade que uma mensagem cancelou ficam na etapa deles, e o capturado, na etapa e na borda
 * que o pegou.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';
import {
  type RunEvent,
  type RunEventKind,
  stepRefOf,
} from '@/shared/process/step-marks';
import { isFilledText } from '@/shared/process/stored-values';

interface FactSpec {
  readonly kind: RunEventKind;
  /** Os membros do corpo com o nome e o código do que aconteceu. */
  readonly nameMember:
    | 'errorName'
    | 'escalationName'
    | 'signalName'
    | 'messageName'
    | 'activityTitle';
  readonly codeMember?: 'errorCode' | 'escalationCode';
  /** O fato traz a borda que capturou. */
  readonly capture: boolean;
}

const ERROR = { nameMember: 'errorName', codeMember: 'errorCode' } as const;
const ESCALATION = {
  nameMember: 'escalationName',
  codeMember: 'escalationCode',
} as const;
const SIGNAL = { nameMember: 'signalName' } as const;
const MESSAGE = { nameMember: 'messageName' } as const;

const FACTS: Readonly<Record<string, FactSpec>> = {
  'run.error-thrown.v1': { ...ERROR, kind: 'error-thrown', capture: false },
  'run.error-caught.v1': { ...ERROR, kind: 'error-caught', capture: true },
  'run.escalation-thrown.v1': {
    ...ESCALATION,
    kind: 'escalation-thrown',
    capture: false,
  },
  'run.escalation-caught.v1': {
    ...ESCALATION,
    kind: 'escalation-caught',
    capture: true,
  },
  'run.escalation-unresolved.v1': {
    ...ESCALATION,
    kind: 'escalation-unresolved',
    capture: false,
  },
  'run.signal-thrown.v1': { ...SIGNAL, kind: 'signal-thrown', capture: false },
  'run.signal-caught.v1': { ...SIGNAL, kind: 'signal-caught', capture: true },
  'run.message-sent.v1': { ...MESSAGE, kind: 'message-sent', capture: false },
  'run.message-caught.v1': {
    ...MESSAGE,
    kind: 'message-caught',
    capture: true,
  },
  'run.activity-cancelled.v1': {
    nameMember: 'activityTitle',
    kind: 'activity-cancelled',
    capture: false,
  },
};

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

/** O nome e o código, como o fato os traz. */
function detailOf(entry: TimelineEntry, spec: FactSpec): string | undefined {
  const name = textOf(entry.body[spec.nameMember]);
  const code =
    spec.codeMember === undefined ? '' : textOf(entry.body[spec.codeMember]);
  if (name === '') {
    return code === '' ? undefined : `código ${code}`;
  }
  return code === '' ? name : `${name} (código ${code})`;
}

/** O endereço da borda no mesmo subprocesso da etapa. */
function boundaryRef(stepRef: string, exception: string): string {
  const cut = stepRef.lastIndexOf('/');
  const scope = cut === -1 ? undefined : stepRef.slice(0, cut);
  return stepRefOf({ scope, id: exception });
}

/** Um registro e a etapa em que ele aparece, com o nome dela quando o fato o traz. */
export interface EventRecord {
  readonly stepRef: string;
  readonly name: string;
  readonly event: RunEvent;
}

/** Os registros de um fato de erro, escalação, sinal ou mensagem; outro fato, e o fato sem etapa, não dão nenhum. */
export function eventRecords(entry: TimelineEntry): readonly EventRecord[] {
  const stepRef = textOf(entry.body.step);
  const spec = FACTS[entry.type];
  if (stepRef === '' || spec === undefined) {
    return [];
  }
  const stepName = textOf(entry.body.stepName) || stepRef;
  const event: RunEvent = {
    at: entry.occurredAt,
    detail: detailOf(entry, spec),
    label: stepName,
    kind: spec.kind,
    stepRef,
  };
  const onStep = { stepRef, name: stepName, event };
  const exception = spec.capture ? textOf(entry.body.exception) : '';
  if (exception === '') {
    return [onStep];
  }
  const ref = boundaryRef(stepRef, exception);
  const name = textOf(entry.body.exceptionName) || ref;
  return [onStep, { stepRef: ref, name, event: { ...event, stepRef: ref } }];
}
