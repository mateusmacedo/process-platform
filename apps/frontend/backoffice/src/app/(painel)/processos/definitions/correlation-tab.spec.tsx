import { fireEvent, screen, within } from '@testing-library/react';

import {
  type CorrelationProperty,
  type Declarations,
  EMPTY_DECLARATIONS,
} from '../model/declarations';
import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { STRUCTURED_ITEM } from '../model/structured-payload-test-kit';
import {
  type DefinitionsHarnessParams,
  openDefinitionsTab,
} from './definitions-test-kit';

const PROPERTY_CARD = 'Propriedade de correlação Valor do pedido';
const KEY_CARD = 'Chave de correlação Pedido';

const openTab = (params: DefinitionsHarnessParams) =>
  openDefinitionsTab({ ...params, tab: 'Correlação' });

const region = (name: string) => screen.getByRole('region', { name });

const row = (message: string) =>
  screen.getByRole('listitem', { name: `Valor na mensagem ${message}` });

function choose(within_: HTMLElement, label: string, value: string) {
  fireEvent.change(within(within_).getByLabelText(label), {
    target: { value },
  });
}

function issue(itemId: string, message: string): ProcessIssue {
  return { key: `codigo:${itemId}`, severity: 'error', itemId, message };
}

function withProperty(change: Partial<CorrelationProperty>): Declarations {
  const [property] = CORRELATION_DECLARATIONS.correlationProperties;
  return {
    ...CORRELATION_DECLARATIONS,
    correlationProperties: [{ ...property, ...change }],
  };
}

