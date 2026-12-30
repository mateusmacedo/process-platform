# Retorno do backend: passo 3, os cinco serviços dizem o que o acesso respondeu

Nada foi compilado, formatado nem rodado: o Gradle é de quem orquestra.

## O que mudou

| Onde                                                                | Mudança                                                                                                                                                                                                                                                   |
| ------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `packages/rest-errors/src/main`                                     | novos `AccessFailures` (`translated`), `AccessRefused`, `AccessFailureCounter` e `AccessRefusedMapper`; `UnansweredQueries` intacto                                                                                                                       |
| `packages/outbox/.../MetricLines.java`                              | constante `ACCESS_UNAVAILABLE = "AccessUnavailable"`                                                                                                                                                                                                      |
| `AccessGrants` dos cinco; `AccessPeople` do `board` e do `task`     | `.transform(AccessFailures::translated)`; no `AccessPeople`, depois do `recoverWithNull` do `404`; `WHY:` atualizado                                                                                                                                      |
| `config/UseCases` dos cinco                                         | produtor de `AccessFailureCounter`                                                                                                                                                                                                                        |
| `adapters/in/rest/*Resource` dos cinco                              | `@APIResponse` `503` na classe; nos quatro recursos com `503` próprio (`Cards`, `BoardBindings`, `CardDelegations`, `InboundIntegrations`), a descrição do método ganhou o `access_unavailable`. `InboundEventsResource` ficou de fora (token de máquina) |
| `openapi/openapi.yaml` dos cinco                                    | `503` inserido à mão por programa em cada operação e nas descrições existentes; `401` e `403` já estavam em todas                                                                                                                                         |
| `access`: `KeyedRequests.skippedSteps`, `PeopleResource.deactivate` | linha INFO `Provider steps skipped operation=deactivate_person reason=actor_not_platform_admin`; núcleo intacto                                                                                                                                           |

O `smallrye` regrava o `openapi.yaml` a partir das anotações no build da aplicação: conferir o diff depois do `quarkusBuild`, porque a ordem e a quebra de linha das entradas inseridas à mão podem mudar.

## O que o cliente recebe

| Resposta do `access`, depois da repetição | Sai   | `code`                                                                          | Mensagem                                                                                                               |
| ----------------------------------------- | ----- | ------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------- |
| `401`                                     | `401` | `unauthenticated`                                                               | Sua sessão expirou. Entre de novo.                                                                                     |
| `403`                                     | `403` | o do `access`; corpo ilegível ou código fora de `[a-z_]{1,64}` vira `forbidden` | `person_inactive`: Seu acesso está desativado. Demais: Você não tem permissão para fazer isso neste espaço de trabalho |
| `404`                                     | `403` | `forbidden`                                                                     | a mesma do `forbidden`                                                                                                 |
| qualquer outra falha                      | `503` | `access_unavailable`                                                            | Não foi possível conferir suas permissões agora. Tente de novo em instantes.                                           |

Log, só no `503`, uma vez por resposta: `WARN Access unavailable service=<app> reason=<status_NNN ou classe> requestId=<id>`, sem exceção anexada. Medida `AccessUnavailable`, com a propriedade `reason`. `401` e `403` seguem em `RequestRefusals`.

## Decisões

| Questão                                                              | Opções                                                                                  | Escolhida | Por quê                                                                                                                                                       | Fonte                                                                        |
| -------------------------------------------------------------------- | --------------------------------------------------------------------------------------- | --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| Onde sai a linha e a medida                                          | (a) em `translated`, como diz a seção 6; (b) no mapper                                  | b         | o `AccessPeople` do `board` não memoiza e há comandos com várias consultas; no mapper sai uma vez por resposta, com o `requestId`. Desvia da letra do desenho | `desenho-acesso.md`, seção 6; `AssignTask.java:90-101`                       |
| Onde mora o mapper                                                   | (a) `CommonErrorMapper`; (b) classe própria                                             | b         | o `CommonErrorMapperTest` faz `new CommonErrorMapper()`                                                                                                       | `CommonErrorMapperTest.java:25`                                              |
| Falha fora da tabela (outro `4xx`, `2xx` ilegível, exceção qualquer) | (a) `503`; (b) `500`                                                                    | a         | o serviço não conseguiu perguntar; confirma a leitura do qa                                                                                                   | `desenho-acesso.md`, 4.1                                                     |
| Motivo do corpo ilegível                                             | (a) `status_200`; (b) a classe do erro de leitura                                       | b         | o cliente entrega `ClientWebApplicationException` com status `200`, e `status_200` engana quem lê                                                             | `ClientJacksonMessageBodyReader`, jar `quarkus-rest-client-jackson` 3.40.1.2 |
| Mensagem e código do `403`                                           | (a) repassar o corpo; (b) só o código validado, com mensagem própria                    | b         | o corpo do `access` não atravessa; o código vai para log e medida                                                                                             | testes do qa; rule `error-handling`                                          |
| Contrato OpenAPI                                                     | (a) anotar cada método; (b) anotar a classe                                             | b         | vale para todas as operações, e operação nova do recurso já nasce com o `503`                                                                                 | anotações de classe já usadas nos recursos                                   |
| Passo pulado                                                         | (a) mudar o retorno do caso de uso; (b) a entrada REST ler `replayed` e `platformAdmin` | b         | não muda assinatura do núcleo                                                                                                                                 | entrada 58                                                                   |
| `run/worker` (Q5)                                                    | (a) fazer agora; (b) deixar com proposta                                                | b         | ver abaixo                                                                                                                                                    | entrada 29                                                                   |

