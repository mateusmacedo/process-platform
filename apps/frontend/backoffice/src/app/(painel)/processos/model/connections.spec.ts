import type { Graph } from './blocks';
import {
  connectionProblem,
  draggedRequest,
  refusalText,
  sourceHandleOf,
} from './connections';
import { block, decisionBranches, link } from './test-graph';

const graph: Graph = {
  nodes: [
    block({ id: 'start', type: 'start' }),
    block({ id: 'task', type: 'task' }),
    block({ id: 'other', type: 'task' }),
    block({
      id: 'decision',
      type: 'decision',
      data: { branches: decisionBranches },
    }),
    block({ id: 'merge', type: 'merge' }),
    block({ id: 'end', type: 'end' }),
    block({ id: 'note', type: 'annotation' }),
  ],
  edges: [
    link({ source: 'start', target: 'task' }),
    link({ source: 'decision', target: 'merge', sourceHandle: 'yes' }),
  ],
};

interface ProblemParams {
  readonly connection: Parameters<typeof connectionProblem>[0]['connection'];
  readonly ignoreEdgeId?: string;
}

function problem({ connection, ignoreEdgeId }: Readonly<ProblemParams>) {
  return connectionProblem({ graph, connection, ignoreEdgeId });
}

describe('connectionProblem', () => {
  it('aceita a conexão que respeita as regras', () => {
    expect(
      problem({
        connection: { source: 'task', target: 'end', sourceHandle: 'out' },
      }),
    ).toBeNull();
    expect(
      problem({
        connection: { source: 'decision', target: 'end', sourceHandle: 'no' },
      }),
    ).toBeNull();
  });

  it('aceita várias entradas na Convergência e no Fim', () => {
    expect(
      problem({
        connection: { source: 'task', target: 'merge', sourceHandle: 'out' },
      }),
    ).toBeNull();
  });

  it('recusa bloco inexistente e ligação do bloco com ele mesmo', () => {
    expect(problem({ connection: { source: 'x', target: 'end' } })).toBe(
      'unknown-block',
    );
    expect(problem({ connection: { source: 'task', target: 'task' } })).toBe(
      'self',
    );
  });

  it('recusa sair de bloco sem saída e entrar em bloco sem entrada', () => {
    expect(problem({ connection: { source: 'end', target: 'task' } })).toBe(
      'no-output',
    );
    expect(problem({ connection: { source: 'note', target: 'task' } })).toBe(
      'no-output',
    );
    expect(problem({ connection: { source: 'other', target: 'start' } })).toBe(
      'no-input',
    );
    expect(problem({ connection: { source: 'other', target: 'note' } })).toBe(
      'no-input',
    );
  });

  it('recusa ponto de saída que o bloco não tem', () => {
    expect(
      problem({
        connection: {
          source: 'decision',
          target: 'end',
          sourceHandle: 'talvez',
        },
      }),
    ).toBe('unknown-output');
  });

  it('recusa conexão repetida e saída já ocupada', () => {
    expect(
      problem({
        connection: {
          source: 'decision',
          target: 'merge',
          sourceHandle: 'yes',
        },
      }),
    ).toBe('duplicate');
    expect(
      problem({
        connection: {
          source: 'decision',
          target: 'end',
          sourceHandle: 'yes',
        },
      }),
    ).toBe('output-taken');
  });

  it('recusa a segunda entrada numa Etapa ou Decisão', () => {
    expect(
      problem({
        connection: { source: 'decision', target: 'task', sourceHandle: 'no' },
      }),
    ).toBe('input-taken');
  });

  it('ignora a própria conexão ao reconectá-la', () => {
    expect(
      problem({
        connection: { source: 'start', target: 'other' },
        ignoreEdgeId: 'start-out-task',
      }),
    ).toBeNull();
  });
});

