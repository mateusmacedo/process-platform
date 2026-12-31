import { render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { testSession } from '@/shared/process/process-providers-test-kit';

import type { BlockData } from '../model/blocks';
import type { ProcessDocument } from '../model/document';
import { ProposalChanges } from './proposal-changes';

function documentOf(data: Partial<BlockData>): ProcessDocument {
  const node = {
    id: 'a',
    type: 'task',
    position: { x: 0, y: 0 },
    data: { label: 'Revisar', ...data },
  };
  return { version: 2, lanes: [], graph: { nodes: [node], edges: [] } };
}

function shown(before: Partial<BlockData>, after: Partial<BlockData>) {
  const session = testSession('w-1');
  const view = render(
    <SessionProvider
      value={{ ...session, user: { displayName: 'Ana', personId: 'p-ana' } }}
    >
      <ProposalChanges
        document={documentOf(before)}
        proposed={documentOf(after)}
        levelPath={[]}
      />
    </SessionProvider>,
  );
  return view.container;
}

function values() {
  return screen.getAllByRole('definition').map((item) => item.textContent);
}

describe('ProposalChanges: responsável', () => {
  it('escreve o candidato por expressão com a própria expressão', () => {
    shown({}, { candidates: [{ kind: 'person', expression: 'entrada.dono' }] });

    expect(values()).toEqual(['Qualquer membro', 'entrada.dono']);
  });

  it('escreve o responsável do cartão, a própria pessoa e o que a lista não leu', () => {
    shown(
      { assignee: { kind: 'role', id: 'r-1' } },
      {
        candidates: [
          { kind: 'card-assignee' },
          { kind: 'person', id: 'p-ana' },
          { kind: 'role' },
        ],
      },
    );

    expect(values()).toEqual([
      'Um papel do espaço',
      'O responsável do cartão, Você, Qualquer membro',
    ]);
  });

  it('diz "Ninguém" quando a lista de candidatos fica vazia', () => {
    shown({}, { candidates: [] });

    expect(values()).toEqual(['Qualquer membro', 'Ninguém']);
  });

  it('não desenha a lista quando nada mudou', () => {
    const assignee = { kind: 'person', id: 'p-ana' } as const;

    const container = shown({ assignee }, { assignee });

    expect(container.firstChild).toBeNull();
  });
});
