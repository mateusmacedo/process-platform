/** A notação, os textos e os detalhes dos eventos: o gatilho, o erro, a escalação, o sinal e a mensagem. */
import { nodeDetail } from '../nodes/node-details';
import { notationOf } from './block-notation';
import type { BlockData } from './blocks';
import type { EventTriggerType } from './declarations';
import {
  EVENT_DECLARATIONS,
  SAMPLE_DECLARATIONS,
} from './declarations-test-kit';
import { exceptionTriggerText } from './exceptions';
import { nodeNotation } from './node-notation';
import { block } from './test-graph';

interface NotationForParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
}

function notationFor({ type, data = {} }: NotationForParams) {
  return nodeNotation(block({ id: 'node', type, data }));
}

const ERRORS = {
  eventDefinitions: [
    { id: 'd-1', type: 'error' as const, errorRef: 'e-pedido' },
    { id: 'd-2', type: 'error' as const, errorRef: 'e-estoque' },
  ],
};
const ONE = { eventDefinitions: [ERRORS.eventDefinitions[0]] };
const TIMED = {
  eventDefinitions: [
    { id: 'd-1', type: 'timer' as const, timeDuration: 'P2D' },
  ],
};

describe('notação dos eventos de erro', () => {
  it('desenha o erro, ou o múltiplo com mais de uma definição', () => {
    const end = (data: typeof ONE) =>
      nodeNotation(block({ id: 'f', type: 'end', data }));
    const boundary = (data: typeof ONE) =>
      nodeNotation(block({ id: 'b', type: 'exception', data }));

    expect(end(ONE)).toMatchObject({ marker: 'error-throw' });
    expect(boundary(ONE)).toMatchObject({ marker: 'error' });
    expect(end(ERRORS)).toMatchObject({ marker: 'multiple-throw' });
    expect(boundary(ERRORS)).toMatchObject({ marker: 'multiple' });
  });

  it('diz os erros capturados na legenda da borda', () => {
    const text = exceptionTriggerText({
      data: { ...ERRORS, label: 'b' },
      declarations: SAMPLE_DECLARATIONS,
    });

    expect(text).toBe('Erro: Pedido inválido, Sem estoque');
  });

  it('diz os erros que o Fim lança, com o desfecho quando há', () => {
    const lone = nodeDetail({
      ...block({ id: 'f', type: 'end', data: ONE }),
      declarations: SAMPLE_DECLARATIONS,
    });
    const withOutcome = nodeDetail({
      ...block({
        id: 'f',
        type: 'end',
        data: { ...ERRORS, outcome: 'completed' },
      }),
      declarations: SAMPLE_DECLARATIONS,
    });

    expect(lone).toBe('Lança: Pedido inválido');
    expect(withOutcome).toContain(' · Lança: Pedido inválido, Sem estoque');
  });
});

describe('notação do início e da borda pelo gatilho', () => {
  it('desenha o Início manual sem marcador', () => {
    expect(notationFor({ type: 'start' })).toEqual(notationOf('start'));
    expect(notationFor({ type: 'start', data: { trigger: 'manual' } })).toEqual(
      notationOf('start'),
    );
  });

  it('marca o Início pelo gatilho de mensagem ou de agendamento', () => {
    expect(
      notationFor({ type: 'start', data: { trigger: 'message' } }),
    ).toMatchObject({
      shape: 'start-event',
      marker: 'message',
      bpmnName: 'Evento de início por mensagem',
    });
    expect(
      notationFor({ type: 'start', data: { trigger: 'schedule' } }),
    ).toMatchObject({
      shape: 'start-event',
      marker: 'timer',
      bpmnName: 'Evento de início por timer',
    });
  });

  it('marca o Início pela definição de evento, contida ou reutilizável', () => {
    const start = (data: Partial<BlockData>) =>
      nodeNotation(
        block({ id: 'node', type: 'start', data }),
        EVENT_DECLARATIONS,
      );

    expect(
      start({ eventDefinitions: [{ id: 'd', type: 'timer' }] }),
    ).toMatchObject({
      marker: 'timer',
      bpmnName: 'Evento de início por timer',
    });
    expect(start({ eventDefinitionRefs: ['r-pago'] })).toMatchObject({
      marker: 'signal',
      bpmnName: 'Evento de início por sinal',
    });
    expect(
      start({
        eventDefinitions: [
          { id: 'd-1', type: 'signal' },
          { id: 'd-2', type: 'message' },
        ],
      }),
    ).toMatchObject({
      marker: 'multiple',
      bpmnName: 'Evento de início múltiplo',
    });
  });

  it('marca a borda por erro ou por tempo', () => {
    expect(notationFor({ type: 'exception' })).toEqual(notationOf('exception'));
    expect(
      notationFor({ type: 'exception', data: { exceptionTrigger: 'error' } }),
    ).toMatchObject({ marker: 'error', interrupting: true });
    expect(notationFor({ type: 'exception', data: TIMED })).toMatchObject({
      shape: 'boundary-event',
      marker: 'timer',
      bpmnName: 'Evento de borda de timer',
      interrupting: true,
    });
  });

  it.each([
    ['erro', { exceptionTrigger: 'error' } as const],
    ['tempo', TIMED],
  ])('marca a borda por %s que não interrompe a atividade', (_name, data) => {
    const notation = notationFor({
      type: 'exception',
      data: { ...data, interrupting: false },
    });

    expect(notation.interrupting).toBe(false);
  });

  it('trata como adaptação só a borda por erro que não interrompe, que o BPMN não tem', () => {
    const open = { interrupting: false } as const;

    expect(
      notationFor({
        type: 'exception',
        data: { exceptionTrigger: 'error', ...open },
      }).adapted,
    ).toBe(true);
    expect(
      notationFor({ type: 'exception', data: { ...TIMED, ...open } }).adapted,
    ).toBeFalsy();
    expect(
      notationFor({ type: 'exception', data: { exceptionTrigger: 'error' } })
        .adapted,
    ).toBe(false);
  });
});

