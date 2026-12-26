import { fireEvent, render, screen, within } from '@testing-library/react';
import { useRef, useState } from 'react';

import { apiResponse } from '@/shared/api/api-test-kit';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';

import type { DeclarationChange } from '../declaration-commands';
import type { Graph } from '../model/blocks';
import { SHOP_COLLABORATION } from '../model/collaboration-test-kit';
import { type Declarations, EMPTY_DECLARATIONS } from '../model/declarations';
import { SAMPLE_DECLARATIONS } from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { PURCHASE_ITEM } from '../model/item-structure-test-kit';
import { processesWithSides } from './collaboration-tab-test-kit';
import { DefinitionsButton } from './definitions-button';
import { DefinitionsDialog } from './definitions-dialog';

const EMPTY_GRAPH: Graph = { nodes: [], edges: [] };

const GRAPH_WITH_USES: Graph = {
  nodes: [
    {
      id: 'borda',
      type: 'exception',
      position: { x: 0, y: 0 },
      data: {
        label: 'Recusa',
        eventDefinitions: [{ id: 'd-1', type: 'error', errorRef: 'e-estoque' }],
        eventDefinitionRefs: ['r-1'],
      },
    },
  ],
  edges: [],
};

interface HarnessProps {
  readonly initial: Declarations;
  readonly graph?: Graph;
  readonly issues?: readonly ProcessIssue[];
  readonly readOnly?: boolean;
  readonly seen: { current: Declarations };
  readonly onClose?: () => void;
}

function Harness({
  initial,
  graph = EMPTY_GRAPH,
  issues = [],
  readOnly = false,
  seen,
  onClose = () => {},
}: Readonly<HarnessProps>) {
  const [declarations, setDeclarations] = useState(initial);
  const created = useRef(0);
  seen.current = declarations;
  return (
    <DefinitionsDialog
      declarations={declarations}
      graph={graph}
      issues={issues}
      readOnly={readOnly}
      onClose={onClose}
      editor={{
        changeDeclarations: ({ update }: DeclarationChange) =>
          setDeclarations(update),
        createId: () => `novo-${++created.current}`,
        pinDataKeys: () => {},
        canUndo: false,
        canRedo: false,
        undo: () => {},
        redo: () => {},
      }}
    />
  );
}

function open(props: Omit<HarnessProps, 'seen'>) {
  const seen = { current: props.initial };
  render(<Harness {...props} seen={seen} />);
  return seen;
}

function commit(input: HTMLElement, value: string) {
  fireEvent.change(input, { target: { value } });
  fireEvent.blur(input);
}

const region = (name: string) => screen.getByRole('region', { name });

