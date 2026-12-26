import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { documentBoundaries } from './document-boundaries';

describe('documentBoundaries', () => {
  it('acha os eventos de borda do desenho e os de dentro do subprocesso, pela etapa a que estão presos', () => {
    const text = serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: {
        nodes: [
          block({ id: 'start', type: 'start', data: { label: 'Início' } }),
          block({
            id: 'sub',
            type: 'subprocess',
            data: {
              label: 'Cobrança',
              process: {
                nodes: [
                  block({
                    id: 'charge',
                    type: 'task',
                    data: { label: 'Cobrar' },
                  }),
                  {
                    ...block({
                      id: 'refused',
                      type: 'exception',
                      data: { label: 'Recusa' },
                    }),
                    parentId: 'charge',
                  },
                ],
                edges: [],
              },
            },
          }),
          {
            ...block({ id: 'late', type: 'exception', data: { label: '' } }),
            parentId: 'sub',
          },
        ],
        edges: [link({ source: 'start', target: 'sub' })],
      },
    });

    expect([...documentBoundaries(text)]).toEqual([
      ['sub/charge:refused', 'Recusa'],
      ['sub:late', 'Evento de borda'],
    ]);
  });

  it('não acha nenhum quando o texto não é um desenho', () => {
    expect(documentBoundaries('não é json').size).toBe(0);
  });
});
