import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import {
  CButton,
  CFormInput,
  CFormSelect,
  CModal,
  CModalBody,
  CModalFooter,
  CModalHeader,
  CModalTitle,
} from '@coreui/react';
import { useId, useState } from 'react';
import type { BoardCommands } from '../board-commands';
import { NewLabelForm, type NewLabelTexts } from '../details/new-label-form';
import type { Board, BoardCardType, LabelColor } from '../model/board';
import {
  cardTypesOf,
  cardTypeUseCount,
  DEFAULT_CARD_TYPE_NAME,
} from '../model/card-types';
import { LABEL_COLORS } from '../model/labels';
import { CardTypeFieldsEditor } from './card-type-fields-editor';
import { OnClosed } from './on-closed';

type CardTypeCommands = Pick<
  BoardCommands,
  | 'createCardType'
  | 'updateCardType'
  | 'defineCardTypeFields'
  | 'removeCardType'
>;

const NEW_TYPE_TEXTS: NewLabelTexts = {
  nameLabel: 'Nome do novo tipo',
  placeholder: 'Novo tipo',
  colorLabel: 'Cor do novo tipo',
  emptyName: 'Dê um nome ao tipo.',
  takenName: 'Já existe um tipo com esse nome.',
};

function usageText(count: number): string {
  return count === 1 ? 'usado por 1 card' : `usado por ${count} cards`;
}

interface CardTypeEditProps {
  readonly cardType: BoardCardType;
  readonly commands: CardTypeCommands;
}

/** O nome do tipo, gravado a cada tecla; ao sair do campo, mostra o nome que valeu. */
function CardTypeNameInput({
  cardType,
  commands,
}: Readonly<CardTypeEditProps>) {
  const [draft, setDraft] = useState(cardType.name);
  const [seen, setSeen] = useState(cardType.name);
  if (seen !== cardType.name) {
    setSeen(cardType.name);
    setDraft(cardType.name);
  }
  return (
    <CFormInput
      size="sm"
      className="kanban-label-name"
      aria-label={`Nome do tipo ${cardType.name}`}
      value={draft}
      onChange={(event) => {
        setDraft(event.target.value);
        commands.updateCardType({
          typeId: cardType.id,
          patch: { name: event.target.value },
        });
      }}
      onBlur={() => setDraft(cardType.name)}
    />
  );
}

function CardTypeColorSelect({
  cardType,
  commands,
}: Readonly<CardTypeEditProps>) {
  return (
    <CFormSelect
      size="sm"
      className="w-auto"
      aria-label={`Cor do tipo ${cardType.name}`}
      value={cardType.color}
      onChange={(event) =>
        commands.updateCardType({
          typeId: cardType.id,
          patch: { color: event.target.value as LabelColor },
        })
      }
    >
      {LABEL_COLORS.map((option) => (
        <option key={option.color} value={option.color}>
          {option.name}
        </option>
      ))}
    </CFormSelect>
  );
}

interface CardTypeRowProps {
  readonly cardType: BoardCardType;
  /** Cards que usam o tipo, contando os arquivados. */
  readonly useCount: number;
  readonly commands: CardTypeCommands;
  /** Os campos do tipo estão abertos para edição. */
  readonly fieldsOpen: boolean;
  readonly onToggleFields: () => void;
}

interface FieldsToggleProps {
  readonly cardType: BoardCardType;
  readonly fieldCount: number;
  readonly open: boolean;
  readonly controls: string;
  readonly onToggle: () => void;
}

function FieldsToggle({
  cardType,
  fieldCount,
  open,
  controls,
  onToggle,
}: Readonly<FieldsToggleProps>) {
  return (
    <CButton
      type="button"
      color="secondary"
      variant="outline"
      size="sm"
      aria-label={`Campos do tipo ${cardType.name} (${fieldCount})`}
      aria-expanded={open}
      aria-controls={open ? controls : undefined}
      onClick={onToggle}
    >
      {`Campos (${fieldCount})`}
    </CButton>
  );
}

/**
 * Um tipo do catálogo; o nome tem rascunho para o campo poder ficar vazio enquanto a pessoa digita. Só o tipo do
 * serviço tem campos e oferece editá-los.
 */
