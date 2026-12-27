import {
  EXIT_DATA_KEY,
  isDataKey,
  NOTE_DATA_KEY,
  suggestDataKey,
  uniqueDataKey,
} from '@/shared/process/data-keys';
import { fieldKeys, stepFieldName } from '@/shared/process/field-keys';
import type { FieldType } from '@/shared/process/fields';
import { blockName, kindOf, usesActivity } from './block-specs';
import type { BlockKind, Graph, GraphNode } from './blocks';
import { FIELDS_BY_KIND } from './conversion';
import {
  type Declarations,
  definitionsOf,
  EMPTY_DECLARATIONS,
} from './declarations';
import { messageStructure, structureOf } from './event-types';
import { sentByPlatform } from './message-tasks';
import { withRepeatedData } from './repeated-data';
import { structuredData } from './structured-data';
import { nextBlocks, previousBlocks, walk } from './validation-graph';

/** Tipo de um dado oferecido: o do campo ou, no que o motor e as expressões produzem, texto ou o que a expressão der. */
export type OfferedType = FieldType | 'computed';

/** A lista da carga, que nenhum "para cada" lê, porque não é um campo de lista desenhado. */
export interface PayloadList {
  /** Cada item dela pode abrir uma instância da etapa que se repete. */
  readonly repeatable: boolean;
}

/** Um dado que um bloco produz e os seguintes podem ler. */
export interface OfferedData {
  /** O nome do dado ou, por dentro de um objeto da carga, o caminho inteiro, como `cliente.nome`. */
  readonly key: string;
  /** Nome para a pessoa: o do campo ou o que o dado significa. */
  readonly label: string;
  readonly type: OfferedType;
  /** Campo que produz o dado; os dados do motor e as saídas do subprocesso não têm. */
  readonly fieldId?: string;
  /** Valores possíveis do dado de escolha que não vem de um campo desenhado, como o capturado de um erro. */
  readonly options?: readonly string[];
  /** Só na lista que vem da carga de um evento. */
  readonly payloadList?: PayloadList;
}

