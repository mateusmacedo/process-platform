import type { BoardIntent, FieldChanges } from './board-intents';

type CardEdit = Extract<BoardIntent, { kind: 'edit-card' }>;

function isCardEdit(intent: BoardIntent): intent is CardEdit {
  return intent.kind === 'edit-card';
}

interface FieldsMerge {
  readonly earlier?: FieldChanges;
  readonly later?: FieldChanges;
}

function mergedFields({
  earlier,
  later,
}: FieldsMerge): FieldChanges | undefined {
  if (earlier === undefined) {
    return later;
  }
  if (later === undefined) {
    return earlier;
  }
  return { ...earlier, ...later };
}

export interface MergeIntentsParams {
  /** A última intenção da fila, que ainda não foi enviada. */
  readonly earlier: BoardIntent;
  readonly later: BoardIntent;
}

/**
 * Junta duas edições seguidas do mesmo card numa só, como se a segunda tivesse sido pedida sozinha depois da primeira:
 * o que a segunda traz vale, e o que ela não traz fica como a primeira pediu. `null` quando as duas não se juntam.
 */
export function mergeIntents(params: MergeIntentsParams): BoardIntent | null {
  const { earlier, later } = params;
  if (
    !isCardEdit(earlier) ||
    !isCardEdit(later) ||
    earlier.cardId !== later.cardId
  ) {
    return null;
  }
  return {
    kind: 'edit-card',
    cardId: later.cardId,
    title: later.title ?? earlier.title,
    description:
      later.description === undefined ? earlier.description : later.description,
    fields: mergedFields({ earlier: earlier.fields, later: later.fields }),
  };
}
