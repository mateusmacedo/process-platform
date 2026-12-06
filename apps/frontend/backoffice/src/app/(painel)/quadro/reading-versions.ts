import type { BoardIntent, IntentOutcome } from './store/board-intents';
import type { BoardCommandStore } from './store/board-store';

/** O que a tela lê à parte do quadro e precisa ler de novo depois de um comando. */
export type ReadingKind =
  | 'comments'
  | 'attachments'
  | 'relations'
  | 'activity'
  | 'archive';

/** Quantas vezes cada leitura à parte ficou velha; a tela relê quando o número muda. */
export type ReadingVersions = Readonly<Record<ReadingKind, number>>;

export const FIRST_READINGS: ReadingVersions = {
  comments: 0,
  attachments: 0,
  relations: 0,
  activity: 0,
  archive: 0,
};

const KINDS_BY_INTENT: Readonly<
  Partial<Record<BoardIntent['kind'], readonly ReadingKind[]>>
> = {
  'add-comment': ['comments'],
  'remove-comment': ['comments'],
  'add-attachment': ['attachments'],
  'remove-attachment': ['attachments'],
  relation: ['relations'],
  'archive-card': ['archive'],
  'restore-card': ['archive'],
};

export interface ChangedReadingsParams {
  readonly intent: BoardIntent;
  readonly outcome: IntentOutcome;
}

/**
 * As leituras que a resposta deixou velhas. A recusa não muda nada; a intenção aceita muda o histórico do card e, conforme
 * o tipo, os comentários, os anexos, as relações ou o arquivo do quadro.
 */
export function changedReadings(
  params: ChangedReadingsParams,
): readonly ReadingKind[] {
  if (params.outcome.kind !== 'done') {
    return [];
  }
  return ['activity', ...(KINDS_BY_INTENT[params.intent.kind] ?? [])];
}

export interface BumpReadingsParams {
  readonly versions: ReadingVersions;
  readonly kinds: readonly ReadingKind[];
}

/** As versões com as leituras velhas marcadas; as mesmas versões quando nada mudou. */
export function bumpReadings(params: BumpReadingsParams): ReadingVersions {
  const { versions, kinds } = params;
  if (kinds.length === 0) {
    return versions;
  }
  const next: Record<ReadingKind, number> = { ...versions };
  for (const kind of kinds) {
    next[kind] += 1;
  }
  return next;
}

export interface TrackReadingsParams {
  readonly store: Pick<BoardCommandStore, 'send' | 'snapshot'>;
  /** Recebe as leituras que cada resposta deixou velhas. */
  readonly onChanged: (kinds: readonly ReadingKind[]) => void;
}

/** A porta do quadro que avisa, depois de cada resposta, o que a tela lê à parte e ficou velho. */
export function trackReadings(
  params: TrackReadingsParams,
): Pick<BoardCommandStore, 'send' | 'snapshot'> {
  const { store, onChanged } = params;
  return {
    snapshot: store.snapshot,
    send: async (intent) => {
      const outcome = await store.send(intent);
      const kinds = changedReadings({ intent, outcome });
      if (kinds.length > 0) {
        onChanged(kinds);
      }
      return outcome;
    },
  };
}