/** Um bloco que produz dados, com a chave pela qual as expressões o leem. */
export interface OfferedStep {
  readonly nodeId: string;
  readonly key: string;
  readonly name: string;
  readonly data: readonly OfferedData[];
  /** O que a pessoa precisa saber para ler os dados deste bloco. */
  readonly note?: string;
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

/** A chave escrita na tarefa de recebimento, por onde as etapas seguintes leem os dados da mensagem. */
function receivedKey(node: GraphNode): string | undefined {
  const written = node.data.outputKey?.trim();
  return kindOf(node) === 'receive-task' && isDataKey(written)
    ? written
    : undefined;
}

/**
 * As chaves escritas nas capturas dos eventos e nas tarefas de recebimento, que as chaves dos blocos não podem repetir.
 */
function capturedKeys(graph: Graph): Set<string> {
  const keys = new Set<string>();
  for (const node of graph.nodes) {
    for (const output of node.data.eventOutputs ?? []) {
      const key = output.key.trim();
      if (isDataKey(key)) {
        keys.add(key);
      }
    }
    const received = receivedKey(node);
    if (received !== undefined) {
      keys.add(received);
    }
  }
  return keys;
}

/** As chaves de dados em uso no canvas: as dos blocos, as das capturas dos eventos e as das mensagens recebidas. */
export function takenDataKeys(graph: Graph): ReadonlySet<string> {
  const keys = capturedKeys(graph);
  for (const key of stepKeys(graph).values()) {
    keys.add(key);
  }
  return keys;
}

/**
 * Chave de cada bloco do canvas que tem chave, pelo id. Vale a que a pessoa escreveu, quando serve; senão, a sugerida
 * pelo título. A repetida ganha um número no fim, na ordem do desenho, para toda chave levar a um bloco só.
 */
export function stepKeys(graph: Graph): ReadonlyMap<string, string> {
  const keys = new Map<string, string>();
  const taken = capturedKeys(graph);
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

interface FieldDataTypeParams {
  readonly node: GraphNode;
  readonly type: FieldType;
}

/** O "para cada" deixa, por campo do resultado, a lista dos valores do campo em cada item (ADR 0041). */
function fieldDataType({ node, type }: FieldDataTypeParams): OfferedType {
  return kindOf(node) === 'for-each' ? 'list' : type;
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
        type: fieldDataType({ node, type: field.type }),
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

/** Os campos do resultado da atividade de `activityType`, lidos do catálogo; nenhum quando ela não está nele. */
export type ActivityResult = (call: ActivityCall) => readonly OfferedData[];

/** A atividade que o bloco executa e a operação escolhida nele, que dá os campos da guiada. */
export interface ActivityCall {
  readonly activityType: string;
  readonly operationRef?: string;
}

const NO_ACTIVITY_RESULT: ActivityResult = () => [];

interface OfferedDataParams {
  readonly node: GraphNode;
  readonly activityResult: ActivityResult;
}

/** Dados que o bloco oferece aos seguintes, na ordem em que a tela os mostra. */
function offeredData({
  node,
  activityResult,
}: OfferedDataParams): OfferedData[] {
  const kind = kindOf(node);
  const data: OfferedData[] = [];
  if (FIELDS_BY_KIND[kind].includes('fields')) {
    data.push(...fieldData(node));
  }
  const { activityType } = node.data;
  const runsActivity = usesActivity(kind) && !sentByPlatform(node);
  if (runsActivity && activityType !== undefined) {
    const { operationRef } = node.data;
    data.push(...activityResult({ activityType, operationRef }));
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

interface CapturedParams {
  readonly node: GraphNode;
  readonly declarations: Declarations;
}

/** O que uma borda ou uma espera entrega a cada captura: os campos da estrutura da carga, lidos pela chave escrita nela. */
function capturedSteps({ node, declarations }: CapturedParams): OfferedStep[] {
  const definitions = definitionsOf(node.data, declarations);
  const steps: OfferedStep[] = [];
  for (const output of node.data.eventOutputs ?? []) {
    const key = output.key.trim();
    const definition = definitions.find(
      (candidate) => candidate.id === output.definitionId,
    );
    if (isDataKey(key) && definition !== undefined) {
      steps.push({
        nodeId: node.id,
        key,
        name: blockName(node),
        data: structuredData(structureOf(definition, declarations)),
      });
    }
  }
  return steps;
}

/** O que a tarefa de recebimento entrega: os campos da estrutura da mensagem, lidos pela chave escrita nela. */
function receivedSteps({ node, declarations }: CapturedParams): OfferedStep[] {
  const key = receivedKey(node);
  if (key === undefined) {
    return [];
  }
  const { messageRef } = node.data;
  const data = structuredData(messageStructure({ messageRef, declarations }));
  return [{ nodeId: node.id, key, name: blockName(node), data }];
}

export interface OfferedStepsParams {
  readonly graph: Graph;
  /** De onde vêm os campos do resultado das atividades; sem ele, os blocos de atividade não oferecem nenhum. */
  readonly activityResult?: ActivityResult;
  /** As estruturas de onde vêm os dados que as bordas, as esperas e as tarefas de recebimento capturam. */
  readonly declarations?: Declarations;
}

/** Blocos do canvas que têm chave, com os dados que cada um oferece, e o que os eventos e as mensagens entregam. */
export function offeredSteps(
  params: OfferedStepsParams,
): readonly OfferedStep[] {
  const {
    graph,
    activityResult = NO_ACTIVITY_RESULT,
    declarations = EMPTY_DECLARATIONS,
  } = params;
  const keys = stepKeys(graph);
  const steps: OfferedStep[] = [];
  for (const node of graph.nodes) {
    const key = keys.get(node.id);
    if (key !== undefined) {
      const data = offeredData({ node, activityResult });
      const step = { nodeId: node.id, key, name: blockName(node), data };
      steps.push(withRepeatedData({ node, step }));
    }
    steps.push(
      ...capturedSteps({ node, declarations }),
      ...receivedSteps({ node, declarations }),
    );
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
