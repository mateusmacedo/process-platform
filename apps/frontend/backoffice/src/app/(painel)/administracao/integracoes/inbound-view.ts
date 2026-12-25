import {
  INBOUND_KINDS,
  type InboundKind,
  type InboundOutcome,
} from '@/shared/api/inbound-integration-contract';

/** O rótulo de cada tipo na tela; o nome técnico só aparece no contrato. */
export const INBOUND_KIND_LABELS: Readonly<Record<InboundKind, string>> = {
  CREATE_CARD: 'Cria cartão',
  SIGNAL_RUN: 'Sinaliza execução',
  PUBLISH_SIGNAL: 'Publica sinal',
  PUBLISH_MESSAGE: 'Publica mensagem',
};

/** O rótulo do tipo de uma recepção; sem tipo, um traço, e um tipo desconhecido aparece como o serviço o mandou. */
export function inboundKindLabel(kind: string | null): string {
  if (kind === null) {
    return '—';
  }
  return (INBOUND_KINDS as readonly string[]).includes(kind)
    ? INBOUND_KIND_LABELS[kind as InboundKind]
    : kind;
}

/** O rótulo de cada resultado de recepção. */
export const INBOUND_OUTCOME_LABELS: Readonly<Record<InboundOutcome, string>> =
  {
    ACCEPTED: 'Aceita',
    DUPLICATE: 'Repetida, não duplicada',
    REJECTED: 'Recusada',
  };

/** O aviso de cada tipo: o que acontece com o evento que chega. */
export const INBOUND_KIND_WARNINGS: Readonly<Record<InboundKind, string>> = {
  CREATE_CARD:
    'O cartão entra na coluna escolhida, criado pelo sistema em nome da integração.',
  SIGNAL_RUN:
    'O sinal só vale se a execução já espera o evento. Sinal não leva dados. Se a execução não existir, for de outro espaço de trabalho, já tiver terminado ou houver zero ou mais de uma espera por esse evento, o sinal é recusado sem erro para quem enviou.',
  PUBLISH_SIGNAL:
    'O sinal é entregue a todas as execuções do espaço de trabalho que escutam o nome naquele momento, inclusive de outros processos. Sem nenhuma escuta, nada acontece.',
  PUBLISH_MESSAGE:
    'A mensagem é entregue a quem espera esse nome no espaço de trabalho: a todas as esperas em que casa uma chave de correlação calculada pelos dados do processo e, entre as demais, a uma única execução, a que tem os mesmos valores nas chaves ou, sem chave preenchida, a única que a espera. Sem nenhuma, ela fica guardada pelo prazo que o processo que a espera declara, de até 30 dias. Entre as demais, com mais de uma possível, ou sem o valor de uma chave, nenhuma a recebe, sem erro para quem enviou.',
};

/** O aviso que vale para todos os tipos. */
export const INBOUND_IDEMPOTENCY_WARNING =
  'Use uma Idempotency-Key única por evento. Repetir a mesma chave não duplica o efeito.';

/** A nota do caminho relativo, enquanto a origem pública do serviço não está configurada. */
export const RELATIVE_ENDPOINT_NOTE =
  'Caminho relativo. Some a origem do serviço de integrações antes de usar.';

/** Tira as barras do fim do texto, uma a uma, sem expressão regular com retrocesso. */
function trimTrailingSlashes(value: string): string {
  let end = value.length;
  while (end > 0 && value[end - 1] === '/') {
    end -= 1;
  }
  return value.slice(0, end);
}

/** Junta a origem pública e o caminho relativo do `eventsPath`, sem barra dupla; `null` sem origem configurada. */
export function endpointUrl({
  origin,
  eventsPath,
}: Readonly<{ origin: string | null; eventsPath: string }>): string | null {
  if (origin === null) {
    return null;
  }
  const base = trimTrailingSlashes(origin);
  const path = eventsPath.startsWith('/') ? eventsPath : `/${eventsPath}`;
  return `${base}${path}`;
}

/** O texto de cada passo do exemplo de uso: pedir o token e, depois, enviar o evento com o token. */
/**
 * O corpo que cada tipo aceita, como o `integration` o valida. `SIGNAL_RUN` não tem campo `data`: o sinal não leva dados.
 */
export const INBOUND_BODY_EXAMPLES: Readonly<Record<InboundKind, string>> = {
  CREATE_CARD: '{"title":"Título do cartão","description":"Texto opcional"}',
  SIGNAL_RUN: '{"runId":"<id da execução>","eventName":"<nome do evento>"}',
  PUBLISH_SIGNAL:
    '{"signalName":"<nome do sinal>","values":{"<campo>":"<valor>"}}',
  PUBLISH_MESSAGE:
    '{"messageName":"<nome da mensagem>","values":{"<campo>":"<valor>"}}',
};

/** Os limites do corpo de cada tipo, para a pessoa ver o que o serviço recusa. */
export const INBOUND_BODY_NOTES: Readonly<Record<InboundKind, string>> = {
  CREATE_CARD:
    'O título tem até 80 caracteres e a descrição até 1000. Sem os campos obrigatórios, o evento é recusado.',
  SIGNAL_RUN:
    'Informe a execução pelo id e o evento pelo nome. O sinal não leva campo de dados.',
  PUBLISH_SIGNAL:
    'Informe o sinal pelo nome, como está nas definições do processo. O campo values, opcional, leva os dados do sinal.',
  PUBLISH_MESSAGE:
    'Informe a mensagem pelo nome, como está nas definições do processo. O campo values, opcional, leva os dados da mensagem.',
};

/**
 * Coloca um valor entre aspas simples para o shell, com o `'` do próprio valor escapado. Aspas simples não deixam o
 * shell expandir `$` nem crase, então um endereço com `$default` chega inteiro.
 */
const SHELL_SINGLE_QUOTE_ESCAPE = String.raw`'\''`;

export function shellQuote(value: string): string {
  return `'${value.replaceAll("'", SHELL_SINGLE_QUOTE_ESCAPE)}'`;
}

/** O exemplo em duas etapas, com o corpo do tipo: pedir o token e, depois, enviar o evento com o token. */
export function usageExampleText({
  endpoint,
  tokenUrl,
  kind,
}: Readonly<{
  endpoint: string | null;
  tokenUrl: string | null;
  kind: InboundKind;
}>): string {
  const tokenAddress = tokenUrl ?? '<endereço do token>';
  const eventAddress = endpoint ?? '<endereço de envio>';
  return [
    '# 1. Peça o token com client_credentials',
    `curl -X POST ${shellQuote(tokenAddress)} \\`,
    "  -d 'grant_type=client_credentials' \\",
    "  -d 'client_id=<clientId>' \\",
    "  -d 'client_secret=<clientSecret>'",
    '',
    '# 2. Envie o evento com o token e uma chave única',
    `curl -X POST ${shellQuote(eventAddress)} \\`,
    "  -H 'Authorization: Bearer <token>' \\",
    "  -H 'Idempotency-Key: <chave-unica-do-evento>' \\",
    "  -H 'Content-Type: application/json' \\",
    `  -d ${shellQuote(INBOUND_BODY_EXAMPLES[kind])}`,
  ].join('\n');
}
