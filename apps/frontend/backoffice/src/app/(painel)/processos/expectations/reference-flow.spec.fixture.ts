import type {
  SimulationBody,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';
import { payloadOfText } from '../document-payload';
import type { BlockData } from '../model/blocks';
import { DOCUMENT_VERSION, type ProcessDocument } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { openStep, resultOf } from '../simulation-test-kit';

export const ABOVE = 'etapas.pedido.valor > 1000';
export const FROM = 'etapas.pedido.valor >= 1000';
export const BROKEN = 'etapas.pedido.total > 1000';

export const CASE_IDS = [
  'below-limit',
  'at-limit',
  'above-limit',
  'urgent-without-justification',
  'missing-amount',
  'evaluation-error',
] as const;

const FIELDS = [
  {
    id: 'f-valor',
    key: 'valor',
    label: 'Valor',
    type: 'number',
    required: true,
  },
  {
    id: 'f-urgente',
    key: 'urgente',
    label: 'Urgente',
    type: 'checkbox',
    required: false,
  },
  {
    id: 'f-just',
    key: 'justificativa',
    label: 'Justificativa',
    type: 'text',
    required: true,
    visibleWhen: 'formulario.urgente == true',
  },
] as unknown as BlockData['fields'];

export function referenceDocument(condition = ABOVE): ProcessDocument {
  return {
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'inicio', type: 'start', data: { label: 'Começo' } }),
        block({
          id: 'pedir',
          type: 'human-task',
          data: { label: 'Pedido', key: 'pedido', fields: FIELDS },
        }),
        block({
          id: 'alcada',
          type: 'decision',
          data: {
            label: 'Alçada',
            automatic: true,
            defaultBranchId: 'normal',
            branches: [
              { id: 'alto', label: 'Diretoria', condition },
              { id: 'normal', label: 'Compras' },
            ],
          },
        }),
        block({ id: 'fim', type: 'end', data: { label: 'Encerrado' } }),
      ],
      edges: [
        link({ source: 'inicio', target: 'pedir' }),
        link({ source: 'pedir', target: 'alcada' }),
        link({ source: 'alcada', target: 'fim', sourceHandle: 'alto' }),
        link({ source: 'alcada', target: 'fim', sourceHandle: 'normal' }),
      ],
    },
  };
}

export function payloadOf(document: ProcessDocument) {
  return payloadOfText(serializeDocument(document)) ?? {};
}

const ASKING_FORM = () =>
  openStep({
    token: 't-pedir',
    step: 'pedir',
    kind: 'human-task',
    name: 'Pedido',
  });

function refused(message: string): SimulationResult {
  const issue = { code: 'missing-fields', message, answer: 0 };
  return resultOf({
    open: [ASKING_FORM()],
    issues: [issue] as unknown as SimulationResult['issues'],
  });
}

function conditionOf(body: SimulationBody): string {
  const { graph } = body.document as unknown as ProcessDocument;
  const decision = graph.nodes.find((node) => node.id === 'alcada');
  return decision?.data.branches?.[0]?.condition ?? '';
}

/** O `process` falso do fluxo de referência: valida o formulário e escolhe o ramo pela condição do desenho enviado. */
export function referenceProcess(body: SimulationBody): SimulationResult {
  const answer = body.answers[0];
  if (answer?.type !== 'complete') {
    return resultOf({ open: [ASKING_FORM()] });
  }
  const values = answer.values ?? {};
  const amount = values['f-valor'];
  if (amount === undefined || amount === '') {
    return refused('Valor é obrigatório.');
  }
  if (values['f-urgente'] === true && !values['f-just']) {
    return refused('Justificativa é obrigatória.');
  }
  const read = /etapas\.pedido\.(\w+) (>=|>) (\d+)/.exec(conditionOf(body));
  if (read?.[1] !== 'valor') {
    const undecided = {
      code: 'rule-undecided',
      message: 'O dado não existe. A escolha ficou com uma pessoa.',
      answer: null,
    };
    return resultOf({
      applied: 1,
      issues: [undecided] as unknown as SimulationResult['issues'],
      open: [openStep({ step: 'alcada', kind: 'decision', name: 'Alçada' })],
    });
  }
  const limit = Number(read[3]);
  const passes =
    read[2] === '>=' ? Number(amount) >= limit : Number(amount) > limit;
  return resultOf({
    status: 'completed',
    applied: 1,
    takenExits: new Set([`alcada:${passes ? 'alto' : 'normal'}`]),
  });
}
