/** Classe do tema que tira o elemento só do papel. */
const NOT_PRINTED = 'd-print-none';

/** Classe do tema que solta a rolagem. */
const UNCLIPPED = 'overflow-visible';

/**
 * Deixa só as folhas no papel e devolve como desfazer: tudo o que está ao lado delas no `body` sai da impressão, e o
 * `body` volta a ter a altura do conteúdo.
 *
 * WHY: a janela aberta escreve no próprio elemento o `display: block` dela e o `overflow: hidden` do `body`, e a casca
 * do painel usa o `d-flex` do tema; seletor nenhum da folha de estilo vence os três, e as classes do tema vencem.
 *
 * NOTE: quem já não ia para o papel continua assim depois de desfazer.
 */
export function isolateSheets(sheets: Element): () => void {
  const { body } = document;
  const hidden = [...body.children].filter(
    (element) => element !== sheets && !element.classList.contains(NOT_PRINTED),
  );
  for (const element of hidden) {
    element.classList.add(NOT_PRINTED);
  }
  body.classList.add(UNCLIPPED);
  return () => {
    for (const element of hidden) {
      element.classList.remove(NOT_PRINTED);
    }
    body.classList.remove(UNCLIPPED);
  };
}
