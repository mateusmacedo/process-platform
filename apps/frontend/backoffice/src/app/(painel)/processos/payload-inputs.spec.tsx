import { fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import type { ItemDefinition } from './model/declarations';
import { structureFieldsOf } from './model/structure-fields';
import { STRUCTURED_ITEM } from './model/structured-payload-test-kit';
import { payloadValues, type TypedPayload } from './model/typed-payload';
import { PayloadInputs } from './payload-inputs';

interface HarnessProps {
  readonly item: ItemDefinition;
  readonly onType: (typed: TypedPayload) => void;
}

function Harness({ item, onType }: Readonly<HarnessProps>) {
  const [typed, setTyped] = useState<TypedPayload>({});
  return (
    <PayloadInputs
      fields={structureFieldsOf(item)}
      typed={typed}
      onType={(next) => {
        setTyped(next);
        onType(next);
      }}
    />
  );
}

/** Mostra as entradas da estrutura e devolve a leitura da carga digitada até agora. */
function open(item: ItemDefinition = STRUCTURED_ITEM) {
  const onType = vi.fn<(typed: TypedPayload) => void>();
  render(<Harness item={item} onType={onType} />);
  return () =>
    payloadValues({
      fields: structureFieldsOf(item),
      typed: onType.mock.lastCall?.[0] ?? {},
    });
}

const group = (name: string) => screen.getByRole('group', { name });

const type = (scope: HTMLElement, label: string, value: string) =>
  fireEvent.change(within(scope).getByLabelText(label), { target: { value } });

const addTo = (list: string) =>
  fireEvent.click(
    within(group(list)).getByRole('button', { name: 'Acrescentar item' }),
  );

describe('PayloadInputs', () => {
  it('põe os campos de um grupo dentro dele, com o obrigatório dito', () => {
    const values = open();
    const customer = group('Cliente');

    type(customer, 'Nome (obrigatório)', 'Ana');
    type(customer, 'Idade', '42');
    fireEvent.click(
      within(customer).getByRole('checkbox', { name: 'Cliente antigo' }),
    );
    type(group('Endereço'), 'Cidade', 'Recife');

    expect(customer.contains(group('Endereço'))).toBe(true);
    expect(values()).toEqual({
      cliente: {
        nome: 'Ana',
        idade: 42,
        vip: true,
        endereco: { cidade: 'Recife' },
      },
    });
  });

  it('acrescenta e tira os itens de uma lista de grupos sem trocar o que foi digitado', () => {
    const values = open();

    expect(within(group('Itens')).getByText('Nenhum item.')).toBeDefined();
    addTo('Itens');
    addTo('Itens');
    type(group('Itens, item 1'), 'Produto (obrigatório)', 'Caixa');
    type(group('Itens, item 2'), 'Produto (obrigatório)', 'Fita');
    type(group('Itens, item 2'), 'Quantidade', '3');
    fireEvent.click(
      screen.getByRole('button', { name: 'Tirar o item 1 de Itens' }),
    );

    expect(
      within(group('Itens, item 1')).getByLabelText('Produto (obrigatório)'),
    ).toHaveProperty('value', 'Fita');
    expect(values()).toEqual({ itens: [{ produto: 'Fita', quantidade: 3 }] });
  });

  it('escolhe cada item de uma lista de opções', () => {
    const values = open();

    addTo('Canais');
    type(group('Canais'), 'Canais, item 1', 'loja');

    expect(values()).toEqual({ canais: ['loja'] });
  });

  it('digita as linhas de uma lista de números', () => {
    const values = open({
      id: 'x',
      structure: {
        type: 'object',
        properties: {
          notas: { type: 'array', title: 'Notas', items: { type: 'number' } },
        },
      },
    });

    type(group('Notas'), 'Notas, item 1', '7.5');
    addTo('Notas');
    type(group('Notas'), 'Notas, item 2', '9');

    expect(values()).toEqual({ notas: [7.5, 9] });
  });

  it('para no máximo de itens da lista e diz por quê', () => {
    const items = Array.from({ length: 100 }, (_, index) => ({
      key: index + 1,
    }));
    render(
      <PayloadInputs
        fields={structureFieldsOf(STRUCTURED_ITEM).filter(
          ({ name }) => name === 'canais',
        )}
        typed={{ canais: { kind: 'items', items } }}
        onType={vi.fn()}
      />,
    );

    expect(
      screen
        .getByRole('button', { name: 'Acrescentar item' })
        .hasAttribute('disabled'),
    ).toBe(true);
    expect(screen.getByText(/chegou a 100 itens, o máximo/)).toBeDefined();
  });
});
