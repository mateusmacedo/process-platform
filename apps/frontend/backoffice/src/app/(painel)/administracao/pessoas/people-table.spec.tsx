import { render, screen, within } from '@testing-library/react';

import { AdminProviders, fakeAccessApi } from '../access-test-kit';
import { PeopleTable } from './people-table';
import { ANA, DORA } from './people-test-kit';

function renderTable(administratorIds: ReadonlySet<string> = new Set()) {
  render(
    <AdminProviders>
      <PeopleTable
        administratorIds={administratorIds}
        api={fakeAccessApi()}
        caption="Pessoas"
        onChanged={vi.fn()}
        people={[ANA, DORA]}
      />
    </AdminProviders>,
  );
}

describe('PeopleTable: situação e ações por pessoa', () => {
  it('marca só a pessoa inativa com o selo Inativa', () => {
    renderTable();

    const rows = screen.getAllByRole('row');
    expect(within(rows[1]).queryByText('Inativa')).toBeNull();
    expect(within(rows[2]).getByText('Inativa')).toBeTruthy();
  });

  it('oferece desativar a quem está ativa e reativar a quem está inativa', () => {
    renderTable();

    expect(screen.getByRole('button', { name: 'Desativar Ana' })).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Reativar Dora Souza' }),
    ).toBeTruthy();
  });

  it('mostra o selo de administração junto com o de inativa', () => {
    renderTable(new Set(['p-dora']));

    const row = screen.getAllByRole('row')[2];
    expect(within(row).getByText('Administra a plataforma')).toBeTruthy();
    expect(within(row).getByText('Inativa')).toBeTruthy();
  });
});