describe('DefinitionsDialog: itens de dados', () => {
  it('começa vazio e cria um item com campos', () => {
    const seen = open({ initial: EMPTY_DECLARATIONS });

    expect(screen.getByText(/Nenhum item de dados definido/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'Novo item de dados' }));
    const card = region('Item de dados estrutura_1');
    fireEvent.click(
      within(card).getByRole('button', { name: 'Adicionar campo' }),
    );

    expect(seen.current.itemDefinitions[0].structure?.properties).toEqual({
      campo_1: { type: 'string' },
    });
  });

  it('renomeia o item com os erros que apontam para ele, recusando o nome inválido', () => {
    const seen = open({ initial: SAMPLE_DECLARATIONS });
    const card = region('Item de dados pedido_invalido');
    const identifier = within(card).getByLabelText('Identificador');

    commit(identifier, '1 erro');
    expect(within(card).getByText(/começando por letra/)).toBeDefined();
    commit(identifier, 'e-estoque');
    expect(
      within(card).getByText('Outra definição já usa esse identificador.'),
    ).toBeDefined();
    fireEvent.change(identifier, { target: { value: 'recusa' } });
    fireEvent.keyDown(identifier, { key: 'Enter' });

    expect(seen.current.itemDefinitions[0].id).toBe('recusa');
    expect(seen.current.errors[0].structureRef).toBe('recusa');
    expect(region('Item de dados recusa')).toBe(card);
  });

  it('grava a natureza, a coleção e a documentação', () => {
    const seen = open({ initial: SAMPLE_DECLARATIONS });
    const card = region('Item de dados pedido_invalido');

    fireEvent.change(within(card).getByLabelText('Natureza'), {
      target: { value: 'physical' },
    });
    fireEvent.click(within(card).getByRole('checkbox', { name: /coleção/ }));
    fireEvent.change(within(card).getByLabelText('Documentação'), {
      target: { value: 'O pedido' },
    });

    expect(seen.current.itemDefinitions[0]).toMatchObject({
      kind: 'physical',
      collection: true,
      documentation: [{ text: 'O pedido' }],
    });
    fireEvent.change(within(card).getByLabelText('Natureza'), {
      target: { value: 'information' },
    });
    fireEvent.change(within(card).getByLabelText('Documentação'), {
      target: { value: '' },
    });
    expect(seen.current.itemDefinitions[0].kind).toBe('information');
    expect(seen.current.itemDefinitions[0].documentation).toBeUndefined();
  });

  it('edita o nome, o título, o tipo, as opções e a obrigatoriedade do campo', () => {
    const seen = open({ initial: SAMPLE_DECLARATIONS });
    const field = () => screen.getByRole('listitem', { name: 'Campo valor' });
    const name = within(field()).getByLabelText('Nome do campo');

    commit(name, 'com espaço');
    expect(within(field()).getByText(/até 40 letras/)).toBeDefined();
    commit(name, 'motivo');
    expect(
      within(field()).getByText('Outro campo já tem esse nome.'),
    ).toBeDefined();
    commit(name, 'total');
    const total = screen.getByRole('listitem', { name: 'Campo total' });
    fireEvent.change(within(total).getByLabelText('Título'), {
      target: { value: 'Total' },
    });
    fireEvent.change(within(total).getByLabelText('Tipo'), {
      target: { value: 'choice' },
    });
    const options = within(total).getByLabelText('Opções (uma por linha)');
    commit(options, '  \n');
    expect(
      within(total).getByText('Informe ao menos uma opção.'),
    ).toBeDefined();
    commit(options, 'a\nb\na\n');
    fireEvent.click(
      within(total).getByRole('checkbox', { name: 'Obrigatório' }),
    );

    const structure = seen.current.itemDefinitions[0].structure;
    expect(structure?.properties.total).toEqual({
      type: 'string',
      title: 'Total',
      enum: ['a', 'b'],
    });
    expect(structure?.required).toContain('total');
  });

  it('tira a estrutura com o último campo e remove o item sem uso', () => {
    const seen = open({
      initial: {
        ...EMPTY_DECLARATIONS,
        itemDefinitions: [
          {
            id: 'so',
            structure: {
              type: 'object',
              properties: { x: { type: 'boolean' } },
            },
          },
        ],
      },
    });
    const card = region('Item de dados so');

    fireEvent.click(
      within(card).getByRole('button', { name: 'Remover o campo x' }),
    );
    expect(seen.current.itemDefinitions[0].structure).toBeUndefined();
    expect(within(card).getByText(/Sem campos/)).toBeDefined();
    fireEvent.click(
      within(card).getByRole('button', { name: 'Remover o item so' }),
    );

    expect(seen.current.itemDefinitions).toEqual([]);
  });

  it('recusa remover o item que um objeto de dados representa', () => {
    const seen = open({
      initial: { ...EMPTY_DECLARATIONS, itemDefinitions: [{ id: 'pedido' }] },
      graph: {
        nodes: [
          {
            id: 'order',
            type: 'data-object',
            position: { x: 0, y: 0 },
            data: { label: 'Pedido', itemRef: 'pedido' },
          },
        ],
        edges: [],
      },
    });
    const card = region('Item de dados pedido');

    fireEvent.click(
      within(card).getByRole('button', { name: /Remover o item/ }),
    );

    expect(within(card).getByRole('alert').textContent).toContain(
      'objeto de dados "Pedido"',
    );
    expect(seen.current.itemDefinitions).toHaveLength(1);
  });

  it('recusa remover o item em uso e mostra os problemas dele', () => {
    const seen = open({
      initial: SAMPLE_DECLARATIONS,
      issues: [
        {
          key: 'item-property-title:pedido_invalido',
          severity: 'error',
          itemId: 'pedido_invalido.motivo',
          message: 'Título longo demais.',
        },
      ],
    });
    const card = region('Item de dados pedido_invalido');

    fireEvent.click(
      within(card).getByRole('button', { name: /Remover o item/ }),
    );

    expect(within(card).getByRole('alert').textContent).toContain(
      'erro "Pedido inválido"',
    );
    expect(within(card).getByText('Título longo demais.')).toBeDefined();
    expect(seen.current.itemDefinitions).toHaveLength(1);
  });
});

