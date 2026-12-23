import { screen } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import { KEY_FORMAT_HELP } from '../properties/data-fields';
import {
  change,
  input,
  issueOf,
  origin,
  problemOf,
  renderSettings,
  STEP_ID,
} from './form-builder-test-kit';

describe('propriedades do campo: chave e valor inicial', () => {
  const total: StepField = {
    id: 'f-total',
    label: 'Total',
    type: 'number',
    required: false,
    initial: 'etapas.pedido.desconto',
  };

  it('mostra a chave sugerida pelo nome e grava a escrita', () => {
    const onChange = renderSettings({ field: total });
    expect(input('Chave nas expressões do campo Total').placeholder).toBe(
      'total',
    );

    change({ name: 'Chave nas expressões do campo Total', value: 'soma' });

    expect(onChange).toHaveBeenCalledExactlyOnceWith({ key: 'soma' });
  });

  it('grava o valor inicial', () => {
    const onChange = renderSettings({ field: total });

    change({
      name: 'Valor inicial do campo Total',
      value: 'etapas.pedido.valor * 2',
    });

    expect(onChange).toHaveBeenCalledExactlyOnceWith({
      initial: 'etapas.pedido.valor * 2',
    });
  });

  it('mostra junto do campo o problema do valor inicial que a validação do serviço devolveu', () => {
    const message =
      'Pedido: o valor inicial do campo Total: o bloco Pedido não tem o dado "desconto".';

    renderSettings({
      field: total,
      issues: [issueOf({ key: `field-initial:${STEP_ID}:f-total`, message })],
    });

    expect(
      input('Valor inicial do campo Total').getAttribute('aria-invalid'),
    ).toBe('true');
    expect(screen.getByText(message)).toBeTruthy();
  });

  it('mostra o problema da chave que a validação aponta', () => {
    const message = 'Pedido: a chave "soma" está repetida.';

    renderSettings({
      field: { ...total, key: 'soma' },
      issues: [
        issueOf({ key: `field-key-repeated:${STEP_ID}:f-total`, message }),
      ],
    });

    expect(problemOf('Chave nas expressões do campo Total')).toBe(message);
  });

  it('explica o formato no lugar da mensagem quando a chave escrita não serve', () => {
    const message = 'Pedido: chave fora do formato.';

    renderSettings({
      field: { ...total, key: 'Minha chave' },
      issues: [
        issueOf({ key: `field-key-format:${STEP_ID}:f-total`, message }),
      ],
    });

    expect(problemOf('Chave nas expressões do campo Total')).toBe(
      KEY_FORMAT_HELP,
    );
    expect(screen.queryByText(message)).toBeNull();
  });
});

describe('propriedades do campo em somente leitura', () => {
  it.each([
    'Nome do campo 1',
    'Tipo do campo Origem do pedido',
    'Opções do campo Origem do pedido',
    'Campo Origem do pedido obrigatório',
    'Chave nas expressões do campo Origem do pedido',
    'Valor inicial do campo Origem do pedido',
  ])('desliga o controle "%s"', (control) => {
    renderSettings({ field: origin, readOnly: true });

    expect(screen.getByLabelText(control).matches(':disabled')).toBe(true);
  });

  it('deixa os controles ligados em edição', () => {
    renderSettings({ field: origin });

    expect(screen.getByLabelText('Nome do campo 1').matches(':disabled')).toBe(
      false,
    );
  });
});
