import type { GraphNode } from './blocks';
import {
  exceptionLinks,
  exceptionsOf,
  exceptionTriggerText,
} from './exceptions';
import { block } from './test-graph';

interface AttachedParams {
  readonly id: string;
  readonly ownerId: string;
  /** Posição na borda da dona; a fila das exceções é contada da direita para a esquerda. */
  readonly x: number;
}

function attached({ id, ownerId, x }: AttachedParams): GraphNode {
  return {
    ...block({ id, type: 'exception' }),
    parentId: ownerId,
    position: { x, y: 44 },
  };
}

const nodes: GraphNode[] = [
  block({
    id: 'approve',
    type: 'approval',
    data: { label: 'Aprovar a compra' },
  }),
  attached({ id: 'left', ownerId: 'approve', x: 60 }),
  attached({ id: 'right', ownerId: 'approve', x: 100 }),
  block({ id: 'ship', type: 'task', data: { label: 'Enviar' } }),
  attached({ id: 'other', ownerId: 'ship', x: 100 }),
  block({ id: 'loose', type: 'exception' }),
];

describe('exceptionTriggerText', () => {
  it('trata a exceção sem gatilho escolhido como erro técnico', () => {
    expect(exceptionTriggerText({ data: { label: 'Falhou' } })).toBe(
      'Erro técnico',
    );
  });

  it('diz o prazo da exceção de tempo esgotado', () => {
    const data = {
      label: 'Atrasou',
      exceptionTrigger: 'timeout',
      timeout: { amount: 3, unit: 'days' },
    } as const;

    expect(exceptionTriggerText({ data })).toBe('Tempo esgotado, após 3 dias');
  });

  it('fica só com o nome do gatilho quando o prazo ainda não foi preenchido', () => {
    const data = { label: 'Atrasou', exceptionTrigger: 'timeout' } as const;

    expect(exceptionTriggerText({ data })).toBe('Tempo esgotado');
  });

  it('não mostra o prazo que sobrou numa exceção de erro técnico', () => {
    const data = {
      label: 'Falhou',
      exceptionTrigger: 'error',
      timeout: { amount: 1, unit: 'hours' },
    } as const;

    expect(exceptionTriggerText({ data })).toBe('Erro técnico');
  });
});

describe('exceptionsOf', () => {
  it('traz as exceções presas à etapa, da direita para a esquerda', () => {
    const found = exceptionsOf({ nodes, ownerId: 'approve' });

    expect(found.map((node) => node.id)).toEqual(['right', 'left']);
  });

  it('não devolve nada para a etapa sem exceção', () => {
    expect(exceptionsOf({ nodes, ownerId: 'loose' })).toEqual([]);
  });

  it('ignora o bloco preso à etapa que não é exceção', () => {
    const note: GraphNode = {
      ...block({ id: 'note', type: 'annotation' }),
      parentId: 'ship',
    };

    const found = exceptionsOf({ nodes: [...nodes, note], ownerId: 'ship' });

    expect(found.map((node) => node.id)).toEqual(['other']);
  });
});

describe('exceptionLinks', () => {
  it('liga cada exceção à etapa dona, com o nome dela e o lugar na fila', () => {
    const links = exceptionLinks(nodes);

    expect(links.get('right')).toEqual({
      ownerId: 'approve',
      ownerName: 'Aprovar a compra',
      slot: 0,
    });
    expect(links.get('left')).toEqual({
      ownerId: 'approve',
      ownerName: 'Aprovar a compra',
      slot: 1,
    });
    expect(links.get('other')).toMatchObject({ ownerId: 'ship', slot: 0 });
  });

  it('deixa de fora a exceção solta, que não tem etapa dona', () => {
    const links = exceptionLinks(nodes);

    expect(links.has('loose')).toBe(false);
    expect(links.size).toBe(3);
  });
});