function openErrors(props: Omit<HarnessProps, 'seen'>) {
  const seen = open(props);
  fireEvent.click(screen.getByRole('tab', { name: 'Erros' }));
  return seen;
}

describe('DefinitionsDialog: erros', () => {
  it('começa vazio, cria um erro e edita os dados dele', () => {
    const seen = openErrors({
      initial: {
        ...EMPTY_DECLARATIONS,
        itemDefinitions: SAMPLE_DECLARATIONS.itemDefinitions,
      },
    });

    expect(screen.getByText(/Nenhum erro definido/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'Novo erro' }));
    const card = region('Erro erro_1');
    fireEvent.change(within(card).getByLabelText('Nome'), {
      target: { value: '' },
    });
    const renamed = region('Erro sem nome');
    fireEvent.change(within(renamed).getByLabelText('Código'), {
      target: { value: '' },
    });
    fireEvent.change(within(renamed).getByLabelText('Dados que o erro leva'), {
      target: { value: 'pedido_invalido' },
    });
    fireEvent.change(within(renamed).getByLabelText('Documentação'), {
      target: { value: 'Quando usar' },
    });

    expect(seen.current.errors[0]).toEqual({
      id: 'novo-1',
      name: '',
      structureRef: 'pedido_invalido',
      documentation: [{ text: 'Quando usar' }],
    });
    fireEvent.change(within(renamed).getByLabelText('Código'), {
      target: { value: 'X1' },
    });
    fireEvent.change(within(renamed).getByLabelText('Dados que o erro leva'), {
      target: { value: '' },
    });
    expect(seen.current.errors[0].errorCode).toBe('X1');
    expect(seen.current.errors[0].structureRef).toBeUndefined();
  });

  it('mostra a estrutura inválida e recusa remover o erro em uso', () => {
    const seen = openErrors({
      initial: {
        ...SAMPLE_DECLARATIONS,
        itemDefinitions: [],
      },
      graph: GRAPH_WITH_USES,
    });
    const card = region('Erro Sem estoque');

    expect(
      within(region('Erro Pedido inválido')).getByRole('option', {
        name: 'pedido_invalido (inválido)',
      }),
    ).toBeDefined();
    fireEvent.click(
      within(card).getByRole('button', { name: 'Remover o erro Sem estoque' }),
    );

    expect(within(card).getByRole('alert').textContent).toContain(
      'bloco "Recusa"',
    );
    expect(seen.current.errors).toHaveLength(2);
  });

  it('dá ao erro a estrutura com grupos e listas, com o problema apontado no cartão', () => {
    const seen = openErrors({
      initial: {
        ...EMPTY_DECLARATIONS,
        itemDefinitions: [PURCHASE_ITEM],
        errors: [
          { id: 'e-1', name: 'Falha' },
          { id: 'e-2', name: 'Recusa' },
        ],
      },
      issues: [
        {
          key: 'repeated-error-name:e-1',
          severity: 'error',
          itemId: 'e-1',
          message: 'O nome "Falha" se repete.',
        },
      ],
    });
    const card = within(region('Erro Falha'));

    fireEvent.change(card.getByLabelText('Dados que o erro leva'), {
      target: { value: 'pedido' },
    });

    expect(seen.current.errors).toEqual([
      { id: 'e-1', name: 'Falha', structureRef: 'pedido' },
      { id: 'e-2', name: 'Recusa' },
    ]);
    expect(card.getByText(/"Falha" se repete/)).toBeDefined();
    expect(card.queryByText(/campos simples/)).toBeNull();
  });

  it('remove o erro sem uso', () => {
    const seen = openErrors({
      initial: {
        ...EMPTY_DECLARATIONS,
        errors: SAMPLE_DECLARATIONS.errors,
      },
    });

    fireEvent.click(
      screen.getByRole('button', { name: 'Remover o erro Sem estoque' }),
    );

    expect(seen.current.errors.map((error) => error.id)).toEqual(['e-pedido']);
  });

  it('cria, escolhe o erro e remove uma definição reutilizável', () => {
    const seen = openErrors({
      initial: {
        ...EMPTY_DECLARATIONS,
        errors: SAMPLE_DECLARATIONS.errors,
      },
    });

    fireEvent.click(
      screen.getByRole('button', { name: 'Nova definição reutilizável' }),
    );
    const select = () =>
      screen.getByRole('combobox', { name: /^Definição reutilizável 1:/ });
    fireEvent.change(select(), { target: { value: 'e-estoque' } });
    expect(seen.current.eventDefinitions[0]).toMatchObject({
      type: 'error',
      errorRef: 'e-estoque',
    });
    fireEvent.change(select(), { target: { value: '' } });
    expect(seen.current.eventDefinitions[0]).toEqual({
      id: 'novo-1',
      type: 'error',
    });
    const row = screen.getByRole('listitem', {
      name: 'Definição reutilizável 1: qualquer erro',
    });
    fireEvent.change(within(row).getByLabelText('Documentação'), {
      target: { value: 'Geral' },
    });
    expect(seen.current.eventDefinitions[0].documentation).toEqual([
      { text: 'Geral' },
    ]);
    fireEvent.click(within(row).getByRole('button', { name: /^Remover:/ }));

    expect(seen.current.eventDefinitions).toEqual([]);
  });

  it('mostra e muda a documentação da definição reutilizável sem perder as extensões', () => {
    const seen = openErrors({
      initial: {
        ...EMPTY_DECLARATIONS,
        eventDefinitions: [
          {
            id: 'r-1',
            type: 'error',
            documentation: [{ text: 'Antiga' }],
            extensionElements: { origem: 'x' },
          },
        ],
      },
    });
    const field = within(
      screen.getByRole('listitem', { name: /^Definição reutilizável 1:/ }),
    ).getByLabelText<HTMLTextAreaElement>('Documentação');
    expect(field.value).toBe('Antiga');

    fireEvent.change(field, { target: { value: 'Nova' } });

    expect(seen.current.eventDefinitions).toEqual([
      {
        id: 'r-1',
        type: 'error',
        documentation: [{ text: 'Nova' }],
        extensionElements: { origem: 'x' },
      },
    ]);
  });

  it('recusa remover a definição referida e mostra a referência perdida', () => {
    const seen = openErrors({
      initial: {
        ...EMPTY_DECLARATIONS,
        eventDefinitions: [{ id: 'r-1', type: 'error', errorRef: 'sumiu' }],
      },
      graph: GRAPH_WITH_USES,
    });
    const row = screen.getByRole('listitem', {
      name: 'Definição reutilizável 1: erro que não existe',
    });

    expect(
      within(row).getByRole('option', { name: 'Erro que não existe' }),
    ).toBeDefined();
    fireEvent.click(within(row).getByRole('button', { name: /^Remover:/ }));

    expect(within(row).getByRole('alert')).toBeDefined();
    expect(seen.current.eventDefinitions).toHaveLength(1);
  });
});

