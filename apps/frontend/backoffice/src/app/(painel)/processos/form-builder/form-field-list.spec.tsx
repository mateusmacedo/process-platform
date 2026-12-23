import { screen, within } from '@testing-library/react';

import { amount, openBuilder, origin, STEP_ID } from './form-builder-test-kit';

const EMPTY_MESSAGE = 'Nenhum campo: a etapa é resolvida sem preencher nada.';
const EMPTY_HINT =
  'Arraste um tipo de campo para cá ou use o botão de incluir.';
const REVIEW_MARK = 'Confira este campo';

function form(): HTMLElement {
  return screen.getByRole('region', { name: 'Campos a preencher' });
}

function card(name: string): HTMLElement {
  return within(form()).getByRole('button', {
    name: `Selecionar o campo ${name}`,
  });
}

describe('lista de campos do construtor', () => {
  it('diz que a etapa não pede nada e como incluir o primeiro campo', async () => {
    await openBuilder({});

    expect(within(form()).getByText(EMPTY_MESSAGE)).toBeTruthy();
    expect(within(form()).getByText(EMPTY_HINT)).toBeTruthy();
  });

  it('não ensina a incluir campos em somente leitura', async () => {
    await openBuilder({ fields: [], readOnly: true });

    expect(within(form()).getByText(EMPTY_MESSAGE)).toBeTruthy();
    expect(within(form()).queryByText(EMPTY_HINT)).toBeNull();
  });

  it('descreve cada campo pelo tipo e pela obrigatoriedade', async () => {
    await openBuilder({ fields: [amount, origin] });

    expect(card('Valor aprovado').textContent).toBe(
      'Valor aprovadoNúmero, obrigatório',
    );
    expect(card('Origem do pedido').textContent).toBe(
      'Origem do pedidoLista de opções',
    );
    expect(within(form()).queryByText(EMPTY_MESSAGE)).toBeNull();
  });

  it('chama o campo sem nome pela posição dele', async () => {
    await openBuilder({
      fields: [
        amount,
        { id: 'blank', label: ' ', type: 'text', required: false },
      ],
    });

    expect(card('Campo 2').textContent).toContain(REVIEW_MARK);
    expect(
      within(form()).getByRole('button', { name: 'Remover o campo Campo 2' }),
    ).toBeTruthy();
  });

  it('pede a conferência do campo que a validação do processo aponta', async () => {
    await openBuilder({
      fields: [amount, origin],
      issues: [
        {
          key: `field-initial:${STEP_ID}:origin`,
          nodeId: STEP_ID,
          severity: 'error',
          message: 'Pedido: o valor inicial não serve.',
        },
      ],
    });

    expect(card('Origem do pedido').textContent).toContain(REVIEW_MARK);
    expect(card('Valor aprovado').textContent).not.toContain(REVIEW_MARK);
  });
});
