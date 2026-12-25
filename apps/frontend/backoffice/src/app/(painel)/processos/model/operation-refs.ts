/**
 * O id de uma operação de serviço diz de onde ela vem: a atividade do catálogo e a mensagem declarada já são operações
 * das duas interfaces embutidas da plataforma, com ids na forma reservada `<nome>.v<versão>`; as demais são do processo.
 */

export type EmbeddedOrigin = 'catalog' | 'platform';
export type OperationOrigin = EmbeddedOrigin | 'declared';

/** Os nomes com que o `process` apresenta as interfaces embutidas. */
export const EMBEDDED_INTERFACE_NAME: Readonly<Record<EmbeddedOrigin, string>> =
  {
    catalog: 'Atividades do catálogo',
    platform: 'Mensagens da plataforma',
  };

const RESERVED_ID = /^\S+\.v[1-9]\d{0,8}$/;
const MESSAGE_PREFIX = 'platform.message.';
const MESSAGE_SUFFIX = '.v1';

/** A operação com que a plataforma envia e recebe a mensagem. */
export function messageOperation(messageId: string): string {
  return `${MESSAGE_PREFIX}${messageId}${MESSAGE_SUFFIX}`;
}

/** O id da mensagem de uma operação da plataforma; `undefined` nas demais. */
export function operationMessage(operationRef: string): string | undefined {
  const isPlatform =
    operationRef.startsWith(MESSAGE_PREFIX) &&
    operationRef.endsWith(MESSAGE_SUFFIX) &&
    operationRef.length > MESSAGE_PREFIX.length + MESSAGE_SUFFIX.length;
  return isPlatform
    ? operationRef.slice(MESSAGE_PREFIX.length, -MESSAGE_SUFFIX.length)
    : undefined;
}

export function operationOrigin(operationRef: string): OperationOrigin {
  if (operationMessage(operationRef) !== undefined) {
    return 'platform';
  }
  return RESERVED_ID.test(operationRef) ? 'catalog' : 'declared';
}

/** O que guarda a operação escolhida: um bloco ou uma definição de mensagem. */
export interface OperationCarrier {
  readonly operationRef?: string;
}

/** A operação que a pessoa escolheu; em branco é o mesmo que não escolher. */
export function chosenOperation({
  operationRef,
}: OperationCarrier): string | undefined {
  return operationRef?.trim() ? operationRef : undefined;
}

export interface MessageSwapParams extends OperationCarrier {
  /** A mensagem que passa a valer; sem ela, nenhuma. */
  readonly messageRef: string | undefined;
}

/**
 * A operação escolhida depois da troca da mensagem: a da plataforma é a da própria mensagem, e por isso acompanha a
 * nova; as demais ficam, e a validação diz quando a operação não troca a mensagem.
 */
export function operationAfterMessage({
  operationRef,
  messageRef,
}: MessageSwapParams): string | undefined {
  if (
    operationRef === undefined ||
    operationOrigin(operationRef) !== 'platform'
  ) {
    return operationRef;
  }
  return messageRef === undefined ? undefined : messageOperation(messageRef);
}
