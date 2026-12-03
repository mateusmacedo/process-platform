import { type ReactNode, type SubmitEvent, useState } from 'react';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import type {
  BoardCardType,
  BoardLane,
  BoardPerson,
  BoardRules,
  BoardStartBinding,
} from '../model/board';
import {
  isValidKeyPrefix,
  normalizeKeyPrefix,
  suggestKeyPrefix,
} from '../model/config';
import { BoardIdentityFields } from './board-identity-fields';
import { BoardRulesField } from './board-rules-field';
import { DoneLaneField } from './done-lane-field';
import { LimitLanesField } from './limit-lanes-field';
import { PeopleEditor } from './people-editor';
import { StartBindingsField } from './start-bindings-field';

export interface BoardFormValues {
  readonly name: string;
  readonly keyPrefix: string;
  /** Só na configuração de um quadro existente. */
  readonly doneLaneId?: string;
  /** Só na configuração de um quadro existente. */
  readonly people?: readonly BoardPerson[];
  /** Só na configuração de um quadro existente: o conjunto inteiro das regras. */
  readonly rules?: BoardRules;
  /** Só na configuração de um quadro existente: as colunas que usam limite de cards. */
  readonly limitLaneIds?: readonly string[];
  /** Só na configuração de um quadro existente: o conjunto inteiro dos inícios automáticos. */
  readonly startBindings?: readonly BoardStartBinding[];
}

export interface BoardFormDialogProps {
  readonly visible: boolean;
  readonly title: string;
  readonly confirmLabel: string;
  readonly initial: BoardFormValues;
  /** O prefixo segue o nome enquanto não for editado. */
  readonly suggestPrefix?: boolean;
  /** Devolve o nome que vale, ou `null` quando ele está vazio ou repetido. */
  readonly validateName: (name: string) => string | null;
  /** Texto de apoio do campo do prefixo. */
  readonly prefixHelp?: string;
  /** Colunas do quadro; com elas, a janela também configura a coluna de conclusão, as regras e as pessoas. */
  readonly lanes?: readonly BoardLane[];
  /** Tipos de card do quadro, para o início automático de processo. */
  readonly cardTypes?: readonly BoardCardType[];
  readonly onSave: (values: BoardFormValues) => void;
  readonly onCancel: () => void;
  /** Conteúdo extra da janela, depois dos campos. */
  readonly children?: ReactNode;
}

/**
 * Nome e prefixo do código de um quadro, para criar um quadro novo ou configurar o aberto. Num quadro novo, o prefixo
 * acompanha o nome até a pessoa mexer nele.
 */
export function BoardFormDialog({
  visible,
  title,
  confirmLabel,
  initial,
  suggestPrefix = false,
  validateName,
  prefixHelp,
  lanes,
  cardTypes = [],
  onSave,
  onCancel,
  children,
}: Readonly<BoardFormDialogProps>) {
  const [name, setName] = useState(initial.name);
  const [prefix, setPrefix] = useState(initial.keyPrefix);
  const [prefixEdited, setPrefixEdited] = useState(!suggestPrefix);
  const [doneLaneId, setDoneLaneId] = useState(initial.doneLaneId ?? '');
  const [people, setPeople] = useState(initial.people ?? []);
  const [rules, setRules] = useState(initial.rules ?? {});
  const [limitLaneIds, setLimitLaneIds] = useState(initial.limitLaneIds ?? []);
  const [startBindings, setStartBindings] = useState(
    initial.startBindings ?? [],
  );

  const validName = validateName(name);
  const keyPrefix = normalizeKeyPrefix(prefix);
  const prefixValid = isValidKeyPrefix(keyPrefix);
  const canSave = validName !== null && prefixValid;
  const prefixExample = `Exemplo: ${keyPrefix}-12.`;

  function changeName(nextName: string) {
    setName(nextName);
    if (!prefixEdited) {
      setPrefix(suggestKeyPrefix(nextName));
    }
  }

  function changePrefix(nextPrefix: string) {
    setPrefix(nextPrefix);
    setPrefixEdited(true);
  }

  function save(event?: SubmitEvent<HTMLFormElement>) {
    event?.preventDefault();
    if (validName === null || !prefixValid) {
      return;
    }
    if (lanes) {
      onSave({
        name: validName,
        keyPrefix,
        doneLaneId: doneLaneId || undefined,
        people,
        rules,
        limitLaneIds,
        startBindings,
      });
    } else {
      onSave({ name: validName, keyPrefix });
    }
  }

  return (
    <ConfirmModal
      visible={visible}
      title={title}
      confirmLabel={confirmLabel}
      confirmDisabled={!canSave}
      onConfirm={() => save()}
      onCancel={onCancel}
    >
      <form onSubmit={save} className="d-grid gap-3">
        <BoardIdentityFields
          name={name}
          nameTaken={name.trim() !== '' && validName === null}
          prefix={prefix}
          prefixValid={prefixValid}
          prefixHelp={
            prefixHelp ? `${prefixHelp} ${prefixExample}` : prefixExample
          }
          onNameChange={changeName}
          onPrefixChange={changePrefix}
        />
        {lanes ? (
          <>
            <DoneLaneField
              lanes={lanes}
              doneLaneId={doneLaneId}
              onChange={setDoneLaneId}
            />
            <BoardRulesField
              rules={rules}
              hasDoneLane={lanes.some((lane) => lane.id === doneLaneId)}
              onChange={setRules}
            />
            <LimitLanesField
              lanes={lanes}
              doneLaneId={doneLaneId}
              laneIds={limitLaneIds}
              onChange={setLimitLaneIds}
            />
            <StartBindingsField
              lanes={lanes}
              doneLaneId={doneLaneId}
              cardTypes={cardTypes}
              bindings={startBindings}
              onChange={setStartBindings}
            />
            <PeopleEditor people={people} onChange={setPeople} />
          </>
        ) : null}
        {/* NOTE: sem botão de envio, o Enter nos campos não enviaria o formulário. */}
        <button type="submit" hidden aria-hidden="true" tabIndex={-1} />
      </form>
      {children}
    </ConfirmModal>
  );
}
