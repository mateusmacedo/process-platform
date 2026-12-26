import { sanitizeBlockData } from './draft-fields';
import { LEGACY_MESSAGING_APP_CHANNEL, legacyDuration } from './draft-legacy';

describe('legacyDuration', () => {
  it('converte o texto livre reconhecível da versão 1', () => {
    expect(legacyDuration('48 horas')).toEqual({ amount: 48, unit: 'hours' });
    expect(legacyDuration('2 dias')).toEqual({ amount: 2, unit: 'days' });
    expect(legacyDuration('30 min')).toEqual({ amount: 30, unit: 'minutes' });
    expect(legacyDuration('1 semana')).toEqual({ amount: 1, unit: 'weeks' });
  });

  it('não adivinha o que não reconhece', () => {
    expect(legacyDuration('amanhã')).toBeUndefined();
    expect(legacyDuration('0 horas')).toBeUndefined();
    expect(legacyDuration('2 anos')).toBeUndefined();
  });
});

describe('sanitizeBlockData: objeto de dados', () => {
  it('mantém a lista e o item, e conta o ajuste do que não serve', () => {
    const data = { label: 'Pedido', collection: true, itemRef: 'pedido' };

    expect(sanitizeBlockData({ label: 'Pedido', raw: data })).toEqual({
      data,
      adjusted: 0,
    });
    expect(
      sanitizeBlockData({
        label: 'Pedido',
        raw: { label: 'Pedido', collection: 'sim', itemRef: 7 },
      }),
    ).toEqual({ data: { label: 'Pedido' }, adjusted: 2 });
  });
});

describe('sanitizeBlockData', () => {
  it('mantém os dados válidos sem contar ajuste', () => {
    const result = sanitizeBlockData({
      label: 'Esperar',
      raw: {
        label: 'Esperar',
        timerMode: 'duration',
        duration: { amount: 2, unit: 'days' },
      },
    });

    expect(result).toEqual({
      data: {
        label: 'Esperar',
        timerMode: 'duration',
        duration: { amount: 2, unit: 'days' },
      },
      adjusted: 0,
    });
  });

  it('converte desfecho, canal e prazos em texto e conta os ajustes', () => {
    const result = sanitizeBlockData({
      label: 'X',
      raw: {
        label: 'X',
        outcome: 'Concluído',
        channel: 'E-mail',
        deadline: '48 horas',
        dueIn: 'quando der',
      },
    });

    expect(result.data).toEqual({
      label: 'X',
      outcome: 'completed',
      channel: 'email',
      deadline: { amount: 48, unit: 'hours' },
    });
    expect(result.adjusted).toBe(4);
  });

  it('guarda um desfecho fora da lista como Outro, com o nome dele', () => {
    const { data } = sanitizeBlockData({
      label: 'Fim',
      raw: { label: 'Fim', outcome: 'Arquivado' },
    });

    expect(data).toMatchObject({ outcome: 'other', outcomeLabel: 'Arquivado' });
  });

  it('tira data, agendamento, opção e ramo padrão inválidos', () => {
    const result = sanitizeBlockData({
      label: 'X',
      raw: {
        label: 'X',
        until: '2026-02-30T09:00',
        schedule: { recurrence: 'weekly', time: '25:00', weekday: 1 },
        trigger: 'sempre',
        branches: [{ id: 'a', label: 'A' }, { label: 'sem id' }],
        defaultBranchId: 'sumiu',
      },
    });

    expect(result.data).toEqual({
      label: 'X',
      branches: [{ id: 'a', label: 'A' }],
    });
    expect(result.adjusted).toBe(5);
  });
});

describe('sanitizeBlockData: data do temporizador', () => {
  it('mantém a data com o deslocamento, que o editor grava', () => {
    const result = sanitizeBlockData({
      label: 'Esperar',
      raw: {
        label: 'Esperar',
        timerMode: 'until',
        until: '2026-12-01T09:00-03:00',
      },
    });

    expect(result.adjusted).toBe(0);
    expect(result.data).toMatchObject({ until: '2026-12-01T09:00-03:00' });
  });

  it('mantém sem deslocamento a data de um rascunho antigo: ela ganha o deslocamento quando a pessoa a altera', () => {
    const result = sanitizeBlockData({
      label: 'Esperar',
      raw: { label: 'Esperar', timerMode: 'until', until: '2026-12-01T09:00' },
    });

    expect(result.adjusted).toBe(0);
    expect(result.data).toMatchObject({ until: '2026-12-01T09:00' });
  });

  it('tira a data com o deslocamento fora do formato', () => {
    const result = sanitizeBlockData({
      label: 'Esperar',
      raw: {
        label: 'Esperar',
        timerMode: 'until',
        until: '2026-12-01T09:00-3',
      },
    });

    expect(result.data).not.toHaveProperty('until');
    expect(result.adjusted).toBe(1);
  });
});

