import { parsePlan } from '@/shared/process/plan-parse';
import { compilePlan } from './plan-compile';
import {
  compiled,
  drawing,
  exception,
  fields,
  finance,
  keyedFields,
  purchaseStep,
  start,
  stepOf,
} from './plan-compile-test-kit';
import { block, link } from './test-graph';

describe('compilePlan: atividades', () => {
  it('compila a Etapa com a descrição e os campos a preencher', () => {
    const data = { label: 'Conferir', description: ' Confere. ', fields };

    expect(compiled(block({ id: 'a', type: 'task', data }))).toEqual({
      id: 'a',
      key: 'conferir',
      kind: 'task',
      label: 'Conferir',
      description: 'Confere.',
      fields: keyedFields,
      exits: [{ id: 'out', meaning: 'next' }],
    });
  });

  it('usa o nome do tipo quando o bloco está sem título', () => {
    const untitled = block({ id: 'a', type: 'task', data: { label: ' ' } });

    expect(compiled(untitled)?.label).toBe('Etapa');
  });

  it('trata o bloco de tipo desconhecido como Etapa', () => {
    expect(compiled(block({ id: 'a', type: 'mystery' }))?.kind).toBe('task');
  });

  it('deixa a etapa sem campos quando a lista está vazia', () => {
    const plain = block({ id: 'a', type: 'task', data: { fields: [] } });

    expect(compiled(plain)?.fields).toBeUndefined();
  });

  it('compila a Tarefa humana com papel, instruções, resultado, prazo e campos', () => {
    expect(purchaseStep('review')).toEqual({
      id: 'review',
      key: 'analisar_pedido',
      kind: 'human-task',
      label: 'Analisar pedido',
      description: 'Confere o pedido de compra.',
      role: 'Financeiro',
      instructions: 'Compare com o orçamento.',
      expectedResult: 'Pedido analisado.',
      dueIn: { amount: 2, unit: 'days' },
      fields: keyedFields,
      exits: [{ id: 'out', meaning: 'next', to: 'approved' }],
      events: [
        {
          id: 'late',
          label: 'Análise atrasada',
          trigger: 'timeout',
          interrupting: false,
          timeout: { amount: 3, unit: 'days' },
          to: 'notify',
        },
      ],
    });
  });

  it('descarta o prazo que não é uma duração válida', () => {
    const data = { dueIn: { amount: 0, unit: 'days' } } as const;

    const step = compiled(block({ id: 'a', type: 'human-task', data }));

    expect(step?.dueIn).toBeUndefined();
  });

  it('compila a Aprovação com papel aprovador, instruções, prazo, campos e os dois pareceres', () => {
    const approval = block({
      id: 'ok',
      type: 'approval',
      data: {
        label: 'Aprovar compra',
        description: 'Decide a compra.',
        role: 'Diretoria',
        instructions: ' Confira o orçamento. ',
        expectedResult: 'Não é da aprovação.',
        dueIn: { amount: 1, unit: 'days' },
        fields,
      },
    });
    const done = block({ id: 'done', type: 'task' });
    const refused = block({ id: 'refused', type: 'task' });
    const edges = [
      link({ source: 'ok', target: 'done', sourceHandle: 'approved' }),
      link({ source: 'ok', target: 'refused', sourceHandle: 'rejected' }),
    ];

    const step = stepOf({
      id: 'ok',
      nodes: [approval, done, refused],
      edges,
    });

    expect(step).toEqual({
      id: 'ok',
      key: 'aprovar_compra',
      kind: 'approval',
      label: 'Aprovar compra',
      description: 'Decide a compra.',
      role: 'Diretoria',
      instructions: 'Confira o orçamento.',
      dueIn: { amount: 1, unit: 'days' },
      fields: keyedFields,
      exits: [
        {
          id: 'approved',
          meaning: 'approved',
          label: 'Aprovado',
          to: 'done',
        },
        {
          id: 'rejected',
          meaning: 'rejected',
          label: 'Rejeitado',
          to: 'refused',
        },
      ],
    });
  });

  it('gera um roteiro de Aprovação que a leitura do armazenamento aceita de volta', () => {
    const document = drawing({
      nodes: [
        start,
        block({
          id: 'ok',
          type: 'approval',
          data: { role: 'Diretoria', fields },
        }),
        block({ id: 'done', type: 'end', data: { outcome: 'completed' } }),
        block({ id: 'refused', type: 'end', data: { outcome: 'rejected' } }),
      ],
      edges: [
        link({ source: 'start', target: 'ok' }),
        link({ source: 'ok', target: 'done', sourceHandle: 'approved' }),
        link({ source: 'ok', target: 'refused', sourceHandle: 'rejected' }),
      ],
    });

    const plan = compilePlan(document);
    const stored: unknown = JSON.parse(JSON.stringify(plan));

    expect(parsePlan(stored)).toEqual(plan);
  });

  it('usa a raia como papel aprovador e leva a exceção presa à Aprovação', () => {
    const approval = block({
      id: 'ok',
      type: 'approval',
      data: { laneId: finance.id, dueIn: { amount: 0, unit: 'days' } },
    });
    const late = exception({
      id: 'late',
      parentId: 'ok',
      data: {
        exceptionTrigger: 'timeout',
        timeout: { amount: 2, unit: 'days' },
      },
    });

    const step = stepOf({
      id: 'ok',
      nodes: [approval, late],
      lanes: [finance],
    });

    expect(step).toMatchObject({
      kind: 'approval',
      role: 'Financeiro',
      exits: [
        { id: 'approved', meaning: 'approved' },
        { id: 'rejected', meaning: 'rejected' },
      ],
      events: [{ id: 'late', trigger: 'timeout', interrupting: true }],
    });
    expect(step?.dueIn).toBeUndefined();
    expect(step?.fields).toBeUndefined();
  });

  it('leva ao roteiro só o campo completo, com o nome e as opções limpos', () => {
    const data = {
      fields: [
        { id: 'a', label: ' Valor ', type: 'number', required: true },
        { id: 'b', label: '', type: 'text', required: false },
        { id: 'c', label: 'Motivo', type: 'choice', required: false },
        {
          id: 'd',
          label: 'Origem',
          type: 'choice',
          required: false,
          options: ['Loja', '', ' Site ', 'Loja'],
        },
      ],
    } as const;

    const step = compiled(block({ id: 'a', type: 'task', data }));

    expect(step?.fields).toEqual([
      {
        id: 'a',
        label: 'Valor',
        type: 'number',
        required: true,
        key: 'valor',
      },
      {
        id: 'd',
        key: 'origem',
        label: 'Origem',
        type: 'choice',
        required: false,
        options: ['Loja', 'Site'],
      },
    ]);
  });

  it('lista só os dados preenchidos da Tarefa automatizada', () => {
    const data = { system: 'ERP', operation: ' ', inputs: 'Pedido' };

    const step = compiled(block({ id: 'a', type: 'automated-task', data }));

    expect(step?.details).toEqual([
      { label: 'Sistema', value: 'ERP' },
      { label: 'Entradas', value: 'Pedido' },
    ]);
  });

  it('deixa a etapa sem dados quando nenhum foi preenchido', () => {
    const step = compiled(block({ id: 'a', type: 'automated-task' }));

    expect(step?.details).toBeUndefined();
  });

  it('dá o nome do canal nos dados de Enviar mensagem', () => {
    expect(purchaseStep('notify')?.details).toEqual([
      { label: 'Destinatário', value: 'Solicitante' },
      { label: 'Canal', value: 'E-mail' },
      { label: 'Conteúdo ou modelo', value: 'Recusa' },
    ]);
  });

  it('omite o canal da mensagem que ainda não tem um', () => {
    const data = { recipient: 'Solicitante' };

    const step = compiled(block({ id: 'a', type: 'send-message', data }));

    expect(step?.details).toEqual([
      { label: 'Destinatário', value: 'Solicitante' },
    ]);
  });
});

