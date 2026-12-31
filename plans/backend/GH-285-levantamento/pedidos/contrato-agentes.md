# Contrato da #286: agente do espaço, chave e catálogo de perfis

Vale para o `access`, o BFF e o painel. Segue o contrato da revisão (`contrato-revisao.md`): `Idempotency-Key` em todo comando, `If-Match` em toda alteração, `ETag` e `revision` nas respostas.

## Rotas do `access`

| Rota                                             | Quem                        | Resposta                                                           |
| ------------------------------------------------ | --------------------------- | ------------------------------------------------------------------ |
| `GET /agent-profiles`                            | qualquer pessoa autenticada | `200 {"items":[Profile]}`: todas as versões do catálogo            |
| `GET /workspaces/{workspaceId}/agents`           | qualquer membro ativo       | `200 {"items":[AgentSummary]}`, em ordem de nome                   |
| `POST /workspaces/{workspaceId}/agents`          | `workspace:manage`          | `201 Agent`, com `ETag`                                            |
| `GET /workspaces/{workspaceId}/agents/{agentId}` | `workspace:manage`          | `200 Agent`, com `ETag`                                            |
| `PUT /workspaces/{workspaceId}/agents/{agentId}` | `workspace:manage`          | `200 Agent`, com `ETag`                                            |
| `GET /workspaces/{workspaceId}/agent-operators`  | qualquer membro ativo       | `200 {"enabled":false,"revision":0}`, com `ETag`                   |
| `PUT /workspaces/{workspaceId}/agent-operators`  | `workspace:manage`          | corpo `{"enabled":true}`; a primeira gravação leva `If-Match: "0"` |

## Formatos

- `Profile`: `name`, `version`, `title`, `description`, `objective`, `capability`, `reads` e `writes` (`id`, `title`, `description`, `type` e, só em `writes`, `quotedFrom`), `actions`. As instruções ao modelo e os motivos de devolução não saem na rota: a tela não os usa.
- `AgentSummary`: `id`, `name`, `status` (`active` ou `suspended`), `profile` (`name`, `version`, `title`), `reads`, `writes` e `actions` (listas de ids) e `supervisorStatus` (`active`, `pending`, `inactive`, com a conta desativada, ou `absent`, fora do espaço), calculado na leitura. O recorte vai no resumo porque quem desenha e publica o processo, sem administrar o espaço, precisa dele para não passar do limite do agente.
- `Agent`: o resumo e mais `supervisorId`, `provider` (`anthropic` ou `openai`) e `revision`.
- Corpo do `POST` e do `PUT`: `name`, `supervisorId`, `profile` (`name` e `version`), `provider`, `reads`, `writes`, `actions`. O `PUT` troca o cadastro inteiro. A situação não entra: nasce `active`, e suspender é da #292.

## Regras

1. O nome é único entre os agentes do espaço, com a mesma normalização do nome de agrupamento e erro próprio, `409 agent_name_taken`.
2. A supervisora é membro **ativo** do espaço, com a conta ativa. Fora disso, `400 invalid_input` com o campo `supervisorId`.
3. O perfil e a versão existem no catálogo. Fora disso, `400` com o campo `profile`.
4. `reads`, `writes` e `actions` são recortes do que o perfil declara, cada um com ao menos um item e sem repetição. O dado com `quotedFrom` só entra com a fonte dele em `reads`. Fora disso, `400` com o campo.
5. O cadastro guarda a versão escolhida. Versão nova do catálogo não muda agente nenhum.
6. **Remover do espaço quem supervisiona um agente** é recusado com `409 supervisor_in_use`, e a mensagem diz os nomes dos agentes. Desativar a conta continua possível. Cadastrar o agente e remover a supervisora no mesmo instante não pode passar: use a técnica da marca de atribuição do papel (#327, caso c).
7. Agente de outro espaço responde `404`, igual ao que não existe. Espaço excluído nega tudo.
8. A chave desligada **não impede** cadastrar nem alterar o agente: ela decide o uso, que é conferido pela etapa, pelo encaminhamento e pelo executor (partes 2, 4 e 6). O cadastro fica guardado ao desligar.
9. O agente não é membro: não tem papel, permissão, senha nem e-mail, e não entra em `ReferenceKind`, na resolução do diretório, em `/me` nem na contagem de membros.
10. Quem não tem `workspace:manage` recebe `403` no cadastro completo e nas alterações.
