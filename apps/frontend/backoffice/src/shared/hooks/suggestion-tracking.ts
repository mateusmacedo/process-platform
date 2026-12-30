import type {
  SuggestionData,
  SuggestionPart,
  SuggestionStage,
  SuggestionStatus,
} from '@/shared/api/assistance-contract';

/**
 * `sending` é o pedido no ar (o `POST`); de `queued` a `checking`, a etapa que o serviço informa; o resto, o desfecho,
 * que só aparece depois da última parte mostrada.
 */
export type SuggestionPhase =
  | 'idle'
  | 'sending'
  | SuggestionStage
  | 'ready'
  | 'failed'
  | 'cancelled'
  | 'expired';

export const PHASE_LABELS: Readonly<Record<SuggestionPhase, string>> = {
  idle: '',
  sending: 'Lendo o processo',
  queued: 'Na fila',
  reading: 'Preparando os dados do processo',
  consulting: 'Consultando o processo',
  assembling: 'Montando a sugestão',
  checking: 'Conferindo a sugestão',
  ready: 'Sugestão pronta',
  failed: 'A sugestão falhou',
  cancelled: 'Pedido cancelado',
  expired: 'A sugestão venceu',
};

const READING_LABELS: ReadonlyMap<string, string> = new Map([
  ['read_decision', 'Lendo a decisão'],
  ['read_form', 'Lendo o formulário'],
  ['read_step', 'Lendo um bloco'],
  ['read_field', 'Lendo um campo'],
  ['list_data_before', 'Lendo os dados anteriores'],
]);

export interface Tracked {
  readonly id: string | null;
  readonly sending: boolean;
  readonly status: SuggestionStatus | null;
  /** As partes em ordem, sem buraco a partir da primeira. */
  readonly parts: readonly SuggestionPart[];
  readonly partial: boolean;
  readonly testAnswer: boolean;
  readonly failure?: string;
  /** Quantas das partes já foram mostradas. */
  readonly shown: number;
  readonly stage?: SuggestionStage;
  readonly stageTool?: string;
  readonly revision?: number;
  readonly deadline?: string;
  /** O prazo passou sem desfecho: o acompanhamento parou de reler sozinho. */
  readonly stalled: boolean;
  readonly errorMessage?: string;
}

export const NOTHING_TRACKED: Tracked = {
  id: null,
  sending: false,
  status: null,
  parts: [],
  partial: false,
  testAnswer: false,
  shown: 0,
  stalled: false,
};

export function phaseOf(tracked: Tracked): SuggestionPhase {
  if (tracked.sending) {
    return 'sending';
  }
  if (tracked.status === null) {
    return 'idle';
  }
  if (tracked.status === 'pending') {
    return tracked.stage ?? 'queued';
  }
  return tracked.shown < tracked.parts.length ? 'assembling' : tracked.status;
}

export function phaseLabelOf(tracked: Tracked): string {
  const phase = phaseOf(tracked);
  const reading =
    phase === 'consulting'
      ? READING_LABELS.get(tracked.stageTool ?? '')
      : undefined;
  return reading ?? PHASE_LABELS[phase];
}

export interface Reading {
  readonly tracked: Tracked;
  /** As partes já recebidas por `seq`, inclusive as adiantadas. */
  readonly received: Map<number, SuggestionPart>;
  readonly data: SuggestionData;
}

/** Uma leitura somada ao que já havia: a parte repetida não entra e a adiantada espera o buraco fechar. */
export function withReading(reading: Reading): Tracked {
  const { tracked, received, data } = reading;
  for (const part of data.parts) {
    received.set(part.seq, part);
  }
  const parts = [...tracked.parts];
  let next = received.get(parts.length + 1);
  while (next !== undefined) {
    parts.push(next);
    next = received.get(parts.length + 1);
  }
  if (isOlder(data, tracked)) {
    return { ...tracked, parts, errorMessage: undefined };
  }
  return {
    ...tracked,
    status: data.status,
    parts: data.status === 'cancelled' ? [] : parts,
    partial: data.partial,
    testAnswer: data.testAnswer,
    failure: data.failure,
    stage: data.stage,
    stageTool: data.stageTool,
    revision: data.revision,
    deadline: data.deadline,
    stalled: tracked.stalled && data.status === 'pending',
    errorMessage: undefined,
  };
}

function isOlder(data: SuggestionData, tracked: Tracked): boolean {
  return (
    data.revision !== undefined &&
    tracked.revision !== undefined &&
    data.revision < tracked.revision
  );
}

export interface AnnouncedState {
  /** O texto da etapa em que o pedido está. */
  readonly label: string;
  readonly count: number;
}

export interface AnnouncedChange {
  readonly before: AnnouncedState;
  readonly after: AnnouncedState;
}

/** O aviso de uma mudança: a etapa e o lote de itens novos numa frase só; `null` quando nada mudou. */
export function announcementOf(change: AnnouncedChange): string | null {
  const { before, after } = change;
  const added = after.count - before.count;
  if (added <= 0) {
    return after.label === before.label ? null : after.label;
  }
  const items = added === 1 ? '1 item novo' : `${added} itens novos`;
  return `${after.label}: ${items}`;
}
