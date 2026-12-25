import { isRecord } from '@/shared/process/stored-values';

import {
  compact,
  isText,
  optional,
  readBase,
  type Tally,
} from './draft-members';
import type { CodeMember, StructureMember } from './event-types';

interface DeclarationParams {
  readonly value: unknown;
  readonly tally: Tally;
  /** O nome do membro do código, ausente no sinal e na mensagem. */
  readonly codeMember?: CodeMember;
  readonly structureMember?: StructureMember;
}

/** Uma definição com nome: erro, escalação, sinal ou mensagem. */
export function readDeclared(params: DeclarationParams) {
  const { value, tally, codeMember, structureMember = 'structureRef' } = params;
  if (!isRecord(value) || !isText(value.name)) {
    return null;
  }
  const base = readBase(value, tally);
  if (base === null) {
    return null;
  }
  const record = value;
  const code =
    codeMember === undefined
      ? undefined
      : optional({ record, member: codeMember, isValid: isText, tally });
  return compact({
    ...base,
    name: value.name,
    ...(codeMember === undefined ? {} : { [codeMember]: code }),
    [structureMember]: optional({
      record,
      member: structureMember,
      isValid: isText,
      tally,
    }),
  });
}
