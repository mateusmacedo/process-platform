import { SCHEMA_TEXT_LIMIT } from '@/shared/api/schema-conversion-contract';

/** Em UTF-8, uma unidade de texto do JavaScript ocupa no máximo três bytes. */
const MAX_BYTES_PER_UNIT = 3;

const TOO_LARGE = `O arquivo tem mais de ${SCHEMA_TEXT_LIMIT.toLocaleString('pt-BR')} caracteres. Escolha um arquivo menor.`;

export interface SchemaText {
  readonly ok: true;
  readonly text: string;
}

export interface SchemaTextRefusal {
  readonly ok: false;
  /** O motivo em PT-BR, pronto para a tela. */
  readonly message: string;
}

function refused(message: string): SchemaTextRefusal {
  return { ok: false, message };
}

/**
 * O texto do arquivo, lido no navegador, ou o motivo de ele não servir para enviar.
 *
 * WHY: o tamanho em bytes já diz que o arquivo enorme passa do limite, sem carregar o conteúdo dele na memória.
 */
export async function readSchemaFile(
  file: File,
): Promise<SchemaText | SchemaTextRefusal> {
  if (file.size > SCHEMA_TEXT_LIMIT * MAX_BYTES_PER_UNIT) {
    return refused(TOO_LARGE);
  }
  let text: string;
  try {
    text = await file.text();
  } catch {
    return refused(`Não foi possível ler o arquivo ${file.name}.`);
  }
  if (text.trim() === '') {
    return refused(`O arquivo ${file.name} está vazio.`);
  }
  return text.length > SCHEMA_TEXT_LIMIT
    ? refused(TOO_LARGE)
    : { ok: true, text };
}