describe('DefinitionsDialog: só leitura', () => {
  it('mostra sem edição e fecha', () => {
    const onClose = vi.fn();
    openErrors({ initial: EMPTY_DECLARATIONS, readOnly: true, onClose });

    expect(screen.getByText(/só pode ler este processo/)).toBeDefined();
    expect(screen.queryByRole('button', { name: 'Novo erro' })).toBeNull();
    expect(
      screen.queryByRole('heading', { name: 'Definições reutilizáveis' }),
    ).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Fechar' }));

    expect(onClose).toHaveBeenCalled();
  });

  it('desliga os campos dos itens', () => {
    open({ initial: SAMPLE_DECLARATIONS, readOnly: true });

    expect(
      screen.queryByRole('button', { name: 'Novo item de dados' }),
    ).toBeNull();
    expect(screen.queryByRole('button', { name: /Remover/ })).toBeNull();
    expect(
      screen.getByLabelText('Identificador').hasAttribute('disabled'),
    ).toBe(true);
  });
});

describe('DefinitionsDialog: troca de tipo do campo', () => {
  it('tira as opções ao deixar de ser lista de opções', () => {
    const seen = open({ initial: SAMPLE_DECLARATIONS });
    const type = () =>
      within(
        screen.getByRole('listitem', { name: 'Campo valor' }),
      ).getByLabelText('Tipo');

    const value = () =>
      seen.current.itemDefinitions[0].structure?.properties.valor;

    fireEvent.change(type(), { target: { value: 'choice' } });
    expect(value()).toEqual({ type: 'string', enum: ['Opção 1'] });
    fireEvent.change(type(), { target: { value: 'number' } });

    expect(value()).toEqual({ type: 'number' });
  });
});

