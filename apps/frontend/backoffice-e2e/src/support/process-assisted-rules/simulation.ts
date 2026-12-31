import { singleStepSimulation } from '../process-service/simulation-answers';
import type { SimulationAnswer } from '../process-service/world';

const REQUEST = { step: 'order', name: 'Pedido', kind: 'human-task' };
const DECISION = { step: 'range', name: 'Valor alto?', kind: 'decision' };

interface SimulatedDocument {
  readonly graph: {
    readonly nodes: readonly {
      readonly id: string;
      readonly data: {
        readonly branches?: readonly { readonly condition?: string }[];
      };
    }[];
  };
}

interface Given {
  readonly values?: Readonly<Record<string, unknown>>;
}

function conditionOf(document: unknown): string {
  const { graph } = document as SimulatedDocument;
  const decision = graph.nodes.find((node) => node.id === DECISION.step);
  return decision?.data.branches?.[0]?.condition ?? '';
}

function refusalOf(values: Readonly<Record<string, unknown>>) {
  const amount = values['f-valor'];
  if (amount === undefined || amount === '') {
    return 'Valor é obrigatório.';
  }
  if (values['f-urgente'] === true && !values['f-justificativa']) {
    return 'Justificativa é obrigatória.';
  }
  return undefined;
}

/**
 * A simulação do pedido com a decisão, no formato do serviço: lê só a comparação do ramo "Alto" com o valor (`>` ou
 * `>=`). Sem condição, ou com um dado que o formulário não tem, a escolha fica com uma pessoa. Não avalia CEL.
 */
export const orderSimulation: SimulationAnswer = (request) => {
  const asking = singleStepSimulation(REQUEST);
  const answers = request.answers as readonly Given[] | undefined;
  const given = answers?.[0];
  if (given === undefined) {
    return asking({ ...request, answers: undefined });
  }
  const values = given.values ?? {};
  const message = refusalOf(values);
  if (message !== undefined) {
    const issue = {
      code: 'missing-fields',
      step: REQUEST.step,
      nodeId: REQUEST.step,
      answer: 0,
      message,
    };
    return { ...asking({ ...request, answers: undefined }), issues: [issue] };
  }
  const read = /etapas\.pedido\.valor (>=|>) (\d+)/.exec(
    conditionOf(request.document),
  );
  if (read === null) {
    const undecided = {
      code: 'rule-undecided',
      step: DECISION.step,
      nodeId: DECISION.step,
      answer: null,
      message: 'O dado não existe. A escolha ficou com uma pessoa.',
    };
    return {
      ...singleStepSimulation(DECISION)({ ...request, answers: undefined }),
      issues: [undecided],
    };
  }
  const amount = Number(values['f-valor']);
  const limit = Number(read[2]);
  const passes = read[1] === '>=' ? amount >= limit : amount > limit;
  return {
    ...asking(request),
    takenExits: [`${DECISION.step}:${passes ? 'alto' : 'baixo'}`],
  };
};
