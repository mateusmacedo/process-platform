import { fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import { serviceEventOf } from '../block-catalog-test-kit';
import type { BlockData, BlockKind } from '../model/blocks';
import type { Declarations, EventRole } from '../model/declarations';
import {
  EVENT_DECLARATIONS,
  SAMPLE_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { STRUCTURED_DECLARATIONS } from '../model/structured-payload-test-kit';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { EventDefinitions } from './event-definitions';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';

interface HarnessProps {
  readonly role: EventRole;
  readonly kind: BlockKind;
  readonly data: BlockData;
  readonly declarations: Declarations;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommandsMock;
}

function Harness({
  role,
  kind,
  data,
  declarations,
  issues,
  commands,
}: Readonly<HarnessProps>) {
  const graph = toProcessGraph({
    nodes: [
      {
        id: 'ev',
        type: kind,
        position: { x: 0, y: 0 },
        data,
      },
    ],
    edges: [],
  });
  const [node, setNode] = useState<ProcessNode>(graph.nodes[0]);
  commands.updateBlock.mockImplementation(({ patch }) =>
    setNode((current) => ({
      ...current,
      data: { ...current.data, ...patch },
    })),
  );
  return (
    <EventDefinitions
      block={{
        node,
        graph,
        role,
        types: serviceEventOf(kind)?.types ?? [],
        declarations,
        issues,
        commands,
      }}
    />
  );
}

interface OpenParams {
  readonly role: EventRole;
  readonly kind?: BlockKind;
  readonly data?: Partial<BlockData>;
  readonly declarations?: Declarations;
  readonly issues?: readonly ProcessIssue[];
}

function open(params: OpenParams): PanelCommandsMock {
  const {
    role,
    kind = role === 'throw' ? 'end' : 'exception',
    data,
    declarations = SAMPLE_DECLARATIONS,
    issues = [],
  } = params;
  let count = 0;
  const commands = panelCommandsMock();
  commands.createId.mockImplementation(() => `id-${++count}`);
  render(
    <Harness
      role={role}
      kind={kind}
      data={{ label: 'Evento', ...data }}
      declarations={declarations}
      issues={issues}
      commands={commands}
    />,
  );
  return commands;
}

function lastPatch(commands: PanelCommandsMock) {
  return commands.updateBlock.mock.calls.at(-1)?.[0].patch;
}

const row = (position: number) =>
  screen.getByRole('listitem', { name: `Erro ${position}` });

const click = (name: string) =>
  fireEvent.click(screen.getByRole('button', { name }));

describe('EventDefinitions: Fim de erro', () => {
  it('adiciona o erro, escolhe e preenche a carga dele', () => {
    const commands = open({ role: 'throw' });

    expect(screen.getByText(/encerra o caminho/)).toBeDefined();
    click('Adicionar erro');
    fireEvent.change(within(row(1)).getByLabelText('Erro 1'), {
      target: { value: 'e-pedido' },
    });
    fireEvent.change(screen.getByLabelText('Motivo (obrigatório)'), {
      target: { value: 'etapas.a.b' },
    });

    expect(lastPatch(commands)?.eventInputs).toEqual([
      {
        definitionId: 'id-1',
        mappings: [{ id: 'id-2', key: 'motivo', expression: 'etapas.a.b' }],
      },
    ]);
    expect(commands.updateBlock).toHaveBeenLastCalledWith(
      expect.objectContaining({ typing: 'id-1.motivo' }),
    );
    expect(screen.getByLabelText('origem')).toBeDefined();
  });

  it('leva o objeto e a lista inteiros, cada um com uma expressão só', () => {
    const commands = open({
      role: 'throw',
      data: {
        eventDefinitions: [{ id: 'd-1', type: 'error', errorRef: 'e-pedido' }],
      },
      declarations: STRUCTURED_DECLARATIONS,
    });

    expect(
      screen.getByText(/devolve o objeto inteiro, como \{'nome': /),
    ).toBeDefined();
    expect(screen.queryByLabelText('Nome (obrigatório)')).toBeNull();
    fireEvent.change(screen.getByLabelText('Cliente'), {
      target: { value: "{'nome': etapas.pedido.nome}" },
    });
    fireEvent.change(screen.getByLabelText('Itens'), {
      target: { value: 'etapas.pedido.itens' },
    });

    expect(lastPatch(commands)?.eventInputs).toEqual([
      {
        definitionId: 'd-1',
        mappings: [
          {
            id: 'id-1',
            key: 'cliente',
            expression: "{'nome': etapas.pedido.nome}",
          },
          { id: 'id-2', key: 'itens', expression: 'etapas.pedido.itens' },
        ],
      },
    ]);
  });

  it('mostra a expressão de um campo que saiu e a remove', () => {
    const commands = open({
      role: 'throw',
      data: {
        eventDefinitions: [{ id: 'd-1', type: 'error', errorRef: 'e-pedido' }],
        eventInputs: [
          {
            definitionId: 'd-1',
            mappings: [{ id: 'm-1', key: 'velho', expression: '1' }],
          },
        ],
      },
    });

    expect(screen.getByText(/"velho" não é um campo/)).toBeDefined();
    click('Remover a expressão de velho');

    expect(lastPatch(commands)?.eventInputs).toEqual([
      { definitionId: 'd-1', mappings: [] },
    ]);
  });

  it('mostra o problema do campo e o erro que não existe', () => {
    open({
      role: 'throw',
      data: {
        eventDefinitions: [
          { id: 'd-1', type: 'error', errorRef: 'sumiu' },
          { id: 'd-2', type: 'error', errorRef: 'e-pedido' },
        ],
      },
      issues: [
        {
          key: 'unknown-error:ev:d-1',
          severity: 'error',
          nodeId: 'ev',
          itemId: 'd-1',
          message: 'O erro escolhido não existe.',
        },
        {
          key: 'missing-payload-property:ev:d-2.motivo',
          severity: 'error',
          nodeId: 'ev',
          itemId: 'd-2.motivo',
          message: 'Preencha o motivo.',
        },
      ],
    });

    expect(screen.getByText('O erro escolhido não existe.')).toBeDefined();
    expect(screen.getByText('Preencha o motivo.')).toBeDefined();
    expect(
      within(row(1)).getByRole('option', { name: 'Erro que não existe' }),
    ).toBeDefined();
  });

  it('cria um erro novo sem sair das propriedades', () => {
    const commands = open({
      role: 'throw',
      data: { eventDefinitions: [{ id: 'd-1', type: 'error' }] },
    });

    click('Novo erro');
    const create = screen.getByRole('button', { name: 'Criar e usar' });
    fireEvent.change(screen.getByLabelText('Nome do erro novo'), {
      target: { value: 'Recusado' },
    });
    expect(create.hasAttribute('disabled')).toBe(true);
    fireEvent.change(screen.getByLabelText('Código'), {
      target: { value: 'REC' },
    });
    fireEvent.click(create);

    expect(commands.createDeclarationFor).toHaveBeenCalledWith({
      nodeId: 'ev',
      definitionId: 'd-1',
      type: 'error',
      name: 'Recusado',
      code: 'REC',
    });
    expect(screen.queryByRole('button', { name: 'Criar e usar' })).toBeNull();
  });
});

describe('EventDefinitions: borda', () => {
  it.each([
    [undefined, /captura qualquer erro da atividade, e uma pessoa também/],
    [true, /captura qualquer erro da atividade, e uma pessoa também/],
    [false, /sem interromper a atividade, a borda só é acionada por uma/],
  ])(
    'diz o que aciona a borda sem gatilho (interrompe: %s)',
    (interrupting, text) => {
      open({ role: 'catch', data: { interrupting } });

      expect(screen.getByText(text)).toBeDefined();
    },
  );

  it('captura um erro, sugere a chave e interrompe a atividade', () => {
    const commands = open({ role: 'catch', data: { interrupting: false } });

    click('Adicionar erro');
    expect(lastPatch(commands)?.interrupting).toBe(true);
    fireEvent.change(within(row(1)).getByLabelText('Erro 1'), {
      target: { value: 'e-pedido' },
    });
    const key = screen.getByLabelText('Chave dos dados capturados');

    expect((key as HTMLInputElement).value).toBe('pedido_invalido');
    expect(screen.getByText(/etapas\.pedido_invalido\.motivo/)).toBeDefined();
    fireEvent.change(key, { target: { value: 'Ruim' } });
    expect(screen.getByText(/letras minúsculas/)).toBeDefined();
    fireEvent.change(key, { target: { value: '' } });
    expect(lastPatch(commands)?.eventOutputs).toBeUndefined();
    expect(commands.updateBlock).toHaveBeenLastCalledWith(
      expect.objectContaining({ typing: 'id-1' }),
    );
  });

  it('usa uma definição reutilizável e muda a ordem das definições', () => {
    const commands = open({
      role: 'catch',
      data: {
        eventDefinitions: [
          { id: 'd-1', type: 'error', errorRef: 'e-estoque' },
          { id: 'd-2', type: 'error' },
        ],
      },
    });

    fireEvent.change(screen.getByLabelText('Usar uma definição reutilizável'), {
      target: { value: 'r-1' },
    });
    expect(lastPatch(commands)?.eventDefinitionRefs).toEqual(['r-1']);
    expect(row(3).textContent).toContain('Definição reutilizável 1');
    expect(
      screen.queryByLabelText('Usar uma definição reutilizável'),
    ).toBeNull();

    click('Descer o erro 1');
    expect(lastPatch(commands)?.eventDefinitions?.[0].id).toBe('d-2');
    click('Subir o erro 2');
    expect(lastPatch(commands)?.eventDefinitions?.[0].id).toBe('d-1');
    click('Remover o erro 3');
    expect(lastPatch(commands)?.eventDefinitionRefs).toBeUndefined();
  });

  it('tira o gatilho de erro com a primeira definição e o devolve quando a última sai', () => {
    const commands = open({
      role: 'catch',
      data: { exceptionTrigger: 'error' },
    });

    click('Adicionar sinal');
    expect(lastPatch(commands)).toHaveProperty('exceptionTrigger', undefined);
    click('Remover o sinal 1');

    expect(lastPatch(commands)?.exceptionTrigger).toBe('error');
    expect(screen.getByText(/captura qualquer erro/)).toBeDefined();
  });

  it('abre a escalação ao lado da atividade, sem mexer numa borda que também captura erro', () => {
    const commands = open({ role: 'catch', data: { interrupting: true } });

    click('Adicionar escalação');
    expect(lastPatch(commands)?.interrupting).toBe(false);
    click('Adicionar erro');
    expect(lastPatch(commands)?.interrupting).toBe(true);
    click('Adicionar escalação');

    expect(lastPatch(commands)).not.toHaveProperty('interrupting');
  });

  it('adiciona um tempo só, que já nasce com uma hora', () => {
    const commands = open({
      role: 'catch',
      declarations: {
        ...SAMPLE_DECLARATIONS,
        eventDefinitions: [
          { id: 'r-tempo', type: 'timer', timeDuration: 'P2D' },
        ],
      },
    });

    click('Adicionar tempo');

    expect(lastPatch(commands)?.eventDefinitions).toEqual([
      { id: 'id-1', type: 'timer', timeDuration: 'PT1H' },
    ]);
    expect(
      screen.queryByRole('button', { name: 'Adicionar tempo' }),
    ).toBeNull();
    expect(
      screen.queryByLabelText('Usar uma definição reutilizável'),
    ).toBeNull();
    expect(
      screen.getByRole('button', { name: 'Adicionar erro' }),
    ).toBeDefined();
  });

  it('refere um tempo reutilizável e mostra quando ele dispara', () => {
    const commands = open({
      role: 'catch',
      declarations: {
        ...SAMPLE_DECLARATIONS,
        eventDefinitions: [
          { id: 'r-tempo', type: 'timer', timeDuration: 'P2D' },
        ],
      },
    });

    fireEvent.change(screen.getByLabelText('Usar uma definição reutilizável'), {
      target: { value: 'r-tempo' },
    });

    expect(lastPatch(commands)?.eventDefinitionRefs).toEqual(['r-tempo']);
    expect(
      screen.getByRole('listitem', { name: 'Tempo 1' }).textContent,
    ).toContain('após 2 dias');
  });

  it('mostra que falta o gatilho e que a declaração se repete na atividade', () => {
    open({
      role: 'catch',
      data: { eventDefinitions: [{ id: 'd-1', type: 'signal' }] },
      issues: [
        {
          key: 'boundary-without-definition:ev',
          severity: 'error',
          nodeId: 'ev',
          message: 'A borda não diz o que captura.',
        },
        {
          key: 'repeated-boundary-declaration:ev:d-1',
          severity: 'error',
          nodeId: 'ev',
          itemId: 'd-1',
          message: 'Outra borda da atividade já captura este sinal.',
        },
      ],
    });

    expect(screen.getByText('A borda não diz o que captura.')).toBeDefined();
    expect(
      screen.getByText('Outra borda da atividade já captura este sinal.'),
    ).toBeDefined();
  });

  it('cancela o erro novo', () => {
    const commands = open({
      role: 'catch',
      data: { eventDefinitions: [{ id: 'd-1', type: 'error' }] },
    });

    click('Novo erro');
    expect(screen.getByLabelText('Código (opcional)')).toBeDefined();
    click('Cancelar');

    expect(commands.createDeclarationFor).not.toHaveBeenCalled();
    expect(screen.getByRole('button', { name: 'Novo erro' })).toBeDefined();
  });
});

describe('EventDefinitions: valores em branco', () => {
  const unnamed = {
    ...SAMPLE_DECLARATIONS,
    errors: [{ id: 'e-vazio', name: '' }],
    eventDefinitions: [{ id: 'r-1', type: 'error' as const }],
  };

  it('mostra o erro sem nome e volta a não escolher', () => {
    const commands = open({
      role: 'throw',
      declarations: unnamed,
      data: {
        eventDefinitions: [{ id: 'd-1', type: 'error', errorRef: 'e-vazio' }],
      },
    });
    const select = screen.getByRole('combobox', { name: 'Erro 1' });

    expect(within(select).getByText('Erro sem nome')).toBeDefined();
    fireEvent.change(select, { target: { value: '' } });

    expect(lastPatch(commands)?.eventDefinitions).toEqual([
      { id: 'd-1', type: 'error' },
    ]);
  });

  it('usa a reutilizável no fim sem mexer na interrupção', () => {
    const commands = open({ role: 'throw', declarations: unnamed });
    const reuse = screen.getByLabelText('Usar uma definição reutilizável');

    fireEvent.change(reuse, { target: { value: '' } });
    expect(commands.updateBlock).not.toHaveBeenCalled();
    fireEvent.change(reuse, { target: { value: 'r-1' } });

    expect(lastPatch(commands)).toMatchObject({
      eventDefinitionRefs: ['r-1'],
    });
    expect(lastPatch(commands)).not.toHaveProperty('interrupting');
  });
});

describe('EventDefinitions: mensagem', () => {
  const contained = (messageRef?: string): Partial<BlockData> => ({
    eventDefinitions: [
      { id: 'd-1', type: 'message', ...(messageRef && { messageRef }) },
    ],
  });
  const choice = () => screen.getByRole('combobox', { name: 'Mensagem 1' });

  it.each<[BlockKind, EventRole]>([
    ['end', 'throw'],
    ['throw-event', 'throw'],
    ['exception', 'catch'],
    ['wait-event', 'catch'],
  ])('oferece a mensagem em %s', (kind, role) => {
    const commands = open({ role, kind, declarations: EVENT_DECLARATIONS });

    click('Adicionar mensagem');

    expect(lastPatch(commands)?.eventDefinitions).toEqual([
      { id: 'id-1', type: 'message' },
    ]);
  });

  it('envia a mensagem escolhida, com uma expressão por campo', () => {
    const commands = open({
      role: 'throw',
      declarations: EVENT_DECLARATIONS,
      data: contained(),
    });

    fireEvent.change(choice(), { target: { value: 'm-pedido' } });
    fireEvent.change(screen.getByLabelText('Motivo (obrigatório)'), {
      target: { value: 'etapas.a.b' },
    });

    expect(lastPatch(commands)).toMatchObject({
      eventDefinitions: [
        { id: 'd-1', type: 'message', messageRef: 'm-pedido' },
      ],
      eventInputs: [
        {
          definitionId: 'd-1',
          mappings: [{ id: 'id-1', key: 'motivo', expression: 'etapas.a.b' }],
        },
      ],
    });
  });

  it('recebe a mensagem escolhida, com a chave sugerida, sem forçar a interrupção', () => {
    const commands = open({
      role: 'catch',
      declarations: EVENT_DECLARATIONS,
      data: { ...contained(), interrupting: false },
    });

    fireEvent.change(choice(), { target: { value: 'm-pedido' } });

    expect(lastPatch(commands)?.eventOutputs).toEqual([
      { definitionId: 'd-1', key: 'pedido_recebido' },
    ]);
    expect(lastPatch(commands)).not.toHaveProperty('interrupting');
  });

  it('pede a escolha também na captura e mostra o que a validação aponta', () => {
    open({
      role: 'catch',
      kind: 'wait-event',
      declarations: EVENT_DECLARATIONS,
      data: contained(),
      issues: [
        {
          key: 'missing-message-reference:ev:d-1',
          severity: 'error',
          nodeId: 'ev',
          itemId: 'd-1',
          message: 'Espera: escolha a mensagem que o bloco espera.',
        },
      ],
    });

    expect(
      within(choice()).getByRole('option', { name: 'Escolha a mensagem' }),
    ).toBeDefined();
    expect(
      screen.getByText('Espera: escolha a mensagem que o bloco espera.'),
    ).toBeDefined();
  });

  it('mostra a mensagem que não existe mais', () => {
    open({
      role: 'throw',
      declarations: EVENT_DECLARATIONS,
      data: contained('sumiu'),
      issues: [
        {
          key: 'unknown-message:ev:d-1',
          severity: 'error',
          nodeId: 'ev',
          itemId: 'd-1',
          message: 'Fim: a mensagem escolhida não existe.',
        },
      ],
    });

    expect(
      within(choice()).getByRole('option', {
        name: 'Mensagem que não existe',
      }),
    ).toBeDefined();
    expect(
      screen.getByText('Fim: a mensagem escolhida não existe.'),
    ).toBeDefined();
  });
});

describe('EventDefinitions: escalação e sinal', () => {
  const withType = (type: 'escalation' | 'signal') => ({
    eventDefinitions: [{ id: 'd-1', type }],
  });

  it.each([
    ['Lançar evento', 'throw', 'throw-event', /o bloco é um marco/],
    ['espera', 'catch', 'wait-event', /escolha o evento que o bloco espera/],
  ] as const)('oferece em %s só os tipos do bloco', (_, role, kind, empty) => {
    open({ role, kind, declarations: EVENT_DECLARATIONS });

    expect(screen.getByText(empty)).toBeDefined();
    expect(screen.queryByRole('button', { name: 'Adicionar erro' })).toBeNull();
    expect(
      screen.getByRole('button', { name: 'Adicionar sinal' }),
    ).toBeDefined();
  });

  it.each([
    ['Adicionar mensagem', 'message'],
    ['Adicionar sinal', 'signal'],
  ])('não força a interrupção em %s', (button, type) => {
    const commands = open({ role: 'catch', data: { interrupting: false } });

    click(button);

    expect(lastPatch(commands)?.eventDefinitions).toEqual([
      { id: 'id-1', type },
    ]);
    expect(lastPatch(commands)).not.toHaveProperty('interrupting');
  });

  it('lança a escalação escolhida, com a carga dela', () => {
    const commands = open({
      role: 'throw',
      declarations: EVENT_DECLARATIONS,
      data: withType('escalation'),
    });

    fireEvent.change(screen.getByRole('combobox', { name: 'Escalação 1' }), {
      target: { value: 'x-atraso' },
    });

    expect(lastPatch(commands)?.eventDefinitions).toEqual([
      { id: 'd-1', type: 'escalation', escalationRef: 'x-atraso' },
    ]);
    expect(screen.getByLabelText('Motivo (obrigatório)')).toBeDefined();
  });

  it('cria um sinal só com o nome', () => {
    const commands = open({ role: 'throw', data: withType('signal') });

    click('Novo sinal');
    expect(screen.queryByLabelText('Código')).toBeNull();
    fireEvent.change(screen.getByLabelText('Nome do sinal novo'), {
      target: { value: 'pago' },
    });
    click('Criar e usar');

    expect(commands.createDeclarationFor).toHaveBeenCalledWith({
      nodeId: 'ev',
      definitionId: 'd-1',
      type: 'signal',
      name: 'pago',
      code: '',
    });
  });
});

describe('EventDefinitions: critério da mensagem esperada', () => {
  const eventDefinitions = [
    { id: 'd-1', type: 'message', messageRef: 'm-pedido' },
  ] as const;

  it('diz na captura que a espera é por predicado', () => {
    open({
      role: 'catch',
      kind: 'wait-event',
      data: { eventDefinitions },
      declarations: SUBSCRIBED_DECLARATIONS,
    });

    expect(
      within(screen.getByRole('listitem', { name: 'Mensagem 1' })).getByText(
        /^Esta espera é por predicado/,
      ),
    ).toBeDefined();
  });

  it('não diz nada no lançamento', () => {
    open({
      role: 'throw',
      data: { eventDefinitions },
      declarations: SUBSCRIBED_DECLARATIONS,
    });

    expect(screen.queryByText(/^Esta espera/)).toBeNull();
  });
});
