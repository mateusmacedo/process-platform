import { fireEvent, render, screen, within } from '@testing-library/react';

import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import { fakeTask } from '@/shared/api/task-api-fake';
import {
  ANY_MEMBER,
  type TaskCandidate,
} from '@/shared/api/task-candidates-contract';

import { ReassignDialog } from './reassign-dialog';
import {
  type DirectoryDetails,
  WorkspaceDirectoryProvider,
} from './workspace-directory';

const DETAILS: DirectoryDetails = {
  roles: [{ id: 'r-1', name: 'Financeiro' }],
  groups: [
    { kind: 'group', id: 'g-1', name: 'Fiscal' },
    { kind: 'position', id: 'c-1', name: 'Gerente' },
  ],
  members: [
    { personId: 'p-1', name: 'Ana' },
    { personId: 'p-2', name: 'Bruno' },
  ],
};

interface DialogParams {
  readonly candidates: readonly TaskCandidate[];
  readonly problem?: string;
  readonly refused?: readonly string[];
  /** As respostas do `access`, na ordem; depois delas, os detalhes completos. */
  readonly answers?: readonly ApiResult<DirectoryDetails>[];
}

/** A janela de reatribuir uma tarefa com os candidatos dados, sobre o `access` simulado. */
async function openDialog(params: DialogParams) {
  const { candidates, problem = '', refused = [], answers = [] } = params;
  const pending = [...answers];
  const reader = {
    workspace: async () => pending.shift() ?? succeeded(DETAILS),
  };
  const onConfirm = vi.fn(async () => undefined);
  render(
    <WorkspaceDirectoryProvider source={{ workspaceId: 'w-1', reader }}>
      <ReassignDialog
        task={fakeTask({ candidates })}
        busy={false}
        problem={problem}
        refused={refused}
        onConfirm={onConfirm}
        onCancel={vi.fn()}
      />
    </WorkspaceDirectoryProvider>,
  );
  const dialog = await screen.findByRole('dialog', {
    name: 'Reatribuir: Revisar contrato',
  });
  return { dialog, onConfirm };
}

async function box(
  dialog: HTMLElement,
  name: string,
): Promise<HTMLInputElement> {
  const found = await within(dialog).findByRole('checkbox', { name });
  return found as HTMLInputElement;
}

function confirmButton(dialog: HTMLElement): HTMLButtonElement {
  const confirm = within(dialog).getByRole('button', { name: 'Reatribuir' });
  return confirm as HTMLButtonElement;
}