describe('DefinitionsDialog: nomes em branco', () => {
  const unnamed: Declarations = {
    ...EMPTY_DECLARATIONS,
    itemDefinitions: [
      {
        id: 'i-1',
        structure: {
          type: 'object',
          properties: { '': { type: 'string' } },
        },
      },
    ],
    errors: [{ id: 'e-vazio', name: '' }],
    eventDefinitions: [{ id: 'r-1', type: 'error', errorRef: 'e-vazio' }],
  };

  it('rotula o campo e o erro sem nome, e a leitura não remove', () => {
    open({ initial: unnamed, readOnly: true });

    expect(
      screen.getByRole('listitem', { name: 'Campo sem nome' }),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('tab', { name: 'Erros' }));

    expect(screen.getByRole('option', { name: 'Erro sem nome' })).toBeDefined();
    expect(screen.queryByRole('button', { name: /^Remover/ })).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Nova definição reutilizável' }),
    ).toBeNull();
  });
});

describe('DefinitionsButton', () => {
  const issue: ProcessIssue = {
    key: 'missing-error-name:e-1',
    severity: 'error',
    itemId: 'e-1',
    message: 'Erro sem nome.',
  };

  it('conta só os problemas das definições', () => {
    const onOpen = vi.fn();
    render(
      <DefinitionsButton
        issues={[issue, { ...issue, key: 'n', nodeId: 'n' }]}
        onOpen={onOpen}
      />,
    );

    const button = screen.getByRole('button', { name: /Definições/ });
    fireEvent.click(button);

    expect(button.textContent).toContain('1 problema');
    expect(onOpen).toHaveBeenCalled();
  });

  it('não mostra aviso sem problemas e usa o plural', () => {
    const { rerender } = render(
      <DefinitionsButton issues={[]} onOpen={() => {}} />,
    );
    expect(screen.getByRole('button').textContent).toBe('Definições');

    rerender(
      <DefinitionsButton
        issues={[issue, { ...issue, key: 'x', itemId: 'e-2' }]}
        onOpen={() => {}}
      />,
    );

    expect(screen.getByRole('button').textContent).toContain('2 problemas');
  });
});

