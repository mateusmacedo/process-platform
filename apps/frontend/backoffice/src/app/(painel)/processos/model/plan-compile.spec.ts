import { parsePlan } from '@/shared/process/plan-parse';
import { compilePlan } from './plan-compile';
import {
  compiled,
  drawing,
  purchase,
  purchaseStep,
  start,
} from './plan-compile-test-kit';
import { sampleProcess } from './sample-process';
import { block } from './test-graph';

describe('compilePlan', () => {
  it('compila o processo de exemplo do Início ao Fim', () => {
    const plan = compilePlan(drawing(sampleProcess));

    expect(plan).toEqual({
      startId: 'start',
      steps: [
        {
          id: 'start',
          kind: 'start',
          label: 'Início',
          details: [{ label: 'Gatilho', value: 'Manual' }],
          exits: [{ id: 'out', meaning: 'next', to: 'task-1' }],
        },
        {
          id: 'task-1',
          key: 'primeira_etapa',
          kind: 'task',
          label: 'Primeira etapa',
          description: 'Descreva a atividade.',
          exits: [{ id: 'out', meaning: 'next', to: 'end' }],
        },
        {
          id: 'end',
          kind: 'end',
          label: 'Fim',
          exits: [],
          outcome: { kind: 'completed', label: 'Concluído' },
        },
      ],
    });
  });

  it('dá a cada etapa o id do bloco, na ordem do desenho', () => {
    const plan = compilePlan(purchase);

    expect(plan.startId).toBe('start');
    expect(plan.steps.map((step) => step.id)).toEqual([
      'start',
      'review',
      'approved',
      'payment',
      'notify',
      'delivery',
      'cooling',
      'end',
    ]);
  });

  it('gera um roteiro que a leitura do armazenamento devolve igual', () => {
    const plan = compilePlan(purchase);
    const stored: unknown = JSON.parse(JSON.stringify(plan));

    expect(parsePlan(stored)).toEqual(plan);
  });

  it('devolve um roteiro sem etapas quando o desenho não tem Início', () => {
    const document = drawing({ nodes: [block({ id: 'a', type: 'task' })] });

    expect(compilePlan(document)).toEqual({ startId: '', steps: [] });
  });

  it('começa pelo primeiro Início quando o desenho tem mais de um', () => {
    const second = block({ id: 'second', type: 'start' });

    const plan = compilePlan(drawing({ nodes: [start, second] }));

    expect(plan.startId).toBe('start');
    expect(plan.steps.map((step) => step.id)).toEqual(['start', 'second']);
  });

  it('deixa a anotação fora do roteiro', () => {
    expect(compiled(block({ id: 'note', type: 'annotation' }))).toBeUndefined();
  });
});

describe('compilePlan: Início', () => {
  it('assume o gatilho manual quando nenhum foi escolhido', () => {
    const plan = compilePlan(drawing({ nodes: [start] }));

    expect(plan.steps).toEqual([
      {
        id: 'start',
        kind: 'start',
        label: 'start',
        details: [{ label: 'Gatilho', value: 'Manual' }],
        exits: [{ id: 'out', meaning: 'next' }],
      },
    ]);
  });

  it('descreve o agendamento do gatilho por agendamento', () => {
    expect(purchaseStep('start')?.details).toEqual([
      { label: 'Gatilho', value: 'Por agendamento' },
      { label: 'Agendamento', value: 'Todos os dias às 09:00' },
    ]);
  });

  it('leva a mensagem do gatilho por mensagem', () => {
    const data = { trigger: 'message', triggerMessage: 'Pedido' } as const;
    const byMessage = block({ id: 'start', type: 'start', data });

    const plan = compilePlan(drawing({ nodes: [byMessage] }));

    expect(plan.steps[0]?.details).toEqual([
      { label: 'Gatilho', value: 'Por mensagem' },
      { label: 'Mensagem que inicia', value: 'Pedido' },
    ]);
  });

  it('ignora o agendamento incompleto e o dado de outro gatilho', () => {
    const incomplete = block({
      id: 'start',
      type: 'start',
      data: {
        trigger: 'schedule',
        schedule: { recurrence: 'weekly', time: '09:00' },
        triggerMessage: 'Pedido',
      },
    });

    const plan = compilePlan(drawing({ nodes: [incomplete] }));

    expect(plan.steps[0]?.details).toEqual([
      { label: 'Gatilho', value: 'Por agendamento' },
    ]);
  });
});

describe('compilePlan: Fim', () => {
  it.each([
    ['completed', 'Concluído'],
    ['rejected', 'Recusado'],
    ['cancelled', 'Cancelado'],
    ['expired', 'Expirado'],
  ] as const)('dá ao desfecho %s o nome %s', (outcome, label) => {
    const end = block({ id: 'end', type: 'end', data: { outcome } });

    expect(compiled(end)).toEqual({
      id: 'end',
      kind: 'end',
      label: 'end',
      exits: [],
      outcome: { kind: outcome, label },
    });
  });

  it('dá ao desfecho Outro o nome escolhido pelo usuário', () => {
    expect(purchaseStep('end')?.outcome).toEqual({
      kind: 'other',
      label: 'Compra encerrada',
    });
  });

  it('chama de Outro o desfecho Outro que ficou sem nome', () => {
    const data = { outcome: 'other', outcomeLabel: ' ' } as const;

    const step = compiled(block({ id: 'end', type: 'end', data }));

    expect(step?.outcome).toEqual({ kind: 'other', label: 'Outro' });
  });

  it('fica sem desfecho quando nenhum foi escolhido', () => {
    const step = compiled(block({ id: 'end', type: 'end' }));

    expect(step?.outcome).toBeUndefined();
  });
});
