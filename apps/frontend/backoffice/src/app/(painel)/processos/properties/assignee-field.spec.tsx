import { fireEvent, render, screen, within } from '@testing-library/react';
import type { ReactNode } from 'react';
import type { Mock } from 'vitest';

import type { WorkspaceDetails } from '@/shared/api/access-contract';
import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import {
  type DirectorySource,
  type WorkspaceDetailsReader,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';
import type { Assignee } from '../model/blocks';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { AssigneeField, assigneePatch } from './assignee-field';
import type { Update } from './field-controls';

const details: WorkspaceDetails = {
  id: 'ws-1',
  name: 'Compras',
  permissions: [],
  roles: [
    { id: 'r-2', name: 'Financeiro', permissions: [] },
    { id: 'r-1', name: 'Diretoria', permissions: [] },
  ],
  groups: [],
  members: [
    {
      personId: 'p-2',
      name: 'Bruno',
      email: 'bruno@exemplo.com',
      roles: [],
      status: 'active',
      groups: [],
      attributes: {},
    },
    {
      personId: 'p-1',
      name: '',
      email: 'ana@exemplo.com',
      roles: ['r-1'],
      status: 'active',
      groups: [],
      attributes: {},
    },
  ],
};

type DetailsResult = ApiResult<WorkspaceDetails>;
type ReadDetails = (id: string) => Promise<DetailsResult>;

interface FakeReader extends WorkspaceDetailsReader {
  readonly workspace: Mock<ReadDetails>;
}

/** O `access` simulado: devolve as respostas na ordem dada e, depois delas, os detalhes completos. */
function fakeReader(...answers: Promise<DetailsResult>[]): FakeReader {
  const pending = [...answers];
  return {
    workspace: vi.fn<ReadDetails>(
      () => pending.shift() ?? Promise.resolve(succeeded(details)),
    ),
  };
}

function nodeWith(assignee: Assignee | undefined): ProcessNode {
  const data = assignee === undefined ? {} : { assignee };
  const graph = toProcessGraph({
    nodes: [block({ id: 'fill', type: 'human-task', data })],
    edges: [],
  });
  return graph.nodes[0] as ProcessNode;
}

interface FieldParams {
  readonly assignee?: Assignee;
  readonly update: Update;
}

function field({ assignee, update }: FieldParams): ReactNode {
  const node = nodeWith(assignee);
  return (
    <AssigneeField
      field="assignee"
      node={node}
      graph={{ nodes: [node], edges: [] }}
      lanes={[]}
      update={update}
    />
  );
}

interface RenderParams {
  readonly assignee?: Assignee;
  /** O `access` do editor; sem ele, o campo fica fora do editor de um espaço. */
  readonly reader?: WorkspaceDetailsReader;
}

function renderField({ assignee, reader }: RenderParams = {}): Mock<Update> {
  const update = vi.fn<Update>();
  const content = field({ assignee, update });
  if (reader === undefined) {
    render(content);
    return update;
  }
  const source: DirectorySource = { workspaceId: 'ws-1', reader };
  render(
    <WorkspaceDirectoryProvider source={source}>
      {content}
    </WorkspaceDirectoryProvider>,
  );
  return update;
}

function optionTexts(label: string): (string | null)[] {
  const select = screen.getByLabelText(label);
  return within(select)
    .getAllByRole('option')
    .map((option) => option.textContent);
}

function select(label: string): HTMLSelectElement {
  return screen.getByLabelText(label) as HTMLSelectElement;
}

describe('AssigneeField: formas do responsável', () => {
  it('oferece as quatro formas e começa sem responsável', () => {
    renderField();

    expect(optionTexts('Responsável')).toEqual([
      'Qualquer membro com a permissão',
      'Um papel do espaço',
      'Uma pessoa do espaço',
      'O responsável do cartão',
    ]);
    expect(select('Responsável').value).toBe('anyone');
    expect(
      screen.getByText(
        'Quem pode decidir tarefas neste espaço pode assumir a tarefa.',
      ),
    ).toBeTruthy();
    expect(screen.queryByLabelText('Papel')).toBeNull();
  });

  it('grava o papel e a pessoa ainda sem a escolha, e o responsável do cartão sem id', () => {
    const update = renderField();

    fireEvent.change(select('Responsável'), { target: { value: 'role' } });
    fireEvent.change(select('Responsável'), { target: { value: 'person' } });
    fireEvent.change(select('Responsável'), {
      target: { value: 'card-assignee' },
    });

    expect(update.mock.calls).toEqual([
      [{ assignee: { kind: 'role' } }],
      [{ assignee: { kind: 'person' } }],
      [{ assignee: { kind: 'card-assignee' } }],
    ]);
  });

  it('tira o responsável ao voltar para qualquer membro', () => {
    const update = renderField({ assignee: { kind: 'card-assignee' } });

    expect(
      screen.getByText(
        'A tarefa vai para a pessoa responsável pelo cartão quando a execução começa.',
      ),
    ).toBeTruthy();
    fireEvent.change(select('Responsável'), { target: { value: 'anyone' } });

    expect(update).toHaveBeenCalledWith({ assignee: undefined });
    expect(assigneePatch('person')).toEqual({ assignee: { kind: 'person' } });
  });

  it('não lê a lista do espaço sem papel nem pessoa', () => {
    const reader = fakeReader();

    renderField({ assignee: { kind: 'card-assignee' }, reader });

    expect(screen.queryByLabelText('Pessoa')).toBeNull();
    expect(reader.workspace).not.toHaveBeenCalled();
  });
});

describe('AssigneeField: papel e pessoa do espaço', () => {
  it('lista os papéis do espaço em ordem de nome e grava o id do escolhido', async () => {
    const reader = fakeReader();
    const update = renderField({ assignee: { kind: 'role' }, reader });

    await screen.findByRole('option', { name: 'Diretoria' });
    expect(optionTexts('Papel')).toEqual([
      'Escolha o papel',
      'Diretoria',
      'Financeiro',
    ]);
    fireEvent.change(select('Papel'), { target: { value: 'r-2' } });

    expect(update).toHaveBeenCalledWith({
      assignee: { kind: 'role', id: 'r-2' },
    });
    expect(reader.workspace).toHaveBeenCalledWith('ws-1');
  });

  it('lista os membros pelo nome, ou pelo e-mail sem nome, e grava o id interno da pessoa', async () => {
    const reader = fakeReader();
    const update = renderField({
      assignee: { kind: 'person', id: 'p-1' },
      reader,
    });

    await screen.findByRole('option', { name: 'Bruno' });
    expect(optionTexts('Pessoa')).toEqual([
      'Escolha a pessoa',
      'ana@exemplo.com',
      'Bruno',
    ]);
    expect(select('Pessoa').value).toBe('p-1');
    fireEvent.change(select('Pessoa'), { target: { value: 'p-2' } });

    expect(update).toHaveBeenCalledWith({
      assignee: { kind: 'person', id: 'p-2' },
    });
  });

  it('mantém visível o papel gravado que não está mais no espaço', async () => {
    renderField({
      assignee: { kind: 'role', id: 'r-9' },
      reader: fakeReader(),
    });

    await screen.findByRole('option', { name: 'Diretoria' });
    expect(select('Papel').selectedOptions[0]?.textContent).toBe(
      'Papel que não está mais neste espaço',
    );
  });

  it('avisa quando o espaço ainda não tem papéis', async () => {
    const empty = fakeReader(
      Promise.resolve(succeeded({ ...details, roles: [] })),
    );

    renderField({ assignee: { kind: 'role' }, reader: empty });

    expect(
      await screen.findByText('Este espaço ainda não tem papéis.'),
    ).toBeTruthy();
    expect(optionTexts('Papel')).toEqual(['Escolha o papel']);
  });
});

describe('AssigneeField: leitura da lista', () => {
  it('mostra a leitura em andamento com a escolha gravada e o seletor travado', () => {
    const waiting = fakeReader(new Promise<DetailsResult>(() => undefined));

    renderField({ assignee: { kind: 'role', id: 'r-1' }, reader: waiting });

    expect(screen.getByText('Carregando os papéis do espaço…')).toBeTruthy();
    expect(select('Papel').disabled).toBe(true);
    expect(select('Papel').selectedOptions[0]?.textContent).toBe(
      'Papel escolhido',
    );
  });

  it('mostra a falha e lê de novo a pedido', async () => {
    const reader = fakeReader(Promise.resolve(failed({ kind: 'network' })));

    renderField({ assignee: { kind: 'person' }, reader });

    const alert = await screen.findByRole('alert');
    expect(alert.textContent).toContain(
      'Não foi possível carregar os papéis e as pessoas do espaço.',
    );
    expect(alert.textContent).toContain('Confira a conexão');
    fireEvent.click(
      within(alert).getByRole('button', { name: 'Tentar de novo' }),
    );

    await screen.findByRole('option', { name: 'Bruno' });
    expect(screen.queryByRole('alert')).toBeNull();
    expect(reader.workspace).toHaveBeenCalledTimes(2);
  });

  it('lê a lista uma vez para os blocos seguintes', async () => {
    const reader = fakeReader();
    const update = vi.fn<Update>();
    const source: DirectorySource = { workspaceId: 'ws-1', reader };
    const { rerender } = render(
      <WorkspaceDirectoryProvider source={source}>
        {field({ assignee: { kind: 'role' }, update })}
      </WorkspaceDirectoryProvider>,
    );
    await screen.findByRole('option', { name: 'Diretoria' });

    rerender(
      <WorkspaceDirectoryProvider source={source}>
        {field({ assignee: { kind: 'person' }, update })}
      </WorkspaceDirectoryProvider>,
    );

    expect(screen.getByRole('option', { name: 'Bruno' })).toBeTruthy();
    expect(reader.workspace).toHaveBeenCalledTimes(1);
  });

  it('avisa que a lista vem do espaço ativo fora do editor de um espaço', () => {
    renderField({ assignee: { kind: 'person', id: 'p-1' } });

    expect(
      screen.getByText(
        'Os papéis e as pessoas vêm do espaço de trabalho ativo.',
      ),
    ).toBeTruthy();
    expect(select('Pessoa').disabled).toBe(true);
    expect(select('Pessoa').selectedOptions[0]?.textContent).toBe(
      'Pessoa escolhida',
    );
  });
});
