import type {
  EventDeclaration,
  EventDefinitionType,
} from '../model/declarations';
import {
  declarationCode,
  declaredOfType,
  EVENT_TYPE_SPECS,
} from '../model/event-types';
import { operationErrorRefs } from '../model/operation-errors';
import type { EventBlock } from './event-block';

interface OptionLabelParams {
  readonly declaration: EventDeclaration;
  readonly type: EventDefinitionType;
}

function optionLabel({ declaration, type }: OptionLabelParams): string {
  const name = declaration.name || EVENT_TYPE_SPECS[type].unnamedOption;
  const code = declarationCode(declaration, type);
  return code ? `${name} (${code})` : name;
}

interface OptionsProps {
  readonly declared: readonly EventDeclaration[];
  readonly type: EventDefinitionType;
}

function Options({ declared, type }: Readonly<OptionsProps>) {
  return (
    <>
      {declared.map((declaration) => (
        <option key={declaration.id} value={declaration.id}>
          {optionLabel({ declaration, type })}
        </option>
      ))}
    </>
  );
}

export interface DeclarationOptionsProps {
  readonly block: EventBlock;
  readonly type: EventDefinitionType;
}

/**
 * As declarações que uma definição pode referir. Na borda de uma atividade com operação, os erros que a operação pode
 * dar vêm primeiro.
 *
 * NOTE: os outros erros continuam na lista, porque o `process` não restringe a borda aos da operação.
 */
export function DeclarationOptions({
  block,
  type,
}: Readonly<DeclarationOptionsProps>) {
  const declared = declaredOfType(block.declarations, type);
  const expected =
    type === 'error' ? operationErrorRefs(block) : new Set<string>();
  const ofOperation = declared.filter(({ id }) => expected.has(id));
  const others = declared.filter(({ id }) => !expected.has(id));
  if (ofOperation.length === 0) {
    return <Options declared={declared} type={type} />;
  }
  return (
    <>
      <optgroup label="Erros da operação">
        <Options declared={ofOperation} type={type} />
      </optgroup>
      {others.length > 0 ? (
        <optgroup label="Outros erros">
          <Options declared={others} type={type} />
        </optgroup>
      ) : null}
    </>
  );
}
