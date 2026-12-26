import { render, screen, within } from '@testing-library/react';

import type { CollectionItem } from '@/shared/process/collection-item';

import { RunStepItems } from './run-step-items';

const ITEMS: readonly CollectionItem[] = [
  { index: 2, value: 'Caixa C' },
  { index: 1, value: 'Caixa B' },
];

function listed(): (string | null)[] {
  const section = screen.getByRole('region', { name: 'Itens em curso' });
  return within(section)
    .getAllByRole('listitem')
    .map((item) => item.textContent);
}

describe('RunStepItems', () => {
  it('não mostra nada sem item em curso', () => {
    const { container } = render(
      <RunStepItems items={[]} progress={{ done: 2, total: 2 }} />,
    );

    expect(container.firstChild).toBeNull();
  });

  it('diz qual item é, de quantos, com os ativos, os concluídos e o total', () => {
    render(<RunStepItems items={ITEMS} progress={{ done: 1, total: 12 }} />);

    expect(listed()).toEqual([
      'Item 2 de 12: Caixa B',
      'Item 3 de 12: Caixa C',
    ]);
    expect(screen.getByText('2 ativos, 1 concluído, 12 no total')).toBeTruthy();
  });

  it('conta um só ativo no singular e nenhum concluído no plural', () => {
    render(
      <RunStepItems
        items={[{ index: 0, value: 7 }]}
        progress={{ done: 0, total: 1 }}
      />,
    );

    expect(listed()).toEqual(['Item 1 de 1: 7']);
    expect(screen.getByText('1 ativo, 0 concluídos, 1 no total')).toBeTruthy();
  });

  it('fica sem as contagens na execução que não traz o andamento', () => {
    render(<RunStepItems items={ITEMS} />);

    expect(listed()).toEqual(['Item 2: Caixa B', 'Item 3: Caixa C']);
    expect(screen.queryByText(/no total/)).toBeNull();
  });
});