describe('DefinitionsDialog: mensagens', () => {
  const MESSAGE_ONLY: Declarations = {
    ...EMPTY_DECLARATIONS,
    itemDefinitions: SAMPLE_DECLARATIONS.itemDefinitions,
    messages: [
      { id: 'm-pedido', name: 'pedido.recebido', itemRef: 'pedido_invalido' },
    ],
  };

  function openMessages(props: Omit<HarnessProps, 'seen'>) {
    const seen = open(props);
    fireEvent.click(screen.getByRole('tab', { name: 'Mensagens' }));
    return seen;
  }

  it('começa vazia e cria a mensagem só com o nome, sem código', () => {
    const seen = openMessages({ initial: EMPTY_DECLARATIONS });

    expect(screen.getByText(/Nenhuma mensagem definida/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'Nova mensagem' }));
    const card = region('Mensagem mensagem_1');

    expect(within(card).queryByLabelText('Código')).toBeNull();
    expect(within(card).getByText(/pelo nome que a mensagem/)).toBeDefined();
    expect(seen.current.messages).toEqual([
      { id: 'novo-1', name: 'mensagem_1' },
    ]);
  });

  it('grava a estrutura no itemRef e não oferece a que é coleção', () => {
    const [item] = SAMPLE_DECLARATIONS.itemDefinitions;
    const seen = openMessages({
      initial: {
        ...EMPTY_DECLARATIONS,
        itemDefinitions: [item, { id: 'lista', collection: true }],
        messages: [{ id: 'm-1', name: 'aviso' }],
      },
    });
    const structure = within(region('Mensagem aviso')).getByLabelText(
      'Dados que a mensagem leva',
    );

    expect(
      within(structure).queryByRole('option', { name: 'lista' }),
    ).toBeNull();
    fireEvent.change(structure, { target: { value: 'pedido_invalido' } });

    expect(seen.current.messages[0]).toEqual({
      id: 'm-1',
      name: 'aviso',
      itemRef: 'pedido_invalido',
    });
  });

  it('muda o nome e a documentação e mostra o problema da mensagem', () => {
    const seen = openMessages({
      initial: MESSAGE_ONLY,
      issues: [
        {
          key: 'missing-message-name:m-pedido',
          severity: 'error',
          itemId: 'm-pedido',
          message: 'Uma mensagem está sem nome.',
        },
      ],
    });
    const card = region('Mensagem pedido.recebido');

    expect(within(card).getByText('Uma mensagem está sem nome.')).toBeDefined();
    fireEvent.change(within(card).getByLabelText('Documentação'), {
      target: { value: 'Chega do cliente.' },
    });
    fireEvent.change(within(card).getByLabelText('Nome'), {
      target: { value: 'pedido.criado' },
    });

    expect(seen.current.messages[0]).toMatchObject({
      name: 'pedido.criado',
      documentation: [{ text: 'Chega do cliente.' }],
    });
  });

  it('recusa remover a mensagem em uso por uma tarefa e remove a sem uso', () => {
    const inUse: Graph = {
      nodes: [
        {
          id: 'receber',
          type: 'receive-task',
          position: { x: 0, y: 0 },
          data: { label: 'Receber o pedido', messageRef: 'm-pedido' },
        },
      ],
      edges: [],
    };
    const seen = openMessages({
      initial: {
        ...MESSAGE_ONLY,
        messages: [...MESSAGE_ONLY.messages, { id: 'm-2', name: 'aviso' }],
      },
      graph: inUse,
    });

    fireEvent.click(
      screen.getByRole('button', {
        name: 'Remover a mensagem pedido.recebido',
      }),
    );
    expect(screen.getByRole('alert').textContent).toContain(
      'bloco "Receber o pedido"',
    );
    fireEvent.click(
      screen.getByRole('button', { name: 'Remover a mensagem aviso' }),
    );

    expect(seen.current.messages.map((message) => message.id)).toEqual([
      'm-pedido',
    ]);
  });

  it('só lê sem a permissão de alterar', () => {
    openMessages({ initial: MESSAGE_ONLY, readOnly: true });

    expect(
      within(region('Mensagem pedido.recebido'))
        .getByLabelText('Nome')
        .hasAttribute('disabled'),
    ).toBe(true);
    expect(screen.queryByRole('button', { name: 'Nova mensagem' })).toBeNull();
  });
});

