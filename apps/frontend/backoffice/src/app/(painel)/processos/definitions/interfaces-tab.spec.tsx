import { fireEvent, screen, within } from '@testing-library/react';

import { type Declarations, EMPTY_DECLARATIONS } from '../model/declarations';
import { SERVICE_DECLARATIONS } from '../model/declarations-test-kit';
import { block } from '../model/test-graph';
import {
  type DefinitionsHarnessParams,
  openDefinitionsTab,
} from './definitions-test-kit';

const STOCK = 'Interface Estoque';
const RESERVE = 'Operação Reservar itens';

const open = (params: Partial<DefinitionsHarnessParams> = {}) =>
  openDefinitionsTab({
    tab: 'Serviços',
    initial: SERVICE_DECLARATIONS,
    ...params,
  });

const region = (name: string) => screen.getByRole('region', { name });
const click = (name: string) =>
  fireEvent.click(screen.getByRole('button', { name }));

interface WriteParams {
  readonly place: string;
  readonly label: string;
  readonly value: string;
}

const write = ({ place, label, value }: WriteParams) =>
  fireEvent.change(within(region(place)).getByLabelText(label), {
    target: { value },
  });
const check = (place: string, name: string) =>
  within(region(place)).getByRole<HTMLInputElement>('checkbox', { name });

const operationOf = (declarations: Declarations, index: number) =>
  declarations.interfaces[0]?.operations[index];

describe('InterfacesTab: criar e alterar', () => {
  it('cria a interface e a operação, com a mensagem, a resposta e os erros do processo', () => {
    const seen = open({
      initial: {
        ...SERVICE_DECLARATIONS,
        interfaces: [],
        supportedInterfaceRefs: [],
      },
    });
    expect(
      screen.getByText('Nenhuma interface de serviço definida.'),
    ).toBeTruthy();

    click('Nova interface');
    write({
      place: 'Interface servico_1',
      label: 'Nome da interface',
      value: 'Estoque',
    });
    expect(screen.getByText('Nenhuma operação nesta interface.')).toBeTruthy();
    click('Nova operação');
    const place = 'Operação operacao_1';
    write({ place, label: 'Mensagem de entrada', value: 'm-pedido' });
    write({
      place,
      label: 'Mensagem de resposta (opcional)',
      value: 'm-reserva',
    });
    fireEvent.click(check(place, 'Sem estoque (SEM_ESTOQUE)'));
    write({ place, label: 'Documentação', value: 'Reserva no depósito.' });
    write({ place, label: 'Nome da operação', value: 'Reservar' });
    fireEvent.click(
      check('Interface Estoque', 'O próprio processo oferece esta interface'),
    );

    expect(seen.current.interfaces).toEqual([
      {
        id: 'novo-1',
        name: 'Estoque',
        operations: [
          {
            id: 'novo-2',
            name: 'Reservar',
            inMessageRef: 'm-pedido',
            outMessageRef: 'm-reserva',
            errorRefs: ['e-estoque'],
            documentation: [{ text: 'Reserva no depósito.' }],
          },
        ],
      },
    ]);
    expect(seen.current.supportedInterfaceRefs).toEqual(['novo-1']);
  });

  it('tira a resposta e o erro da operação e deixa de oferecer a interface', () => {
    const seen = open();

    write({
      place: RESERVE,
      label: 'Mensagem de resposta (opcional)',
      value: '',
    });
    fireEvent.click(check(RESERVE, 'Sem estoque (SEM_ESTOQUE)'));
    fireEvent.click(check(STOCK, 'O próprio processo oferece esta interface'));

    expect(operationOf(seen.current, 0)?.outMessageRef).toBeUndefined();
    expect(operationOf(seen.current, 0)?.errorRefs).toEqual([]);
    expect(seen.current.supportedInterfaceRefs).toEqual([]);
  });

  it('documenta a interface', () => {
    const seen = open();

    write({
      place: STOCK,
      label: 'Documentação da interface',
      value: 'Do depósito.',
    });

    expect(seen.current.interfaces[0]?.documentation).toEqual([
      { text: 'Do depósito.' },
    ]);
  });
});

