import { drawnBlock } from './drawn-block-test-kit';
import { facingAnchors } from './facing-anchors';

const SIZE = { width: 180, height: 64 };
const order = drawnBlock({
  id: 'order',
  type: 'data-object',
  x: 400,
  y: 0,
  ...SIZE,
});
const task = drawnBlock({ id: 'task', x: 0, y: 0, ...SIZE });

describe('facingAnchors', () => {
  it('põe cada ponta no meio do lado de frente para o outro bloco', () => {
    expect(facingAnchors({ source: order, target: task })).toEqual({
      source: { side: 'left', at: 0.5 },
      target: { side: 'right', at: 0.5 },
    });
    expect(facingAnchors({ source: task, target: order })).toEqual({
      source: { side: 'right', at: 0.5 },
      target: { side: 'left', at: 0.5 },
    });
  });

  it('usa o alto e a base quando um bloco está acima do outro', () => {
    const below = drawnBlock({ id: 'below', x: 400, y: 300, ...SIZE });

    expect(facingAnchors({ source: order, target: below })).toEqual({
      source: { side: 'bottom', at: 0.5 },
      target: { side: 'top', at: 0.5 },
    });
  });

  it('não muda a ligação do fluxo nem a que ainda não foi medida', () => {
    const unmeasured = drawnBlock({ id: 'new', x: 0, y: 0 });

    expect(facingAnchors({ source: task, target: task })).toBeUndefined();
    expect(
      facingAnchors({ source: order, target: unmeasured }),
    ).toBeUndefined();
    expect(facingAnchors({ source: undefined, target: order })).toBeUndefined();
  });
});
