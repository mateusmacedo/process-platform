import { cilPlus, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput, CFormSelect } from '@coreui/react';
import { useId } from 'react';
import { AssistedRule } from '../assisted-rule/assisted-rule';
import { kindOf } from '../model/block-specs';
import type { Branch } from '../model/blocks';
import type { OfferedStep } from '../model/data-catalog';
import type { ProcessIssue } from '../model/issues';
import type { DataPick } from '../model/pinned-keys';
import type { ProcessNode } from '../process-graph';
import { ConditionBuilder } from './condition-builder';
import { ExpressionInput, itemIssue } from './expression-input';
import type { PanelCommands } from './panel-commands';

/** O que a condição calculada de um ramo precisa: os dados que ela pode ler e os problemas dela. */
export interface RuleSupport {
  /** Blocos por onde o fluxo passa antes da decisão e o que cada um oferece. */
  readonly steps: readonly OfferedStep[];
  /** Opções de um campo de lista, pelo id do campo. */
  readonly optionsOf: (fieldId: string | undefined) => readonly string[];
  readonly issues: readonly ProcessIssue[];
  /** Avisa o dado escolhido, para o editor fixar as chaves que a condição passa a citar. */
  readonly onPick: (pick: DataPick) => void;
}

export interface BranchEditorProps {
  readonly node: ProcessNode;
  readonly commands: PanelCommands;
  /** Sem isto, a condição é só um texto, como na decisão que uma pessoa escolhe. */
  readonly rules?: RuleSupport;
}

interface BranchRowProps {
  readonly node: ProcessNode;
  readonly branch: Branch;
  readonly position: number;
  readonly hasCondition: boolean;
  /** Outro ramo da mesma decisão já usa este nome. */
  readonly repeated: boolean;
  readonly commands: PanelCommands;
  readonly rules?: RuleSupport;
}

/** Códigos dos problemas da condição de um ramo, na ordem em que a linha os mostra. */
const RULE_ISSUE_CODES: readonly string[] = ['rule-missing', 'rule-condition'];

interface RuleConditionProps {
  readonly node: ProcessNode;
  readonly branch: Branch;
  readonly rules: RuleSupport;
  readonly onChange: (condition: string) => void;
}

/** Condição calculada de um ramo: a expressão, o problema dela e o construtor que a monta sem escrever. */
function RuleCondition({
  node,
  branch,
  rules,
  onChange,
}: Readonly<RuleConditionProps>) {
  const issue = itemIssue({
    issues: rules.issues,
    codes: RULE_ISSUE_CODES,
    nodeId: node.id,
    itemId: branch.id,
  });
  const expression = branch.condition ?? '';
  return (
    <>
      <ExpressionInput
        name={`Condição do ramo ${branch.label}`}
        placeholder="Condição, por exemplo: etapas.pedido.valor > 1000"
        value={expression}
        issue={issue}
        onChange={onChange}
      />
      <ConditionBuilder
        name={branch.label}
        expression={expression}
        steps={rules.steps}
        optionsOf={rules.optionsOf}
        onChange={onChange}
        onPick={rules.onPick}
      />
    </>
  );
}

function nameProblem(
  params: Readonly<Pick<BranchRowProps, 'branch' | 'repeated'>>,
): string | null {
  if (params.branch.label.trim() === '') {
    return 'Dê um nome ao ramo.';
  }
  return params.repeated ? 'Já existe um ramo com este nome.' : null;
}

type BranchConditionAreaProps = Omit<BranchRowProps, 'position' | 'repeated'>;

