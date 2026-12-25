import { fireEvent, render, screen } from '@testing-library/react';

import type { BlockData, BlockKind } from '../model/blocks';
import type { BlockField } from '../model/conversion';
import { DEFAULT_DURATION, DEFAULT_SCHEDULE } from '../model/fields';
import { toProcessGraph } from '../process-graph';
import {
  EventField,
  exceptionPatch,
  timerModePatch,
  triggerPatch,
} from './event-fields';

interface RenderFieldParams {
  readonly field: BlockField;
  readonly type: BlockKind;
  readonly data: BlockData;
}

/** Desenha o campo de um bloco só e devolve o que ele pede para gravar. */
function renderField({ field, type, data }: RenderFieldParams) {
  const update = vi.fn();
  const graph = toProcessGraph({
    nodes: [{ id: 'block', type, position: { x: 0, y: 0 }, data }],
    edges: [],
  });
  render(
    <EventField
      field={field}
      node={graph.nodes[0]}
      graph={graph}
      lanes={[]}
      update={update}
    />,
  );
  return update;
}

describe('triggerPatch', () => {
  it('o agendamento entra com o padrão e apaga a mensagem', () => {
    expect(triggerPatch('schedule')).toEqual({
      trigger: 'schedule',
      schedule: DEFAULT_SCHEDULE,
      triggerMessage: undefined,
    });
  });

  it('a mensagem começa vazia e apaga o agendamento', () => {
    expect(triggerPatch('message')).toEqual({
      trigger: 'message',
      schedule: undefined,
      triggerMessage: '',
    });
  });

  it('o início manual apaga o agendamento e a mensagem', () => {
    expect(triggerPatch('manual')).toEqual({
      trigger: 'manual',
      schedule: undefined,
      triggerMessage: undefined,
    });
  });
});

/** O navegador está a `minutesWest` minutos a oeste de Greenwich, como o `getTimezoneOffset` informa. */
function browserWest(minutesWest: number) {
  vi.spyOn(Date.prototype, 'getTimezoneOffset').mockReturnValue(minutesWest);
}

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('timerModePatch', () => {
  it('até data e horário começa em amanhã às 09:00 com o deslocamento do navegador e apaga a duração', () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 10, 28, 15, 30));
    browserWest(180);

    expect(timerModePatch('until')).toEqual({
      timerMode: 'until',
      duration: undefined,
      until: '2026-11-29T09:00-03:00',
    });
  });

  it('amanhã vira o mês quando hoje é o último dia', () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 10, 30, 23, 0));
    browserWest(180);

    expect(timerModePatch('until').until).toBe('2026-12-01T09:00-03:00');
  });

  it('por duração entra com a duração padrão e apaga a data', () => {
    expect(timerModePatch('duration')).toEqual({
      timerMode: 'duration',
      duration: DEFAULT_DURATION,
      until: undefined,
    });
  });
});

describe('exceptionPatch', () => {
  it('tempo esgotado entra com o tempo limite padrão', () => {
    expect(exceptionPatch('timeout')).toEqual({
      exceptionTrigger: 'timeout',
      timeout: DEFAULT_DURATION,
    });
  });

  it('erro técnico não tem tempo limite', () => {
    expect(exceptionPatch('error')).toEqual({
      exceptionTrigger: 'error',
      timeout: undefined,
    });
  });
});

