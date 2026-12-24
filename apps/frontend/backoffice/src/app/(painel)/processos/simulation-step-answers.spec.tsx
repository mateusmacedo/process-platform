import { fireEvent, render, screen } from '@testing-library/react';
import type { OpenStep } from '@/shared/api/process-simulation-contract';
import { SimulationStep } from './simulation-step';
import { openStep } from './simulation-test-kit';

interface RenderStepParams {
  readonly open: OpenStep;
  readonly expiresByExit?: boolean;
}

function renderStep({ open, expiresByExit }: RenderStepParams) {
  const onAct = vi.fn();
  render(
    <ul>
      <SimulationStep
        open={open}
        busy={false}
        onAct={onAct}
        expiresByExit={expiresByExit}
      />
    </ul>,
  );
  return onAct;
}

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

describe('SimulationStep: respostas por tipo de etapa', () => {
  it('informa o resultado da atividade com os valores dela', () => {
    const onAct = renderStep({
      open: openStep({
        step: 'emitir-nf',
        kind: 'automated-task',
        waiting: 'activity',
        fields: [
          { id: 'f-numero', label: 'Número', type: 'text', required: false },
        ],
      }),
    });

    fireEvent.change(screen.getByLabelText('Número'), {
      target: { value: 'NF-10' },
    });
    fireEvent.click(button('Informar o resultado'));

    expect(onAct).toHaveBeenCalledWith({
      type: 'activity-result',
      step: 'emitir-nf',
      token: 't1',
      values: { 'f-numero': 'NF-10' },
    });
    expect(screen.queryByRole('button', { name: 'Concluir' })).toBeNull();
  });

  it('recebe a mensagem e vence o prazo da espera que tem prazo', () => {
    const onAct = renderStep({
      open: openStep({
        step: 'aguardar',
        kind: 'wait-event',
        waiting: 'message',
        resolution: 'choose',
        choices: [{ id: 'received', name: 'Recebida' }],
        times: {
          dueIn: null,
          deadline: { amount: 2, unit: 'days' },
          duration: null,
          until: null,
        },
      }),
    });

    fireEvent.click(button('Mensagem recebida'));
    fireEvent.click(button('Prazo vencido'));

    expect(onAct.mock.calls).toEqual([
      [{ type: 'message', step: 'aguardar', token: 't1' }],
      [{ type: 'deadline', step: 'aguardar', token: 't1' }],
    ]);
    expect(
      screen.queryByRole('button', { name: 'Seguir: Recebida' }),
    ).toBeNull();
  });

  it('não oferece o prazo vencido à espera por mensagem sem prazo', () => {
    renderStep({ open: openStep({ kind: 'wait-event', waiting: 'message' }) });

    expect(
      screen.getByRole('button', { name: 'Mensagem recebida' }),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Prazo vencido' })).toBeNull();
  });

  it('vence o prazo de atendimento da tarefa humana, ao lado de concluir', () => {
    const onAct = renderStep({
      open: openStep({
        step: 'preencher',
        kind: 'human-task',
        times: {
          dueIn: { amount: 2, unit: 'days' },
          deadline: null,
          duration: null,
          until: null,
        },
      }),
    });

    expect(button('Concluir')).toBeTruthy();
    fireEvent.click(button('Prazo vencido'));

    expect(onAct).toHaveBeenCalledWith({
      type: 'deadline',
      step: 'preencher',
      token: 't1',
    });
  });

  it('não oferece o prazo vencido quando o desenho abre intervenção ou reatribui, que a simulação não faz', () => {
    const timed = openStep({
      kind: 'human-task',
      times: {
        dueIn: { amount: 2, unit: 'days' },
        deadline: null,
        duration: null,
        until: null,
      },
    });

    renderStep({ open: timed, expiresByExit: false });

    expect(button('Concluir')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Prazo vencido' })).toBeNull();
  });

  it('segue oferecendo o prazo vencido ao temporizador e à espera com prazo, que não têm política de vencimento', () => {
    renderStep({
      open: openStep({ kind: 'timer', waiting: 'time' }),
      expiresByExit: false,
    });

    expect(button('Prazo vencido')).toBeTruthy();
  });

  it('vence o prazo da aprovação junto dos pareceres', () => {
    renderStep({
      open: openStep({
        kind: 'approval',
        resolution: 'choose',
        choices: [
          { id: 'approved', name: 'Aprovado' },
          { id: 'rejected', name: 'Rejeitado' },
        ],
        times: {
          dueIn: { amount: 1, unit: 'days' },
          deadline: null,
          duration: null,
          until: null,
        },
      }),
    });

    expect(button('Seguir: Aprovado')).toBeTruthy();
    expect(button('Prazo vencido')).toBeTruthy();
  });

  it('não oferece o prazo vencido à etapa de uma pessoa sem prazo', () => {
    renderStep({ open: openStep({ kind: 'human-task' }) });

    expect(button('Concluir')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Prazo vencido' })).toBeNull();
  });

  it('vence o prazo do temporizador', () => {
    const onAct = renderStep({
      open: openStep({ step: 'espera', kind: 'timer', waiting: 'time' }),
    });

    fireEvent.click(button('Prazo vencido'));

    expect(onAct).toHaveBeenCalledWith({
      type: 'deadline',
      step: 'espera',
      token: 't1',
    });
    expect(
      screen.queryByRole('button', { name: 'Mensagem recebida' }),
    ).toBeNull();
  });
});
