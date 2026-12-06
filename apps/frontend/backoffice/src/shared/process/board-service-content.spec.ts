import { serviceBoardContent } from './board-service-content';
import { serviceCard } from './board-service-records';

const summary = {
  codePrefix: 'VD',
  legacyBindings: {
    startBindings: [],
    processes: [{ definitionId: 'process-1', version: 1 }],
  },
};

describe('serviceBoardContent', () => {
  it('leva o prefixo e os membros do espaço para a configuração do quadro', () => {
    const content = serviceBoardContent({
      summary,
      columns: [],
      people: [{ personId: 'p1', name: 'Ana Souza' }],
    });

    expect(content.config).toEqual({
      keyPrefix: 'VD',
      people: [{ id: 'p1', name: 'Ana Souza' }],
    });
  });

  it('sem os membros, deixa o quadro sem pessoas', () => {
    const content = serviceBoardContent({ summary, columns: [] });

    expect(content.config.people).toEqual([]);
  });

  it('lê os roteiros do campo de transição do quadro, e nenhum quando ele não existe', () => {
    const withBindings = serviceBoardContent({ summary, columns: [] });
    const withoutBindings = serviceBoardContent({
      summary: { codePrefix: 'VD', legacyBindings: null },
      columns: [],
    });

    expect(withBindings.processes).toEqual([
      { definitionId: 'process-1', version: 1 },
    ]);
    expect(withoutBindings.processes).toEqual([]);
  });

  it('monta uma coluna por coluna lida, com os cards na ordem e a execução e a etapa dos campos de transição', () => {
    const process = { runId: 'r-1' };
    const stepOf = { parentId: 'k-9', tokenId: 't-1' };
    const content = serviceBoardContent({
      summary,
      columns: [
        {
          columnId: 'todo',
          cards: [
            serviceCard({
              id: 'k-1',
              number: 1,
              title: 'Atender',
              assigneeId: 'p1',
              process,
              stepOf,
            }),
            serviceCard({ id: 'k-2', number: 2, title: 'Sem processo' }),
          ],
        },
        { columnId: 'done', cards: [] },
      ],
    });

    expect(content.lanes).toEqual([
      {
        id: 'todo',
        cards: [
          {
            id: 'k-1',
            title: 'Atender',
            number: 1,
            assigneeId: 'p1',
            process,
            stepOf,
          },
          {
            id: 'k-2',
            title: 'Sem processo',
            number: 2,
            assigneeId: undefined,
            process: undefined,
            stepOf: undefined,
          },
        ],
      },
      { id: 'done', cards: [] },
    ]);
  });
});