describe('EventField: início', () => {
  it('trocar o gatilho grava o dado que o gatilho novo pede', () => {
    const update = renderField({
      field: 'trigger',
      type: 'start',
      data: { label: 'Início' },
    });

    fireEvent.change(screen.getByLabelText('Gatilho'), {
      target: { value: 'schedule' },
    });

    expect(update).toHaveBeenCalledWith(triggerPatch('schedule'));
  });

  it('o agendamento só aparece no início agendado, e a mudança dele é gravada', () => {
    const update = renderField({
      field: 'schedule',
      type: 'start',
      data: { label: 'Início', trigger: 'schedule' },
    });

    fireEvent.change(screen.getByLabelText('Horário'), {
      target: { value: '18:00' },
    });

    expect(update).toHaveBeenCalledWith({
      schedule: { ...DEFAULT_SCHEDULE, time: '18:00' },
    });
  });

  it('o início manual não mostra agendamento nem mensagem', () => {
    renderField({
      field: 'schedule',
      type: 'start',
      data: { label: 'Início', trigger: 'manual' },
    });
    renderField({
      field: 'triggerMessage',
      type: 'start',
      data: { label: 'Início', trigger: 'manual' },
    });

    expect(screen.queryByText('Agendamento')).toBeNull();
    expect(screen.queryByLabelText('Mensagem que inicia')).toBeNull();
  });

  it('o início por mensagem pede a mensagem que inicia', () => {
    const update = renderField({
      field: 'triggerMessage',
      type: 'start',
      data: { label: 'Início', trigger: 'message', triggerMessage: '' },
    });

    fireEvent.change(screen.getByLabelText('Mensagem que inicia'), {
      target: { value: 'Proposta aceita' },
    });

    expect(update).toHaveBeenCalledWith({ triggerMessage: 'Proposta aceita' });
  });
});

describe('EventField: espera e temporizador', () => {
  it('o prazo da espera é opcional e entra quando a pessoa marca', () => {
    const update = renderField({
      field: 'deadline',
      type: 'wait-event',
      data: { label: 'Aguardar a resposta' },
    });

    fireEvent.click(
      screen.getByLabelText('Tem prazo (abre a saída Prazo expirado)'),
    );

    expect(update).toHaveBeenCalledWith({ deadline: DEFAULT_DURATION });
  });

  it('trocar o tipo de espera deixa só o dado do tipo novo', () => {
    const update = renderField({
      field: 'timerMode',
      type: 'timer',
      data: { label: 'Esperar', timerMode: 'until', until: '2026-12-01T09:00' },
    });

    fireEvent.change(screen.getByLabelText('Tipo de espera'), {
      target: { value: 'duration' },
    });

    expect(update).toHaveBeenCalledWith(timerModePatch('duration'));
  });

  it('a duração some no modo até data e horário', () => {
    renderField({
      field: 'duration',
      type: 'timer',
      data: { label: 'Esperar', timerMode: 'until', until: '2026-12-01T09:00' },
    });

    expect(screen.queryByLabelText('Duração')).toBeNull();
  });

  it('a duração é gravada quando muda', () => {
    const update = renderField({
      field: 'duration',
      type: 'timer',
      data: { label: 'Esperar', duration: { amount: 1, unit: 'weeks' } },
    });

    fireEvent.change(screen.getByLabelText('Duração'), {
      target: { value: '2' },
    });

    expect(update).toHaveBeenCalledWith({
      duration: { amount: 2, unit: 'weeks' },
    });
  });

  it('a data só aparece no modo até data e horário e só grava data completa, com o deslocamento do navegador', () => {
    browserWest(180);
    const update = renderField({
      field: 'until',
      type: 'timer',
      data: {
        label: 'Esperar',
        timerMode: 'until',
        until: '2026-12-01T09:00-03:00',
      },
    });
    const until = screen.getByLabelText('Data e horário');

    fireEvent.change(until, { target: { value: '' } });
    expect(update).not.toHaveBeenCalled();

    fireEvent.change(until, { target: { value: '2026-12-05T14:30' } });
    expect(update).toHaveBeenCalledWith({ until: '2026-12-05T14:30-03:00' });
  });

  it('mostra no fuso do navegador a data gravada com outro deslocamento, sem regravá-la', () => {
    browserWest(180);
    const update = renderField({
      field: 'until',
      type: 'timer',
      data: {
        label: 'Esperar',
        timerMode: 'until',
        until: '2026-12-01T12:00+00:00',
      },
    });

    const until = screen.getByLabelText<HTMLInputElement>('Data e horário');

    expect(until.value).toBe('2026-12-01T09:00');
    expect(update).not.toHaveBeenCalled();
  });

  it('mostra como horário local a data de um rascunho sem deslocamento e só a regrava quando a pessoa a altera', () => {
    browserWest(180);
    const update = renderField({
      field: 'until',
      type: 'timer',
      data: { label: 'Esperar', timerMode: 'until', until: '2026-12-01T09:00' },
    });
    const until = screen.getByLabelText<HTMLInputElement>('Data e horário');

    expect(until.value).toBe('2026-12-01T09:00');
    expect(update).not.toHaveBeenCalled();

    fireEvent.change(until, { target: { value: '2026-12-01T10:00' } });
    expect(update).toHaveBeenCalledWith({ until: '2026-12-01T10:00-03:00' });
  });

  it('a data não aparece no modo por duração', () => {
    renderField({
      field: 'until',
      type: 'timer',
      data: { label: 'Esperar', timerMode: 'duration' },
    });

    expect(screen.queryByLabelText('Data e horário')).toBeNull();
  });
});

