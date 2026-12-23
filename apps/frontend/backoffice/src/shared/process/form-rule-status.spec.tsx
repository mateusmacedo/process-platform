import { fireEvent, render, screen } from '@testing-library/react';

import type { StepField } from './fields';
import { FormRuleStatus, type FormRuleStatusProps } from './form-rule-status';

const type: StepField = {
  id: 'tipo',
  label: 'Tipo',
  type: 'text',
  required: false,
};
const company: StepField = {
  id: 'cnpj',
  label: 'CNPJ',
  type: 'text',
  required: false,
  visibleWhen: 'formulario.tipo == "PJ"',
};
const fields = [type, company];

function setup(props: Partial<FormRuleStatusProps> = {}) {
  const base: FormRuleStatusProps = {
    status: 'ready',
    fields,
    visible: [type],
    onRetry: vi.fn(),
    ...props,
  };
  const view = render(<FormRuleStatus {...base} />);
  const show = (next: Partial<FormRuleStatusProps>) =>
    view.rerender(<FormRuleStatus {...base} {...next} />);
  return { ...view, show, onRetry: base.onRetry };
}

function announced(container: HTMLElement): string {
  return container.querySelector('[aria-live="polite"]')?.textContent ?? '';
}

describe('FormRuleStatus', () => {
  it('não desenha nada no formulário sem regra', () => {
    const { container } = setup({ fields: [type] });

    expect(container.childElementCount).toBe(0);
  });

  it('não anuncia o estado inicial', () => {
    const { container } = setup({ visible: fields });

    expect(announced(container)).toBe('');
  });

  it('anuncia o campo que entra e o que sai', () => {
    const { container, show } = setup();

    show({ visible: fields });
    expect(announced(container)).toBe('Campo CNPJ incluído no formulário.');
    show({ visible: [type] });
    expect(announced(container)).toBe('Campo CNPJ removido do formulário.');
  });

  it('toma como ponto de partida o primeiro desenho com as regras prontas', () => {
    const { container, show } = setup({ status: 'loading' });

    expect(screen.getByText(/Carregando as regras/)).toBeDefined();
    show({ status: 'ready', visible: fields });
    expect(announced(container)).toBe('');
  });

  it('diz que falhou e deixa tentar de novo', () => {
    const { onRetry } = setup({ status: 'failed' });

    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível carregar as regras',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(onRetry).toHaveBeenCalledOnce();
  });

  it('não perde o foco quando o botão de tentar de novo sai da tela', () => {
    const { container, show } = setup({ status: 'failed' });
    const retry = screen.getByRole('button', { name: 'Tentar de novo' });
    retry.focus();

    fireEvent.click(retry);
    show({ status: 'loading' });
    expect(document.activeElement).toBe(container.firstElementChild);
    show({ status: 'ready' });
    expect(document.activeElement).toBe(container.firstElementChild);
  });
});