describe('notação dos eventos de escalação, de sinal e de mensagem', () => {
  const contained = (...types: readonly EventTriggerType[]) =>
    types.map((type, index) => ({ id: `d-${index}`, type }));

  it.each([
    ['end', ['escalation'], 'escalation-throw', 'Evento de fim de escalação'],
    ['end', ['signal'], 'signal-throw', 'Evento de fim de sinal'],
    ['end', ['message'], 'message-throw', 'Evento de fim de mensagem'],
    ['end', ['signal', 'signal'], 'multiple-throw', 'Evento de fim múltiplo'],
    [
      'throw-event',
      ['message'],
      'message-throw',
      'Evento intermediário de lançamento de mensagem',
    ],
    ['exception', ['message'], 'message', 'Evento de borda de mensagem'],
    [
      'wait-event',
      ['message'],
      'message',
      'Evento intermediário de captura de mensagem',
    ],
    [
      'wait-event',
      ['message', 'signal'],
      'multiple',
      'Evento intermediário de captura múltiplo',
    ],
    [
      'throw-event',
      ['escalation'],
      'escalation-throw',
      'Evento intermediário de lançamento de escalação',
    ],
    [
      'throw-event',
      ['signal', 'escalation'],
      'multiple-throw',
      'Evento intermediário de lançamento múltiplo',
    ],
    ['throw-event', [], 'none', 'Evento intermediário de lançamento'],
    ['exception', ['escalation'], 'escalation', 'Evento de borda de escalação'],
    ['exception', ['signal'], 'signal', 'Evento de borda de sinal'],
    ['exception', ['timer', 'message'], 'multiple', 'Evento de borda múltiplo'],
    ['throw-event', ['timer'], 'none', 'Evento intermediário de lançamento'],
    [
      'wait-event',
      ['signal'],
      'signal',
      'Evento intermediário de captura de sinal',
    ],
    [
      'wait-event',
      ['timer'],
      'timer',
      'Evento intermediário de captura de timer',
    ],
    ['end', ['error'], 'error-throw', 'Evento de fim de erro'],
    ['end', ['terminate'], 'terminate', 'Evento de fim de término'],
    [
      'end',
      ['message', 'terminate'],
      'multiple-throw',
      'Evento de fim múltiplo',
    ],
    [
      'throw-event',
      ['terminate'],
      'none',
      'Evento intermediário de lançamento',
    ],
    [
      'wait-event',
      ['signal', 'signal'],
      'multiple',
      'Evento intermediário de captura múltiplo',
    ],
  ] as const)('%s com %j', (type, types, marker, bpmnName) => {
    const notation = nodeNotation({
      type,
      data: { label: 'Evento', eventDefinitions: contained(...types) },
    });

    expect(notation).toMatchObject({ marker, bpmnName });
  });

  it('lê nas declarações o tipo da definição reutilizável que a espera usa', () => {
    const data = { label: 'Espera', eventDefinitionRefs: ['r-pedido'] };
    const notation = nodeNotation(
      { type: 'wait-event', data },
      EVENT_DECLARATIONS,
    );

    expect(notation.marker).toBe('message');
  });

  it('marca como adaptação só a espera com prazo, que o evento do BPMN não tem', () => {
    const eventDefinitions = contained('message');
    const deadline = { amount: 2, unit: 'days' } as const;
    const limited = notationFor({
      type: 'wait-event',
      data: { eventDefinitions, deadline },
    });

    expect(limited).toMatchObject({ marker: 'message', adapted: true });
    expect(
      notationFor({ type: 'wait-event', data: { deadline } }).adapted,
    ).toBe(true);
    expect(
      notationFor({ type: 'wait-event', data: { eventDefinitions } }).adapted,
    ).toBe(false);
  });

  it('aceita a borda de sinal sem interromper, sem marcar adaptação', () => {
    const notation = nodeNotation({
      type: 'exception',
      data: {
        label: 'Pago',
        interrupting: false,
        eventDefinitions: contained('signal'),
      },
    });

    expect(notation.interrupting).toBe(false);
    expect(notation.adapted).toBeFalsy();
  });
});
