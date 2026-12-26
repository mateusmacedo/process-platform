import type { BlockData, Schedule } from './blocks';
import { EMPTY_DECLARATIONS } from './declarations';
import { EVENT_DECLARATIONS } from './declarations-test-kit';
import {
  convertedTrigger,
  isPlainStart,
  oldTriggerText,
  scheduledTime,
  startChoice,
  withoutTrigger,
} from './start-trigger';

/** Uma quinta-feira, às 15:30 no relógio do navegador. */
const NOW = new Date(2026, 11, 31, 15, 30);

function start(data: Partial<BlockData>): BlockData {
  return { label: 'Início', ...data };
}

afterEach(() => {
  vi.restoreAllMocks();
});

describe('gatilho em vigor', () => {
  it('é o da definição de evento, contida ou referida, e nunca o do formato antigo', () => {
    const choice = (data: Partial<BlockData>) =>
      startChoice(start(data), EVENT_DECLARATIONS);

    expect(choice({})).toBe('none');
    expect(choice({ trigger: 'message', triggerMessage: 'Pedido' })).toBe(
      'none',
    );
    expect(choice({ eventDefinitions: [{ id: 'd', type: 'timer' }] })).toBe(
      'timer',
    );
    expect(choice({ eventDefinitionRefs: ['r-pago'] })).toBe('signal');
    expect(choice({ eventDefinitions: [{ id: 'd', type: 'error' }] })).toBe(
      'none',
    );
  });

  it('sem definição, uma pessoa ou a coluna começa o processo', () => {
    expect(isPlainStart(start({ trigger: 'schedule' }))).toBe(true);
    expect(
      isPlainStart(start({ eventDefinitions: [{ id: 'd', type: 'signal' }] })),
    ).toBe(false);
  });

  it('sem gatilho, o Início fica como o que nasce no canvas', () => {
    expect(withoutTrigger()).toEqual({
      trigger: 'manual',
      schedule: undefined,
      triggerMessage: undefined,
      eventDefinitions: undefined,
      eventDefinitionRefs: undefined,
      eventOutputs: undefined,
    });
  });
});

describe('gatilho do formato antigo', () => {
  it('diz o que ele guarda', () => {
    expect(oldTriggerText(start({}))).toBeUndefined();
    expect(oldTriggerText(start({ trigger: 'manual' }))).toBeUndefined();
    expect(
      oldTriggerText(
        start({
          trigger: 'schedule',
          schedule: { recurrence: 'daily', time: '07:00' },
        }),
      ),
    ).toBe('Todos os dias às 07:00');
    expect(oldTriggerText(start({ trigger: 'schedule' }))).toBe(
      'Agendamento sem horário',
    );
    expect(
      oldTriggerText(start({ trigger: 'message', triggerMessage: 'Pedido' })),
    ).toBe('Ao receber: Pedido');
    expect(
      oldTriggerText(start({ trigger: 'message', triggerMessage: ' ' })),
    ).toBe('Mensagem sem nome');
  });

  it.each<[string, Schedule, string]>([
    [
      'a data única',
      { recurrence: 'once', time: '08:00', date: '2027-02-03' },
      '2027-02-03T08:00',
    ],
    [
      'o horário de hoje que já passou',
      { recurrence: 'daily', time: '09:00' },
      'R/2027-01-01T09:00/P1D',
    ],
    [
      'o horário de hoje que ainda vem',
      { recurrence: 'daily', time: '18:00' },
      'R/2026-12-31T18:00/P1D',
    ],
    [
      'a segunda-feira seguinte',
      { recurrence: 'weekly', time: '09:00', weekday: 1 },
      'R/2027-01-04T09:00/P1W',
    ],
    [
      'o mesmo dia da semana, com o horário já passado',
      { recurrence: 'weekly', time: '09:00', weekday: 4 },
      'R/2027-01-07T09:00/P1W',
    ],
    [
      'o domingo, quando falta o dia da semana',
      { recurrence: 'weekly', time: '09:00' },
      'R/2027-01-03T09:00/P1W',
    ],
    [
      'o dia do mês seguinte',
      { recurrence: 'monthly', time: '09:00', monthDay: 10 },
      'R/2027-01-10T09:00/P1M',
    ],
    [
      'o primeiro dia, quando falta o dia do mês',
      { recurrence: 'monthly', time: '09:00' },
      'R/2027-01-01T09:00/P1M',
    ],
    [
      'o último dia deste mês',
      { recurrence: 'monthly', time: '18:00', monthDay: 'last' },
      'R/2026-12-31T18:00/P1M',
    ],
    [
      'o último dia do mês seguinte',
      { recurrence: 'monthly', time: '09:00', monthDay: 'last' },
      'R/2027-01-31T09:00/P1M',
    ],
  ])('leva o agendamento para %s', (_, schedule, text) => {
    expect(scheduledTime({ schedule, now: NOW }).text).toBe(text);
  });

  it('conta o último dia do mês do dia 31 anterior, para a repetição não ficar no dia 28', () => {
    const { text } = scheduledTime({
      schedule: { recurrence: 'monthly', time: '09:00', monthDay: 'last' },
      now: new Date(2027, 1, 5, 12, 0),
    });

    expect(text).toBe('R/2027-01-31T09:00/P1M');
  });

  it('converte o agendamento em repetição, no fuso do navegador, e tira os campos antigos', () => {
    vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions').mockReturnValue({
      timeZone: 'America/Sao_Paulo',
    } as Intl.ResolvedDateTimeFormatOptions);

    const { patch, newMessage } = convertedTrigger({
      data: start({
        trigger: 'schedule',
        schedule: { recurrence: 'daily', time: '09:00' },
      }),
      declarations: EMPTY_DECLARATIONS,
      id: 'd-novo',
      now: NOW,
    });

    expect(newMessage).toBeUndefined();
    expect(patch).toEqual({
      trigger: undefined,
      schedule: undefined,
      triggerMessage: undefined,
      eventDefinitionRefs: undefined,
      eventOutputs: undefined,
      eventDefinitions: [
        {
          id: 'd-novo',
          type: 'timer',
          timeCycle: 'R/2027-01-01T09:00/P1D',
          timeZone: 'America/Sao_Paulo',
        },
      ],
    });
  });

  it('converte o agendamento sem horário no tempo com que todo Início nasce', () => {
    const { patch } = convertedTrigger({
      data: start({ trigger: 'schedule' }),
      declarations: EMPTY_DECLARATIONS,
      id: 'd-novo',
      now: NOW,
    });

    expect(patch.eventDefinitions).toMatchObject([
      { id: 'd-novo', type: 'timer', timeCycle: expect.stringMatching(/P1D$/) },
    ]);
  });

  it.each([
    ['pedido.recebido', { messageRef: 'm-pedido' }, undefined],
    ['Outro pedido', {}, 'Outro pedido'],
    ['  ', {}, undefined],
  ])(
    'converte a mensagem "%s" na declarada com o mesmo nome ou pede uma nova',
    (triggerMessage, ref, newMessage) => {
      const converted = convertedTrigger({
        data: start({ trigger: 'message', triggerMessage }),
        declarations: EVENT_DECLARATIONS,
        id: 'd-novo',
        now: NOW,
      });

      expect(converted.newMessage).toBe(newMessage);
      expect(converted.patch.eventDefinitions).toEqual([
        { id: 'd-novo', type: 'message', ...ref },
      ]);
    },
  );
});
