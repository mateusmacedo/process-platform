import { fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import type { BlockData } from '../model/blocks';
import type { Declarations } from '../model/declarations';
import { SAMPLE_DECLARATIONS } from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import type { EventRole } from './event-block';
import { EventDefinitions } from './event-definitions';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';

interface HarnessProps {
  readonly role: EventRole;
  readonly data: BlockData;
  readonly declarations: Declarations;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommandsMock;
}

function Harness({
  role,
  data,
  declarations,
  issues,
  commands,
}: Readonly<HarnessProps>) {
  const graph = toProcessGraph({
    nodes: [
      {
        id: 'ev',
        type: role === 'throw' ? 'end' : 'exception',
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
      block={{ node, graph, role, declarations, issues, commands }}
    />
  );
}

interface OpenParams {
  readonly role: EventRole;
  readonly data?: Partial<BlockData>;
  readonly declarations?: Declarations;
  readonly issues?: readonly ProcessIssue[];
}

function open(params: OpenParams): PanelCommandsMock {
  const {
    role,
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
          code: 'unknown-error',
          severity: 'error',
          nodeId: 'ev',
          itemId: 'd-1',
          message: 'O erro escolhido não existe.',
        },
        {
          key: 'missing-payload-property:ev:d-2.motivo',
          code: 'missing-payload-property',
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

    expect(commands.createErrorFor).toHaveBeenCalledWith({
      nodeId: 'ev',
      definitionId: 'd-1',
      name: 'Recusado',
      errorCode: 'REC',
    });
    expect(screen.queryByRole('button', { name: 'Criar e usar' })).toBeNull();
  });
});

describe('EventDefinitions: borda', () => {
  it('captura um erro, sugere a chave e interrompe a atividade', () => {
    const commands = open({ role: 'catch', data: { interrupting: false } });

    expect(screen.getByText(/acionada por uma pessoa/)).toBeDefined();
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

  it('não oferece erro na borda de prazo', () => {
    open({
      role: 'catch',
      data: {
        exceptionTrigger: 'timeout',
        eventDefinitions: [{ id: 'd-1', type: 'error' }],
      },
    });

    expect(screen.queryByRole('button', { name: 'Adicionar erro' })).toBeNull();
    expect(screen.queryByLabelText('Chave dos dados capturados')).toBeNull();
  });

  it('cancela o erro novo', () => {
    const commands = open({
      role: 'catch',
      data: { eventDefinitions: [{ id: 'd-1', type: 'error' }] },
    });

    click('Novo erro');
    expect(screen.getByLabelText('Código (opcional)')).toBeDefined();
    click('Cancelar');

    expect(commands.createErrorFor).not.toHaveBeenCalled();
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
