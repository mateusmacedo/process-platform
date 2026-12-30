import { CButton, CFormInput, CFormSelect } from '@coreui/react';
import { useId } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import {
  type FieldCheck,
  MAX_CHECK_MESSAGE,
  MAX_CHECK_PATH,
  MAX_CHECKED_FIELDS,
  VALUE_PLACEHOLDER,
} from '@/shared/process/field-check';
import { MAX_GROUP_ROWS } from '@/shared/process/fields';
import { CheckField } from '@/shared/ui/check-field';
import { PanelLink } from '@/shared/ui/panel-link';

import { useActivityChoicesContext } from '../activity-choices-context';
import type { StepFieldPatch } from '../model/step-fields';
import type { CheckProblems } from '../model/validation-step-fields';
import { CONNECTIONS_HREF } from '../properties/activity-connection-select';
import { problemProps } from '../properties/problem-props';
import type { SettingProps } from './field-identity-settings';
import type { GroupChangeMerge } from './group-settings';

const OWN_STEP: GroupChangeMerge = { discrete: true };
const NEW_CHECK: FieldCheck = {
  connectionId: '',
  path: '',
  message: '',
  whenUnavailable: 'allow',
};

const LIMIT_TEXT = `Esta etapa já tem ${MAX_CHECKED_FIELDS} campos conferidos numa API, que é o máximo.`;
const PATH_PROBLEM = `Comece com "/" e use ${VALUE_PLACEHOLDER} uma vez, ocupando um trecho inteiro do caminho ou o valor inteiro de um parâmetro.`;
const MESSAGE_PROBLEM = `Escreva o que mostrar quando a API recusar, com até ${MAX_CHECK_MESSAGE} caracteres.`;

interface CheckPartProps {
  readonly check: FieldCheck;
  readonly name: string;
  readonly problems: CheckProblems | undefined;
  readonly fieldId: string;
  readonly inRows?: boolean;
  readonly onChange: (patch: StepFieldPatch, merge: GroupChangeMerge) => void;
}

/** A conexão HTTP do espaço que a conferência chama, com os estados da leitura. */
function ConnectionChoice({
  check,
  name,
  problems,
  onChange,
  inRows,
}: Readonly<CheckPartProps>) {
  const id = useId();
  const { connections } = useActivityChoicesContext();
  const session = useOptionalSession();
  const manages =
    session?.activeWorkspace?.permissions.includes('workspace:manage') === true;

  if (connections.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary">
        Carregando as conexões…
      </output>
    );
  }
  if (connections.kind === 'failed') {
    return (
      <div role="alert" className="small">
        <span className="text-danger me-2">{connections.message}</span>
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={connections.retry}
        >
          Ler as conexões de novo
        </CButton>
      </div>
    );
  }
  const http = connections.value.filter(({ type }) => type === 'http');
  const chosen = check.connectionId !== '';
  const unlisted =
    chosen && !http.some((item) => item.connectionId === check.connectionId);
  const message = problems?.connection
    ? `Escolha a conexão que confere o campo "${name}".`
    : undefined;
  return (
    <div>
      {http.length === 0 && !chosen ? null : (
        <CFormSelect
          id={id}
          size="sm"
          label="Conexão"
          aria-label={`Conexão que confere o campo ${name}`}
          {...problemProps({ controlId: id, message })}
          value={check.connectionId}
          onChange={(event) =>
            onChange(
              { check: { ...check, connectionId: event.target.value } },
              OWN_STEP,
            )
          }
        >
          <option value="" disabled>
            Escolha a conexão
          </option>
          {unlisted ? (
            <option value={check.connectionId}>{check.connectionId}</option>
          ) : null}
          {http.map((item) => (
            <option key={item.connectionId} value={item.connectionId}>
              {item.name}
            </option>
          ))}
        </CFormSelect>
      )}
      {inRows ? (
        <RateNotice
          rate={
            http.find((item) => item.connectionId === check.connectionId)
              ?.ratePerMinute
          }
        />
      ) : null}
      {http.length === 0 ? (
        <p className="small mb-0">
          Nenhuma conexão HTTP neste espaço.{' '}
          {manages ? (
            <>
              Crie uma em{' '}
              <PanelLink href={CONNECTIONS_HREF}>Conexões</PanelLink>.
            </>
          ) : (
            'Peça a quem administra o espaço que crie uma.'
          )}
        </p>
      ) : null}
    </div>
  );
}

interface RateNoticeProps {
  /** Conferências por minuto da conexão escolhida. */
  readonly rate: number | undefined;
}