/** A condição do ramo, como o caminho a tem, e o ajuste assistido dela. */
function BranchConditionArea({
  node,
  branch,
  hasCondition,
  commands,
  rules,
}: Readonly<BranchConditionAreaProps>) {
  const isDefault = branch.id === node.data.defaultBranchId;
  const calculated = node.data.automatic === true && rules !== undefined;
  const setCondition = (condition: string) =>
    commands.updateBranch({
      nodeId: node.id,
      branchId: branch.id,
      patch: { condition },
    });
  const decideAlone = () =>
    commands.updateBlock({ nodeId: node.id, patch: { automatic: true } });
  return (
    <>
      {hasCondition && isDefault ? (
        <p className="small text-body-secondary mt-1 mb-0">
          Caminho padrão: segue quando nenhuma condição é atendida, por isso não
          tem condição.
        </p>
      ) : null}
      {hasCondition && !isDefault && calculated ? (
        <RuleCondition
          node={node}
          branch={branch}
          rules={rules}
          onChange={setCondition}
        />
      ) : null}
      {hasCondition && !isDefault && !calculated ? (
        <CFormInput
          size="sm"
          className="mt-1"
          aria-label={`Condição do ramo ${branch.label}`}
          placeholder="Condição, por exemplo: valor acima do limite"
          value={branch.condition ?? ''}
          onChange={(event) => setCondition(event.target.value)}
        />
      ) : null}
      {kindOf(node) === 'decision' && !isDefault ? (
        <AssistedRule
          target={{ kind: 'branch', nodeId: node.id, branchId: branch.id }}
          onDecideAlone={node.data.automatic === true ? undefined : decideAlone}
        />
      ) : null}
    </>
  );
}

function BranchRow({
  node,
  branch,
  position,
  hasCondition,
  repeated,
  commands,
  rules,
}: Readonly<BranchRowProps>) {
  const problem = nameProblem({ branch, repeated });
  return (
    <li className="process-branch-row">
      <div className="d-flex gap-2">
        <CFormInput
          size="sm"
          aria-label={`Nome do ramo ${position}`}
          invalid={problem !== null}
          feedbackInvalid={problem ?? undefined}
          value={branch.label}
          onChange={(event) =>
            commands.renameBranch({
              nodeId: node.id,
              branchId: branch.id,
              label: event.target.value,
            })
          }
        />
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover o ramo ${branch.label}`}
          onClick={() =>
            commands.removeBranch({ nodeId: node.id, branchId: branch.id })
          }
        >
          <CIcon icon={cilTrash} aria-hidden="true" />
        </CButton>
      </div>
      <BranchConditionArea
        node={node}
        branch={branch}
        hasCondition={hasCondition}
        commands={commands}
        rules={rules}
      />
      <CFormInput
        size="sm"
        className="mt-1"
        aria-label={`Descrição do ramo ${branch.label}`}
        placeholder="Descrição"
        value={branch.description ?? ''}
        onChange={(event) =>
          commands.updateBranch({
            nodeId: node.id,
            branchId: branch.id,
            patch: { description: event.target.value },
          })
        }
      />
    </li>
  );
}

/** Ids dos ramos cujo nome já apareceu antes na mesma decisão, sem diferença de maiúsculas e espaços. */
function repeatedBranchIds(branches: readonly Branch[]): Set<string> {
  const seen = new Set<string>();
  const repeated = new Set<string>();
  for (const branch of branches) {
    const key = branch.label.trim().toLocaleLowerCase('pt-BR');
    if (key !== '' && seen.has(key)) {
      repeated.add(branch.id);
    }
    seen.add(key);
  }
  return repeated;
}

/** Ramos de uma decisão ou abertura: nome, condição, descrição, caminho padrão, criar e remover. */
export function BranchEditor({
  node,
  commands,
  rules,
}: Readonly<BranchEditorProps>) {
  const branches = node.data.branches ?? [];
  const hasCondition = kindOf(node) !== 'parallel-split';
  const defaultId = useId();
  const repeatedNames = repeatedBranchIds(branches);
  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">Ramos</legend>
      <ul className="list-unstyled d-grid gap-3 mb-2">
        {branches.map((branch, index) => (
          <BranchRow
            key={branch.id}
            node={node}
            branch={branch}
            position={index + 1}
            hasCondition={hasCondition}
            repeated={repeatedNames.has(branch.id)}
            commands={commands}
            rules={rules}
          />
        ))}
      </ul>
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        className="mb-2"
        onClick={() => commands.addBranch(node.id)}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        Adicionar ramo
      </CButton>
      {hasCondition ? (
        <CFormSelect
          id={defaultId}
          size="sm"
          label="Caminho padrão"
          value={node.data.defaultBranchId ?? ''}
          onChange={(event) =>
            commands.setDefaultBranch({
              nodeId: node.id,
              branchId: event.target.value || undefined,
            })
          }
        >
          <option value="">Nenhum</option>
          {branches.map((branch) => (
            <option key={branch.id} value={branch.id}>
              {branch.label}
            </option>
          ))}
        </CFormSelect>
      ) : null}
    </fieldset>
  );
}
