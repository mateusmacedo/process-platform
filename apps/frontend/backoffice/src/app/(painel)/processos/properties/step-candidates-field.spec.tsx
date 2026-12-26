import { fireEvent, render, screen } from '@testing-library/react';
import { type ReactNode, useState } from 'react';
import type { Mock } from 'vitest';

import { succeeded } from '@/shared/api/api-result';
import {
  type DirectoryDetails,
  type DirectorySource,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';
import type { StepCandidate } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import {
  StepCandidatesField,
  type StepCandidatesFieldProps,
} from './step-candidates-field';

const DETAILS: DirectoryDetails = {
  roles: [{ id: 'r-1', name: 'Diretoria' }],
  groups: [
    { kind: 'group', id: 'g-1', name: 'Fiscal' },
    { kind: 'position', id: 'g-2', name: 'Gerente' },
    { kind: 'unit', id: 'g-3', name: 'Filial Sul' },
  ],
  members: [{ personId: 'p-1', name: 'Ana' }],
};

const SOURCE: DirectorySource = {
  workspaceId: 'ws-1',
  reader: { workspace: () => Promise.resolve(succeeded(DETAILS)) },
};

type Change = StepCandidatesFieldProps['onChange'];

interface EditedParams {
  readonly start: readonly StepCandidate[];
  readonly issues?: readonly ProcessIssue[];
  readonly onChange: Change;
}

/** O campo com a lista que o editor guardaria, para a escolha seguinte partir da anterior. */
function Edited({ start, issues, onChange }: Readonly<EditedParams>) {
  const [candidates, setCandidates] = useState(start);
  return (
    <StepCandidatesField
      nodeId="fill"
      candidates={candidates}
      issues={issues}
      onChange={(changed) => {
        onChange(changed);
        setCandidates(changed);
      }}
    />
  );
}

function inWorkspace(content: ReactNode): ReactNode {
  return (
    <WorkspaceDirectoryProvider source={SOURCE}>
      {content}
    </WorkspaceDirectoryProvider>
  );
}

async function edited(
  params: Partial<Omit<EditedParams, 'onChange'>> = {},
): Promise<Mock<Change>> {
  const onChange = vi.fn<Change>();
  render(
    inWorkspace(
      <Edited
        start={params.start ?? []}
        issues={params.issues}
        onChange={onChange}
      />,
    ),
  );
  await screen.findByRole('checkbox', { name: 'Diretoria' });
  return onChange;
}

function box(name: string): HTMLInputElement {
  return screen.getByRole('checkbox', { name }) as HTMLInputElement;
}

function button(name: string): HTMLElement {
  return screen.getByRole('button', { name });
}

function choose(label: string, value: string): void {
  fireEvent.change(screen.getByRole('combobox', { name: label }), {
    target: { value },
  });
}

function options(label: string): readonly string[] {
  const select = screen.getByRole('combobox', {
    name: label,
  }) as HTMLSelectElement;
  return [...select.options].map((option) => option.value);
}

function write(label: string, value: string): void {
  fireEvent.change(screen.getByRole('textbox', { name: label }), {
    target: { value },
  });
}

/** O problema que o serviço aponta numa expressão do 2º candidato. */
function ruleIssue(code: string, message: string): ProcessIssue {
  return {
    key: `${code}:fill:2`,
    message,
    severity: 'error',
    nodeId: 'fill',
    itemId: '2',
  };
}

/** O texto que descreve o campo para quem usa leitor de tela. */
function described(label: string): string | null | undefined {
  const id = screen
    .getByRole('textbox', { name: label })
    .getAttribute('aria-describedby');
  return id === null ? null : document.getElementById(id)?.textContent;
}

describe('StepCandidatesField', () => {
  it('oferece cada tipo que o espaço tem e o responsável do cartão', async () => {
    await edited();

    expect(
      screen
        .getAllByRole('checkbox')
        .map((checkbox) => (checkbox as HTMLInputElement).labels?.[0])
        .map((label) => label?.textContent),
    ).toEqual([
      'O responsável do cartão',
      'Ana',
      'Diretoria',
      'Fiscal',
      'Gerente',
      'Filial Sul',
    ]);
    expect(screen.getByText('Nenhum candidato escolhido.')).toBeTruthy();
  });

  it('grava os marcados com o responsável do cartão no fim, sem id, e conta todos', async () => {
    const onChange = await edited();

    fireEvent.click(box('O responsável do cartão'));
    fireEvent.click(box('Fiscal'));
    fireEvent.click(box('Ana'));

    expect(onChange).toHaveBeenLastCalledWith([
      { kind: 'group', id: 'g-1' },
      { kind: 'person', id: 'p-1' },
      { kind: 'card-assignee' },
    ]);
    expect(screen.getByText('3 candidatos escolhidos.')).toBeTruthy();
  });

  it('tira o desmarcado e grava a lista vazia quando não sobra nenhum', async () => {
    const onChange = await edited({
      start: [{ kind: 'role', id: 'r-1' }, { kind: 'card-assignee' }],
    });

    fireEvent.click(box('O responsável do cartão'));
    expect(onChange).toHaveBeenLastCalledWith([{ kind: 'role', id: 'r-1' }]);

    fireEvent.click(box('Diretoria'));
    expect(onChange).toHaveBeenLastCalledWith([]);
  });

  it('mantém na lista o candidato que o espaço não tem mais, também depois de desmarcado', async () => {
    const onChange = await edited({ start: [{ kind: 'unit', id: 'g-9' }] });
    const missing = 'Uma unidade não encontrada no espaço';

    expect(box(missing).checked).toBe(true);
    fireEvent.click(box(missing));

    expect(onChange).toHaveBeenLastCalledWith([]);
    expect(box(missing).checked).toBe(false);
  });

  it('avisa o teto contando o responsável do cartão', async () => {
    const people: StepCandidate[] = Array.from({ length: 20 }, (_, index) => ({
      kind: 'person',
      id: `p-${index}`,
    }));
    await edited({ start: people });
    expect(screen.queryByRole('alert')).toBeNull();

    fireEvent.click(box('O responsável do cartão'));

    expect(screen.getByRole('alert').textContent).toBe(
      'Uma tarefa tem até 20 candidatos.',
    );
  });

  it('a regra nova é um cargo da unidade de quem iniciou, por escolher', async () => {
    const onChange = await edited({ start: [{ kind: 'role', id: 'r-1' }] });

    fireEvent.click(button('Adicionar candidato por regra'));
    expect(onChange).toHaveBeenLastCalledWith([
      { kind: 'role', id: 'r-1' },
      { kind: 'position', sameUnitAs: 'execucao.iniciadaPor' },
    ]);
    expect(screen.getByText('2 candidatos escolhidos.')).toBeTruthy();
    expect(screen.getByRole('group', { name: '2º candidato' })).toBeTruthy();

    choose('Cargo', 'g-2');
    expect(onChange).toHaveBeenLastCalledWith([
      { kind: 'role', id: 'r-1' },
      { kind: 'position', sameUnitAs: 'execucao.iniciadaPor', id: 'g-2' },
    ]);
  });

  it('marcar nas listas mantém a regra no fim, e removê-la não mexe nas listas', async () => {
    const rule: StepCandidate = { kind: 'group', expression: '"Fiscal"' };
    const onChange = await edited({ start: [rule] });

    fireEvent.click(box('Ana'));
    expect(onChange).toHaveBeenLastCalledWith([
      { kind: 'person', id: 'p-1' },
      rule,
    ]);

    fireEvent.click(button('Remover o 2º candidato'));
    expect(onChange).toHaveBeenLastCalledWith([{ kind: 'person', id: 'p-1' }]);
  });

  it('a expressão diz quem é e, se quiser, de qual unidade', async () => {
    const onChange = await edited({
      start: [
        { kind: 'position', id: 'g-2', sameUnitAs: 'execucao.iniciadaPor' },
      ],
    });
    expect(options('Quem vale')).toEqual(['starter', 'person']);

    choose('Quem é', 'expression');
    write('Expressão do 1º candidato', 'etapas.pedido.cargo');
    choose('Quem vale', 'person');
    write('Pessoa da unidade do 1º candidato', 'etapas.pedido.solicitante');
    expect(onChange).toHaveBeenLastCalledWith([
      {
        kind: 'position',
        expression: 'etapas.pedido.cargo',
        sameUnitAs: 'etapas.pedido.solicitante',
      },
    ]);

    choose('Quem vale', 'any');
    expect(onChange).toHaveBeenLastCalledWith([
      { kind: 'position', expression: 'etapas.pedido.cargo' },
    ]);

    choose('Quem é', 'listed');
    expect(onChange).toHaveBeenLastCalledWith([
      { kind: 'position', sameUnitAs: 'execucao.iniciadaPor' },
    ]);
  });

  it('trocar o tipo tira a escolha da lista e mantém a expressão', async () => {
    const onChange = await edited({
      start: [
        { kind: 'position', id: 'g-2', sameUnitAs: 'execucao.iniciadaPor' },
      ],
    });

    choose('Tipo', 'role');
    expect(onChange).toHaveBeenLastCalledWith([
      { kind: 'role', sameUnitAs: 'execucao.iniciadaPor' },
    ]);
  });

  it('mostra o problema de cada expressão no campo dela', async () => {
    await edited({
      start: [
        { kind: 'group', id: 'g-1' },
        { kind: 'person', expression: '12', sameUnitAs: 'etapas.x.y' },
      ],
      issues: [
        ruleIssue('candidate-expression', 'o resultado precisa ser um texto'),
        ruleIssue('candidate-unit', 'o bloco x não existe'),
      ],
    });

    expect(described('Expressão do 2º candidato')).toBe(
      'o resultado precisa ser um texto',
    );
    expect(described('Pessoa da unidade do 2º candidato')).toBe(
      'o bloco x não existe',
    );
  });

  it('mostra os problemas de candidatos do bloco, e só os dele', async () => {
    await edited({
      issues: [
        {
          key: 'empty-candidates:fill',
          message: 'Conferir: indique ao menos um candidato.',
          severity: 'error',
          nodeId: 'fill',
        },
        {
          key: 'empty-candidates:other',
          message: 'Outra: indique ao menos um candidato.',
          severity: 'error',
          nodeId: 'other',
        },
      ],
    });

    expect(
      screen.getAllByRole('alert').map((node) => node.textContent),
    ).toEqual(['Conferir: indique ao menos um candidato.']);
  });
});
