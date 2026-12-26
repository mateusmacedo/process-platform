import type { BlockData } from '../model/blocks';
import {
  EMPTY_DECLARATIONS,
  type EventDefinition,
  type TimerEventDefinition,
} from '../model/declarations';
import { EVENT_DECLARATIONS } from '../model/declarations-test-kit';
import { block } from '../model/test-graph';
import { nodeDetail } from './node-details';

afterEach(() => {
  vi.restoreAllMocks();
});

function timed(times: Omit<TimerEventDefinition, 'id' | 'type'>) {
  const definition = { id: 'd', type: 'timer' as const, ...times };
  return { label: 'A', eventDefinitions: [definition] };
}

describe('nodeDetail: Início', () => {
  const start = (data: Partial<BlockData>) =>
    nodeDetail({
      type: 'start',
      data: { label: 'Início', ...data },
      declarations: EVENT_DECLARATIONS,
    });

  it('diz quando o processo começa sozinho, no relógio do fuso escrito', () => {
    expect(
      start(
        timed({
          timeDate: '2027-01-31T18:00',
          timeZone: 'America/Sao_Paulo',
        }),
      ),
    ).toBe('Começa em 31/01/2027 às 18:00 (America/Sao_Paulo)');
    expect(
      start(
        timed({ timeCycle: 'R/2027-01-31T09:00/P1M', timeZone: 'Asia/Tokyo' }),
      ),
    ).toBe('Começa a cada 1 mês, a partir de 31/01/2027 às 09:00 (Asia/Tokyo)');
  });

  it('fica vazio sem gatilho e com o tempo que o Início não aceita', () => {
    expect(start({ trigger: 'manual' })).toBe('');
    expect(start(timed({ timeDuration: 'P1D' }))).toBe('');
  });

  it('diz o sinal ou a mensagem que o começa, e todos quando são muitos', () => {
    const signal = { id: 's', type: 'signal', signalRef: 's-pago' } as const;
    const message = {
      id: 'm',
      type: 'message',
      messageRef: 'm-pedido',
    } as const;

    expect(start({ eventDefinitions: [signal] })).toBe(
      'Ao receber: pedido-pago',
    );
    expect(start({ eventDefinitions: [message] })).toBe(
      'Ao receber: pedido.recebido',
    );
    expect(start({ eventDefinitions: [signal, message] })).toBe(
      'Sinal: pedido-pago; Mensagem: pedido.recebido',
    );
  });

  it('avisa que o gatilho do formato antigo não começa o processo', () => {
    expect(
      start({
        trigger: 'schedule',
        schedule: { recurrence: 'daily', time: '07:00' },
      }),
    ).toBe('Todos os dias às 07:00 (não começa sozinho)');
    expect(start({ trigger: 'message', triggerMessage: 'Pedido' })).toBe(
      'Ao receber: Pedido (não começa sozinho)',
    );
  });
});

