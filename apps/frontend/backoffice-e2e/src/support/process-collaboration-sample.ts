import { BANK_ROLE, STATIONERY_COMPANY } from './partner-seeds';
import {
  EXAMPLE_PROCESS,
  initialProcess,
  MAIN_PROCESS_ID,
} from './process-documents';
import {
  copyOfInitialProcess,
  endNode,
  LANE_WIDTH,
  processWithDraft,
  startNode,
} from './process-drafts';
import type { IssueBody, JsonObject } from './process-service/records';
import type { ProcessSeed } from './process-service/world';

/** A loja, que é o próprio processo, compra de um fornecedor que é uma empresa e cumpre um papel do cadastro. */
export const PURCHASE_COLLABORATION: JsonObject = {
  id: 'col-compra',
  name: 'Compra com o fornecedor',
  participants: [
    { id: 'p-loja', name: 'Loja', processRef: { self: true } },
    {
      id: 'p-fornecedor',
      name: 'Fornecedor',
      partnerEntityRefs: [STATIONERY_COMPANY.partnerId],
      partnerRoleRefs: [BANK_ROLE.partnerId],
    },
  ],
  messageFlows: [
    {
      id: 'mf-pedido',
      name: 'Pedido',
      sourceRef: { participantRef: 'p-loja', elementRef: 'task-1' },
      targetRef: { participantRef: 'p-fornecedor' },
    },
  ],
};

function documentWith(
  document: JsonObject,
  collaboration: JsonObject,
): JsonObject {
  return { ...document, declarations: { collaboration } };
}

export interface CollaborationSeedParams {
  readonly collaboration: JsonObject;
  /** Se a versão 1 já traz a colaboração; sem isso, só o rascunho. */
  readonly published?: boolean;
}

/** O processo da base do e2e com a colaboração dada. */
export function processWithCollaboration({
  collaboration,
  published = false,
}: CollaborationSeedParams): ProcessSeed {
  const seed = initialProcess();
  const versions = (seed.versions ?? []).map((version) => ({
    ...version,
    document: documentWith(version.document, collaboration),
  }));
  return {
    ...seed,
    draft: documentWith(seed.draft, collaboration),
    versions: published ? versions : seed.versions,
  };
}

/** Outro processo do espaço, publicado, que um participante pode usar. */
export function sellingProcess(): ProcessSeed {
  const seed = copyOfInitialProcess({
    id: 'process-venda',
    name: 'Vender',
    stepTitle: 'Separar o pedido',
  });
  return { ...seed, versions: [{ document: seed.draft }] };
}

/** Uma colaboração com um problema de cada tipo que o serviço dá a participante e a fluxo de mensagem. */
export const PROBLEMATIC_COLLABORATION: JsonObject = {
  id: 'col-problemas',
  participants: [
    { id: 'p-loja', name: 'Loja', processRef: { self: true } },
    { id: 'p-filial', name: 'Filial', processRef: { self: true } },
    {
      id: 'p-fornecedor',
      name: 'Fornecedor',
      outlined: false,
      partnerEntityRefs: ['partner-sumiu'],
    },
    {
      id: 'p-entrega',
      name: 'Entrega',
      processRef: { definitionId: 'process-9', name: 'Entregar', version: 2 },
    },
  ],
  messageFlows: [
    {
      id: 'mf-interno',
      name: 'Interno',
      sourceRef: { participantRef: 'p-loja' },
      targetRef: { participantRef: 'p-loja', elementRef: 'task-1' },
    },
    {
      id: 'mf-resposta',
      name: 'Resposta',
      sourceRef: { participantRef: 'p-loja', elementRef: 'start' },
      targetRef: { participantRef: 'p-fornecedor' },
    },
    {
      id: 'mf-aviso',
      name: 'Aviso',
      sourceRef: { participantRef: 'p-loja' },
      targetRef: { participantRef: 'p-fornecedor', elementRef: 'sumiu' },
    },
  ],
};

