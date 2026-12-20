import { sampleDocument } from '../document-payload';
import { sampleProcess } from '../model/sample-process';
import { nodeNameOf, nodesOfDocument } from './version-nodes';

describe('nodeNameOf', () => {
  const nodes = [{ id: 'review', name: 'Analisar pedido' }];

  it('devolve o nome do nó com o id pedido', () => {
    expect(nodeNameOf(nodes, 'review')).toBe('Analisar pedido');
  });

  it('devolve o próprio id quando a versão não tem o nó', () => {
    expect(nodeNameOf(nodes, 'approve')).toBe('approve');
  });
});

describe('nodesOfDocument', () => {
  it('lê o id e o nome de cada nó do desenho da versão', () => {
    const nodes = nodesOfDocument(sampleDocument(sampleProcess));
    expect(nodes.map((node) => node.id)).toEqual(
      sampleProcess.nodes.map((node) => node.id),
    );
    expect(nodes.every((node) => node.name.length > 0)).toBe(true);
  });

  it('devolve lista vazia quando não há desenho', () => {
    expect(nodesOfDocument(null)).toEqual([]);
  });
});