describe('nodeDetail', () => {
  it('mostra o campo principal de cada tipo', () => {
    expect(
      nodeDetail({
        type: 'human-task',
        data: { label: 'A', role: 'Jurídico' },
      }),
    ).toBe('Papel: Jurídico');
    expect(
      nodeDetail({
        type: 'approval',
        data: { label: 'A', role: 'Diretoria' },
      }),
    ).toBe('Aprovador: Diretoria');
    expect(
      nodeDetail({
        type: 'script-task',
        data: {
          label: 'A',
          description: 'Soma os itens',
          fields: [
            { id: 'f-1', label: 'Total', type: 'number', required: false },
            { id: 'f-2', label: '', type: 'text', required: false },
          ],
        },
      }),
    ).toBe('Calcula: Total, Campo 2');
    expect(
      nodeDetail({
        type: 'script-task',
        data: { label: 'A', description: 'Soma os itens' },
      }),
    ).toBe('Soma os itens');
    expect(
      nodeDetail({
        type: 'wait-event',
        data: { label: 'A', deadline: { amount: 48, unit: 'hours' } },
      }),
    ).toBe('Prazo: 48 horas');
    expect(
      nodeDetail({
        type: 'timer',
        data: timed({ timeDuration: 'P2D' }),
      }),
    ).toBe('Espera 2 dias');
    expect(
      nodeDetail({ type: 'end', data: { label: 'Fim', outcome: 'rejected' } }),
    ).toBe('Recusado');
    expect(
      nodeDetail({ type: 'task', data: { label: 'A', description: 'Texto' } }),
    ).toBe('Texto');
  });

  it('mostra a data do temporizador no fuso do navegador, mesmo gravada com outro deslocamento', () => {
    vi.spyOn(Date.prototype, 'getTimezoneOffset').mockReturnValue(180);

    expect(
      nodeDetail({
        type: 'timer',
        data: timed({ timeDate: '2026-12-01T12:00+00:00' }),
      }),
    ).toBe('Até 01/12/2026 às 09:00');
  });

  it.each([
    [{ timeDuration: 'etapas.pedido.prazo' }, 'Espera etapas.pedido.prazo'],
    [{ timeDate: 'etapas.pedido.data' }, 'Até etapas.pedido.data'],
    [{ timeCycle: 'R3/P1D' }, 'Espera a próxima vez: a cada 1 dia, 3 vezes'],
    [{ timeDuration: ' ' }, ''],
    [{}, ''],
  ])('diz o que a espera por tempo aguarda: %j', (time, text) => {
    expect(nodeDetail({ type: 'timer', data: timed(time) })).toBe(text);
  });

  it('acha o tempo reutilizável nas definições do processo', () => {
    expect(
      nodeDetail({
        type: 'timer',
        data: { label: 'A', eventDefinitionRefs: ['r'] },
        declarations: {
          ...EMPTY_DECLARATIONS,
          eventDefinitions: [{ id: 'r', type: 'timer', timeDuration: 'PT4H' }],
        },
      }),
    ).toBe('Espera 4 horas');
  });

  it('fica vazio quando o campo não foi preenchido', () => {
    expect(nodeDetail({ type: 'automated-task', data: { label: 'A' } })).toBe(
      '',
    );
    expect(nodeDetail({ type: 'timer', data: { label: 'A' } })).toBe('');
    expect(nodeDetail({ type: 'approval', data: { label: 'A' } })).toBe('');
  });
});

describe('nodeDetail: mensagem', () => {
  const data = { label: 'Pedido', messageRef: 'm-pedido' };
  const declarations = EVENT_DECLARATIONS;

  it.each([
    ['send-message', 'Envia: pedido.recebido'],
    ['receive-task', 'Espera: pedido.recebido'],
  ])('diz a mensagem da tarefa %s', (type, text) => {
    expect(nodeDetail({ type, data, declarations })).toBe(text);
  });

  it('não inventa o nome sem as definições do processo nem sem a escolha', () => {
    expect(nodeDetail({ type: 'receive-task', data })).toBe('');
    expect(
      nodeDetail({ type: 'send-message', data: { label: 'A' }, declarations }),
    ).toBe('');
  });
});

describe('nodeDetail: escalação e sinal', () => {
  const eventDefinitions = [{ id: 'd', type: 'signal' as const }];

  it('resume o que o bloco lança e o que a espera recebe', () => {
    const thrown = block({
      id: 't',
      type: 'throw-event',
      data: { label: 'Avisar', eventDefinitions },
    });
    const waiting = block({
      id: 'w',
      type: 'wait-event',
      data: { label: 'Esperar', eventDefinitions },
    });

    expect(nodeDetail(thrown)).toContain('qualquer sinal');
    expect(nodeDetail(waiting)).toContain('Recebe: ');
  });
});

describe('nodeDetail: marco e término', () => {
  it('diz o marco do bloco que não lança nada, e a descrição sem o marco', () => {
    const described = { label: 'A', description: 'Texto' };

    expect(
      nodeDetail({
        type: 'throw-event',
        data: { ...described, milestone: 'Separação' },
      }),
    ).toBe('Marco: Separação');
    expect(nodeDetail({ type: 'throw-event', data: described })).toBe('Texto');
  });

  it('separa do que o Fim lança o término, que encerra tudo', () => {
    const terminate = { id: 't', type: 'terminate' as const };
    const signal = { id: 's', type: 'signal' as const, signalRef: 's-pago' };
    const end = (eventDefinitions: readonly EventDefinition[]) =>
      nodeDetail({
        type: 'end',
        data: { label: 'Fim', outcome: 'rejected', eventDefinitions },
        declarations: EVENT_DECLARATIONS,
      });

    expect(end([terminate])).toBe('Recusado · Encerra tudo');
    expect(end([signal, terminate])).toBe(
      'Recusado · Lança: Sinal: pedido-pago · Encerra tudo',
    );
  });
});