describe('sanitizeBlockData nos tipos errados', () => {
  it('tira texto que não é texto, chave que não é booleana e listas quebradas', () => {
    const result = sanitizeBlockData({
      label: 'X',
      raw: {
        label: 'X',
        description: 42,
        interrupting: 'sim',
        branches: 'Sim, Não',
        channel: 'pombo-correio',
        outcome: '  ',
        duration: '',
      },
    });

    expect(result.data).toEqual({ label: 'X' });
    expect(result.adjusted).toBe(6);
  });

  it('mantém canal, desfecho e escolhas já válidos', () => {
    const result = sanitizeBlockData({
      label: 'X',
      raw: {
        label: 'X',
        channel: 'messaging-app',
        outcome: 'other',
        outcomeLabel: 'Arquivado',
        trigger: 'schedule',
        schedule: { recurrence: 'daily', time: '07:00' },
        exceptionTrigger: 'timeout',
        timerMode: 'until',
        until: '2026-12-01T09:00',
        interrupting: false,
      },
    });

    expect(result.adjusted).toBe(0);
    expect(result.data).toMatchObject({
      channel: 'messaging-app',
      outcome: 'other',
      outcomeLabel: 'Arquivado',
      interrupting: false,
    });
  });

  it('converte o canal antigo, que levava nome de produto, para o aplicativo de mensagens', () => {
    const result = sanitizeBlockData({
      label: 'Avisar',
      raw: { label: 'Avisar', channel: LEGACY_MESSAGING_APP_CHANNEL },
    });

    expect(result.data.channel).toBe('messaging-app');
    expect(result.adjusted).toBe(1);
  });

  it('reconhece o canal escrito por extenso, sem diferença de maiúsculas', () => {
    const result = sanitizeBlockData({
      label: 'Avisar',
      raw: { label: 'Avisar', channel: 'Aplicativo de Mensagens' },
    });

    expect(result.data.channel).toBe('messaging-app');
  });

  it('mantém os campos a preencher, inclusive o que ainda está incompleto', () => {
    const fields = [
      { id: 'amount', label: 'Valor', type: 'number', required: true },
      { id: 'draft', label: '', type: 'choice', required: false, options: [] },
    ];

    const result = sanitizeBlockData({
      label: 'Conferir',
      raw: { label: 'Conferir', fields },
    });

    expect(result.data.fields).toEqual(fields);
    expect(result.adjusted).toBe(0);
  });

  it('tira o campo a preencher que não dá para editar e conta o ajuste', () => {
    const result = sanitizeBlockData({
      label: 'Conferir',
      raw: {
        label: 'Conferir',
        fields: [
          { id: 'amount', label: 'Valor', type: 'number', required: true },
          { id: 'amount', label: 'Repetido', type: 'text', required: false },
          { id: 'odd', label: 'Estranho', type: 'color', required: false },
          'solto',
        ],
      },
    });

    expect(result.data.fields).toEqual([
      { id: 'amount', label: 'Valor', type: 'number', required: true },
    ]);
    expect(result.adjusted).toBe(1);
  });

  it('descarta campos a preencher que não são uma lista', () => {
    const result = sanitizeBlockData({
      label: 'Conferir',
      raw: { label: 'Conferir', fields: 'Valor, Data' },
    });

    expect(result.data.fields).toBeUndefined();
    expect(result.adjusted).toBe(1);
  });
});