interface ProblemParams {
  readonly code: string;
  readonly itemId: string;
  /** O que a chave tem depois do id: o membro e, no parceiro, o id dele. */
  readonly rest?: readonly string[];
  readonly message: string;
}

function problem({
  code,
  itemId,
  rest = [],
  message,
}: ProblemParams): IssueBody {
  const [field] = rest;
  return {
    key: [code, itemId, ...rest].join(':'),
    code,
    severity: 'error',
    itemId,
    ...(field === undefined ? {} : { field }),
    message,
  };
}

/** O que o serviço responde para a `PROBLEMATIC_COLLABORATION`: um problema de cada código, com o texto dele. */
export const COLLABORATION_PROBLEMS: readonly IssueBody[] = [
  problem({
    code: 'duplicate-declaration-id',
    itemId: 'p-loja',
    message: 'O id "p-loja" é usado por mais de uma definição.',
  }),
  problem({
    code: 'participant-self-repeated',
    itemId: 'p-filial',
    message:
      'O participante "Filial" repete o próprio processo, que só pode ser um participante.',
  }),
  problem({
    code: 'pool-outline-repeated',
    itemId: 'p-fornecedor',
    message:
      'O Pool do participante "Fornecedor" está sem contorno, e só um Pool pode ficar assim.',
  }),
  problem({
    code: 'participant-process-unknown',
    itemId: 'p-entrega',
    message:
      'O participante "Entrega" usa a versão 2 do processo "Entregar", que não existe neste espaço de trabalho.',
  }),
  problem({
    code: 'partner-unknown',
    itemId: 'p-fornecedor',
    rest: ['partnerEntityRefs', 'partner-sumiu'],
    message:
      'O participante "Fornecedor" cita uma empresa que não existe nos parceiros deste espaço de trabalho.',
  }),
  problem({
    code: 'message-flow-same-pool',
    itemId: 'mf-interno',
    message:
      'O fluxo de mensagem "Interno" liga dois pontos do mesmo participante, e ele só liga participantes diferentes.',
  }),
  problem({
    code: 'message-flow-end-not-allowed',
    itemId: 'mf-resposta',
    rest: ['sourceRef'],
    message:
      'A origem do fluxo de mensagem "Resposta" é o bloco "Início" (Início), que só pode ser o destino de um fluxo de mensagem.',
  }),
  problem({
    code: 'message-flow-end-unknown',
    itemId: 'mf-aviso',
    rest: ['targetRef'],
    message:
      'O destino do fluxo de mensagem "Aviso" aponta um elemento do participante "Fornecedor", que não tem processo.',
  }),
];

/** A recusa da publicação de uma versão com conexões e parceiros demais, que é do processo inteiro. */
export const USES_LIMIT_PROBLEM: IssueBody = {
  key: 'version-uses-limit',
  code: 'version-uses-limit',
  severity: 'error',
  message:
    'O processo usa mais de 48 conexões e parceiros, o máximo de uma versão.',
};

/** O processo com um elemento de cada caso da Table 7.4: aceito nos dois lados, só num deles e em nenhum. */
export function processWithRefusedElements(): ProcessSeed {
  return processWithDraft({
    id: MAIN_PROCESS_ID,
    name: EXAMPLE_PROCESS,
    draft: {
      lanes: [{ id: 'lane-1', name: 'Compras', width: LANE_WIDTH }],
      nodes: [
        startNode({ x: 40, y: 0 }),
        {
          id: 'task-1',
          type: 'task',
          position: { x: 0, y: 120 },
          data: { label: 'Primeira etapa' },
        },
        {
          id: 'decision-1',
          type: 'decision',
          position: { x: 0, y: 280 },
          data: {
            label: 'Tem estoque?',
            branches: [
              { id: 'yes', label: 'Sim' },
              { id: 'no', label: 'Não' },
            ],
          },
        },
        {
          id: 'note-1',
          type: 'annotation',
          position: { x: 0, y: 440 },
          data: { label: 'Falar com o fornecedor' },
        },
        endNode({ x: 40, y: 600 }),
      ],
    },
  });
}