describe('EventField: exceção', () => {
  it('trocar o gatilho da exceção grava ou apaga o tempo limite', () => {
    const update = renderField({
      field: 'exceptionTrigger',
      type: 'exception',
      data: { label: 'Falha', exceptionTrigger: 'error' },
    });

    fireEvent.change(screen.getByLabelText('Gatilho da exceção'), {
      target: { value: 'timeout' },
    });

    expect(update).toHaveBeenCalledWith(exceptionPatch('timeout'));
  });

  it('o tempo limite só aparece no tempo esgotado e é gravado quando muda', () => {
    const update = renderField({
      field: 'timeout',
      type: 'exception',
      data: {
        label: 'Atraso',
        exceptionTrigger: 'timeout',
        timeout: { amount: 3, unit: 'days' },
      },
    });

    fireEvent.change(screen.getByLabelText('Tempo limite'), {
      target: { value: '5' },
    });

    expect(update).toHaveBeenCalledWith({
      timeout: { amount: 5, unit: 'days' },
    });
  });

  it('o erro técnico não mostra tempo limite', () => {
    renderField({
      field: 'timeout',
      type: 'exception',
      data: { label: 'Falha', exceptionTrigger: 'error' },
    });

    expect(screen.queryByLabelText('Tempo limite')).toBeNull();
  });

  it('a exceção interrompe a atividade até a pessoa desmarcar', () => {
    const update = renderField({
      field: 'interrupting',
      type: 'exception',
      data: { label: 'Atraso', exceptionTrigger: 'timeout' },
    });
    const interrupting = screen.getByLabelText(
      'Interrompe a atividade (sem marcar, abre um caminho a mais)',
    ) as HTMLInputElement;

    expect(interrupting.checked).toBe(true);
    fireEvent.click(interrupting);

    expect(update).toHaveBeenCalledWith({ interrupting: false });
  });
});

describe('EventField: interrupção por tipo de evento', () => {
  const checkbox = () =>
    screen.getByLabelText(
      'Interrompe a atividade (sem marcar, abre um caminho a mais)',
    ) as HTMLInputElement;
  const boundary = (type: 'error' | 'escalation' | 'signal') =>
    renderField({
      field: 'interrupting',
      type: 'exception',
      data: { label: 'Borda', eventDefinitions: [{ id: 'd', type }] },
    });

  it('trava a borda de erro, que sempre interrompe', () => {
    boundary('error');

    expect(checkbox().disabled).toBe(true);
  });

  it.each(['escalation', 'signal'] as const)(
    'deixa a borda de %s sem interromper',
    (type) => {
      const update = boundary(type);

      fireEvent.click(checkbox());

      expect(update).toHaveBeenCalledWith({ interrupting: false });
    },
  );
});
