import {
  EXIT_DATA_KEY,
  isDataKey,
  NOTE_DATA_KEY,
  STEP_DATA_KEYS,
  suggestDataKey,
  uniqueDataKey,
} from '@/shared/process/data-keys';
import type { FieldType, StepField } from '@/shared/process/fields';

import {
  type BlockKind,
  blockName,
  type Graph,
  type GraphNode,
  kindOf,
} from './blocks';
import { FIELDS_BY_KIND } from './conversion';
import { stepFieldName } from './step-fields';
import { nextBlocks, previousBlocks, walk } from './validation-graph';

/** Tipo de um dado oferecido: o do campo ou, no que o motor e as expressões produzem, texto ou o que a expressão der. */
export type OfferedType = FieldType | 'computed';

/** Um dado que um bloco produz e os seguintes podem ler. */
export interface OfferedData {
  readonly key: string;
  /** Nome para a pessoa: o do campo ou o que o dado significa. */
  readonly label: string;
  readonly type: OfferedType;
  /** Campo que produz o dado; os dados do motor e as saídas do subprocesso não têm. */
  readonly fieldId?: string;
}

/** Um bloco que produz dados, com a chave pela qual as expressões o leem. */
export interface OfferedStep {
  readonly nodeId: string;
  readonly key: string;
  readonly name: string;
  readonly data: readonly OfferedData[];
}

/** Tipos de bloco que escolhem um caminho e, por isso, oferecem a saída escolhida. */
const CHOICE_KINDS: ReadonlySet<BlockKind> = new Set([
  'decision',
  'inclusive-split',
  'wait-event',
  'approval',
]);

/** Diz se o tipo de bloco tem chave: os que produzem algum dado para os seguintes. */
export function hasDataKey(kind: BlockKind): boolean {
  return FIELDS_BY_KIND[kind].includes('key');
}

/**
 * Chave de cada bloco do canvas que tem chave, pelo id. Vale a que a pessoa escreveu, quando serve; senão, a sugerida
 * pelo título. A repetida ganha um número no fim, na ordem do desenho, para toda chave levar a um bloco só.
 */
export function stepKeys(graph: Graph): ReadonlyMap<string, string> {
  const keys = new Map<string, string>();
  const taken = new Set<string>();
  for (const node of graph.nodes) {
    if (!hasDataKey(kindOf(node))) {
      continue;
    }
    const written = node.data.key?.trim();
    const base = isDataKey(written) ? written : suggestDataKey(blockName(node));
    const key = uniqueDataKey({ base, taken });
    taken.add(key);
    keys.set(node.id, key);
  }
  return keys;
}

/**
 * Chave de cada campo do bloco, pelo id do campo, com a mesma regra dos blocos. As chaves que o motor preenche em
 * toda etapa ficam reservadas.
 */
export function fieldKeys(
  fields: readonly StepField[],
): ReadonlyMap<string, string> {
  const keys = new Map<string, string>();
  const taken = new Set<string>(STEP_DATA_KEYS);
  let position = 0;
  for (const field of fields) {
    position += 1;
    const written = field.key?.trim();
    const name = stepFieldName({ field, position });
    const base = isDataKey(written) ? written : suggestDataKey(name);
    const key = uniqueDataKey({ base, taken });
    taken.add(key);
    keys.set(field.id, key);
  }
  return keys;
}

function fieldData(node: GraphNode): OfferedData[] {
  const fields = node.data.fields ?? [];
  const keys = fieldKeys(fields);
  const data: OfferedData[] = [];
  let position = 0;
  for (const field of fields) {
    position += 1;
    const key = keys.get(field.id);
    if (key !== undefined) {
      data.push({
        key,
        label: stepFieldName({ field, position }),
        type: field.type,
        fieldId: field.id,
      });
    }
  }
  return data;
}

function outputData(node: GraphNode): OfferedData[] {
  const data: OfferedData[] = [];
  const seen = new Set<string>();
  for (const mapping of node.data.dataOutputs ?? []) {
    const key = mapping.key.trim();
    if (isDataKey(key) && !seen.has(key)) {
      seen.add(key);
      data.push({ key, label: key, type: 'computed' });
    }
  }
  return data;
}

/** Dados que o bloco oferece aos seguintes, na ordem em que a tela os mostra. */
function offeredData(node: GraphNode): OfferedData[] {
  const kind = kindOf(node);
  const data: OfferedData[] = [];
  if (FIELDS_BY_KIND[kind].includes('fields')) {
    data.push(...fieldData(node));
  }
  if (kind === 'subprocess') {
    data.push(...outputData(node));
  }
  if (CHOICE_KINDS.has(kind)) {
    data.push({ key: EXIT_DATA_KEY, label: 'Caminho seguido', type: 'text' });
  }
  if (kind === 'approval') {
    data.push({ key: NOTE_DATA_KEY, label: 'Parecer', type: 'long-text' });
  }
  return data;
}

/** Blocos do canvas que têm chave, com os dados que cada um oferece. */
export function offeredSteps(graph: Graph): readonly OfferedStep[] {
  const keys = stepKeys(graph);
  const steps: OfferedStep[] = [];
  for (const node of graph.nodes) {
    const key = keys.get(node.id);
    if (key !== undefined) {
      steps.push({
        nodeId: node.id,
        key,
        name: blockName(node),
        data: offeredData(node),
      });
    }
  }
  return steps;
}

export interface UpstreamParams {
  readonly graph: Graph;
  readonly nodeId: string;
}

/**
 * Blocos por onde o fluxo pode ter passado antes de chegar ao bloco: os que alcançam o bloco seguindo as conexões.
 * O próprio bloco só entra quando está num ciclo.
 */
export function upstreamIds(params: UpstreamParams): ReadonlySet<string> {
  const { graph, nodeId } = params;
  const previous = previousBlocks(nextBlocks(graph));
  return walk({ from: previous.get(nodeId) ?? [], links: previous });
}