## Seção 4.2: o que não coube

Os consumidores do pacote 1 já repetem pela fila. O `run/worker` (Q5, entrada 29) **não foi feito**. Não muda contrato de mensagens, mas:

- não está na lista de arquivos do passo 3 (`desenho-acesso.md`, seção 7);
- não há teste vermelho do qa;
- a entrada 29 pede medida e alerta (o alerta é do devops);
- o `run-worker` não declara `rest-errors` (`run/worker/build.gradle`), e o manifesto está fora do meu escopo.

Proposta para o próximo pacote, sem `Workflow.getVersion`:

1. `EngineActivities.resolveCandidates` lança `ApplicationFailure` do tipo `AccessUnavailable` em `5xx`, rede e prazo, com a linha `Access unavailable service=run-worker reason=...` e a medida.
2. `RunActivityCalls.resolveCandidates` mantém as 5 tentativas de `DIRECTORY_OPTIONS`. Esgotadas com esse tipo, chama um segundo stub sem limite de tentativas, com intervalo até 1 min. Retentativa de atividade não cresce o histórico.
3. Falha de outro tipo segue como hoje (lista vazia), o que mantém o `InterpreterWorkflowDirectoryTest` (linha 184).
4. Histórico antigo nunca traz o tipo `AccessUnavailable`, então o replay não muda de caminho. **Não conferido** com teste de replay.

## O que o qa deve cobrir em `rest-errors`

- `AccessFailures.translated`: `401`; `403` com `code` válido, `person_inactive`, corpo ilegível, sem corpo e código fora do formato; `404`; `500`, `502`, `503`, `504`, `400`; `200` com causa; `ConnectException`, `TimeoutException`, `ProcessingException`; `getCause()` é a falha original; o corpo e o `requestId` do `access` não saem.
- `AccessRefusedMapper`: no `503`, uma linha e uma contagem, com o motivo; em `401` e `403`, nenhuma; sem bean de contador, responde do mesmo jeito.

## Para o painel

Códigos novos nas rotas dos cinco: `503 access_unavailable`; `401 unauthenticated` e `403 forbidden` ou `person_inactive` onde antes vinha `500`. O texto do `503` já vem do servidor, igual ao da seção 4.4. O BFF repassar o `code` **não foi conferido**.

## Para o devops e o arquiteto

- Alerta `access-indisponivel` sobre a linha `Access unavailable`.
- A medida `AccessUnavailable` não está nos painéis do Grafana nem nos guias de observabilidade, que listam a `WorkspaceStatusUnavailable` (`infra/terraform/modules/observability-stack/config/grafana-dashboard-*.json`, `docs/guides/observabilidade-*.md`).

## Para rodar

```bash
./gradlew --no-daemon :rest-errors:spotlessApply :outbox:spotlessApply :board:spotlessApply :integration:spotlessApply :process:spotlessApply :run:spotlessApply :task:spotlessApply :access:spotlessApply
```

Depois, os dois comandos dos retornos `acesso-qa-3.md` e `acesso-qa-4.md`, mais `:rest-errors:test`, e o `quarkusBuild` dos cinco para regravar o `openapi.yaml`.

## Pendências

- Compilação e testes não rodados.
- Testes de `rest-errors` (qa).
- Q5 no `run/worker`.