describe('CorrelationTab: propriedades', () => {
  it('começa vazia e cria a propriedade, que pede uma mensagem antes do valor', () => {
    const seen = openTab({ initial: EMPTY_DECLARATIONS });

    expect(
      screen.getByText('Nenhuma propriedade de correlação definida.'),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'Nova propriedade' }));
    const card = region('Propriedade de correlação propriedade_1');

    expect(
      within(card).getByText(/Crie antes, na aba Mensagens, a mensagem/),
    ).toBeDefined();
    expect(
      within(card).queryByRole('button', { name: 'Adicionar mensagem' }),
    ).toBeNull();
    expect(seen.current.correlationProperties).toEqual([
      { id: 'novo-1', name: 'propriedade_1', retrievalExpressions: [] },
    ]);
  });

  it('muda o nome, o tipo e a documentação, e mostra o id no lugar do nome que falta', () => {
    const seen = openTab({ initial: CORRELATION_DECLARATIONS });
    const card = region(PROPERTY_CARD);

    choose(card, 'Tipo', 'date');
    choose(card, 'Documentação', 'O total do pedido.');
    choose(card, 'Nome', '');

    expect(region('Propriedade de correlação p-valor')).toBe(card);
    expect(seen.current.correlationProperties[0]).toMatchObject({
      name: undefined,
      type: 'date',
      documentation: [{ text: 'O total do pedido.' }],
    });
    choose(card, 'Tipo', '');
    expect(seen.current.correlationProperties[0].type).toBeUndefined();
  });

  it('oferece como tipo as estruturas que não são coleção e mantém à vista a que não serve', () => {
    openTab({
      initial: {
        ...withProperty({ type: 'lista' }),
        itemDefinitions: [
          ...CORRELATION_DECLARATIONS.itemDefinitions,
          { id: 'lista', collection: true },
          { id: 'text' },
        ],
      },
    });
    const type = within(region(PROPERTY_CARD)).getByLabelText('Tipo');
    const options = within(type).getAllByRole('option');

    expect(options.map((option) => option.textContent)).toEqual([
      'Qualquer valor simples',
      'Texto',
      'Número',
      'Data',
      'Sim ou não',
      'Estrutura pedido_invalido',
      'Estrutura pagamento',
      'lista (inválido)',
    ]);
  });

  it('acrescenta uma expressão por mensagem, com os campos da estrutura dela', () => {
    const seen = openTab({ initial: CORRELATION_DECLARATIONS });
    const add = () =>
      fireEvent.click(
        screen.getByRole('button', { name: 'Adicionar mensagem' }),
      );

    add();
    choose(row('pedido.pago'), 'Campo da mensagem', 'mensagem.valor');
    add();

    expect(
      within(row('aviso')).getByText(/Esta mensagem não leva dados/),
    ).toBeDefined();
    expect(
      screen.queryByRole('button', { name: 'Adicionar mensagem' }),
    ).toBeNull();
    expect(
      seen.current.correlationProperties[0].retrievalExpressions.slice(1),
    ).toEqual([
      { id: 'novo-1', messageRef: 'm-pago', messagePath: 'mensagem.valor' },
      { id: 'novo-2', messageRef: 'm-aviso', messagePath: '' },
    ]);
  });

  it('escreve a expressão à mão e diz que ela não é a leitura de um campo', () => {
    const seen = openTab({ initial: CORRELATION_DECLARATIONS });

    choose(row('pedido.recebido'), 'Expressão', 'mensagem.valor * 2');

    expect(
      within(row('pedido.recebido')).getByRole('option', {
        name: 'Outra expressão',
        selected: true,
      }),
    ).toBeDefined();
    expect(
      seen.current.correlationProperties[0].retrievalExpressions[0].messagePath,
    ).toBe('mensagem.valor * 2');
  });

  it('documenta a expressão e tira a linguagem que a plataforma não calcula ao reescrevê-la', () => {
    const xpath = {
      messageRef: 'm-pedido',
      messagePath: '/pedido/valor',
      language: 'http://www.w3.org/1999/XPath',
    };
    const cel = {
      messageRef: 'm-pago',
      messagePath: 'mensagem.x',
      language: 'cel',
    };
    const seen = openTab({
      initial: withProperty({ retrievalExpressions: [xpath, cel] }),
    });

    choose(row('pedido.recebido'), 'Documentação da expressão', 'O total.');
    expect(
      seen.current.correlationProperties[0].retrievalExpressions[0],
    ).toEqual({ ...xpath, documentation: [{ text: 'O total.' }] });
    choose(row('pedido.recebido'), 'Campo da mensagem', 'mensagem.valor');
    choose(row('pedido.pago'), 'Campo da mensagem', 'mensagem.valor');

    expect(seen.current.correlationProperties[0].retrievalExpressions).toEqual([
      {
        messageRef: 'm-pedido',
        messagePath: 'mensagem.valor',
        documentation: [{ text: 'O total.' }],
      },
      { ...cel, messagePath: 'mensagem.valor' },
    ]);
  });

  it('só oferece a mensagem inteira à propriedade que é uma estrutura', () => {
    const seen = openTab({ initial: CORRELATION_DECLARATIONS });
    const whole = () =>
      within(row('pedido.recebido')).queryByRole('option', {
        name: 'A mensagem inteira',
      });

    expect(whole()).toBeNull();
    choose(region(PROPERTY_CARD), 'Tipo', 'pedido_invalido');
    expect(whole()).not.toBeNull();
    choose(row('pedido.recebido'), 'Campo da mensagem', 'mensagem');

    expect(
      seen.current.correlationProperties[0].retrievalExpressions[0].messagePath,
    ).toBe('mensagem');
  });

  it('troca a mensagem e guarda a leitura só do campo que a nova também tem', () => {
    const seen = openTab({ initial: CORRELATION_DECLARATIONS });
    const written = () =>
      seen.current.correlationProperties[0].retrievalExpressions[0];

    choose(row('pedido.recebido'), 'Mensagem', 'm-pago');
    expect(written()).toMatchObject({
      messageRef: 'm-pago',
      messagePath: 'mensagem.valor',
    });
    choose(row('pedido.pago'), 'Mensagem', 'm-aviso');

    expect(written()).toMatchObject({
      messageRef: 'm-aviso',
      messagePath: '',
    });
  });

  it('oferece os campos de dentro do objeto que são do tipo da propriedade', () => {
    const seen = openTab({
      initial: {
        ...withProperty({ type: 'text' }),
        itemDefinitions: [
          STRUCTURED_ITEM,
          ...CORRELATION_DECLARATIONS.itemDefinitions.slice(1),
        ],
      },
    });
    const field = () =>
      within(row('pedido.recebido')).getByLabelText('Campo da mensagem');

    expect(
      within(field())
        .getAllByRole('option')
        .slice(1)
        .map((option) => option.textContent),
    ).toEqual(['Motivo', 'Cliente: Nome', 'Cliente: Endereço: Cidade']);
    choose(
      row('pedido.recebido'),
      'Campo da mensagem',
      'mensagem.cliente.nome',
    );
    expect(field()).toHaveProperty('value', 'mensagem.cliente.nome');
    choose(row('pedido.recebido'), 'Mensagem', 'm-pago');

    expect(
      seen.current.correlationProperties[0].retrievalExpressions[0],
    ).toMatchObject({ messageRef: 'm-pago', messagePath: '' });
  });

  it('diz que nenhum campo serve ao tipo e mantém à vista o que a expressão já lê', () => {
    openTab({ initial: withProperty({ type: 'boolean' }) });

    expect(
      within(row('pedido.recebido')).getByRole('option', {
        name: 'valor',
        selected: true,
      }),
    ).toBeDefined();
    choose(row('pedido.recebido'), 'Mensagem', 'm-pago');
    choose(row('pedido.pago'), 'Expressão', '');

    expect(
      within(row('pedido.pago')).getByText(/Nenhum campo desta mensagem é/),
    ).toBeDefined();
  });

  it('mantém à vista a mensagem que não existe mais e a remove', () => {
    const seen = openTab({
      initial: withProperty({
        retrievalExpressions: [
          { messageRef: 'm-sumiu', messagePath: 'mensagem.valor' },
        ],
      }),
    });
    const stray = row('mensagem que não existe');

    expect(within(stray).queryByLabelText('Campo da mensagem')).toBeNull();
    fireEvent.click(
      within(stray).getByRole('button', {
        name: 'Remover o valor na mensagem mensagem que não existe',
      }),
    );

    expect(seen.current.correlationProperties[0].retrievalExpressions).toEqual(
      [],
    );
  });

  it('mostra o problema da expressão no campo dela e o da propriedade no cartão', () => {
    openTab({
      initial: CORRELATION_DECLARATIONS,
      issues: [
        issue('p-valor.m-pedido', 'A expressão está vazia.'),
        issue('p-valor', 'O tipo não serve.'),
      ],
    });
    const input = within(row('pedido.recebido')).getByLabelText('Expressão');
    const noteId = input.getAttribute('aria-describedby') ?? '';

    expect(document.getElementById(noteId)?.textContent).toBe(
      'A expressão está vazia.',
    );
    expect(screen.getAllByText('A expressão está vazia.')).toHaveLength(1);
    expect(
      within(region(PROPERTY_CARD)).getByText('O tipo não serve.'),
    ).toBeDefined();
  });

  it('recusa remover a propriedade de uma chave e remove a sem uso', () => {
    const seen = openTab({ initial: CORRELATION_DECLARATIONS });
    const remove = () =>
      fireEvent.click(
        screen.getByRole('button', {
          name: 'Remover a propriedade de correlação Valor do pedido',
        }),
      );

    remove();
    expect(screen.getByRole('alert').textContent).toContain(
      'chave de correlação "Pedido"',
    );
    fireEvent.click(
      screen.getByRole('button', {
        name: 'Remover a chave de correlação Pedido',
      }),
    );
    remove();

    expect(seen.current.correlationProperties).toEqual([]);
    expect(seen.current.correlationKeys).toEqual([]);
  });
});

