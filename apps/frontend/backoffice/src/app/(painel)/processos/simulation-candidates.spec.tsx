import { render, screen } from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';
import type { SimulatedCandidate } from '@/shared/api/process-simulation-contract';
import {
  type DirectorySource,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';
import { SimulationStep } from './simulation-step';
import { openStep } from './simulation-test-kit';

const SOURCE: DirectorySource = {
  workspaceId: 'ws-1',
  reader: {
    workspace: () =>
      Promise.resolve(
        succeeded({
          roles: [{ id: 'r-1', name: 'Diretoria' }],
          groups: [{ kind: 'position', id: 'g-1', name: 'Gestor' }],
          members: [{ personId: 'p-1', name: 'Ana' }],
        }),
      ),
  },
};

const CANDIDATES: readonly SimulatedCandidate[] = [
  { kind: 'person', id: 'p-1' },
  { kind: 'role', id: 'r-1' },
  { kind: 'card-assignee', id: null },
];

function step(candidates?: readonly SimulatedCandidate[]) {
  return (
    <ul>
      <SimulationStep
        open={openStep({ candidates })}
        busy={false}
        onAct={vi.fn()}
        expiresByExit
      />
    </ul>
  );
}

describe('SimulationStep: quem pode assumir', () => {
  it('mostra os candidatos pelo nome e o responsável do cartão pela forma', async () => {
    render(
      <WorkspaceDirectoryProvider source={SOURCE}>
        {step(CANDIDATES)}
      </WorkspaceDirectoryProvider>,
    );

    expect(
      await screen.findByText(
        'Quem pode assumir: Ana, Papel Diretoria, O responsável do cartão',
      ),
    ).toBeTruthy();
  });

  it('sem a lista do espaço, mostra só o tipo de cada candidato', () => {
    render(step(CANDIDATES));

    expect(
      screen.getByText(
        'Quem pode assumir: Uma pessoa do espaço, Um papel do espaço, O responsável do cartão',
      ),
    ).toBeTruthy();
  });

  it('mostra o que a regra perguntaria ao diretório, pelo nome quando a lista o tem', async () => {
    render(
      <WorkspaceDirectoryProvider source={SOURCE}>
        {step([
          {
            kind: 'position',
            lookup: { values: ['g-1'], sameUnitAs: 'p-1', problem: null },
          },
          {
            kind: 'person',
            lookup: {
              values: ['bia@casa.com', 'p-1'],
              sameUnitAs: null,
              problem: 'over_limit',
            },
          },
          {
            kind: 'group',
            lookup: {
              values: [],
              sameUnitAs: null,
              problem: 'expression_failed',
            },
          },
        ])}
      </WorkspaceDirectoryProvider>,
    );

    expect(
      await screen.findByText(
        'Quem pode assumir: Cargo Gestor (da unidade de Ana), Pessoa bia@casa.com ou Ana (só os 20 primeiros), Grupo (a expressão não pôde ser calculada)',
      ),
    ).toBeTruthy();
    expect(screen.getByText(/a simulação só mostra/)).toBeTruthy();
  });

  it('não explica o diretório quando nenhum candidato é por regra', () => {
    render(step(CANDIDATES));

    expect(screen.queryByText(/a simulação só mostra/)).toBeNull();
  });

  it('não mostra nada na etapa desenhada sem candidatos', () => {
    render(step());

    expect(screen.queryByText(/Quem pode assumir/)).toBeNull();
  });
});
