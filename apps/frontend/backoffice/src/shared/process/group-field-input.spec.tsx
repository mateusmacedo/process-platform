import { fireEvent, render, screen } from '@testing-library/react';

import type { GroupRow, StepField } from './fields';
import { GroupFieldInput, groupRows } from './group-field-input';
import { MultilineText } from './multiline-text';

const PARTNERS: StepField = {
  id: 'g',
  label: 'Sócios',
  type: 'group',
  required: true,
  fields: [
    { id: 's1', label: 'Nome', type: 'text', required: true },
    { id: 's2', label: 'Cota', type: 'number', required: false },
    { id: 's3', label: 'Assina', type: 'checkbox', required: true },
  ],
};

function names(): string[] {
  return screen
    .getAllByRole('textbox', { name: /^Sócios, linha \d+, Nome$/ })
    .map((input) => (input as HTMLInputElement).value);
}

function click(name: string): void {
  fireEvent.click(screen.getByRole('button', { name }));
}

describe('GroupFieldInput', () => {
  it('acrescenta e tira linhas sem trocar o conteúdo das outras, com foco e anúncio', () => {
    const onChange = vi.fn();
    render(
      <GroupFieldInput
        field={PARTNERS}
        initial={[{ s1: 'Ana' }, { s1: 'Bia' }, { s1: 'Caio' }]}
        onChange={onChange}
      />,
    );

    click('Remover linha 2');

    expect(names()).toEqual(['Ana', 'Caio']);
    expect(onChange).toHaveBeenLastCalledWith([{ s1: 'Ana' }, { s1: 'Caio' }]);
    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: 'Remover linha 1' }),
    );
    expect(screen.getByText('Linha 2 removida.')).toBeDefined();

    click('Adicionar linha');

    expect(
      screen.getByRole('group', { name: 'Sócios, linha 3' }),
    ).toBeDefined();
    expect(document.activeElement).toBe(
      screen.getByRole('textbox', { name: 'Sócios, linha 3, Nome' }),
    );
    expect(screen.getByText('Linha 3 adicionada.')).toBeDefined();
  });

  it('anuncia de novo a remoção da mesma posição', () => {
    render(
      <GroupFieldInput
        field={PARTNERS}
        initial={[{ s1: 'Ana' }, { s1: 'Bia' }, { s1: 'Caio' }]}
        onChange={vi.fn()}
      />,
    );

    click('Remover linha 1');
    const first = screen.getByText('Linha 1 removida.');
    click('Remover linha 1');

    expect(screen.getByText('Linha 1 removida.')).not.toBe(first);
  });

  it('diz o limite do texto longo demais', () => {
    render(
      <GroupFieldInput
        field={PARTNERS}
        initial={[{ s1: 'a'.repeat(201), s3: true }]}
        checked
        onChange={vi.fn()}
      />,
    );

    expect(screen.getByText('Use até 200 caracteres.')).toBeDefined();
  });

  it('leva o foco ao botão de adicionar ao tirar a última linha', () => {
    render(<GroupFieldInput field={PARTNERS} onChange={vi.fn()} />);

    click('Remover linha 1');

    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: 'Adicionar linha' }),
    );
  });

  it('guarda o que a pessoa preenche em cada subcampo', () => {
    const onChange = vi.fn();
    render(<GroupFieldInput field={PARTNERS} onChange={onChange} />);

    fireEvent.change(
      screen.getByRole('textbox', { name: 'Sócios, linha 1, Nome' }),
      {
        target: { value: 'Ana' },
      },
    );
    fireEvent.click(
      screen.getByRole('checkbox', { name: 'Sócios, linha 1, Assina' }),
    );

    expect(onChange).toHaveBeenLastCalledWith([{ s1: 'Ana', s3: true }]);
  });

  it('mostra o erro no subcampo da linha recusada', () => {
    render(
      <GroupFieldInput
        field={PARTNERS}
        initial={[{ s1: 'Ana', s3: true }, { s2: '1' }]}
        checked
        onChange={vi.fn()}
      />,
    );

    const [first, second] = screen.getAllByRole('textbox', { name: /, Nome$/ });
    expect(first?.getAttribute('aria-invalid')).toBeNull();
    expect(second?.getAttribute('aria-invalid')).toBe('true');
    const described = second?.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(described)?.textContent).toBe(
      'Preencha este campo.',
    );
  });

  it('cobra ao menos uma linha do grupo obrigatório', () => {
    render(
      <GroupFieldInput
        field={PARTNERS}
        help="Obrigatório."
        checked
        onChange={vi.fn()}
      />,
    );

    expect(
      screen.getByText('Adicione ao menos uma linha preenchida.'),
    ).toBeDefined();
  });

  it('para de acrescentar em 50 linhas e diz por quê', () => {
    const rows: readonly GroupRow[] = Array.from({ length: 50 }, () => ({}));
    render(
      <GroupFieldInput field={PARTNERS} initial={rows} onChange={vi.fn()} />,
    );

    const add = screen.getByRole('button', { name: 'Adicionar linha' });

    expect(add.hasAttribute('disabled')).toBe(true);
    const described = add.getAttribute('aria-describedby') ?? '';
    expect(document.getElementById(described)?.textContent).toContain('50');
  });

  it('só lê como linhas o que são linhas', () => {
    expect(groupRows('a')).toBeUndefined();
    expect(groupRows([{ s1: 'a' }])).toEqual([{ s1: 'a' }]);
  });
});

describe('MultilineText', () => {
  it('mantém as quebras de linha do texto', () => {
    const { container } = render(
      <MultilineText text={'Linha 1: Ana\nLinha 2: Bia'} />,
    );

    expect(container.querySelector('.multiline-text')?.textContent).toBe(
      'Linha 1: Ana\nLinha 2: Bia',
    );
  });
});