describe('connectionProblem nos tipos novos', () => {
  const extended: Graph = {
    nodes: [
      block({ id: 'wait', type: 'wait-event' }),
      block({
        id: 'timed',
        type: 'wait-event',
        data: { deadline: { amount: 48, unit: 'hours' } },
      }),
      block({ id: 'work', type: 'automated-task' }),
      { ...block({ id: 'failure', type: 'exception' }), parentId: 'work' },
      block({ id: 'sync', type: 'parallel-join' }),
      block({ id: 'human', type: 'human-task' }),
      block({ id: 'outcome', type: 'end' }),
    ],
    edges: [link({ source: 'work', target: 'sync' })],
  };

  function extendedProblem(
    connection: ProblemParams['connection'],
  ): ReturnType<typeof connectionProblem> {
    return connectionProblem({ graph: extended, connection });
  }

  it('só aceita a saída de prazo expirado quando a espera tem prazo', () => {
    expect(
      extendedProblem({
        source: 'wait',
        target: 'outcome',
        sourceHandle: 'expired',
      }),
    ).toBe('unknown-output');
    expect(
      extendedProblem({
        source: 'timed',
        target: 'outcome',
        sourceHandle: 'expired',
      }),
    ).toBeNull();
  });

  it('deixa a exceção sair, mas não receber conexão', () => {
    expect(
      extendedProblem({
        source: 'failure',
        target: 'human',
        sourceHandle: 'out',
      }),
    ).toBeNull();
    expect(
      extendedProblem({
        source: 'human',
        target: 'failure',
        sourceHandle: 'out',
      }),
    ).toBe('no-input');
  });

  it('aceita várias entradas na sincronização paralela', () => {
    expect(
      extendedProblem({ source: 'human', target: 'sync', sourceHandle: 'out' }),
    ).toBeNull();
  });

  it('recusa ponto de chegada que não é a entrada do bloco', () => {
    expect(
      extendedProblem({
        source: 'human',
        target: 'outcome',
        sourceHandle: 'out',
        targetHandle: 'out',
      }),
    ).toBe('unknown-input');
  });
});

describe('connectionProblem: objeto de dados', () => {
  const documented: Graph = {
    nodes: [
      block({ id: 'task', type: 'task' }),
      block({ id: 'next', type: 'task' }),
      block({ id: 'end', type: 'end' }),
      block({
        id: 'decision',
        type: 'decision',
        data: { branches: decisionBranches },
      }),
      block({ id: 'order', type: 'data-object' }),
    ],
    edges: [link({ source: 'task', target: 'order' })],
  };
  const refusal = (connection: ReturnType<typeof link>) =>
    connectionProblem({ graph: documented, connection });

  it('não conta a ligação de dados na saída nem na entrada da etapa', () => {
    expect(refusal(link({ source: 'task', target: 'next' }))).toBeNull();
    expect(refusal(link({ source: 'order', target: 'task' }))).toBeNull();
    expect(refusal(link({ source: 'next', target: 'order' }))).toBeNull();
  });

  it('recusa o desvio, a leitura e a gravação que o evento não faz e a dupla repetida', () => {
    expect(
      refusal(
        link({ source: 'decision', target: 'order', sourceHandle: 'yes' }),
      ),
    ).toBe('data-end');
    expect(refusal(link({ source: 'end', target: 'order' }))).toBe(
      'data-read-only',
    );
    expect(refusal(link({ source: 'task', target: 'order' }))).toBe(
      'duplicate',
    );
    expect(refusal(link({ source: 'order', target: 'order' }))).toBe('self');
  });

  it('explica a recusa pelo sentido da linha', () => {
    expect(refusalText('data-end')).toBe(
      'Conexão recusada: o objeto de dados só se liga a atividades e a eventos.',
    );
    expect(refusalText('data-read-only')).toContain('só lê dados');
    expect(refusalText('data-write-only')).toContain('só grava dados');
  });
});

