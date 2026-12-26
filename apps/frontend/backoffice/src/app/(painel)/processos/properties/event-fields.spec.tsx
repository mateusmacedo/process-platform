import { fireEvent, render, screen } from '@testing-library/react';

import type { BlockData, BlockKind } from '../model/blocks';
import type { BlockField } from '../model/conversion';
import { DEFAULT_SCHEDULE } from '../model/fields';
import { toProcessGraph } from '../process-graph';
import { EventField, triggerPatch } from './event-fields';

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

describe('EventField', () => {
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