/** A conexão que aceita menos conferências por minuto que as linhas do grupo barra o preenchimento grande. */
function RateNotice({ rate }: Readonly<RateNoticeProps>) {
  if (rate === undefined || rate >= MAX_GROUP_ROWS) {
    return null;
  }
  return (
    <p className="small text-body-secondary mb-0">
      Esta conexão aceita {rate} conferências por minuto. Uma tarefa com mais
      valores diferentes que isso nas linhas é sempre recusada.
    </p>
  );
}

function CheckDetails(props: Readonly<CheckPartProps>) {
  const { check, name, problems, fieldId, onChange } = props;
  const id = useId();

  function write(patch: Partial<FieldCheck>, part: string) {
    const mergeKey = `${fieldId}:check-${part}`;
    onChange({ check: { ...check, ...patch } }, { mergeKey });
  }
  const pathMessage = problems?.path ? PATH_PROBLEM : undefined;
  const textMessage = problems?.message ? MESSAGE_PROBLEM : undefined;

  return (
    <div className="d-grid gap-3">
      <p className="small text-body-secondary mb-0">
        Quando a pessoa sai do campo, o valor é enviado à API, e ela diz se
        aceita. Por exemplo: o caminho /cnpj/v1/{VALUE_PLACEHOLDER} consulta o
        CNPJ digitado. O caminho é visível a quem vê o processo: senha e token
        ficam no segredo da conexão.
      </p>
      <ConnectionChoice {...props} />
      <CFormInput
        id={`${id}-path`}
        size="sm"
        label="Caminho"
        aria-label={`Caminho da conferência do campo ${name}`}
        maxLength={MAX_CHECK_PATH}
        placeholder={`/cnpj/v1/${VALUE_PLACEHOLDER}`}
        {...problemProps({ controlId: `${id}-path`, message: pathMessage })}
        value={check.path}
        onChange={(event) => write({ path: event.target.value }, 'path')}
      />
      <CFormInput
        id={`${id}-message`}
        size="sm"
        label="Mensagem quando a API recusar"
        aria-label={`Mensagem de recusa do campo ${name}`}
        maxLength={MAX_CHECK_MESSAGE}
        {...problemProps({ controlId: `${id}-message`, message: textMessage })}
        value={check.message}
        onChange={(event) => write({ message: event.target.value }, 'message')}
      />
      <CFormSelect
        id={`${id}-unavailable`}
        size="sm"
        label="Quando a API não responder"
        aria-label={`Quando a API não responder, no campo ${name}`}
        text='Vale também para erro, bloqueio ou limite da API. Se o valor precisa ser conferido, escolha "Não deixar concluir".'
        value={check.whenUnavailable}
        onChange={(event) =>
          onChange(
            {
              check: {
                ...check,
                whenUnavailable:
                  event.target.value === 'block' ? 'block' : 'allow',
              },
            },
            OWN_STEP,
          )
        }
      >
        <option value="allow">
          Concluir e registrar que não foi conferido
        </option>
        <option value="block">Não deixar concluir</option>
      </CFormSelect>
    </div>
  );
}

export interface CheckSettingsProps
  extends Pick<SettingProps, 'field' | 'name'> {
  readonly problems: CheckProblems | undefined;
  /** Outros campos da etapa que já têm conferência. */
  readonly others: number;
  /** O campo é um subcampo, conferido em cada linha. */
  readonly inRows?: boolean;
  readonly onChange: (patch: StepFieldPatch, merge: GroupChangeMerge) => void;
}

/** A conferência do campo de texto numa API: ligar, escolher a conexão e dizer o que acontece em cada resposta. */
export function CheckSettings({
  field,
  name,
  problems,
  others,
  inRows,
  onChange,
}: Readonly<CheckSettingsProps>) {
  const id = useId();
  const reasonId = `${id}-reason`;
  const { check } = field;
  const full = check === undefined && others >= MAX_CHECKED_FIELDS;
  const excess = problems?.excess === true;
  return (
    <div className="d-grid gap-2">
      <CheckField
        id={id}
        label="Conferir numa API"
        accessibleName={`Conferir o campo ${name} numa API`}
        checked={check !== undefined}
        disabled={full}
        describedBy={full || excess ? reasonId : undefined}
        onChange={(on) =>
          onChange({ check: on ? NEW_CHECK : undefined }, OWN_STEP)
        }
      />
      {full || excess ? (
        <p id={reasonId} className="small text-body-secondary mb-0">
          {LIMIT_TEXT}
        </p>
      ) : null}
      {check === undefined ? null : (
        <CheckDetails
          check={check}
          name={name}
          problems={problems}
          fieldId={field.id}
          inRows={inRows}
          onChange={onChange}
        />
      )}
    </div>
  );
}
