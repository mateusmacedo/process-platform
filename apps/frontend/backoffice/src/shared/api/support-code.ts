const LABEL = 'Código do atendimento:';
const REQUEST_ID = /^[A-Za-z0-9._-]{1,128}$/;
const TEXT_WITH_CODE =
  /^([\s\S]*) Código do atendimento: ([A-Za-z0-9._-]{1,128})$/;

/** O texto de um erro separado do código que a pessoa passa a quem atende. */
export interface SupportText {
  readonly text: string;
  readonly code?: string;
}

/** O `requestId` da resposta, se tiver o formato que o BFF gera. */
export function requestIdOf(header: string | null): string | undefined {
  return header !== null && REQUEST_ID.test(header) ? header : undefined;
}

/**
 * O texto de tela do erro com o código do atendimento no fim: o `requestId` que acha, no log, tudo o que o pedido fez.
 *
 * WHY: o erro chega às telas e aos avisos como texto; com o código dentro dele, nenhuma tela precisa receber mais um
 * campo, e `splitSupportCode` o separa onde houver lugar para o botão de copiar.
 */
export function withSupportCode(text: string, requestId?: string): string {
  return requestId === undefined ? text : `${text} ${LABEL} ${requestId}`;
}

/** Desfaz `withSupportCode`; o texto sem código no fim volta inteiro. */
export function splitSupportCode(text: string): SupportText {
  const parts = TEXT_WITH_CODE.exec(text);
  return parts === null ? { text } : { text: parts[1], code: parts[2] };
}
