/**
 * Os erros, as escalações, os sinais, as mensagens, os términos e os eventos de borda da linha do tempo como registros do
 * painel do diagrama: o término fica no Fim dele; o lançado, a escalação sem captura e a atividade cancelada ficam na etapa deles, e o capturado e o
 * disparado, na etapa e no evento de borda.
 */
import type { TimelineEntry } from '@/shared/api/run-contract';
import {
  cancelledItemsText,
  triggerCause,
} from '@/shared/process/boundary-text';
import { firingFacts } from '@/shared/process/boundary-timeline-text';
import {
  type RunEvent,
  type RunEventKind,
  stepRefOf,
} from '@/shared/process/step-marks';
import { isFilledText } from '@/shared/process/stored-values';
import {
  terminatedScopeDetail,
  terminationCause,
} from '@/shared/process/termination-timeline-text';
import { repetitionRecords } from './repetition-records';

interface FactSpec {
  readonly kind: RunEventKind;
  /** Os membros do corpo com o nome e o código do que aconteceu. */
  readonly nameMember:
    | 'errorName'
    | 'escalationName'
    | 'signalName'
    | 'messageName'
    | 'activityTitle'
    | 'exceptionName'
    | 'scopeName';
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
  'run.boundary-triggered.v1': {
    nameMember: 'exceptionName',
    kind: 'boundary-triggered',
    capture: true,
  },
  'run.activity-cancelled.v1': {
    nameMember: 'activityTitle',
    kind: 'activity-cancelled',
    capture: false,
  },
  'run.scope-terminated.v1': {
    nameMember: 'scopeName',
    kind: 'terminated',
    capture: false,
  },
};

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

/** O nome e o código, como o fato os traz. */
function detailOf(entry: TimelineEntry, spec: FactSpec): string | undefined {
  if (spec.kind === 'terminated') {
    return terminatedScopeDetail(entry);
  }
  const name = textOf(entry.body[spec.nameMember]);
  const code =
    spec.codeMember === undefined ? '' : textOf(entry.body[spec.codeMember]);
  if (name === '') {
    return code === '' ? undefined : `código ${code}`;
  }
  return code === '' ? name : `${name} (código ${code})`;
}

function noteOf(entry: TimelineEntry, spec: FactSpec): string | undefined {
  if (spec.kind === 'activity-cancelled') {
    const cause = terminationCause(entry);
    return cause === null ? undefined : `Cancelada ${cause}.`;
  }
  return spec.kind === 'boundary-triggered' ? firingNote(entry) : undefined;
}

/** O que o disparo diz além do nome: o gatilho, o instante previsto, a ocorrência e os itens cancelados. */
function firingNote(entry: TimelineEntry): string | undefined {
  const { trigger, cancelledItems } = entry.body;
  const facts = [triggerCause(textOf(trigger)), ...firingFacts(entry)];
  const text = facts.filter((fact) => fact !== null).join(', ');
  const items =
    typeof cancelledItems === 'number'
      ? cancelledItemsText(cancelledItems)
      : null;
  const note = [text === '' ? '' : `Disparou ${text}.`, items ?? '']
    .filter((part) => part !== '')
    .join(' ');
  return note === '' ? undefined : note;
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

interface OnBoundaryParams {
  readonly event: RunEvent;
  /** O endereço da etapa em que o evento de borda está. */
  readonly stepRef: string;
  readonly exception: string;
  /** Vazio quando o fato não traz o nome do evento de borda. */
  readonly name: string;
}

/** O mesmo registro no evento de borda, para quem o abre no diagrama. */
export function recordOnBoundary(params: OnBoundaryParams): EventRecord {
  const { event, exception, name } = params;
  const stepRef = boundaryRef(params.stepRef, exception);
  return { stepRef, name: name || stepRef, event: { ...event, stepRef } };
}

/** Os registros de um fato de erro, escalação, sinal, mensagem, borda ou repetição; outro fato, e o fato sem etapa, não dão nenhum. */
export function eventRecords(entry: TimelineEntry): readonly EventRecord[] {
  const stepRef = textOf(entry.body.step);
  const spec = FACTS[entry.type];
  if (stepRef === '' || spec === undefined) {
    return repetitionRecords(entry);
  }
  const stepName = textOf(entry.body.stepName) || stepRef;
  const event: RunEvent = {
    at: entry.occurredAt,
    detail: detailOf(entry, spec),
    note: noteOf(entry, spec),
    label: stepName,
    kind: spec.kind,
    stepRef,
  };
  const onStep = { stepRef, name: stepName, event };
  const exception = spec.capture ? textOf(entry.body.exception) : '';
  if (exception === '') {
    return [onStep];
  }
  const name = textOf(entry.body.exceptionName);
  return [onStep, recordOnBoundary({ event, stepRef, exception, name })];
}