function CardTypeRow({
  cardType,
  useCount,
  commands,
  fieldsOpen,
  onToggleFields,
}: Readonly<CardTypeRowProps>) {
  const fieldsId = useId();
  const inUse = useCount > 0;
  const fields = cardType.fields;
  return (
    <li className="d-flex flex-wrap align-items-center gap-2">
      <span
        className={`badge rounded-pill text-bg-${cardType.color}`}
        aria-hidden="true"
      >
        {cardType.name}
      </span>
      <CardTypeNameInput cardType={cardType} commands={commands} />
      <CardTypeColorSelect cardType={cardType} commands={commands} />
      {inUse ? (
        <span className="small text-body-secondary">{usageText(useCount)}</span>
      ) : null}
      {fields ? (
        <FieldsToggle
          cardType={cardType}
          fieldCount={fields.length}
          open={fieldsOpen}
          controls={fieldsId}
          onToggle={onToggleFields}
        />
      ) : null}
      <CButton
        type="button"
        color="danger"
        variant="ghost"
        size="sm"
        aria-label={`Excluir o tipo ${cardType.name}`}
        title={
          inUse ? 'Troque o tipo desses cards antes de excluir.' : undefined
        }
        disabled={inUse}
        onClick={() => commands.removeCardType(cardType.id)}
      >
        <CIcon icon={cilTrash} aria-hidden="true" />
      </CButton>
      {fields && fieldsOpen ? (
        <div id={fieldsId} className="w-100 ps-3 border-start">
          <CardTypeFieldsEditor cardType={cardType} commands={commands} />
        </div>
      ) : null}
    </li>
  );
}

export interface CardTypesDialogProps {
  readonly visible: boolean;
  readonly board: Board;
  readonly commands: CardTypeCommands;
  readonly onClose: () => void;
  /** A janela terminou de fechar. */
  readonly onClosed: () => void;
}

/**
 * Catálogo de tipos de card do quadro: renomear, trocar a cor, criar e excluir o que nenhum card usa e, no tipo do
 * serviço, editar os campos, um tipo por vez.
 */
export function CardTypesDialog({
  visible,
  board,
  commands,
  onClose,
  onClosed,
}: Readonly<CardTypesDialogProps>) {
  const titleId = useId();
  const types = cardTypesOf(board);
  const [fieldsTypeId, setFieldsTypeId] = useState<string | null>(null);
  return (
    <CModal
      visible={visible}
      aria-labelledby={titleId}
      onClose={() => {
        if (visible) {
          onClose();
        }
      }}
    >
      <CModalHeader>
        <CModalTitle id={titleId}>Tipos de card do quadro</CModalTitle>
      </CModalHeader>
      <CModalBody className="d-grid gap-3">
        <p className="mb-0 small text-body-secondary">
          {`O card sem tipo escolhido é do tipo padrão, "${DEFAULT_CARD_TYPE_NAME}". Um tipo em uso só sai do catálogo depois que os cards dele mudam de tipo.`}
        </p>
        {types.length === 0 ? (
          <p className="mb-0 text-body-secondary">Nenhum tipo ainda.</p>
        ) : (
          <ul className="list-unstyled d-grid gap-2 mb-0">
            {types.map((cardType) => (
              <CardTypeRow
                key={cardType.id}
                cardType={cardType}
                useCount={cardTypeUseCount({ board, typeId: cardType.id })}
                commands={commands}
                fieldsOpen={fieldsTypeId === cardType.id}
                onToggleFields={() =>
                  setFieldsTypeId(
                    fieldsTypeId === cardType.id ? null : cardType.id,
                  )
                }
              />
            ))}
          </ul>
        )}
        <NewLabelForm
          texts={NEW_TYPE_TEXTS}
          onCreate={async (cardType) => {
            const typeId = await commands.createCardType(cardType);
            return typeId !== undefined;
          }}
        />
        <OnClosed
          onClosed={() => {
            if (!visible) {
              onClosed();
            }
          }}
        />
      </CModalBody>
      <CModalFooter>
        <CButton type="button" color="secondary" onClick={onClose}>
          Fechar
        </CButton>
      </CModalFooter>
    </CModal>
  );
}
