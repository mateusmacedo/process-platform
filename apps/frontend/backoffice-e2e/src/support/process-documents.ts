import { readJsonFile } from './process-service/files';
import type { JsonObject } from './process-service/records';
import type { ProcessSeed } from './process-service/world';

/** O processo que o editor abre quando o endereço não pede outro. */
export const MAIN_PROCESS_ID = 'process-1';
/** O processo da base do e2e: Início, "Primeira etapa" (tarefa sem campo e sem papel) e Fim. */
export const EXAMPLE_PROCESS = 'Processo de exemplo';
/** O processo rico da amostra, semeado por `purchaseProcess`. */
export const PURCHASE_PROCESS = 'Pedido de compra';
const PURCHASE_PROCESS_ID = 'process-purchase';
const INITIAL_SAMPLE = 'samples/initial-process.json';
const PURCHASE_SAMPLE = 'samples/purchase-process.json';

interface SampleFile {
  readonly name: string;
  readonly description?: string;
  readonly draft: JsonObject;
  readonly versions: readonly { readonly document: JsonObject }[];
}

function sampleOf(path: string): SampleFile {
  return readJsonFile(path) as SampleFile;
}

function seedOf({
  id,
  sample,
}: {
  readonly id: string;
  readonly sample: SampleFile;
}): ProcessSeed {
  return { id, ...sample };
}

/** O processo `process-1` da base do e2e, publicado na versão 1 e sem alteração por publicar. */
export function initialProcess(): ProcessSeed {
  return seedOf({ id: MAIN_PROCESS_ID, sample: sampleOf(INITIAL_SAMPLE) });
}

/**
 * O "Pedido de compra", com id próprio para conviver com o processo da base do e2e: tarefa humana com campos,
 * aprovação, decisão, caminhos em paralelo, subprocesso e dois fins, publicado na versão 1.
 */
export function purchaseProcess(): ProcessSeed {
  return seedOf({ id: PURCHASE_PROCESS_ID, sample: sampleOf(PURCHASE_SAMPLE) });
}

/** O processo da base do e2e sem nenhuma versão publicada: com ele no lugar, o catálogo não tem o que iniciar. */
export function unpublishedInitialProcess(): ProcessSeed {
  return { ...initialProcess(), versions: [] };
}

export interface WithRenamedBlockParams {
  readonly seed: ProcessSeed;
  readonly from: string;
  readonly to: string;
}

/**
 * O mesmo processo com um bloco do rascunho renomeado: é a mudança que "outra pessoa" grava num teste de conflito.
 */
export function withRenamedBlock({
  seed,
  from,
  to,
}: WithRenamedBlockParams): ProcessSeed {
  const text = JSON.stringify(seed.draft).replaceAll(
    JSON.stringify(from),
    JSON.stringify(to),
  );
  return { ...seed, draft: JSON.parse(text) as JsonObject };
}

export interface WithMilestoneParams {
  readonly seed: ProcessSeed;
  /** O bloco que ganha o marco, em todas as versões publicadas e no rascunho. */
  readonly nodeId: string;
  readonly milestone: string;
}

interface MilestoneInDocument {
  readonly document: JsonObject;
  readonly params: WithMilestoneParams;
}

function documentWithMilestone({
  document,
  params,
}: MilestoneInDocument): JsonObject {
  const graph = document.graph as JsonObject;
  const nodes = (graph.nodes as readonly JsonObject[]).map((node) => {
    if (node.id !== params.nodeId) {
      return node;
    }
    const data = node.data as JsonObject;
    return { ...node, data: { ...data, milestone: params.milestone } };
  });
  return { ...document, graph: { ...graph, nodes } };
}

/** O mesmo processo com um "Marco do quadro" num bloco, já publicado: o vínculo liga o marco a uma coluna. */
export function withMilestone(params: WithMilestoneParams): ProcessSeed {
  const { seed } = params;
  return {
    ...seed,
    draft: documentWithMilestone({ document: seed.draft, params }),
    versions: (seed.versions ?? []).map((version) => ({
      ...version,
      document: documentWithMilestone({ document: version.document, params }),
    })),
  };
}
