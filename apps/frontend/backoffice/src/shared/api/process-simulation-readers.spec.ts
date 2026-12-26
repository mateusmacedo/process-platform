import { toSimulationResult } from './process-simulation-readers';

const COMPLETED = { kind: 'completed', label: 'Concluído' };

const OPEN_APPROVAL = {
  token: 'token-2',
  step: 'aprovacao',
  kind: 'approval',
  name: 'Aprovação',
  within: [],
  state: 'pending',
  waiting: 'person',
  resolution: 'choose',
  choices: [
    { id: 'approved', name: 'Aprovado' },
    { id: 'rejected', name: 'Rejeitado' },
  ],
  multiple: false,
  exceptions: [
    {
      id: 'x',
      name: 'Tempo esgotado',
      trigger: 'timeout',
      interrupting: true,
      timeout: { amount: 2, unit: 'days' },
    },
  ],
  fields: [
    {
      id: 'f-motivo',
      label: 'Motivo',
      type: 'text',
      required: false,
      key: 'motivo',
    },
  ],
  initialValues: { 'f-motivo': 'Compra acima de 1000', 'f-valor': 1500 },
  role: 'Diretoria',
  times: {
    dueIn: { amount: 8, unit: 'hours' },
    deadline: null,
    duration: null,
    until: null,
  },
};

const TRAIL = [
  { type: 'process-started' },
  {
    type: 'step-opened',
    step: 'Pedido',
    token: 'token-1',
    kind: 'task',
    name: 'Pedido',
    waiting: 'person',
  },
  {
    type: 'step-resolved',
    step: 'Pedido',
    name: 'Pedido',
    by: 'person',
    exits: [],
    entries: [{ label: 'Valor', text: '1500' }],
    note: 'ok',
  },
  {
    type: 'decision-taken',
    step: 'valor-alto',
    name: 'Valor alto?',
    exits: [
      { id: 'sim', name: 'Sim', condition: 'etapas.pedido.valor > 1000' },
    ],
    byDefault: false,
  },
  {
    type: 'decision-left-to-person',
    step: 'd2',
    name: 'Região',
    reason: 'Nenhuma condição foi atendida. A escolha ficou com uma pessoa.',
  },
  {
    type: 'exception-raised',
    step: 'pay',
    name: 'Pagamento',
    exception: 'erro',
    exceptionName: 'Erro de pagamento',
    interrupting: false,
    note: null,
  },
  {
    type: 'subprocess-entered',
    step: 'pay',
    name: 'Pagamento',
    inputs: { valor: 1500 },
  },
  {
    type: 'subprocess-finished',
    step: 'pay',
    name: 'Pagamento',
    outputs: { aprovado: true },
  },
  {
    type: 'milestone-reached',
    step: 'aprovacao',
    name: 'Aprovação',
    milestone: 'Em aprovação',
  },
  { type: 'path-ended', step: 'fim', name: 'Fim', outcome: COMPLETED },
  { type: 'process-finished', outcome: COMPLETED },
  {
    type: 'node-problem',
    step: 'pay',
    name: 'Pagamento',
    code: 'input-failed',
    message: 'A entrada não pôde ser calculada.',
  },
];

const SAMPLE = {
  status: 'running',
  finished: false,
  outcome: null,
  applied: 1,
  trail: TRAIL,
  open: [OPEN_APPROVAL],
  states: { s: 'done', Pedido: 'done', aprovacao: 'active', junta: 'waiting' },
  takenExits: ['s:out', 'Pedido:out'],
  data: { Pedido: { values: { valor: 1500 }, exit: null, note: 'ok' } },
  issues: [
    {
      code: 'note-required',
      step: 'aprovacao',
      nodeId: 'aprovacao',
      answer: 1,
      message: 'Informe o motivo da rejeição.',
    },
    {
      code: 'invalid-plan',
      step: null,
      nodeId: null,
      answer: null,
      message: 'x',
    },
  ],
};

function readWith(changes: Record<string, unknown>) {
  return toSimulationResult({ ...SAMPLE, ...changes });
}

