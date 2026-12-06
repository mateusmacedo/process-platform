import { fireEvent, render, screen } from '@testing-library/react';

import { activeSteps } from '@/shared/process/engine-active';
import { begin, end, planOf, step } from '@/shared/process/engine-test-kit';
import type { StepField } from '@/shared/process/fields';

import { ProcessStepActions } from './process-step-actions';

describe('ProcessStepActions com valor inicial', () => {
  const fields: readonly StepField[] = [
    { id: 'f-total', label: 'Total', type: 'number', required: false },
    {
      id: 'f-obs',
      label: 'Observação do pedido',
      type: 'text',
      required: false,
    },
  ];
  const plan = planOf([
    step({ id: 'inicio', kind: 'start', to: 'revisar' }),
    step({ id: 'revisar', to: 'fim', data: { label: 'Revisar', fields } }),
    end({ id: 'fim' }),
  ]);

  function renderStep(initial?: Readonly<Record<string, string | boolean>>) {
    const [active] = activeSteps({ plan, run: begin(plan) });
    if (active === undefined) {
      throw new Error('O roteiro de teste não parou em nenhuma etapa.');
    }
    const advance = vi.fn(() => Promise.resolve(undefined));
    render(
      <ProcessStepActions
        active={active}
        actions={{ advance }}
        initial={initial}
      />,
    );
    return { advance, tokenId: active.token.id };
  }

  it('começa os campos com o valor calculado e envia o que a pessoa não mudou', () => {
    const { advance, tokenId } = renderStep({ 'f-total': '3000' });

    expect(screen.getByLabelText('Total')).toHaveProperty('value', '3000');
    fireEvent.change(screen.getByLabelText('Observação do pedido'), {
      target: { value: 'ok' },
    });
    fireEvent.click(screen.getByRole('button', { name: /Concluir/ }));

    expect(advance).toHaveBeenCalledWith(
      expect.objectContaining({
        action: {
          kind: 'complete',
          tokenId,
          note: '',
          values: { 'f-total': '3000', 'f-obs': 'ok' },
        },
      }),
    );
  });

  it('sem valor inicial, os campos começam vazios', () => {
    renderStep();

    expect(screen.getByLabelText('Total')).toHaveProperty('value', '');
  });
});