describe('ReassignDialog', () => {
  it('fechada, não mostra nada', () => {
    render(
      <ReassignDialog
        task={null}
        busy={false}
        problem=""
        refused={[]}
        onConfirm={vi.fn()}
        onCancel={vi.fn()}
      />,
    );

    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('começa pelos candidatos da tarefa e manda a lista inteira com o que mudou', async () => {
    const { dialog, onConfirm } = await openDialog({
      candidates: [
        { kind: 'group', id: 'g-1' },
        { kind: 'person', id: 'p-1' },
      ],
    });

    expect((await box(dialog, 'Fiscal')).checked).toBe(true);
    expect((await box(dialog, 'Ana')).checked).toBe(true);
    expect((await box(dialog, 'Bruno')).checked).toBe(false);
    expect(within(dialog).getByText('2 candidatos escolhidos.')).toBeTruthy();
    fireEvent.click(await box(dialog, 'Ana'));
    expect(within(dialog).getByText('1 candidato escolhido.')).toBeTruthy();
    fireEvent.click(await box(dialog, 'Gerente'));
    fireEvent.click(confirmButton(dialog));

    expect(onConfirm).toHaveBeenCalledWith([
      { kind: 'group', id: 'g-1' },
      { kind: 'position', id: 'c-1' },
    ]);
  });

  it('separa os candidatos por tipo e não mostra o tipo que o espaço não tem', async () => {
    const { dialog } = await openDialog({
      candidates: [{ kind: 'role', id: 'r-1' }],
    });
    await box(dialog, 'Financeiro');

    const groups = within(dialog).getAllByRole('group');
    const names = groups.map(
      (group) => group.querySelector('legend')?.textContent,
    );
    expect(names).toEqual(['Pessoas', 'Papéis', 'Grupos', 'Cargos']);
  });

  it('com qualquer membro, manda só ele e guarda o que estava marcado', async () => {
    const { dialog, onConfirm } = await openDialog({
      candidates: [{ kind: 'role', id: 'r-1' }],
    });
    const destination = within(dialog).getByLabelText('Para quem');

    fireEvent.change(destination, { target: { value: 'anyone' } });
    expect(within(dialog).queryByRole('checkbox')).toBeNull();
    fireEvent.click(confirmButton(dialog));
    expect(onConfirm).toHaveBeenCalledWith([ANY_MEMBER]);

    fireEvent.change(destination, { target: { value: 'chosen' } });
    expect((await box(dialog, 'Financeiro')).checked).toBe(true);
  });

  it('sem nenhum candidato marcado, não deixa reatribuir', async () => {
    const { dialog } = await openDialog({
      candidates: [{ kind: 'role', id: 'r-1' }],
    });

    fireEvent.click(await box(dialog, 'Financeiro'));

    expect(
      within(dialog).getByText('Nenhum candidato escolhido.'),
    ).toBeTruthy();
    expect(confirmButton(dialog).disabled).toBe(true);
  });

  it('acima de 20 candidatos, diz o limite e não deixa reatribuir', async () => {
    const members = Array.from({ length: 21 }, (_, index) => ({
      personId: `p-${index}`,
      name: `Pessoa ${index}`,
    }));
    const candidates = members
      .slice(1)
      .map(({ personId }): TaskCandidate => ({ kind: 'person', id: personId }));
    const { dialog } = await openDialog({
      candidates,
      answers: [succeeded({ members })],
    });

    fireEvent.click(await box(dialog, 'Pessoa 0'));

    expect(within(dialog).getByRole('alert').textContent).toBe(
      'Uma tarefa tem até 20 candidatos.',
    );
    expect(confirmButton(dialog).disabled).toBe(true);
  });

  it('mostra a pessoa que saiu do espaço para quem reatribui poder tirá-la', async () => {
    const { dialog, onConfirm } = await openDialog({
      candidates: [
        { kind: 'person', id: 'p-9' },
        { kind: 'role', id: 'r-1' },
      ],
    });

    const gone = await box(dialog, 'Uma pessoa não encontrada no espaço');
    expect(gone.checked).toBe(true);
    fireEvent.click(gone);
    fireEvent.click(confirmButton(dialog));

    expect(onConfirm).toHaveBeenCalledWith([{ kind: 'role', id: 'r-1' }]);
  });

  it('diz o nome de cada pessoa recusada e marca a caixa dela', async () => {
    const { dialog } = await openDialog({
      candidates: [
        { kind: 'person', id: 'p-1' },
        { kind: 'person', id: 'p-2' },
      ],
      problem: 'Revisar contrato: não deu.',
      refused: ['p-2'],
    });

    expect((await box(dialog, 'Bruno')).getAttribute('aria-invalid')).toBe(
      'true',
    );
    expect((await box(dialog, 'Ana')).getAttribute('aria-invalid')).toBe(
      'false',
    );
    expect(within(dialog).getByRole('alert').textContent).toBe(
      'Revisar contrato: não deu. Fora do espaço: Bruno.',
    );
  });

  it('mostra o motivo da recusa que não é de uma pessoa', async () => {
    const { dialog } = await openDialog({
      candidates: [ANY_MEMBER],
      problem: 'Revisar contrato: a tarefa já fechou.',
    });

    expect(within(dialog).getByRole('alert').textContent).toBe(
      'Revisar contrato: a tarefa já fechou.',
    );
  });
});

describe('ReassignDialog: a lista do espaço', () => {
  const OF_THE_ROLE: readonly TaskCandidate[] = [{ kind: 'role', id: 'r-1' }];

  it('avisa a falha da leitura e lê de novo quando a pessoa pede', async () => {
    const { dialog } = await openDialog({
      candidates: OF_THE_ROLE,
      answers: [failed({ kind: 'network' })],
    });

    const failure = await within(dialog).findByRole('alert');
    expect(failure.textContent).toContain(
      'Não foi possível carregar quem está no espaço.',
    );
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Tentar de novo' }),
    );

    expect((await box(dialog, 'Financeiro')).checked).toBe(true);
  });

  it('mostra que está carregando enquanto a lista não chega', async () => {
    const reader = {
      workspace: () =>
        new Promise<ApiResult<DirectoryDetails>>(() => undefined),
    };
    render(
      <WorkspaceDirectoryProvider source={{ workspaceId: 'w-1', reader }}>
        <ReassignDialog
          task={fakeTask({ candidates: OF_THE_ROLE })}
          busy={false}
          problem=""
          refused={[]}
          onConfirm={vi.fn()}
          onCancel={vi.fn()}
        />
      </WorkspaceDirectoryProvider>,
    );

    expect(
      await screen.findByText('Carregando quem está no espaço…'),
    ).toBeTruthy();
  });

  it('fora de uma tela com a lista do espaço, diz que ela não está disponível', async () => {
    render(
      <ReassignDialog
        task={fakeTask({ candidates: OF_THE_ROLE })}
        busy={false}
        problem=""
        refused={[]}
        onConfirm={vi.fn()}
        onCancel={vi.fn()}
      />,
    );

    expect(
      await screen.findByText(
        'A lista do espaço não está disponível nesta tela.',
      ),
    ).toBeTruthy();
  });
});