describe('InterfacesTab: remover', () => {
  const graph = {
    nodes: [
      block({
        id: 'a',
        type: 'automated-task',
        data: { label: 'Reservar', operationRef: 'o-reservar' },
      }),
    ],
    edges: [],
  };
  const refusal = 'Não dá para remover: está em uso em bloco "Reservar".';

  it('recusa a operação e a interface em uso, dizendo onde', () => {
    const seen = open({ graph });

    click('Remover a operação Reservar itens');
    expect(within(region(RESERVE)).getByText(refusal)).toBeTruthy();
    click('Remover a interface Estoque');
    expect(within(region(STOCK)).getAllByText(refusal)).toHaveLength(2);
    expect(seen.current).toEqual(SERVICE_DECLARATIONS);
  });

  it('tira a operação e a interface que ninguém usa, e a oferta dela', () => {
    const seen = open();

    click('Remover a operação Avisar o depósito');
    expect(seen.current.interfaces[0]?.operations).toHaveLength(1);
    click('Remover a interface Estoque');

    expect(seen.current.interfaces.map(({ id }) => id)).toEqual(['i-cobranca']);
    expect(seen.current.supportedInterfaceRefs).toEqual([]);
  });

  it.each([
    ['a mensagem', 'Mensagens', 'Remover a mensagem estoque.reservado'],
    ['o erro', 'Erros', 'Remover o erro Sem estoque'],
  ])('recusa tirar %s que uma operação usa', (_what, tab, button) => {
    open({
      initial: { ...SERVICE_DECLARATIONS, eventDefinitions: [] },
    });
    fireEvent.click(screen.getByRole('tab', { name: tab }));

    click(button);

    expect(
      screen.getByText(
        'Não dá para remover: está em uso em operação "Reservar itens" da interface "Estoque".',
      ),
    ).toBeTruthy();
  });
});

describe('InterfacesTab: o que falta e quem só lê', () => {
  const broken: Declarations = {
    ...EMPTY_DECLARATIONS,
    interfaces: [
      {
        id: 'i-1',
        name: '',
        operations: [
          {
            id: 'o-1',
            name: '',
            inMessageRef: 'sumiu',
            errorRefs: ['e-sumiu'],
          },
        ],
      },
    ],
    supportedInterfaceRefs: ['i-sumiu', 'i-1', 'i-1'],
  };

  it('mantém à vista as referências ao que não existe, e as tira', () => {
    const seen = open({ initial: broken });

    expect(screen.getByText(/O processo não tem erro definido/)).toBeTruthy();
    expect(
      screen.getByRole<HTMLSelectElement>('combobox', {
        name: 'Mensagem de entrada',
      }).selectedOptions[0]?.text,
    ).toBe('Mensagem que não existe');
    fireEvent.click(check('Operação o-1', 'Erro que não existe'));
    fireEvent.click(check('Interfaces oferecidas', 'Interface que não existe'));

    expect(operationOf(seen.current, 0)?.errorRefs).toEqual([]);
    expect(seen.current.supportedInterfaceRefs).toEqual(['i-1', 'i-1']);
    expect(
      screen.queryByRole('region', { name: 'Interfaces oferecidas' }),
    ).toBeNull();
  });

  it('oferece a mensagem e o erro que ainda não têm nome', () => {
    open({
      initial: {
        ...broken,
        messages: [{ id: 'm-1', name: '' }],
        errors: [{ id: 'e-1', name: '', errorCode: '' }],
      },
    });
    const place = within(region('Operação o-1'));

    expect(
      place.getAllByRole('option', { name: 'Mensagem sem nome' }),
    ).toHaveLength(2);
    expect(check('Operação o-1', 'Erro sem nome').checked).toBe(false);
  });

  it('para quem só lê, mostra tudo sem edição', () => {
    open({ readOnly: true });

    const place = within(region('Interfaces de serviço'));
    for (const role of ['textbox', 'combobox', 'checkbox']) {
      for (const field of place.getAllByRole<HTMLInputElement>(role)) {
        expect(field.disabled).toBe(true);
      }
    }
    expect(place.queryByRole('button')).toBeNull();
  });
});
