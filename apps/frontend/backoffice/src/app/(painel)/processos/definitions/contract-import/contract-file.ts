import { CONTRACT_FILE_LIMIT } from '@/shared/api/contract-reading-contract';
import { decodedText } from './contract-text';

export interface ContractText {
  readonly ok: true;
  readonly content: string;
}

export interface ContractTextRefusal {
  readonly ok: false;
  /** O motivo em PT-BR, pronto para a tela. */
  readonly message: string;
}

function refused(message: string): ContractTextRefusal {
  return { ok: false, message };
}

/** O texto do arquivo, lido no navegador, ou o motivo de ele não ser enviado. */
export async function readContractFile(
  file: File,
): Promise<ContractText | ContractTextRefusal> {
  if (file.size > CONTRACT_FILE_LIMIT) {
    return refused('O arquivo passa de 2 MiB. Envie um arquivo menor.');
  }
  let content: string;
  try {
    content = decodedText(new Uint8Array(await file.arrayBuffer()));
  } catch {
    return refused(`Não foi possível ler o arquivo ${file.name}.`);
  }
  return content.trim() === ''
    ? refused(`O arquivo ${file.name} está vazio.`)
    : { ok: true, content };
}
