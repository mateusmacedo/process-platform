import { normalizedText } from '@/shared/process/text-match';
import { notationOf } from './block-notation';
import type { BlockSpec } from './blocks';

export interface BlockSearchParams {
  readonly specs: readonly BlockSpec[];
  readonly query: string;
}

const LETTER_OR_NUMBER = /[\p{L}\p{N}]/u;

// NOTE: o começo do texto chega aqui como texto vazio, que também separa palavras.
function separatesWords(character: string): boolean {
  return !LETTER_OR_NUMBER.test(character);
}

interface WordPrefixParams {
  readonly text: string;
  readonly prefix: string;
}

// WHY: os termos do BPMN são curtos, como "or" e "and", e casar o trecho no meio de uma palavra traria tipos demais.
function hasWordStartingWith(params: WordPrefixParams): boolean {
  const { text, prefix } = params;
  let index = text.indexOf(prefix);
  while (index !== -1) {
    const previous = text.charAt(index - 1);
    if (separatesWords(previous)) {
      return true;
    }
    index = text.indexOf(prefix, index + 1);
  }
  return false;
}

function wordsOf(query: string): string[] {
  const text = normalizedText(query);
  if (text === '') {
    return [];
  }
  return text.split(/\s+/);
}

function searchableText(spec: BlockSpec): string {
  const { bpmnName, keywords } = notationOf(spec.kind);
  const terms = [spec.label, spec.hint, bpmnName, ...keywords];
  return normalizedText(terms.join(' '));
}

/**
 * Tipos de bloco em que cada palavra da consulta é o começo de uma palavra do nome, da dica, do nome em BPMN ou dos
 * termos, na ordem recebida; a consulta vazia devolve todos.
 */
export function searchBlockSpecs(params: BlockSearchParams): BlockSpec[] {
  const { specs, query } = params;
  const words = wordsOf(query);
  return specs.filter((spec) => {
    const text = searchableText(spec);
    return words.every((prefix) => hasWordStartingWith({ text, prefix }));
  });
}
