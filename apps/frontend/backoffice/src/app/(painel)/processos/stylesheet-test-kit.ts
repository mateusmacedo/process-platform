import { readFileSync } from 'node:fs';
import { join } from 'node:path';

/** A pasta das folhas de estilo do painel. */
const SHEETS = join(import.meta.dirname, '../../../scss');

function sourceOf(sheet: string): string {
  return readFileSync(join(SHEETS, sheet), 'utf8');
}

/**
 * Uma folha do painel como CSS que o navegador de teste entende. NOTE: só serve à folha plana, sem aninhamento nem
 * variável do Sass; o que sai dela são os comentários de linha.
 */
export function flatSheet(sheet: string): string {
  return sourceOf(sheet).replaceAll(/^ *\/\/.*$/gm, '');
}

export interface StyleRuleParams {
  /** O nome do arquivo da folha. */
  readonly sheet: string;
  readonly selector: string;
}

/** A regra sem aninhamento que uma folha do painel tem para o seletor. */
export function styleRule({ sheet, selector }: StyleRuleParams): string {
  const source = sourceOf(sheet);
  const start = source.indexOf(`\n${selector} {`);
  if (start < 0) {
    throw new Error(`A folha ${sheet} não tem regra para ${selector}.`);
  }
  return source.slice(start, source.indexOf('\n}', start) + 2);
}

/** Um valor de cada variável do tema que o teste usa, pelo nome dela. */
type ThemeVariables = Readonly<Record<`--${string}`, string>>;

export interface PageStylesheetParams {
  /** As variáveis que o tema do CoreUI daria. */
  readonly theme?: ThemeVariables;
  readonly rules: readonly string[];
}

/** Um elemento de estilo com as regras, para pôr na página do teste e tirar depois. */
export function pageStylesheet({
  theme = {},
  rules,
}: PageStylesheetParams): HTMLStyleElement {
  const variables = Object.entries(theme).map(
    ([name, value]) => `${name}: ${value};`,
  );
  const stylesheet = document.createElement('style');
  stylesheet.textContent = [`:root { ${variables.join(' ')} }`, ...rules].join(
    '\n',
  );
  return stylesheet;
}