describe('DefinitionsDialog: sinais e escalações', () => {
  function openTab(name: string) {
    const seen = open({ initial: EMPTY_DECLARATIONS });
    fireEvent.click(screen.getByRole('tab', { name }));
    return seen;
  }

  it('cria o sinal sem campo de código e o remove', () => {
    const seen = openTab('Sinais');

    expect(screen.getByText(/Nenhum sinal definido/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'Novo sinal' }));
    const card = region('Sinal sinal_1');

    expect(within(card).queryByLabelText('Código')).toBeNull();
    expect(within(card).getByText(/pelo nome que o sinal/)).toBeDefined();
    fireEvent.click(
      within(card).getByRole('button', { name: 'Remover o sinal sinal_1' }),
    );
    expect(seen.current.signals).toEqual([]);
  });

  it('cria a escalação, muda o código e cria a definição reutilizável', () => {
    const seen = openTab('Escalações');

    fireEvent.click(screen.getByRole('button', { name: 'Nova escalação' }));
    fireEvent.change(
      within(region('Escalação escalacao_1')).getByLabelText('Código'),
      { target: { value: 'AT' } },
    );
    fireEvent.click(
      screen.getByRole('button', { name: 'Nova definição reutilizável' }),
    );

    expect(seen.current.escalations).toMatchObject([
      { name: 'escalacao_1', escalationCode: 'AT' },
    ]);
    expect(seen.current.eventDefinitions).toMatchObject([
      { type: 'escalation' },
    ]);
  });
});

describe('DefinitionsDialog: colaboração', () => {
  const declarations: Declarations = {
    ...SAMPLE_DECLARATIONS,
    collaboration: SHOP_COLLABORATION,
  };
  const selectedTab = () =>
    screen.getByRole('tab', { selected: true }).textContent;

  function renderDialog(issue?: ProcessIssue) {
    render(
      <ProcessProviders processes={processesWithSides()}>
        <DefinitionsDialog
          declarations={declarations}
          graph={EMPTY_GRAPH}
          issues={[]}
          readOnly={false}
          issue={issue}
          onClose={() => {}}
          editor={{
            changeDeclarations: () => {},
            createId: () => 'novo',
            pinDataKeys: () => {},
            canUndo: false,
            canRedo: false,
            undo: () => {},
            redo: () => {},
          }}
        />
      </ProcessProviders>,
    );
  }

  beforeEach(() => {
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>(async () => apiResponse({ body: { items: [] } })),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('é a última aba e mostra os participantes, lendo os parceiros pelo BFF', async () => {
    renderDialog();
    const tabs = screen.getAllByRole('tab').map((tab) => tab.textContent);

    expect(selectedTab()).toBe('Itens de dados');
    expect(tabs.at(-1)).toBe('Colaboração');
    fireEvent.click(screen.getByRole('tab', { name: 'Colaboração' }));

    expect(region('Participante: Fornecedor')).toBeDefined();
    expect(
      await screen.findByText(/Nenhuma empresa nem papel cadastrado/),
    ).toBeDefined();
  });

  it('abre na aba do problema que a pessoa escolheu', async () => {
    renderDialog({
      key: 'participant-self-repeated:p-fornecedor',
      message: 'Repete o próprio processo.',
      severity: 'error',
      itemId: 'p-fornecedor',
    });

    expect(selectedTab()).toBe('Colaboração');
    expect(
      await screen.findByText(/Nenhuma empresa nem papel cadastrado/),
    ).toBeDefined();
  });
});
