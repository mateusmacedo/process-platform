import {
  SUGGESTION_STEP_KINDS,
  type SuggestionPart,
} from '@/shared/api/assistance-contract';
import { normalizedText } from '@/shared/process/text-match';
import type { Point } from '../../model/blocks';
import { itemKey } from './item-ref';
import type { ItemOrigin, Materialization } from './materialize';
import { proposalSteps } from './proposal-steps';

export interface InheritIdentitiesParams {
  readonly previous: Materialization;
  /** As partes da rodada nova, com identificadores temporários novos. */
  readonly parts: readonly SuggestionPart[];
}

export interface InheritedIdentities {
  readonly identities: ReadonlyMap<string, string>;
  readonly positions: ReadonlyMap<string, Point>;
  /** Blocos da rodada anterior sem par na nova, para anunciar. */
  readonly removed: readonly ItemOrigin[];
}

const BLOCK_KINDS: ReadonlySet<string> = new Set(SUGGESTION_STEP_KINDS);

interface BlockName {
  readonly kind: string;
  readonly label: string;
}

function matchKey({ kind, label }: BlockName): string {
  return JSON.stringify([kind, normalizedText(label).replace(/\s+/g, ' ')]);
}

/** O bloco de mesmo `kind` e nome normalizado herda o identificador e a posição da prévia anterior. */
export function inheritIdentities({
  previous,
  parts,
}: InheritIdentitiesParams): InheritedIdentities {
  const unmatched = previous.origins.filter((origin) =>
    BLOCK_KINDS.has(origin.kind),
  );
  const identities = new Map<string, string>();
  const positions = new Map<string, Point>();
  for (const { operation } of proposalSteps(parts)) {
    if (operation.type !== 'addStep' && operation.type !== 'insertStep') {
      continue;
    }
    const wanted = matchKey(operation);
    const found = unmatched.findIndex((origin) => matchKey(origin) === wanted);
    if (found < 0) {
      continue;
    }
    const [match] = unmatched.splice(found, 1) as [ItemOrigin];
    identities.set(itemKey({ nodeId: operation.id }), match.id);
    const position = previous.positions.get(match.id);
    if (position !== undefined) {
      positions.set(match.id, position);
    }
  }
  return { identities, positions, removed: unmatched };
}
