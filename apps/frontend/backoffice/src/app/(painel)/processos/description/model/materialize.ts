import type { SuggestionPart } from '@/shared/api/assistance-contract';
import type { Graph, Point, StepCandidate } from '../../model/blocks';
import type { ProcessDocument } from '../../model/document';
import { graphAt, withInnerGraph } from '../../model/subprocess';
import type { ItemRef } from './item-ref';
import { settleAssignees } from './materialize-assignees';
import {
  addBlocks,
  addBranches,
  connectBlocks,
  insertBlocks,
} from './materialize-blocks';
import {
  applyComparisons,
  applyDefaultBranches,
  pendingConditions,
} from './materialize-conditions';
import { applyActivities, applyOutcomes } from './materialize-contents';
import { applyDeadlines } from './materialize-deadlines';
import { addFields, applyFieldRules } from './materialize-fields';
import { replaceWhatExists } from './materialize-replacements';
import { createAssembly, sameElements } from './materialize-state';
import type { DataSources } from './offered-data';
import { selectSteps } from './proposal-selection';
import { proposalSteps } from './proposal-steps';

/** A escolha da pessoa para o responsável que a proposta escreveu como texto. */
export type AssigneeChoice =
  | {
      readonly kind: 'candidates';
      readonly candidates: readonly StepCandidate[];
    }
  | { readonly kind: 'anyMember' };

export interface MaterializeParams extends DataSources {
  readonly document: ProcessDocument;
  readonly parts: readonly SuggestionPart[];
  /** Os subprocessos até o nível do pedido; vazio é a raiz. */
  readonly levelPath: readonly string[];
  readonly createId: () => string;
  /** `itemKey` para o identificador definitivo já dado nesta sugestão; o que falta vem de `createId`. */
  readonly identities?: ReadonlyMap<string, string>;
  /** Identificador definitivo do bloco para a posição já vista, que não muda. */
  readonly positions?: ReadonlyMap<string, Point>;
  readonly excluded?: readonly ItemRef[];
  /** `itemKey` do bloco para a escolha; sem entrada, o responsável está pendente. */
  readonly assignees?: ReadonlyMap<string, AssigneeChoice>;
}

export type PendingItem =
  | {
      readonly kind: 'assignee';
      readonly ref: ItemRef;
      readonly text: string;
    }
  | { readonly kind: 'condition'; readonly ref: ItemRef }
  | {
      readonly kind: 'connection';
      readonly ref: ItemRef;
      /** O nome do bloco no desenho proposto. */
      readonly text: string;
    };

/** De onde veio cada bloco, ramo ou campo que a proposta criou. */
export interface ItemOrigin {
  readonly ref: ItemRef;
  /** O identificador no documento materializado. */
  readonly id: string;
  /** O tipo do bloco (`SuggestionStepKind`), `branch` ou o tipo do campo. */
  readonly kind: string;
  readonly label: string;
  /** Vazio quando o item não vem do texto. */
  readonly sourceExcerpt: string;
}

export interface Materialization {
  readonly document: ProcessDocument;
  readonly identities: ReadonlyMap<string, string>;
  readonly positions: ReadonlyMap<string, Point>;
  readonly pending: readonly PendingItem[];
  readonly origins: readonly ItemOrigin[];
}

export interface LevelChange {
  readonly document: ProcessDocument;
  readonly levelPath: readonly string[];
  readonly before: Graph;
  readonly after: Graph;
}

/** O documento com o nível trocado; sem elemento alterado, o mesmo `document`. */
export function withLevel({
  document,
  levelPath,
  before,
  after,
}: LevelChange): ProcessDocument {
  const untouched =
    sameElements(before.nodes, after.nodes) &&
    sameElements(before.edges, after.edges);
  if (untouched) {
    return document;
  }
  if (levelPath.length === 0) {
    return { ...document, graph: after };
  }
  const graph = withInnerGraph({
    root: document.graph,
    path: levelPath,
    inner: after,
  });
  return { ...document, graph };
}

/** A mesma montagem para a prévia e para o aplicar; sem nada a mudar, devolve o mesmo `document`. */
export function materialize(params: MaterializeParams): Materialization {
  const { document, parts, levelPath, excluded = [] } = params;
  const level = graphAt({ root: document.graph, path: levelPath });
  const selection = selectSteps({ steps: proposalSteps(parts), excluded });
  const declarations = params.declarations ?? document.declarations;
  const assembly = createAssembly({ ...params, declarations, level });
  const { identities, positions, pending, origins } = assembly;
  if (level === undefined) {
    return { document, identities, positions, pending, origins };
  }
  const { steps, dropped } = selection;
  addBlocks({ assembly, steps });
  addBranches({ assembly, steps });
  insertBlocks({ assembly, steps });
  replaceWhatExists({ assembly, steps });
  applyDeadlines({ assembly, steps });
  addFields({ assembly, steps });
  applyFieldRules({ assembly, steps });
  applyComparisons({ assembly, steps });
  applyDefaultBranches({ assembly, steps });
  connectBlocks({ assembly, steps });
  applyOutcomes({ assembly, steps });
  applyActivities({ assembly, steps });
  settleAssignees({ assembly, steps, choices: params.assignees });
  pendingConditions({ assembly, steps: dropped });
  const after = { nodes: assembly.nodes, edges: assembly.edges };
  return {
    document: withLevel({ document, levelPath, before: level, after }),
    identities,
    positions,
    pending,
    origins,
  };
}
