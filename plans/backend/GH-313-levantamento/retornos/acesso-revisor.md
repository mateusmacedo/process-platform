# Retorno do revisor independente: acesso e espaço ativo (#325, #326, #365)

Pedido: `../pedidos/acesso-revisor.md`. Alvo: a árvore da worktree GH-326 em 30/12/2026, entre 07:00 e 07:55, com os oito commits da #365 e o que não tem commit.

Só leitura. O único programa do repositório executado foi `node tools/ai/check-idempotency.mjs`, que só lê. Todo achado abaixo vem de leitura do código, e nenhum foi reproduzido em execução. A árvore mudou durante a revisão: o `integration` e a checagem têm data de 07:46.

## Veredito

Nenhum achado grave. Três médios pedem decisão ou correção antes do PR (M1, M2 e M3). O contrato do `integration` está no meio de uma mudança e hoje reprova a esteira (P1).

Caminhos abreviados:

- `core/` é `apps/backend/access/core/src/main/java/dev/processplatform/access/core/`;
- `access/` é `apps/backend/access/src/main/java/dev/processplatform/access/`;
- `painel/` é `apps/frontend/backoffice/src/`;
- `worker/` é `apps/backend/run/worker/src/main/java/dev/processplatform/run/worker/adapters/in/engine/`.

## Achados médios

### M1. A desativação pode responder `204` sem encerrar as sessões

`core/application/service/DeactivatePerson.java:105-113`, com `access/adapters/out/persistence/DynamoPeople.java:67-71`.

- **Causa**: quem decide se refaz os passos do Cognito é `people.find`, uma leitura eventual (`getItem` sem `consistentRead`). Se ela ainda vê `active = true`, `reapplied` conclui que a pessoa foi reativada e não faz nada.
- **Cenário**:
  1. Ana desativa Caio. A marca e o recibo são gravados.
  2. O Cognito falha em `deactivate` ou em `endSessions`.
  3. O `KeyedCommand.java:73-79` relê o recibo, que é leitura forte, e o acha: é o da própria tentativa.
  4. `reapplied` lê a pessoa, pega a réplica atrasada e vê `active = true`.
- **Resultado errado**: `204`, e o painel diz "foi desativada" e troca a chave. A conta segue habilitada no Cognito, com as sessões abertas. O `identity_unavailable` que faria Ana repetir some.
- **Alcance**: o `access` continua barrando Caio pela marca, por isso é média e não grave. As sessões antigas voltam a valer se ele for reativado antes de vencerem.
- **Vale também** para a repetição que chega logo depois da queda.
- **Como provar**: teste do `DynamoPeople` que exija `consistentRead(true)` no `find`, como já fazem `DynamoReceipts:41` e `DynamoGroups:65`; ou teste do caso de uso com um `People` falso cujo `find` devolva a versão anterior uma vez e um provedor que falhe na primeira chamada. O Floci não deve mostrar a leitura atrasada (não conferido).

### M2. Outra pessoa na mesma aba fica com as telas da anterior

`painel/layout/workspace-gate.tsx:241`, com `painel/shared/hooks/use-bff-session.ts:190-200` e `:218-224`.

- **Causa**: a `key` que descarta as telas é só o id do espaço. A releitura da sessão troca a pessoa sem recarregar a página.
- **Cenário**:
  1. Ana está no espaço "Vendas" na aba 1, com um rascunho aberto.
  2. Na aba 2 do mesmo navegador, Ana sai e Bia entra. O cookie é comum às abas. Bia também participa de "Vendas".
  3. Na aba 1, um pedido responde `403`, ou `401` numa hora em que a sessão nova já vale, e o painel relê a sessão.
- **Resultado errado**: o usuário e as permissões passam a ser os de Bia, mas as telas não remontam. Ela vê o que Ana carregou, inclusive o que o papel dela não alcança, e o rascunho de Ana sai em nome de Bia.
- A proteção da entrada 52 (espaço da aba guardado com a pessoa) cobre a escolha do espaço, e não o conteúdo montado. Não conferi se a `main` já tinha o mesmo comportamento.
- **Como provar**: em `workspace-gate.spec.tsx`, montar com a pessoa A, preencher um campo, fazer `current()` devolver a pessoa B com o mesmo espaço e chamar `recheck`: o campo deve sumir.

