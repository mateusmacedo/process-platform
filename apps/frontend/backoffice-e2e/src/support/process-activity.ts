import type { BoardWorld } from './board-service/world';
import { seedBinding } from './board-setup';
import { ERP_CONNECTION } from './connection-seeds';
import type { ProcessRuns } from './execution/process-runs';
import {
  connect,
  type DraftNode,
  draftDocument,
  endNode,
  startNode,
} from './process-drafts';
import type { ProcessSeed, ProcessWorld } from './process-service/world';

export const ACTIVITY_PROCESS_ID = 'process-integrated-order';
export const ACTIVITY_PROCESS = 'Pedido integrado';
export const REGISTER_STEP = 'Registrar o pedido no ERP';
export const CHECK_STEP = 'Conferir o registro';
export const REGISTER_ID = 'register';
export const CHECK_ID = 'check';
/** O título da `http.request.v1` no catálogo, que a etapa mostra como "Executando: <título>". */
export const HTTP_ACTIVITY_TITLE = 'Requisição HTTP';
/** Os rótulos dos campos do resultado da `http.request.v1` (os títulos das propriedades da saída). */
export const STATUS_LABEL = 'Status da resposta';
export const BODY_LABEL = 'Corpo da resposta';
/** O card da base em que os specs começam a execução com a atividade. */
export const ACTIVITY_CARD = 'Item 4';
export const ACTIVITY_CARD_ID = 'item-4';
/** O corpo da resposta do ERP nos exemplos: a saída da atividade concluída ou o valor informado no `confirm`. */
export const ORDER_BODY = '{"pedido":"PED-1"}';

const NODES: readonly DraftNode[] = [
  startNode({ x: 40, y: 0 }),
  {
    id: REGISTER_ID,
    type: 'automated-task',
    position: { x: 0, y: 120 },
    data: {
      label: REGISTER_STEP,
      activityType: 'http.request.v1',
      connectionId: ERP_CONNECTION.connectionId,
      inputMappings: [
        { id: 'input-method', key: 'method', expression: '"POST"' },
        { id: 'input-path', key: 'path', expression: '"/pedidos"' },
      ],
    },
  },
  {
    id: CHECK_ID,
    type: 'task',
    position: { x: 0, y: 240 },
    data: { label: CHECK_STEP },
  },
  endNode({ x: 40, y: 400 }),
];

/**
 * Início > "Registrar o pedido no ERP" (tarefa automatizada com a `http.request.v1` na conexão "ERP", que a semântica 3
 * manda ao worker) > "Conferir o registro" > Fim. Publicado na versão 1; o teste semeia a conexão `ERP_CONNECTION`.
 */
export function activityProcess(): ProcessSeed {
  const document = draftDocument({
    nodes: NODES,
    edges: [
      connect({ source: 'start', target: REGISTER_ID }),
      connect({ source: REGISTER_ID, target: CHECK_ID }),
      connect({ source: CHECK_ID, target: 'end' }),
    ],
  });
  return {
    id: ACTIVITY_PROCESS_ID,
    name: ACTIVITY_PROCESS,
    draft: document,
    versions: [{ document }],
  };
}

export interface ActivityRunSeeding {
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  readonly runs: ProcessRuns;
}

/**
 * O "Pedido integrado" publicado, a conexão "ERP", o vínculo no quadro da base e o roteiro que para na atividade de
 * "Registrar o pedido no ERP" e, depois dela, em "Conferir o registro".
 */
export function seedActivityRun({
  board,
  processes,
  runs,
}: ActivityRunSeeding): void {
  processes.seed(activityProcess());
  processes.connections.seed(ERP_CONNECTION);
  seedBinding({
    board,
    binding: { triggerColumnId: 'done', processId: ACTIVITY_PROCESS_ID },
  });
  runs.script({
    processId: ACTIVITY_PROCESS_ID,
    stops: [[{ step: REGISTER_ID, wait: { kind: 'activity' } }], [CHECK_ID]],
  });
}

export interface ActivityRunFixtures {
  readonly runs: ProcessRuns;
}

export interface ActivityRun {
  readonly runId: string;
  readonly activationId: string;
}

/** Começa a execução no "Item 4", que para em "Registrar o pedido no ERP" com a atividade em curso no worker. */
export function startActivityRun({ runs }: ActivityRunFixtures): ActivityRun {
  const runId = runs.startOnCard({
    cardId: ACTIVITY_CARD_ID,
    bindingKey: ACTIVITY_PROCESS_ID,
  });
  const activationId = runs.activationIdOf({ runId, stepName: REGISTER_STEP });
  return { runId, activationId };
}

export interface EffectKeyParams extends ActivityRunFixtures, ActivityRun {
  readonly attempt: number;
}

/** A chave do efeito que o `run` manda ao worker: `<workspace>/<execução>/<ativação>/<tentativa>`. */
export function effectKeyOf({
  runs,
  runId,
  activationId,
  attempt,
}: EffectKeyParams): string {
  return `${runs.world.workspaceId}/${runId}/${activationId}/${attempt}`;
}

export interface StartedKeysParams extends ActivityRunFixtures {
  readonly runId: string;
}

/** As chaves do efeito de cada `run.activity-started.v1` da execução, do fato mais recente ao mais antigo. */
export function startedEffectKeys({
  runs,
  runId,
}: StartedKeysParams): unknown[] {
  return runs.world
    .timeline(runId)
    .filter((entry) => entry.type === 'run.activity-started.v1')
    .map((entry) => entry.body.effectKey);
}