describe('compilePlan: Aguardar evento', () => {
  it('sem prazo, só tem a saída de evento recebido', () => {
    const data = { eventName: 'Entrega' };

    expect(compiled(block({ id: 'a', type: 'wait-event', data }))).toEqual({
      id: 'a',
      key: 'a',
      kind: 'wait-event',
      label: 'a',
      details: [{ label: 'Evento aguardado', value: 'Entrega' }],
      exits: [
        { id: 'received', meaning: 'received', label: 'Evento recebido' },
      ],
    });
  });

  it('com prazo, ganha a saída de prazo expirado', () => {
    const received = { id: 'received', meaning: 'received', to: 'cooling' };
    const expired = { id: 'expired', meaning: 'expired', to: 'end' };

    expect(purchaseStep('delivery')).toMatchObject({
      deadline: { amount: 2, unit: 'weeks' },
      exits: [
        { ...received, label: 'Evento recebido' },
        { ...expired, label: 'Prazo expirado' },
      ],
    });
  });
});

describe('compilePlan: Temporizador', () => {
  it('espera a duração quando o modo é por duração', () => {
    const duration = { amount: 4, unit: 'hours' } as const;
    const data = { duration, until: '2026-12-01T09:00' };

    expect(compiled(block({ id: 'a', type: 'timer', data }))).toEqual({
      id: 'a',
      kind: 'timer',
      label: 'a',
      duration,
      exits: [{ id: 'out', meaning: 'next' }],
    });
  });

  it('espera até a data e o horário quando o modo é esse', () => {
    expect(purchaseStep('cooling')).toEqual({
      id: 'cooling',
      kind: 'timer',
      label: 'cooling',
      until: '2026-12-01T09:00',
      exits: [{ id: 'out', meaning: 'next', to: 'end' }],
    });
  });

  it('descarta a data e o horário fora do formato', () => {
    const data = { timerMode: 'until', until: 'amanhã' } as const;

    const step = compiled(block({ id: 'a', type: 'timer', data }));

    expect(step?.until).toBeUndefined();
  });
});
