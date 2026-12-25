import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import {
  changeDeclaration,
  declarationUsage,
  removeDeclaration,
  withStructure,
} from '../model/declaration-edits';
import type {
  EventDeclaration,
  EventDefinitionType,
  ItemDefinition,
  MessageDeclaration,
} from '../model/declarations';
import {
  declarationCode,
  EVENT_TYPE_SPECS,
  structureRefOf,
} from '../model/event-types';
import { declarationIssues } from '../model/issues';
import { IssueList } from '../properties/issue-list';
import { DECLARATION_TEXTS } from './declaration-texts';
import { type DefinitionsTabProps, inUseMessage } from './definitions-types';
import { DocumentationField } from './documentation-field';
import { RetentionField } from './retention-field';

/** O tamanho que os campos de nome e de código aceitam na tela. */
const NAME_LIMIT = 120;
const CODE_LIMIT = 80;

interface StructureSelectProps {
  readonly label: string;
  /** O id do item escolhido. */
  readonly itemId: string | undefined;
  readonly items: readonly ItemDefinition[];
  readonly readOnly: boolean;
  readonly onChange: (itemId: string | undefined) => void;
}

/**
 * A estrutura dos dados que a declaração leva. Só itens que não são coleção; a referência gravada que não serve continua à
 * vista, para o problema apontado ter o que mostrar.
 */
function StructureSelect({
  label,
  itemId,
  items,
  readOnly,
  onChange,
}: Readonly<StructureSelectProps>) {
  const id = useId();
  const offered = items.filter((item) => item.collection !== true);
  const stray =
    itemId !== undefined && offered.every((item) => item.id !== itemId);
  return (
    <CFormSelect
      id={id}
      label={label}
      size="sm"
      className="mb-2"
      disabled={readOnly}
      value={itemId ?? ''}
      onChange={(event) => onChange(event.target.value || undefined)}
    >
      <option value="">Nenhum dado</option>
      {offered.map((item) => (
        <option key={item.id} value={item.id}>
          {item.id}
        </option>
      ))}
      {stray ? <option value={itemId}>{`${itemId} (inválido)`}</option> : null}
    </CFormSelect>
  );
}

export interface DeclarationCardProps extends DefinitionsTabProps {
  readonly type: EventDefinitionType;
  readonly declaration: EventDeclaration;
}

/** Um erro, uma escalação, um sinal ou uma mensagem do processo: nome, código, dados que leva e documentação. */
export function DeclarationCard({
  type,
  declaration,
  declarations,
  graph,
  issues,
  editor,
  readOnly,
}: Readonly<DeclarationCardProps>) {
  const headingId = useId();
  const nameId = useId();
  const nameHelpId = useId();
  const codeId = useId();
  const codeHelpId = useId();
  const [refusal, setRefusal] = useState<string | null>(null);
  const { codeMember, title, article, noun, removeButton } =
    EVENT_TYPE_SPECS[type];
  const texts = DECLARATION_TEXTS[type];
  const shownName = declaration.name || 'sem nome';

  function update<T extends EventDeclaration>(
    change: (current: T) => T,
    typing?: string,
  ) {
    editor.changeDeclarations({
      key:
        typing === undefined
          ? undefined
          : `${type}:${declaration.id}:${typing}`,
      update: (current) =>
        changeDeclaration({
          declarations: current,
          type,
          id: declaration.id,
          change,
        }),
    });
  }

  function remove() {
    const id = declaration.id;
    const usage = declarationUsage({ graph, declarations, type, id });
    if (usage.length > 0) {
      setRefusal(inUseMessage(usage));
      return;
    }
    editor.changeDeclarations({
      update: (current) =>
        removeDeclaration({ declarations: current, type, id }),
    });
  }

  return (
    <section aria-labelledby={headingId} className="border rounded p-3 mb-3">
      <h3 id={headingId} className="h6">{`${title} ${shownName}`}</h3>
      <CFormInput
        id={nameId}
        label="Nome"
        size="sm"
        className={texts.nameHelp ? undefined : 'mb-2'}
        maxLength={NAME_LIMIT}
        aria-describedby={texts.nameHelp ? nameHelpId : undefined}
        disabled={readOnly}
        value={declaration.name}
        onChange={(event) => {
          const name = event.target.value;
          update((current) => ({ ...current, name }), 'name');
        }}
      />
      {texts.nameHelp ? (
        <div id={nameHelpId} className="form-text mb-2">
          {texts.nameHelp}
        </div>
      ) : null}
      {codeMember === undefined ? null : (
        <>
          <CFormInput
            id={codeId}
            label="Código"
            size="sm"
            className="font-monospace"
            maxLength={CODE_LIMIT}
            aria-describedby={codeHelpId}
            disabled={readOnly}
            value={declarationCode(declaration, type) ?? ''}
            onChange={(event) => {
              const code = event.target.value || undefined;
              update(
                (current) => ({ ...current, [codeMember]: code }),
                codeMember,
              );
            }}
          />
          <div id={codeHelpId} className="form-text mb-2">
            {texts.codeHelp}
          </div>
        </>
      )}
      <StructureSelect
        label={texts.structureLabel}
        itemId={structureRefOf(declaration, type)}
        items={declarations.itemDefinitions}
        readOnly={readOnly}
        onChange={(itemId) =>
          update((current) =>
            withStructure({ declaration: current, type, itemId }),
          )
        }
      />
      {type === 'message' ? (
        <RetentionField
          retention={(declaration as MessageDeclaration).retention}
          readOnly={readOnly}
          onChange={(retention) =>
            update<MessageDeclaration>(
              (current) => ({ ...current, retention }),
              'retention',
            )
          }
        />
      ) : null}
      <DocumentationField
        element={declaration}
        readOnly={readOnly}
        onUpdate={(change) => update(change, 'documentation')}
      />
      <IssueList issues={declarationIssues(issues, declaration.id)} />
      {refusal === null ? null : (
        <p role="alert" className="small text-danger mb-2">
          {refusal}
        </p>
      )}
      {readOnly ? null : (
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover ${article} ${noun} ${shownName}`}
          onClick={remove}
        >
          <CIcon icon={cilTrash} aria-hidden="true" className="me-1" />
          {removeButton}
        </CButton>
      )}
    </section>
  );
}
