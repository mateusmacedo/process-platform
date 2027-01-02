import { fireEvent, render, screen } from '@testing-library/react';

import type { WorkspaceDetails } from '@/shared/api/access-contract';
import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import {
  type DirectorySource,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';
import { RoleSelect } from './role-select';

const LABEL = 'Papel responsável';

const details: WorkspaceDetails = {
  id: 'ws-1',
  name: 'Compras',
  revision: 1,
  permissions: [],
  roles: [
    { id: 'r-2', name: 'Financeiro', permissions: [], revision: 1 },
    { id: 'r-1', name: 'Diretoria', permissions: [], revision: 1 },
  ],
  groups: [],
  members: [],
};

type DetailsResult = ApiResult<WorkspaceDetails>;

/** O `access` simulado: devolve as respostas na ordem dada e, depois delas, os detalhes completos. */
function sourceOf(...answers: Promise<DetailsResult>[]): DirectorySource {
  const pending = [...answers];
  return {
    workspaceId: 'ws-1',
    reader: {
      workspace: () =>
        pending.shift() ??
        Promise.resolve(succeeded<WorkspaceDetails>(details)),
    },
  };
}

interface RenderParams {
  readonly role?: string;
  readonly source?: DirectorySource;
}

function renderSelect({ role = '', source = sourceOf() }: RenderParams = {}) {
  const onChoose = vi.fn<(role: string) => void>();
  render(
    <WorkspaceDirectoryProvider source={source}>
      <RoleSelect label={LABEL} roleName={role} onChoose={onChoose} />
    </WorkspaceDirectoryProvider>,
  );
  return onChoose;
}

function select(): HTMLSelectElement {
  return screen.getByRole('combobox', { name: LABEL }) as HTMLSelectElement;
}

function optionTexts(): (string | null)[] {
  return [...select().options].map((option) => option.textContent);
}

describe('RoleSelect', () => {
  it('lista os papéis do espaço em ordem de nome e grava o nome escolhido', async () => {
    const onChoose = renderSelect();

    await screen.findByRole('option', { name: 'Diretoria' });
    expect(optionTexts()).toEqual(['Sem papel', 'Diretoria', 'Financeiro']);
    select().focus();
    expect(document.activeElement).toBe(select());
    fireEvent.change(select(), { target: { value: 'Financeiro' } });

    expect(onChoose).toHaveBeenCalledWith('Financeiro');
  });

  it('deixa o bloco sem papel', async () => {
    const onChoose = renderSelect({ role: 'Diretoria' });

    await screen.findByRole('option', { name: 'Financeiro' });
    expect(select().value).toBe('Diretoria');
    fireEvent.change(select(), { target: { value: '' } });

    expect(onChoose).toHaveBeenCalledWith('');
  });

  it('avisa que está carregando e mantém o papel gravado', () => {
    renderSelect({
      role: 'Diretoria',
      source: sourceOf(new Promise<DetailsResult>(() => {})),
    });

    expect(screen.getByText('Carregando os papéis do espaço…')).toBeTruthy();
    expect(select().disabled).toBe(true);
    expect(select().value).toBe('Diretoria');
    expect(screen.queryByText(/não encontrado/)).toBeNull();
  });

  it('avisa que o espaço não tem papéis', async () => {
    const empty = succeeded<WorkspaceDetails>({ ...details, roles: [] });
    renderSelect({ source: sourceOf(Promise.resolve(empty)) });

    expect(
      await screen.findByText('Este espaço ainda não tem papéis.'),
    ).toBeTruthy();
    expect(optionTexts()).toEqual(['Sem papel']);
  });

  it('mostra a falha da leitura, mantém o papel e tenta de novo', async () => {
    const failure = failed({ kind: 'network' });
    renderSelect({
      role: 'Diretoria',
      source: sourceOf(Promise.resolve(failure)),
    });

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não foi possível carregar os papéis',
    );
    expect(select().value).toBe('Diretoria');
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    await screen.findByRole('option', { name: 'Financeiro' });
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('mantém o papel antigo que o espaço não tem, identificado e sem regravar', async () => {
    const onChoose = renderSelect({ role: 'financeiro antigo' });

    await screen.findByRole('option', { name: 'Financeiro' });

    expect(select().value).toBe('financeiro antigo');
    expect(select().selectedOptions[0]?.textContent).toBe(
      'financeiro antigo (não encontrado no espaço)',
    );
    expect(onChoose).not.toHaveBeenCalled();
  });

  it('fora do editor de um espaço mostra o papel gravado sem poder trocar', () => {
    render(
      <RoleSelect label={LABEL} roleName="Diretoria" onChoose={() => {}} />,
    );

    expect(select().disabled).toBe(true);
    expect(select().value).toBe('Diretoria');
  });
});