describe('sanitizeBlockData: dados entre etapas', () => {
  it('lê a chave, a decisão automática e as entradas e saídas, ainda incompletas', () => {
    const raw = {
      label: 'Análise',
      key: 'analise',
      automatic: true,
      dataInputs: [
        { id: 'i1', key: 'minimo', expression: 'etapas.pedido.valor' },
        { id: 'i2', key: '', expression: '' },
      ],
      dataOutputs: [{ id: 'o1', key: 'passou', expression: 'true' }],
    };

    const { data, adjusted } = sanitizeBlockData({ label: 'Análise', raw });

    expect(data).toEqual(raw);
    expect(adjusted).toBe(0);
  });

  it('descarta o dado sem id, o de id repetido e a lista fora do formato, contando o ajuste', () => {
    const { data, adjusted } = sanitizeBlockData({
      label: 'Análise',
      raw: {
        label: 'Análise',
        key: 12,
        automatic: 'sim',
        dataInputs: [
          { id: 'i1', key: 'minimo', expression: 'a' },
          { id: 'i1', key: 'outro', expression: 'b' },
          { key: 'sem_id', expression: 'c' },
          { id: 'i4', key: 4, expression: 'd' },
          'texto',
        ],
        dataOutputs: 'nada',
      },
    });

    expect(data).toEqual({
      label: 'Análise',
      dataInputs: [{ id: 'i1', key: 'minimo', expression: 'a' }],
    });
    expect(adjusted).toBe(4);
  });

  it('mantém a versão que o subprocesso chama', () => {
    const called = { definitionId: 'p-9', name: 'Cobrança', version: 3 };

    const result = sanitizeBlockData({
      label: 'Cobrar',
      raw: { label: 'Cobrar', called },
    });

    expect(result.data.called).toEqual(called);
    expect(result.adjusted).toBe(0);
  });

  it('descarta a chamada que não tem processo, nome e número de versão', () => {
    const result = sanitizeBlockData({
      label: 'Cobrar',
      raw: {
        label: 'Cobrar',
        called: { definitionId: 'p-9', name: 'Cobrança', version: 0 },
      },
    });

    expect(result.data).toEqual({ label: 'Cobrar' });
    expect(result.adjusted).toBe(1);
  });
});

describe('sanitizeBlockData: responsável', () => {
  function assigneeOf(assignee: unknown) {
    return sanitizeBlockData({ label: 'X', raw: { label: 'X', assignee } });
  }

  it('mantém o papel, a pessoa e o responsável do cartão sem contar ajuste', () => {
    expect(assigneeOf({ kind: 'role', id: 'r-1' })).toEqual({
      data: { label: 'X', assignee: { kind: 'role', id: 'r-1' } },
      adjusted: 0,
    });
    expect(assigneeOf({ kind: 'person', id: 'p-1' }).data.assignee).toEqual({
      kind: 'person',
      id: 'p-1',
    });
    expect(assigneeOf({ kind: 'card-assignee' })).toEqual({
      data: { label: 'X', assignee: { kind: 'card-assignee' } },
      adjusted: 0,
    });
  });

  it('mantém o papel ainda sem a escolha, que a validação do serviço aponta', () => {
    expect(assigneeOf({ kind: 'role' })).toEqual({
      data: { label: 'X', assignee: { kind: 'role' } },
      adjusted: 0,
    });
  });

  it('tira o id que a forma não aceita e conta o ajuste', () => {
    expect(assigneeOf({ kind: 'person', id: '  ' })).toEqual({
      data: { label: 'X', assignee: { kind: 'person' } },
      adjusted: 1,
    });
    expect(assigneeOf({ kind: 'role', id: 7 }).data.assignee).toEqual({
      kind: 'role',
    });
    expect(assigneeOf({ kind: 'card-assignee', id: 'p-1' })).toEqual({
      data: { label: 'X', assignee: { kind: 'card-assignee' } },
      adjusted: 1,
    });
  });

  it('tira a forma desconhecida e o valor que não é objeto, contando o ajuste', () => {
    expect(assigneeOf({ kind: 'group', id: 'g-1' })).toEqual({
      data: { label: 'X' },
      adjusted: 1,
    });
    expect(assigneeOf('Diretoria')).toEqual({
      data: { label: 'X' },
      adjusted: 1,
    });
  });
});

