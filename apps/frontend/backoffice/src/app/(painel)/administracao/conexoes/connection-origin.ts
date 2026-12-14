const WEB_PROTOCOLS = new Set(['http:', 'https:']);

/**
 * A origem de um destino HTTP: esquema, servidor em minúsculas e porta, sem a porta que é a padrão do esquema, como o
 * `HttpOrigin` do `process` a compara. `null` quando o texto não é uma URL `http://` ou `https://`; quem decide o que
 * fazer com um destino ilegível é o serviço.
 */
export function originOf(destination: string): string | null {
  const text = destination.trim();
  if (!URL.canParse(text)) {
    return null;
  }
  const address = new URL(text);
  return WEB_PROTOCOLS.has(address.protocol) ? address.origin : null;
}

export interface DestinationChange {
  /** O destino da conexão como o serviço o devolveu. */
  readonly saved: string;
  /** O destino que a pessoa digitou. */
  readonly typed: string;
}

/** O destino digitado fala com outro servidor que o guardado: outro esquema, outro nome ou outra porta. */
export function changesOrigin({ saved, typed }: DestinationChange): boolean {
  const before = originOf(saved);
  const after = originOf(typed);
  return before !== null && after !== null && before !== after;
}
