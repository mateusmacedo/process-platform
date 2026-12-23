import { fireEvent, render, screen } from '@testing-library/react';

import type { FormRulesStatus } from '@/shared/process/use-form-rules';

import { amount } from './form-builder-test-kit';
import { FormPreview } from './form-preview';

const state = vi.hoisted(() => ({
  status: 'loading' as string,
  retry: vi.fn(),
}));

vi.mock('@/shared/process/use-form-rules', () => ({
  useFormRules: () => ({
    status: state.status as FormRulesStatus,
    visible: () => [],
    retry: state.retry,
  }),
}));

function renderWith(status: FormRulesStatus) {
  state.status = status;
  render(<FormPreview kind="human-task" fields={[amount]} />);
}

describe('FormPreview com regras que ainda não calculam', () => {
  it('avisa enquanto carrega', () => {
    renderWith('loading');

    expect(screen.getByText(/Carregando os campos condicionais/)).toBeDefined();
  });

  it('avisa a falha e tenta de novo', () => {
    renderWith('failed');

    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível mostrar os campos condicionais.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(state.retry).toHaveBeenCalledOnce();
  });
});
