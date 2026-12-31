import { act, fireEvent, render, screen } from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';
import { WorkspaceDirectoryProvider } from '@/shared/process/workspace-directory';

import { AssigneeField } from './assignee-field';
import type { AssigneeChoice, ItemOrigin } from './model/materialize';
import { OriginConfirmations } from './origin-confirmations';
import { QuestionCard } from './question-card';

const DETAILS = {
  roles: [{ id: 'r-1', name: 'Diretoria' }],
  members: [{ personId: 'p-1', name: 'Bruno' }],
};

const SOURCE = {
  workspaceId: 'w-1',
  reader: { workspace: async () => succeeded(DETAILS) },
};

const DIRECTORY_ROLE: AssigneeChoice = {
  kind: 'candidates',
  candidates: [{ kind: 'role', id: 'r-1' }],
};

interface Field {
  readonly text?: string;
  readonly choice?: AssigneeChoice;
}

async function field({ text = '', choice }: Field = {}) {
  const onChoose = vi.fn();
  render(
    <WorkspaceDirectoryProvider source={SOURCE}>
      <AssigneeField
        blockName="Aprovação"
        text={text}
        choice={choice}
        onChoose={onChoose}
      />
    </WorkspaceDirectoryProvider>,
  );
  await act(async () => undefined);
  const select = screen.getByRole('combobox', {
    name: 'Responsável de Aprovação',
  }) as HTMLSelectElement;
  const pick = (value: string) =>
    fireEvent.change(select, { target: { value } });
  return { select, pick, onChoose };
}

function confirmation() {
  return screen.queryByRole('button', { name: /^Confirmar/ });
}

describe('AssigneeField', () => {
  it('sugere quem tem o nome escrito na descrição e confirma com um clique', async () => {
    const { onChoose } = await field({ text: 'diretoria' });

    fireEvent.click(confirmation() as HTMLElement);

    expect(confirmation()?.textContent).toBe('Confirmar Diretoria');
    expect(onChoose).toHaveBeenCalledWith(DIRECTORY_ROLE);
  });

  it('não sugere ninguém sem texto, mesmo com a lista lida', async () => {
    const { select } = await field();

    expect(select.options).toHaveLength(4);
    expect(confirmation()).toBeNull();
  });

  it('mostra a escolha feita e deixa de sugerir', async () => {
    const { select } = await field({
      text: 'Diretoria',
      choice: DIRECTORY_ROLE,
    });

    expect(select.value).toBe('role:r-1');
    expect(confirmation()).toBeNull();
  });

  it('mostra "Qualquer membro" quando foi a escolha', async () => {
    const { select } = await field({ choice: { kind: 'anyMember' } });

    expect(select.value).toBe('any');
  });

  it.each<[string, AssigneeChoice | undefined]>([
    [
      'person:p-1',
      { kind: 'candidates', candidates: [{ kind: 'person', id: 'p-1' }] },
    ],
    ['any', { kind: 'anyMember' }],
    ['', undefined],
  ])('entrega a escolha do valor "%s"', async (value, expected) => {
    const { pick, onChoose } = await field({ choice: DIRECTORY_ROLE });

    pick(value);

    expect(onChoose).toHaveBeenCalledWith(expected);
  });
});

function origin(id: string, kind: string, branchId?: string): ItemOrigin {
  return {
    id,
    kind,
    label: `Item ${id}`,
    sourceExcerpt: '',
    ref: { nodeId: id, ...(branchId === undefined ? {} : { branchId }) },
  } as ItemOrigin;
}

describe('OriginConfirmations', () => {
  it('pergunta numa vez só pelos blocos que fecham o fluxo e tira todos juntos', () => {
    const onInclude = vi.fn();
    render(
      <OriginConfirmations
        origins={[origin('i', 'start'), origin('f', 'end')]}
        excluded={[]}
        onInclude={onInclude}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Tirar' }));
    fireEvent.click(screen.getByRole('button', { name: 'Manter' }));

    expect(screen.getByText(/fecham o fluxo/)).not.toBeNull();
    expect(onInclude.mock.calls).toEqual([
      [{ nodeId: 'i' }, false],
      [{ nodeId: 'f' }, false],
      [{ nodeId: 'i' }, true],
      [{ nodeId: 'f' }, true],
    ]);
  });

  it('marca "Tirar" no item que já saiu', () => {
    render(
      <OriginConfirmations
        origins={[origin('a', 'task')]}
        excluded={[{ nodeId: 'a' }]}
        onInclude={() => undefined}
      />,
    );

    expect(
      screen.getByRole('button', { name: 'Tirar', pressed: true }),
    ).not.toBeNull();
  });

  it('não oferece manter ou tirar um ramo', () => {
    render(
      <OriginConfirmations
        origins={[origin('g', 'branch', 'sim')]}
        excluded={[]}
        onInclude={() => undefined}
      />,
    );

    expect(screen.queryByRole('button')).toBeNull();
  });
});

const QUESTION = {
  question: 'Quem aprova?',
  options: ['Diretoria'],
  nodeId: 'n2',
};

function card(onAnswer = vi.fn()) {
  render(
    <QuestionCard
      question={QUESTION}
      number={1}
      total={2}
      onAnswer={onAnswer}
    />,
  );
  const free = screen.getByRole('textbox', { name: 'Outra resposta' });
  const answer = (value: string) => {
    fireEvent.change(free, { target: { value } });
    fireEvent.click(screen.getByRole('button', { name: 'Responder' }));
  };
  return { free, answer, onAnswer };
}

describe('QuestionCard', () => {
  it('envia a resposta livre sem os espaços das pontas', () => {
    const { answer, onAnswer } = card();

    answer('  Financeiro  ');

    expect(onAnswer).toHaveBeenCalledWith('Financeiro');
  });

  it('não envia resposta em branco', () => {
    const { answer, onAnswer } = card();

    answer('   ');

    expect(onAnswer).not.toHaveBeenCalled();
  });

  it('leva o foco para a resposta livre', () => {
    const { free } = card();

    expect(document.activeElement).toBe(free);
  });

  it('não tira o foco de quem está digitando', () => {
    const typing = document.body.appendChild(
      document.createElement('textarea'),
    );
    typing.focus();

    card();

    expect(document.activeElement).toBe(typing);
    typing.remove();
  });
});