### M3. O alerta do acesso se apaga com a etapa ainda parada

`infra/terraform/modules/observability-stack/config/grafana-alerts.yaml:150`, com `worker/DirectoryConsultation.java`, método `awaited`.

- **Causa**: o alerta conta linhas `Access unavailable` nos últimos 5 minutos, e o `run-worker` escreve a linha uma vez só, no começo de uma espera sem limite.
- **Cenário**: às 03:00 o `access` está de pé, mas responde `500` (tabela fora, por exemplo). Uma execução chega à etapa e começa a esperar. Não há outro tráfego.
- **Resultado errado**: o alerta dispara e, por volta das 03:05, volta ao normal. A etapa segue parada por horas sem sinal. O `access-instancia-fora` não cobre, porque só vê a falta de instância.
- A entrada 29 pede medida e alerta "para não ficar parada em silêncio". A entrada 62 escolheu a linha única, e nenhuma das duas trata da duração do alerta.
- **Como provar**: pela regra, com uma linha em T e nenhuma depois, a consulta em T+6 min dá vazio e o `noDataState: OK` fecha o alerta.

## Achados leves

- **L1. Repetição contada onde não houve.** `core/application/service/KeyedCommand.java:71-79` e `DeactivatePerson.java:61-68`. Entrada: primeira desativação, com uma falha passageira do Cognito. Resultado: o comando acha o próprio recibo, sai a linha `Request replayed operation=deactivate_person` e conta em `ReplayedRequests`, sem que ninguém tenha repetido. Provar: provedor que falha uma vez e conferir que `replayed` vem verdadeiro.
- **L2. A repetição devolve a administração retirada.** `core/application/service/GrantPlatformAdmin.java:49-51`. Entrada: Ana concede a Caio, e o processo cai entre o Cognito e o recibo; Bia retira a administração; Ana repete com a mesma chave. Resultado: Caio volta a administrar. O `WHY:` da linha 41 só considera o efeito idempotente, e não a mudança no meio. Provar: falso de `CommandReceipts` que falha na primeira gravação, com um `RevokePlatformAdmin` antes da repetição.
- **L3. Criação que valeu e responde `409`.** `core/application/service/PersonProvisioning.java:54-60` e `:85-88`. Entrada: a conta sai no Cognito, o registro falha, a pessoa faz o primeiro acesso (o `IdentifyPerson` a registra) e o administrador repete com a mesma chave. Resultado: `409 identity_exists`, em vez do primeiro resultado. A pessoa existe e nada se duplica. Provar: teste com essa ordem.
- **L4. `500` numa corrida de registro.** `DynamoPeople.java:287-291`, com `:74-78`. Entrada: o `IdentifyPerson` grava o vínculo milissegundos antes do registro da criação. Resultado: a transação é cancelada, a leitura eventual do vínculo ainda não o vê e sai `IllegalStateException`. Provar: `MockedDynamo` com a transação cancelada e o vínculo vazio na primeira leitura. A leitura forte resolve junto com M1.
- **L5. O último espaço da segunda pessoa não é gravado.** `use-bff-session.ts:186` e `:275`, com `painel/layout/use-remember-workspace.ts:56`. Entrada: a mesma troca de pessoa de M2. O `notedId` de Ana não é limpo. Resultado: o painel trata "Vendas" como o último de Bia e não envia o `PUT`. Provar: no mesmo teste de M2, contar os `PUT`.
- **L6. A checagem aceita contrato atrasado.** `tools/ai/check-idempotency.mjs`, `writeRoutes` e `isRequiredKey`: ela só lê o `openapi.yaml`, e o `ci.yml` não compara o arquivo com o que o build gera (busca por `openapi`, `git diff` e `porcelain` vazia). Entrada: rota de gravação nova no Java, sem chave, com o `openapi.yaml` não regravado. Resultado: a checagem passa. A mesma folga vale para a rota que declara o cabeçalho e não o usa. Provar: acrescentar um `@POST` sem chave a um recurso sem regravar o contrato e rodar a checagem. Um passo que regrave e exija `git diff` vazio fecha o primeiro caso.
- **L7. Documentos e comentários que ficaram falsos.**
  - `apps/backend/run/worker/README.md:57` ("tenta 5 vezes e desiste") e `docs/adr/0058-diretorio-do-espaco-e-candidatos-da-tarefa.md:49` ("se o `access` não responde [...] aquele candidato não acrescenta ninguém"): agora a etapa espera.
  - `CreatePerson.java:19-24`: diz que repetir responde `identity_exists`; hoje a conta é adotada.
  - "O corpo padrão ainda ignora o recibo" em `core/domain/port/out/`: `Groups.java:37`, `People.java:56`, `Workspaces.java:45`, `Roles.java:26`, `Memberships.java:35`; e "ainda não consulta o provedor" em `IdentityAdministration.java:42`.
  - A rule `services-errors` não fala do `503 access_unavailable` (busca em `apps/backend/.agents` vazia).