describe('CorrelationTab: chaves', () => {
  it('começa vazia, cria a chave e pede antes uma propriedade', () => {
    const seen = openTab({ initial: EMPTY_DECLARATIONS });

    expect(
      screen.getByText(/Sem chave, a mensagem casa só pelo nome/),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'Nova chave' }));

    expect(
      within(region('Chave de correlação chave_1')).getByText(
        'Crie antes uma propriedade de correlação.',
      ),
    ).toBeDefined();
    expect(seen.current.correlationKeys).toEqual([
      { id: 'novo-1', name: 'chave_1', correlationPropertyRefs: [] },
    ]);
  });

  it('muda o nome e a documentação e escolhe as propriedades', () => {
    const seen = openTab({ initial: CORRELATION_DECLARATIONS });
    fireEvent.click(screen.getByRole('button', { name: 'Nova propriedade' }));
    const card = region(KEY_CARD);

    fireEvent.click(
      within(card).getByRole('checkbox', { name: 'propriedade_1' }),
    );
    expect(seen.current.correlationKeys[0].correlationPropertyRefs).toEqual([
      'p-valor',
      'novo-1',
    ]);
    fireEvent.click(
      within(card).getByRole('checkbox', { name: 'Valor do pedido' }),
    );
    choose(card, 'Documentação', 'Acha o pedido.');
    choose(card, 'Nome', '');

    expect(region('Chave de correlação k-pedido')).toBe(card);
    expect(seen.current.correlationKeys[0]).toMatchObject({
      name: undefined,
      correlationPropertyRefs: ['novo-1'],
      documentation: [{ text: 'Acha o pedido.' }],
    });
  });

  it('mostra a propriedade que não existe, para poder tirá-la, e o problema da chave', () => {
    const [key] = CORRELATION_DECLARATIONS.correlationKeys;
    const seen = openTab({
      initial: {
        ...CORRELATION_DECLARATIONS,
        correlationKeys: [
          { ...key, correlationPropertyRefs: ['p-valor', 'p-sumiu'] },
        ],
      },
      issues: [
        issue('k-pedido.p-sumiu', 'A chave refere o que não existe.'),
        issue('k-pedido.p-valor.m-pago', 'Falta a expressão da propriedade.'),
      ],
    });
    const card = region(KEY_CARD);

    expect(
      within(card).getByText('A chave refere o que não existe.'),
    ).toBeDefined();
    expect(
      within(card).getByText('Falta a expressão da propriedade.'),
    ).toBeDefined();
    fireEvent.click(
      within(card).getByRole('checkbox', {
        name: 'Propriedade que não existe',
      }),
    );

    expect(seen.current.correlationKeys[0].correlationPropertyRefs).toEqual([
      'p-valor',
    ]);
  });
});

describe('CorrelationTab: chave com assinatura', () => {
  it('recusa remover a chave que uma assinatura calcula', () => {
    const seen = openTab({ initial: SUBSCRIBED_DECLARATIONS });

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Remover a chave de correlação Pedido',
      }),
    );

    expect(screen.getByRole('alert').textContent).toContain(
      'assinatura da chave "Pedido"',
    );
    expect(seen.current).toBe(SUBSCRIBED_DECLARATIONS);
  });
});

describe('CorrelationTab: só leitura', () => {
  it('mostra a correlação sem edição', () => {
    openTab({ initial: CORRELATION_DECLARATIONS, readOnly: true });

    expect(
      within(row('pedido.recebido'))
        .getByLabelText('Expressão')
        .matches(':disabled'),
    ).toBe(true);
    expect(
      within(region(KEY_CARD))
        .getByRole('checkbox', { name: 'Valor do pedido' })
        .matches(':disabled'),
    ).toBe(true);
    for (const name of [/^Nova/, /^Remover/, /^Adicionar/]) {
      expect(screen.queryByRole('button', { name })).toBeNull();
    }
  });
});