describe('sanitizeBlockData: candidatos', () => {
  function candidatesOf(candidates: unknown) {
    return sanitizeBlockData({ label: 'X', raw: { label: 'X', candidates } });
  }

  it('mantém cada tipo de candidato e o responsável do cartão sem id, na ordem gravada', () => {
    const candidates = [
      { kind: 'person', id: 'p-1' },
      { kind: 'card-assignee' },
      { kind: 'role', id: 'r-1' },
      { kind: 'group', id: 'g-1' },
      { kind: 'position', id: 'g-2' },
      { kind: 'unit', id: 'g-3' },
    ];

    expect(candidatesOf(candidates)).toEqual({
      data: { label: 'X', candidates },
      adjusted: 0,
    });
  });

  it('mantém o candidato por regra, inclusive o que ainda não diz quem é', () => {
    const candidates = [
      { kind: 'person', expression: 'etapas.pedido.comprador' },
      { kind: 'position', id: 'g-2', sameUnitAs: 'execucao.iniciadaPor' },
      { kind: 'position', sameUnitAs: 'execucao.iniciadaPor' },
      { kind: 'group', expression: '' },
    ];

    expect(candidatesOf(candidates)).toEqual({
      data: { label: 'X', candidates },
      adjusted: 0,
    });
  });

  it('mantém a lista vazia, que não publica, sem contar ajuste', () => {
    expect(candidatesOf([])).toEqual({
      data: { label: 'X', candidates: [] },
      adjusted: 0,
    });
  });

  it('tira o candidato que a tela não entende e conta o ajuste', () => {
    expect(
      candidatesOf([
        'Diretoria',
        { kind: 'anyone' },
        { kind: 'role', id: ' ' },
        { kind: 'group', id: 'g-1' },
      ]),
    ).toEqual({
      data: { label: 'X', candidates: [{ kind: 'group', id: 'g-1' }] },
      adjusted: 1,
    });
  });

  it('deixa vazia a lista fora do formato, em vez de abrir a tarefa a qualquer membro', () => {
    expect(candidatesOf('Diretoria')).toEqual({
      data: { label: 'X', candidates: [] },
      adjusted: 1,
    });
  });
});

describe('sanitizeBlockData: vencimento da tarefa', () => {
  function expiryOf(raw: Record<string, unknown>) {
    return sanitizeBlockData({ label: 'X', raw: { label: 'X', ...raw } });
  }

  it.each(['expired-path', 'open-incident', 'reassign'])(
    'mantém a política %s sem contar ajuste',
    (onExpiry) => {
      expect(expiryOf({ onExpiry })).toEqual({
        data: { label: 'X', onExpiry },
        adjusted: 0,
      });
    },
  );

  it('tira a política desconhecida ou fora do formato e conta o ajuste', () => {
    expect(expiryOf({ onExpiry: 'ignore' })).toEqual({
      data: { label: 'X' },
      adjusted: 1,
    });
    expect(expiryOf({ onExpiry: 3 }).adjusted).toBe(1);
    expect(expiryOf({ onExpiry: '' })).toEqual({
      data: { label: 'X' },
      adjusted: 1,
    });
  });

  it('lê o responsável da reatribuição pela mesma regra do responsável da tarefa', () => {
    expect(
      expiryOf({
        onExpiry: 'reassign',
        expiryAssignee: { kind: 'role', id: 'r-1' },
      }),
    ).toEqual({
      data: {
        label: 'X',
        onExpiry: 'reassign',
        expiryAssignee: { kind: 'role', id: 'r-1' },
      },
      adjusted: 0,
    });
    expect(expiryOf({ expiryAssignee: { kind: 'person', id: ' ' } })).toEqual({
      data: { label: 'X', expiryAssignee: { kind: 'person' } },
      adjusted: 1,
    });
    expect(expiryOf({ expiryAssignee: { kind: 'group' } })).toEqual({
      data: { label: 'X' },
      adjusted: 1,
    });
  });

  it('deixa o rascunho antigo, sem os campos novos, como estava', () => {
    expect(expiryOf({ dueIn: { amount: 2, unit: 'days' } })).toEqual({
      data: { label: 'X', dueIn: { amount: 2, unit: 'days' } },
      adjusted: 0,
    });
  });
});

describe('sanitizeBlockData: compensação', () => {
  function compensationOf(raw: Record<string, unknown>) {
    return sanitizeBlockData({ label: 'X', raw: { label: 'X', ...raw } });
  }

  it('mantém o texto da compensação e o responsável, pela mesma regra do responsável da tarefa', () => {
    expect(
      compensationOf({
        compensation: 'Cancelar a reserva.',
        compensationAssignee: { kind: 'role', id: 'r-1' },
      }),
    ).toEqual({
      data: {
        label: 'X',
        compensation: 'Cancelar a reserva.',
        compensationAssignee: { kind: 'role', id: 'r-1' },
      },
      adjusted: 0,
    });
    expect(
      compensationOf({ compensationAssignee: { kind: 'card-assignee' } }).data
        .compensationAssignee,
    ).toEqual({ kind: 'card-assignee' });
  });

  it('tira o texto que não é texto e o responsável de forma desconhecida, contando o ajuste', () => {
    expect(compensationOf({ compensation: 3 })).toEqual({
      data: { label: 'X' },
      adjusted: 1,
    });
    expect(compensationOf({ compensationAssignee: { kind: 'group' } })).toEqual(
      {
        data: { label: 'X' },
        adjusted: 1,
      },
    );
    expect(
      compensationOf({ compensationAssignee: { kind: 'person', id: ' ' } }),
    ).toEqual({
      data: { label: 'X', compensationAssignee: { kind: 'person' } },
      adjusted: 1,
    });
  });

  it('deixa o rascunho antigo, sem os campos, como estava', () => {
    expect(compensationOf({})).toEqual({ data: { label: 'X' }, adjusted: 0 });
  });
});

