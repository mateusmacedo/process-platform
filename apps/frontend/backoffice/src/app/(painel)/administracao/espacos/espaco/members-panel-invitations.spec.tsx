import { render, screen } from '@testing-library/react';

import type { WorkspaceDetails } from '@/shared/api/access-contract';

import {
  AdminProviders,
  fakeAccessApi,
  LEGAL_DETAILS,
} from '../../access-test-kit';
import { MembersPanel } from './members-panel';

const WITH_PENDING: WorkspaceDetails = {
  ...LEGAL_DETAILS,
  members: [
    ...LEGAL_DETAILS.members,
    {
      personId: 'p-nova',
      name: '',
      email: 'nova@example.com',
      roles: ['r-reader'],
      status: 'pending',
      groups: [],
      attributes: {},
      revision: 1,
    },
  ],
};

function renderPanel(canManage: boolean) {
  render(
    <AdminProviders>
      <MembersPanel
        api={fakeAccessApi()}
        canManage={canManage}
        canManageAttributes={false}
        onChanged={vi.fn()}
        workspace={WITH_PENDING}
      />
    </AdminProviders>,
  );
}

describe('MembersPanel: convites', () => {
  it('marca só o membro pendente com o selo de convite pendente', () => {
    renderPanel(true);

    expect(screen.getAllByText('Convite pendente')).toHaveLength(1);
    const row = screen.getByText('nova@example.com').closest('tr');
    expect(row?.textContent).toContain('Convite pendente');
  });

  it('oferece convidar pessoa só a quem gerencia membros', () => {
    renderPanel(true);
    expect(
      screen.getByRole('button', { name: 'Convidar pessoa' }),
    ).toBeTruthy();
  });

  it('esconde convidar pessoa de quem só vê os membros', () => {
    renderPanel(false);

    expect(
      screen.queryByRole('button', { name: 'Convidar pessoa' }),
    ).toBeNull();
    expect(screen.getByText('Convite pendente')).toBeTruthy();
  });
});
