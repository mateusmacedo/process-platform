import { useMemo, useState } from 'react';

import type { SuggestionPart } from '@/shared/api/assistance-contract';

import type { Point } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import { inheritIdentities } from './model/inherit-identities';
import type { ItemRef } from './model/item-ref';
import {
  type AssigneeChoice,
  type Materialization,
  materialize,
} from './model/materialize';
import type { DataSources } from './model/offered-data';

export interface PreviewMaterializationParams extends DataSources {
  readonly document: ProcessDocument;
  readonly parts: readonly SuggestionPart[];
  readonly levelPath: readonly string[];
  readonly createId: () => string;
  readonly excluded: readonly ItemRef[];
  readonly choices: ReadonlyMap<string, AssigneeChoice>;
}

interface Memory {
  readonly identities: Map<string, string>;
  readonly positions: Map<string, Point>;
  previous: Materialization | null;
}

interface Remembering {
  readonly memory: Memory;
  readonly result: Materialization;
}

function remember({ memory, result }: Remembering): void {
  for (const [key, id] of result.identities) {
    memory.identities.set(key, id);
  }
  for (const [id, position] of result.positions) {
    memory.positions.set(id, position);
  }
}

interface Inheriting {
  readonly memory: Memory;
  readonly parts: readonly SuggestionPart[];
}

function inherit({ memory, parts }: Inheriting) {
  if (memory.previous === null) {
    return [];
  }
  const inherited = inheritIdentities({ previous: memory.previous, parts });
  for (const [key, id] of inherited.identities) {
    memory.identities.set(key, id);
  }
  for (const [id, position] of inherited.positions) {
    memory.positions.set(id, position);
  }
  return inherited.removed;
}

/**
 * A proposta montada inteira (para a lista) e com a seleção da pessoa (para o canvas e o aplicar).
 *
 * WHY: os identificadores e as posições já vistos voltam a cada parte revelada, para nenhum bloco na tela mudar de id
 * nem de lugar; entre rodadas, o bloco de mesmo tipo e nome herda os dois.
 */
export function usePreviewMaterialization({
  document,
  parts,
  levelPath,
  createId,
  excluded,
  choices,
  activities,
  activityResult,
  declarations,
}: PreviewMaterializationParams) {
  const [memory] = useState<Memory>(() => ({
    identities: new Map(),
    positions: new Map(),
    previous: null,
  }));

  const [newId] = useState(() => createId);

  const built = useMemo(() => {
    const removed = inherit({ memory, parts });
    const base = {
      document,
      parts,
      levelPath,
      createId: newId,
      activities,
      activityResult,
      declarations,
    };
    const full = materialize({ ...base, ...memory });
    remember({ memory, result: full });
    const chosen = materialize({
      ...base,
      ...memory,
      excluded,
      assignees: choices,
    });
    remember({ memory, result: chosen });
    return { full, chosen, removed };
  }, [
    document,
    parts,
    levelPath,
    newId,
    excluded,
    choices,
    memory,
    activities,
    activityResult,
    declarations,
  ]);

  /** Chamado antes de um pedido novo: a proposta atual vira a anterior. */
  const startRound = () => {
    if (built.full.origins.length > 0) {
      memory.previous = built.full;
    }
    memory.identities.clear();
    memory.positions.clear();
  };

  /** Chamado quando a proposta entra no rascunho ou é descartada: o pedido seguinte não herda nada dela. */
  const forgetRounds = () => {
    memory.previous = null;
    memory.identities.clear();
    memory.positions.clear();
  };

  return { ...built, startRound, forgetRounds };
}
