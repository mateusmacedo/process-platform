import { BORDER_REACH } from '../edges/anchor-point';
import { ANCHOR_SIDES } from '../model/edge-anchors';
import { ZONE_STYLES } from './zone-styles';

describe('ZONE_STYLES', () => {
  it('põe no retângulo uma faixa reta sobre cada lado, para dentro e para fora da borda', () => {
    const { top, left } = ZONE_STYLES.rectangle;

    expect(top).toMatchObject({
      top: -BORDER_REACH,
      bottom: 'auto',
      height: 2 * BORDER_REACH,
    });
    expect(left).toMatchObject({
      left: -BORDER_REACH,
      right: 'auto',
      width: 2 * BORDER_REACH,
    });
  });

  it('põe no círculo metades arredondadas, que acompanham a circunferência', () => {
    const { top, right } = ZONE_STYLES.circle;

    expect(top).toMatchObject({
      top: -BORDER_REACH,
      bottom: '50%',
      borderRadius: '9999px 9999px 0 0',
    });
    expect(right).toMatchObject({
      right: -BORDER_REACH,
      left: '50%',
      borderRadius: '0 9999px 9999px 0',
    });
  });

  it('põe na folha metades retas, uma de cada lado', () => {
    const { top, left } = ZONE_STYLES.sheet;

    expect(top).toMatchObject({ top: -BORDER_REACH, bottom: '50%' });
    expect(left).toMatchObject({ left: -BORDER_REACH, right: '50%' });
    expect(top.borderRadius).toBe(0);
  });

  it('põe no losango um triângulo em volta de cada vértice', () => {
    const { diamond } = ZONE_STYLES;
    const shapes = new Set(ANCHOR_SIDES.map((side) => diamond[side].clipPath));

    expect(diamond.top.clipPath).toBe('polygon(0 50%, 50% 0, 100% 50%)');
    expect(shapes.size).toBe(ANCHOR_SIDES.length);
  });
});
