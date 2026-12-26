/**
 * O que a biblioteca de blocos e o seletor oferecem: os tipos de bloco e os blocos prontos, que são um tipo já com o
 * evento escolhido.
 */

import type { BlockNotation } from './block-notation';
import { isBlockKind } from './block-specs';
import type { BlockData, BlockKind, BlockSpec } from './blocks';
import { EMPTY_DECLARATIONS } from './declarations';
import { eventNotation } from './event-notation';

/** O Fim que já nasce com o término. */
export const TERMINATE_END = 'terminate-end';

/** O que a pessoa insere pela biblioteca: um tipo ou um bloco pronto. */
export type LibraryChoice = BlockKind | typeof TERMINATE_END;

export interface LibraryEntry extends BlockSpec {
  /** O bloco pronto que a entrada insere; sem ele, o tipo. */
  readonly ready?: typeof TERMINATE_END;
}

const TERMINATE_END_TEXTS = {
  ready: TERMINATE_END,
  label: 'Fim com término',
  hint: 'Encerra na hora tudo o que ainda está aberto no processo ou no subprocesso em que está.',
} as const;

const TERMINATE_KEYWORDS: readonly string[] = [
  'terminate end event',
  'encerrar tudo',
  'cancelar o que falta',
];

function offersTerminate(spec: BlockSpec): boolean {
  return (
    spec.kind === 'end' && spec.event?.types.includes('terminate') === true
  );
}

/** As entradas da biblioteca: cada tipo e, logo depois do Fim, o Fim com término, quando o serviço o aceita. */
export function libraryEntries(
  specs: readonly BlockSpec[],
): readonly LibraryEntry[] {
  return specs.flatMap((spec) =>
    offersTerminate(spec)
      ? [spec, { ...spec, ...TERMINATE_END_TEXTS }]
      : [spec],
  );
}

export function choiceOf(entry: LibraryEntry): LibraryChoice {
  return entry.ready ?? entry.kind;
}

export function isLibraryChoice(value: unknown): value is LibraryChoice {
  return value === TERMINATE_END || isBlockKind(value);
}

/** O tipo do bloco que a escolha insere. */
export function kindOfChoice(choice: LibraryChoice): BlockKind {
  return choice === TERMINATE_END ? 'end' : choice;
}

/** O que o bloco pronto tem a mais que o tipo dele. */
export function readyData(
  choice: LibraryChoice,
  createId: () => string,
): Partial<BlockData> {
  return choice === TERMINATE_END
    ? {
        label: TERMINATE_END_TEXTS.label,
        eventDefinitions: [{ id: createId(), type: 'terminate' }],
      }
    : {};
}

/** O símbolo e os termos de busca da entrada; os do bloco pronto são os do evento que ele já traz. */
export function entryNotation(entry: LibraryEntry): BlockNotation {
  const choice = choiceOf(entry);
  const data = { label: entry.label, ...readyData(choice, () => choice) };
  const notation = eventNotation({
    kind: entry.kind,
    data,
    declarations: EMPTY_DECLARATIONS,
  });
  return entry.ready === undefined
    ? notation
    : {
        ...notation,
        keywords: [...notation.keywords, ...TERMINATE_KEYWORDS],
      };
}
