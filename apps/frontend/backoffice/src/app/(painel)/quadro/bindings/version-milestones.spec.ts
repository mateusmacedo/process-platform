import { versionMilestones } from './version-milestones';

describe('versionMilestones', () => {
  it('lê os marcos dos nós e dos canvases internos, sem repetir e sem seguir o processo chamado', () => {
    const document = {
      version: 2,
      graph: {
        nodes: [
          { id: 'a', data: { milestone: ' Em análise ' } },
          {
            id: 'sub',
            data: {
              process: {
                nodes: [
                  { id: 'b', data: { milestone: 'Aprovado' } },
                  { id: 'c', data: { milestone: 'Em análise' } },
                ],
              },
            },
          },
          {
            id: 'call',
            data: { called: { nodes: [{ data: { milestone: 'Outro' } }] } },
          },
          { id: 'd', data: { milestone: '   ' } },
          { id: 'e' },
          'nó estragado',
        ],
      },
    };

    expect(versionMilestones(document)).toEqual(['Em análise', 'Aprovado']);
  });

  it('não acha marco num desenho sem nós', () => {
    expect(versionMilestones({ version: 2, graph: {} })).toEqual([]);
    expect(versionMilestones({})).toEqual([]);
  });
});
