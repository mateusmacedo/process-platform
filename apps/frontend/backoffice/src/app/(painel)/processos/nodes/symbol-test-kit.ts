/** As classes do símbolo da notação no que foi renderizado: ele é decorativo, sem papel nem nome para consultar. */
export function symbolClasses(container: HTMLElement): string[] {
  const symbol = container.querySelector('.process-symbol');
  return [...(symbol?.classList ?? [])];
}
