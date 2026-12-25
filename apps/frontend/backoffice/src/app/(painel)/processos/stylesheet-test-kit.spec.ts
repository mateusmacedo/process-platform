import { flatSheet, pageStylesheet, styleRule } from './stylesheet-test-kit';

const NOTATION_SHEET = '_process-notation.scss';

describe('apoio de leitura das folhas de estilo', () => {
  it('lê uma folha plana sem os comentários de linha', () => {
    const sheet = flatSheet(NOTATION_SHEET);

    expect(sheet).toContain('.process-symbol {');
    expect(sheet).not.toContain('//');
  });

  it('acha a regra pelo seletor e diz qual falta', () => {
    const rule = styleRule({
      sheet: NOTATION_SHEET,
      selector: '.process-flow-symbol__line',
    });

    expect(rule).toContain('stroke: currentcolor;');
    expect(() =>
      styleRule({ sheet: NOTATION_SHEET, selector: '.não-existe' }),
    ).toThrow('A folha _process-notation.scss não tem regra para .não-existe.');
  });

  it('junta as variáveis do tema e as regras num elemento de estilo', () => {
    const { textContent } = pageStylesheet({
      theme: { '--cui-body-bg': '#fff' },
      rules: ['.a { color: red; }'],
    });

    expect(textContent).toBe(
      ':root { --cui-body-bg: #fff; }\n.a { color: red; }',
    );
  });
});