describe('sourceHandleOf', () => {
  it('usa a saída única quando a conexão não diz o ponto', () => {
    expect(sourceHandleOf({ sourceHandle: null })).toBe('out');
    expect(sourceHandleOf({ sourceHandle: 'yes' })).toBe('yes');
  });
});

describe('draggedRequest e refusalText', () => {
  it('inverte o sentido quando o arraste começa numa entrada', () => {
    expect(
      draggedRequest({
        fromNodeId: 'b',
        fromHandleId: 'in',
        fromHandleRole: 'target',
        toNodeId: 'a',
        toHandleId: 'out',
      }),
    ).toEqual({
      source: 'a',
      sourceHandle: 'out',
      target: 'b',
      targetHandle: 'in',
    });
  });

  it('explica a recusa em PT-BR', () => {
    expect(refusalText('self')).toBe(
      'Conexão recusada: o bloco não pode ligar a ele mesmo.',
    );
  });
});

describe('a saída que leva a vários blocos', () => {
  const race: Graph = {
    nodes: [
      block({ id: 'inicio', type: 'start' }),
      block({ id: 'decisao', type: 'event-gateway' }),
      block({ id: 'resposta', type: 'receive-task' }),
      block({ id: 'prazo', type: 'timer' }),
      block({ id: 'aviso', type: 'wait-event' }),
      block({ id: 'etapa', type: 'task' }),
      block({ id: 'outra', type: 'task' }),
    ],
    edges: [
      link({ source: 'inicio', target: 'etapa' }),
      link({ source: 'decisao', target: 'resposta' }),
      link({ source: 'etapa', target: 'decisao' }),
    ],
  };

  function between(source: string, target: string) {
    return connectionProblem({
      graph: race,
      connection: { source, target, sourceHandle: 'out' },
    });
  }

  it('o Início e a Decisão por evento aceitam mais de uma ligação na mesma saída', () => {
    expect(between('inicio', 'outra')).toBeNull();
    expect(between('decisao', 'prazo')).toBeNull();
    expect(between('decisao', 'aviso')).toBeNull();
  });

  it('a mesma ligação duas vezes e a segunda saída de uma etapa seguem recusadas', () => {
    expect(between('inicio', 'etapa')).toBe('duplicate');
    expect(between('etapa', 'outra')).toBe('output-taken');
  });

  it('a Decisão por evento diz por que não leva a uma etapa', () => {
    expect(between('decisao', 'outra')).toBe('not-an-event');
    expect(refusalText('not-an-event')).toBe(
      'Conexão recusada: a Decisão por evento só leva a Aguardar evento, Temporizador e Receber mensagem.',
    );
  });
});

describe('a entrada única dos blocos que recebem alternativas', () => {
  const drawn: Graph = {
    nodes: [
      block({ id: 'balcao', type: 'start' }),
      block({ id: 'site', type: 'start' }),
      block({ id: 'reunir', type: 'merge' }),
      block({ id: 'etapa', type: 'task' }),
      block({ id: 'decisao', type: 'event-gateway' }),
      block({ id: 'resposta', type: 'wait-event' }),
      block({ id: 'prazo', type: 'timer' }),
      block({ id: 'aviso', type: 'receive-task' }),
    ],
    edges: ['etapa', 'reunir', 'resposta', 'prazo', 'aviso'].map((target) =>
      link({ source: 'balcao', target }),
    ),
  };

  function between(source: string, target: string) {
    return connectionProblem({
      graph: drawn,
      connection: { source, target, sourceHandle: 'out' },
    });
  }

  it('o segundo Início não entra direto na etapa ocupada, e sim na Convergência', () => {
    expect(between('site', 'etapa')).toBe('input-taken');
    expect(between('site', 'reunir')).toBeNull();
  });

  it.each(['resposta', 'prazo', 'aviso'])(
    'a Decisão por evento não leva a %s que já tem outra entrada',
    (target) => {
      expect(between('decisao', target)).toBe('input-taken');
    },
  );
});