describe('sanitizeBlockData: propagação do cancelamento', () => {
  function propagationOf(value: unknown) {
    return sanitizeBlockData({
      label: 'X',
      raw: { label: 'X', cancelPropagation: value },
    });
  }

  it.each(['cancel', 'let-finish'])('mantém %s sem contar ajuste', (value) => {
    expect(propagationOf(value)).toEqual({
      data: { label: 'X', cancelPropagation: value },
      adjusted: 0,
    });
  });

  it('tira o valor desconhecido ou fora do formato e conta o ajuste', () => {
    expect(propagationOf('abandon')).toEqual({
      data: { label: 'X' },
      adjusted: 1,
    });
    expect(propagationOf(true).adjusted).toBe(1);
    expect(propagationOf('')).toEqual({ data: { label: 'X' }, adjusted: 1 });
  });

  it('deixa o rascunho antigo, sem o campo, como estava', () => {
    expect(sanitizeBlockData({ label: 'X', raw: { label: 'X' } })).toEqual({
      data: { label: 'X' },
      adjusted: 0,
    });
  });
});

describe('sanitizeBlockData: máximo de passagens do Laço', () => {
  it('mantém o número, mesmo fora de 1 a 100, para a validação apontar', () => {
    expect(
      sanitizeBlockData({
        label: 'Laço',
        raw: { label: 'Laço', maxPasses: 3 },
      }),
    ).toEqual({ data: { label: 'Laço', maxPasses: 3 }, adjusted: 0 });
    expect(
      sanitizeBlockData({
        label: 'Laço',
        raw: { label: 'Laço', maxPasses: 250 },
      }).data.maxPasses,
    ).toBe(250);
  });

  it('tira o máximo em texto, que o processo recusaria, e conta o ajuste', () => {
    expect(
      sanitizeBlockData({
        label: 'Laço',
        raw: { label: 'Laço', maxPasses: '3' },
      }),
    ).toEqual({ data: { label: 'Laço' }, adjusted: 1 });
  });
});

describe('sanitizeBlockData: lista e teto do "para cada"', () => {
  it('mantém a lista de origem e o teto, mesmo fora de 1 a 100, para a validação apontar', () => {
    expect(
      sanitizeBlockData({
        label: 'Conferir',
        raw: {
          label: 'Conferir',
          source: 'etapas.pedido.itens',
          maxConcurrency: 101,
        },
      }),
    ).toEqual({
      data: {
        label: 'Conferir',
        source: 'etapas.pedido.itens',
        maxConcurrency: 101,
      },
      adjusted: 0,
    });
  });

  it('tira o teto em texto e a lista que não é texto, e conta os ajustes', () => {
    expect(
      sanitizeBlockData({
        label: 'Conferir',
        raw: { label: 'Conferir', source: 3, maxConcurrency: '2' },
      }),
    ).toEqual({ data: { label: 'Conferir' }, adjusted: 2 });
  });

  it('mantém o assunto e a prioridade da tarefa como foram escritos', () => {
    const data = {
      label: 'Aprovar',
      subject: String.raw`'Caixa d\'água'`,
      priority: '3',
    };

    expect(sanitizeBlockData({ label: 'Aprovar', raw: data })).toEqual({
      data,
      adjusted: 0,
    });
  });

  it('tira o assunto e a prioridade que não são texto, e conta os ajustes', () => {
    expect(
      sanitizeBlockData({
        label: 'Aprovar',
        raw: { label: 'Aprovar', subject: 7, priority: 3 },
      }),
    ).toEqual({ data: { label: 'Aprovar' }, adjusted: 2 });
  });
});