describe('toSimulationResult', () => {
  it('lê a resposta inteira: trilha, etapa aberta, diagrama e problemas', () => {
    const result = toSimulationResult(SAMPLE);

    expect(result?.status).toBe('running');
    expect(result?.outcome).toBeNull();
    expect(result?.applied).toBe(1);
    expect(result?.trail).toEqual([
      { type: 'process-started' },
      {
        type: 'step-opened',
        step: 'Pedido',
        token: 'token-1',
        kind: 'task',
        name: 'Pedido',
        waiting: 'person',
      },
      {
        type: 'step-resolved',
        step: 'Pedido',
        name: 'Pedido',
        by: 'person',
        exits: [],
        entries: [{ label: 'Valor', text: '1500' }],
        note: 'ok',
      },
      {
        type: 'decision-taken',
        step: 'valor-alto',
        name: 'Valor alto?',
        exits: [
          { id: 'sim', name: 'Sim', condition: 'etapas.pedido.valor > 1000' },
        ],
        byDefault: false,
      },
      {
        type: 'decision-left-to-person',
        step: 'd2',
        name: 'Região',
        reason:
          'Nenhuma condição foi atendida. A escolha ficou com uma pessoa.',
      },
      {
        type: 'exception-raised',
        step: 'pay',
        name: 'Pagamento',
        exception: 'erro',
        exceptionName: 'Erro de pagamento',
        interrupting: false,
        byPerson: false,
        note: null,
      },
      {
        type: 'subprocess-entered',
        step: 'pay',
        name: 'Pagamento',
        inputs: { valor: 1500 },
      },
      {
        type: 'subprocess-finished',
        step: 'pay',
        name: 'Pagamento',
        outputs: { aprovado: true },
      },
      {
        type: 'milestone-reached',
        step: 'aprovacao',
        name: 'Aprovação',
        milestone: 'Em aprovação',
      },
      { type: 'path-ended', step: 'fim', name: 'Fim', outcome: COMPLETED },
      { type: 'process-finished', outcome: COMPLETED },
      {
        type: 'node-problem',
        step: 'pay',
        name: 'Pagamento',
        code: 'input-failed',
        message: 'A entrada não pôde ser calculada.',
      },
    ]);
    expect(result?.states).toEqual(
      new Map([
        ['s', 'done'],
        ['Pedido', 'done'],
        ['aprovacao', 'active'],
        ['junta', 'waiting'],
      ]),
    );
    expect(result?.takenExits).toEqual(new Set(['s:out', 'Pedido:out']));
    expect(result?.issues).toEqual([
      {
        code: 'note-required',
        step: 'aprovacao',
        nodeId: 'aprovacao',
        answer: 1,
        message: 'Informe o motivo da rejeição.',
      },
      {
        code: 'invalid-plan',
        step: null,
        nodeId: null,
        answer: null,
        message: 'x',
      },
    ]);
  });

  it('lê a etapa aberta com as escolhas, as exceções, os campos, os valores iniciais e os prazos', () => {
    const open = readWith({})?.open[0];

    expect(open).toEqual({
      token: 'token-2',
      step: 'aprovacao',
      kind: 'approval',
      name: 'Aprovação',
      state: 'pending',
      waiting: 'person',
      resolution: 'choose',
      choices: [
        { id: 'approved', name: 'Aprovado' },
        { id: 'rejected', name: 'Rejeitado' },
      ],
      multiple: false,
      exceptions: [
        {
          id: 'x',
          name: 'Tempo esgotado',
          trigger: 'timeout',
          interrupting: true,
        },
      ],
      boundaryTimers: [],
      fields: [
        {
          id: 'f-motivo',
          label: 'Motivo',
          type: 'text',
          required: false,
          key: 'motivo',
        },
      ],
      initialValues: { 'f-motivo': 'Compra acima de 1000', 'f-valor': '1500' },
      times: {
        dueIn: { amount: 8, unit: 'hours' },
        deadline: null,
        duration: null,
        until: null,
      },
    });
  });

  it('lê a resposta como a rota a devolve: o que falta vem como nulo explícito e o campo de lista traz as opções', () => {
    const result = toSimulationResult({
      status: 'running',
      finished: false,
      outcome: null,
      applied: 0,
      trail: [
        {
          type: 'step-resolved',
          step: 'a',
          name: 'Pedido',
          by: 'engine',
          exits: [{ id: 'out', name: 'Seguir', condition: null }],
          entries: [],
          note: null,
        },
        {
          type: 'exception-raised',
          step: 'a',
          name: 'Pedido',
          exception: 'x',
          exceptionName: 'Erro',
          interrupting: true,
          note: null,
          origin: 'person',
        },
      ],
      open: [
        {
          token: 'token-3',
          step: 'pay',
          kind: 'subprocess',
          name: 'Pagamento',
          within: [],
          state: 'scope',
          waiting: null,
          resolution: null,
          choices: [],
          multiple: false,
          exceptions: [
            {
              id: 'y',
              name: 'Erro',
              trigger: 'error',
              interrupting: false,
              timeout: null,
            },
          ],
          fields: [
            {
              id: 'f-tipo',
              label: 'Tipo',
              type: 'choice',
              required: true,
              key: 'tipo',
              options: ['A', 'B'],
            },
            {
              id: 'f-motivo',
              label: 'Motivo',
              type: 'text',
              required: false,
              key: 'motivo',
            },
          ],
          initialValues: { 'f-motivo': null },
          role: null,
          times: { dueIn: null, deadline: null, duration: null, until: null },
        },
      ],
      states: {},
      takenExits: [],
      data: {},
      issues: [
        {
          code: 'missing-start',
          step: null,
          nodeId: null,
          answer: null,
          message: 'x',
        },
      ],
    });

    expect(result?.trail).toEqual([
      {
        type: 'step-resolved',
        step: 'a',
        name: 'Pedido',
        by: 'engine',
        exits: [{ id: 'out', name: 'Seguir', condition: null }],
        entries: [],
        note: null,
      },
      {
        type: 'exception-raised',
        step: 'a',
        name: 'Pedido',
        exception: 'x',
        exceptionName: 'Erro',
        interrupting: true,
        byPerson: true,
        note: null,
      },
    ]);
    expect(result?.open[0]).toMatchObject({
      state: 'scope',
      waiting: null,
      resolution: null,
      initialValues: {},
      fields: [
        { id: 'f-tipo', type: 'choice', options: ['A', 'B'], key: 'tipo' },
        { id: 'f-motivo', type: 'text', key: 'motivo' },
      ],
    });
    expect(result?.issues[0]).toMatchObject({
      step: null,
      nodeId: null,
      answer: null,
    });
  });

  it('lê o desfecho da simulação concluída', () => {
    const result = readWith({ status: 'completed', outcome: COMPLETED });

    expect(result?.status).toBe('completed');
    expect(result?.outcome).toEqual(COMPLETED);
  });

  it('aceita a resposta sem trilha, etapas, diagrama e problemas', () => {
    const result = toSimulationResult({ status: 'not-started', applied: 0 });

    expect(result).toEqual({
      status: 'not-started',
      outcome: null,
      applied: 0,
      trail: [],
      open: [],
      states: new Map(),
      takenExits: new Set(),
      progress: new Map(),
      issues: [],
      correlations: [],
    });
  });

  it('lê a passagem pelo Laço e o andamento dos Laços, deixando de fora o andamento fora do formato', () => {
    const result = readWith({
      trail: [
        {
          type: 'loop-passed',
          step: 'again',
          name: 'De novo?',
          pass: 2,
          maxPasses: 3,
          exhausted: false,
        },
        {
          type: 'loop-passed',
          step: 'again',
          pass: 4,
          maxPasses: 3,
          exhausted: true,
        },
      ],
      progress: {
        again: { done: 2, total: 3 },
        broken: { done: -1, total: 3 },
        zero: { done: 0, total: 0 },
      },
    });

    expect(result?.trail).toEqual([
      {
        type: 'loop-passed',
        step: 'again',
        name: 'De novo?',
        pass: 2,
        maxPasses: 3,
        exhausted: false,
      },
      {
        type: 'loop-passed',
        step: 'again',
        name: 'again',
        pass: 4,
        maxPasses: 3,
        exhausted: true,
      },
    ]);
    expect(result?.progress).toEqual(
      new Map([['again', { done: 2, total: 3 }]]),
    );
  });

  it('lê a parada do ciclo que passou do máximo de voltas', () => {
    const result = readWith({
      trail: [
        {
          type: 'cycle-stopped',
          step: 'back',
          name: 'Voltar',
          token: 't-1',
          maxPasses: 100,
        },
      ],
    });

    expect(result?.trail).toEqual([
      { type: 'cycle-stopped', step: 'back', name: 'Voltar', maxPasses: 100 },
    ]);
  });

  it('deixa de fora o efeito de um tipo que o painel não conhece e o estado de diagrama desconhecido', () => {
    const result = readWith({
      trail: [{ type: 'novo-efeito', step: 'a' }, { type: 'process-started' }],
      states: { a: 'done', b: 'em-pausa' },
    });

    expect(result?.trail).toEqual([{ type: 'process-started' }]);
    expect(result?.states).toEqual(new Map([['a', 'done']]));
  });

  it('usa o endereço quando o nome falta e o id da exceção quando o nome dela falta', () => {
    const result = readWith({
      trail: [
        {
          type: 'exception-raised',
          step: 'pay/x',
          exception: 'erro',
          interrupting: true,
        },
      ],
      open: [
        {
          token: 't',
          step: 'pay/x',
          kind: 'task',
          state: 'pending',
          waiting: 'person',
          resolution: 'complete',
          exceptions: [{ id: 'erro' }],
        },
      ],
    });

    expect(result?.trail).toEqual([
      {
        type: 'exception-raised',
        step: 'pay/x',
        name: 'pay/x',
        exception: 'erro',
        exceptionName: 'erro',
        interrupting: true,
        byPerson: false,
        note: null,
      },
    ]);
    expect(result?.open[0]).toMatchObject({
      name: 'pay/x',
      multiple: false,
      choices: [],
      fields: [],
      initialValues: {},
      exceptions: [
        { id: 'erro', name: 'erro', trigger: 'error', interrupting: false },
      ],
      times: { dueIn: null, deadline: null, duration: null, until: null },
    });
  });

  it('lê a ficha que espera numa junção sem o que ela espera', () => {
    const result = readWith({
      open: [
        { token: 't', step: 'j', kind: 'parallel-join', state: 'waiting' },
      ],
    });

    expect(result?.open[0]).toMatchObject({
      state: 'waiting',
      waiting: null,
      resolution: null,
    });
  });

  it('lê o item do "para cada" de cada ficha aberta e deixa de fora o item fora do formato', () => {
    const item = {
      token: 't-1',
      step: 'conferir',
      kind: 'for-each',
      state: 'pending',
      waiting: 'activity',
      resolution: 'complete',
    };
    const result = readWith({
      open: [
        { ...item, item: { index: 2, value: '2026-12-15' } },
        { ...item, token: 't-2', item: { index: 1.5, value: 'x' } },
        { ...item, token: 't-3', item: null },
      ],
    });

    expect(result?.open.map((open) => open.item)).toEqual([
      { index: 2, value: '2026-12-15' },
      undefined,
      undefined,
    ]);
    expect(result?.open[0]?.waiting).toBe('activity');
  });

  it.each([
    ['sem status conhecido', { status: 'pausada' }],
    ['sem a contagem de respostas', { applied: -1 }],
    ['com a trilha que não é lista', { trail: 'x' }],
    ['com um efeito que não é objeto', { trail: ['x'] }],
    [
      'com um efeito conhecido fora do formato',
      { trail: [{ type: 'step-opened', step: 'a' }] },
    ],
    ['com uma etapa aberta fora do formato', { open: [{ token: 't' }] }],
    ['com uma saída percorrida que não é texto', { takenExits: [1] }],
    ['com um problema sem mensagem', { issues: [{ code: 'x' }] }],
  ])('recusa a resposta %s', (_case, changes) => {
    expect(readWith(changes)).toBeNull();
  });

  it.each([
    [
      'step-opened sem espera',
      { type: 'step-opened', step: 'a', token: 't', kind: 'task' },
    ],
    ['step-resolved sem quem resolveu', { type: 'step-resolved', step: 'a' }],
    [
      'step-resolved com saída sem id',
      { type: 'step-resolved', step: 'a', by: 'person', exits: [{}] },
    ],
    [
      'step-resolved com valor sem texto',
      {
        type: 'step-resolved',
        step: 'a',
        by: 'person',
        entries: [{ label: 'x' }],
      },
    ],
    ['decision-taken sem etapa', { type: 'decision-taken' }],
    [
      'decision-left-to-person sem motivo',
      { type: 'decision-left-to-person', step: 'a' },
    ],
    ['exception-raised sem exceção', { type: 'exception-raised', step: 'a' }],
    ['subprocess-entered sem etapa', { type: 'subprocess-entered' }],
    ['subprocess-finished sem etapa', { type: 'subprocess-finished' }],
    ['milestone-reached sem marco', { type: 'milestone-reached', step: 'a' }],
    [
      'loop-passed sem a passagem',
      { type: 'loop-passed', step: 'a', maxPasses: 3 },
    ],
    ['cycle-stopped sem o máximo', { type: 'cycle-stopped', step: 'a' }],
    ['path-ended sem desfecho', { type: 'path-ended', step: 'a' }],
    ['process-finished sem desfecho', { type: 'process-finished' }],
    [
      'node-problem sem mensagem',
      { type: 'node-problem', step: 'a', code: 'x' },
    ],
  ])('recusa a resposta com %s', (_case, effect) => {
    expect(readWith({ trail: [effect] })).toBeNull();
  });

  it('lê o valor de cada chave de correlação e as que ficaram sem um', () => {
    const correlations = [
      { key: 'k-1', step: null, values: { 'p-1': 7 }, failed: [] },
      { key: 'k-2', step: 'sub', values: {}, failed: ['Código da loja'] },
    ];

    expect(readWith({ correlations })?.correlations).toEqual(correlations);
    expect(readWith({ correlations: [{ key: 'k-1' }] })?.correlations).toEqual([
      { key: 'k-1', step: null, values: {}, failed: [] },
    ]);
    expect(readWith({})?.correlations).toEqual([]);
  });

  it.each([
    ['sem o id', {}],
    ['com a propriedade sem nome', { key: 'k-1', failed: [1] }],
    ['que não é um objeto', 'x'],
  ])('recusa a resposta com a chave %s', (_case, correlation) => {
    expect(readWith({ correlations: [correlation] })).toBeNull();
  });

  function candidatesWith(...candidates: readonly unknown[]) {
    return readWith({ open: [{ ...OPEN_APPROVAL, candidates }] })?.open[0]
      ?.candidates;
  }

  it('lê o candidato fixo, o responsável do cartão e o que a regra perguntaria', () => {
    expect(
      candidatesWith(
        { kind: 'role', id: 'r-1' },
        { kind: 'card-assignee', id: null },
        {
          kind: 'position',
          id: 'g-1',
          lookup: {
            expression: null,
            values: ['g-1'],
            sameUnitAs: 'p-1',
            problem: null,
          },
        },
        {
          kind: 'person',
          id: null,
          lookup: {
            expression: 'etapas.x.y',
            values: [],
            sameUnitAs: null,
            problem: 'expression_failed',
          },
        },
      ),
    ).toEqual([
      { kind: 'role', id: 'r-1' },
      { kind: 'card-assignee', id: null },
      {
        kind: 'position',
        lookup: { values: ['g-1'], sameUnitAs: 'p-1', problem: null },
      },
      {
        kind: 'person',
        lookup: {
          values: [],
          sameUnitAs: null,
          problem: 'expression_failed',
        },
      },
    ]);
  });

  it.each([
    'fora do formato',
    { kind: 'anyone', lookup: { values: [] } },
    { kind: 'group', lookup: 'texto' },
    { kind: 'group', lookup: { values: [1] } },
  ])('deixa os candidatos de fora quando um não se entende', (candidate) => {
    expect(candidatesWith(candidate)).toBeUndefined();
  });

  it('recusa o que não é um objeto', () => {
    expect(toSimulationResult(null)).toBeNull();
    expect(toSimulationResult('x')).toBeNull();
  });
});