## Pendência em andamento

**P1. A checagem reprova hoje.** `node tools/ai/check-idempotency.mjs` sai com código 1 e lista as sete rotas do `integration`. Os recursos Java e a lista `PENDING` mudaram às 07:46, e o `openapi.yaml` é de 06:11. Falta regravar o contrato no build e rodar a checagem de novo. Não conto como defeito, mas o PR não passa assim.

## Itens das issues sem entrega

| Issue       | Item                                                    | Situação                                                                                                                                                                                          |
| ----------- | ------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| #326        | Registrar na issue o que não se reproduziu, com a prova | A issue não tem comentário. O `AccessGrantsSignedOutTest` simula o `401` do `access`; não reproduz o logout com pedido em voo, e o desenho (4.3) diz que o mecanismo do `500` não foi determinado |
| #325        | Chave em toda rota que grava                            | Faltam 16 rotas do `process` e 5 de `board`, `run` e `task`, todas em `PENDING`. Já é decisão (entrada 69): a #325 não pode fechar com este PR                                                    |
| #325 e #326 | Documentação afetada                                    | L7                                                                                                                                                                                                |

## Conferido e certo, por leitura

- **Recibo e efeito**: recibo e mudança saem na mesma `TransactWriteItems` nas gravações do DynamoDB; a leitura do recibo é forte.
- **Chave de outra pessoa**: o recibo é da pessoa e da chave, e o hash leva método, caminho e corpo; a mesma chave com outro pedido é recusada.
- **Dado depois de perder o acesso**: a resposta guardada só sai depois da permissão atual; as rotas sem resposta saem com `204`.
- **Adoção da conta**: só com o e-mail confirmado, e a identidade já ligada a outra pessoa é recusada.
- **Tradução da falha**: igual nos cinco serviços; `AccessPeople` de `board` e `task` segue a mesma.
- **Log e medida do `503`**: uma vez por resposta, no mapper, sem segredo, `traceparent` nem id de pessoa.
- **`run/worker`**: o marcador de versão só entra depois da falha nova, e o histórico antigo segue o caminho antigo; cancelamento é relançado; a espera não cresce o histórico; `400`, `403` e `404` não esperam.
- **Painel, chave**: nas telas de pessoas e espaços que li, o conteúdo leva o alvo, a chave se mantém na falha e troca no sucesso.
- **Painel, caminho do último espaço**: `recent-workspaces-api.ts` não mostra o prefixo, mas o `call` (`access-routes.ts:29`) acrescenta `/access`.
- **Painel, releitura**: limitada a uma por minuto; não achei ciclo. As gravações do último espaço saem uma por vez.
- **Checagem**: contrato apagado, ilegível ou sem gravação reprova; entrada vencida em `PENDING` e dispensa sem motivo também.
- **Consumidores de fila** (`board`, `integration` e `task`): qualquer falha no tratamento devolve a mensagem à fila, e a do `access` não tem caminho à parte.
- **BFF**: repassa a rota nova e devolve `recentWorkspaceIds` sempre como lista.

## Não conferido

- Testes, `tsc`, build, e2e, Sonar, Floci e Grafana: nada foi rodado.
- O replay do `run/worker` com histórico real, e a volta do worker à versão anterior com execuções em espera, que o `acesso-backend-5.md` já aponta como risco.
- O efeito da espera sobre pausa, prazos e decisões de ramos paralelos da mesma execução. Pela leitura, a chamada é síncrona e segura a execução inteira; é consequência da entrada 29, também já apontada.
- O diff do `openapi.yaml` do `access` linha a linha: só o resultado da checagem, que não acusa nada nele.
- Os smokes com a chave: não os li; o `acesso-devops-2.md` diz que foram conferidos por busca.
