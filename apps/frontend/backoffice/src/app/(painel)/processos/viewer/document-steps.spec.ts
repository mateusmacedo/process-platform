import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { documentSteps } from './document-steps';

describe('documentSteps', () => {
  it('lista as etapas do desenho e as de dentro do subprocesso, sem anotação, objeto de dados nem exceção', () => {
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
                ],
                edges: [],
              },
            },
          }),
          block({ id: 'note', type: 'annotation', data: { label: 'Nota' } }),
          block({ id: 'data', type: 'data-object', data: { label: 'Dado' } }),
          block({ id: 'late', type: 'exception', data: { label: 'Atrasou' } }),
          block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
        ],
        edges: [link({ source: 'start', target: 'sub' })],
      },
    });

    expect(documentSteps(text)).toEqual([
      { stepRef: 'start', label: 'Início', kind: 'start' },
      { stepRef: 'sub', label: 'Cobrança', kind: 'subprocess' },
      { stepRef: 'sub/charge', label: 'Cobrar', kind: 'task' },
      { stepRef: 'end', label: 'Fim', kind: 'end' },
    ]);
  });

  it('devolve a lista vazia quando o texto não é um desenho', () => {
    expect(documentSteps('não é json')).toEqual([]);
  });

  it('leva a política de vencimento da tarefa, que a simulação consulta', () => {
    const text = serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: {
        nodes: [
          block({
            id: 'fill',
            type: 'human-task',
            data: {
              label: 'Preencher',
              dueIn: { amount: 1, unit: 'days' },
              onExpiry: 'open-incident',
            },
          }),
          block({ id: 'plain', type: 'task', data: { label: 'Simples' } }),
        ],
        edges: [],
      },
    });

    const [fill, plain] = documentSteps(text);

    expect(fill?.onExpiry).toBe('open-incident');
    expect(plain?.onExpiry).toBeUndefined();
  });
});
