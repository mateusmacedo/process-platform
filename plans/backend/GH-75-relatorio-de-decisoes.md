# GH-75: relatório de decisões

Relatório da issue [#75](https://github.com/mateusmacedo/process-platform/issues/75), "Impedir que a edição de papel tire roles:manage do último papel que a tem", no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-75-ultimo-papel-na-edicao.md](./GH-75-ultimo-papel-na-edicao.md).

## Decididas pelo mantenedor

| Data e hora      | Questão     | Escolha                                                                                                                    |
| ---------------- | ----------- | -------------------------------------------------------------------------------------------------------------------------- |
| 21/12/2026 11:54 | Como seguir | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto |

## Escolhidas pelo caminho recomendado

### Seguir o mapa da issue (21/12/2026, 20:35)

- **Questão**: o trabalho parte de um mapa da #75 feito só lendo o código (o retorno do agente de mapeamento, feito antes da implementação) e de uma crítica do mapa (o retorno do agente crítico do mapeamento); as instruções de quem orquestrou a entrega diz que o mapa está completo.
- **Opções**: 1) seguir o mapa, relendo cada trecho de código antes de editar; ganha: aproveita o levantamento e as recomendações já pesadas, e a crítica só confirma que a tela e o BFF já repassam o 409; perde: o mapa pode ter envelhecido, e cada citação precisa ser reconferida; 2) refazer o levantamento; perde: gasta tempo sem trazer informação nova, porque o `access` e o painel não mudaram desde a `016dab294`.
- **Escolhida**: 1.
- **Por quê**: Aproveita o levantamento e as recomendações já pesadas, e refazê-lo não traria informação nova, porque o `access` e o painel não mudaram desde a `016dab294`.
- **Fonte**: o mapa da #75 e a seção 2 da crítica (`#75: a tela e o BFF já repassam o 409`), conferidos no `Grants.java` desta worktree (base `91d4f6ffa`).

### Nome do plano e do relatório (21/12/2026, 20:35)

- **Questão**: o mapa propõe `GH-75-ultimo-papel-com-roles-manage.md`, e as instruções de quem orquestrou a entrega manda `GH-75-ultimo-papel-na-edicao.md`.
- **Opções**: 1) o nome das instruções de quem orquestrou a entrega; ganha: é o que quem orquestra vai citar no índice; perde: nada relevante; 2) o nome do mapa; perde: o índice do programa, que é de quem orquestra, ficaria com um link diferente do combinado.
- **Escolhida**: 1.
- **Por quê**: É o nome que quem orquestra vai citar no índice, e o nome do mapa deixaria o índice do programa com um link diferente do combinado.
- **Fonte**: as instruções de quem orquestrou a entrega; o formato é o do GH-97 (`GH-<n>-<tema>.md`, rule `decision-report`).

### Posição do 409 na ordem dos erros (21/12/2026, 20:35)

- **Questão**: em que ponto do `changedRole` entra a recusa `last_admin_role`, em relação aos 403 e ao 404.
- **Opções**: 1) depois dos dois `requireAll`, na ordem 403 (`roles:manage`), 404, 403 (permissões de antes e de depois), 409; ganha: o 409 só aparece para quem tem direito de fazer a edição, sem revelar o estado dos papéis a quem não pode, e fica coerente com a exclusão; perde: nada relevante; 2) logo depois do 404, antes dos `requireAll`; ganha: o motivo mais específico sobe; perde: quem não pode editar o papel recebe 409 em vez de 403.
- **Escolhida**: 1.
- **Por quê**: O 409 só aparece para quem tem direito de fazer a edição, sem revelar o estado dos papéis a quem não pode, e fica coerente com a exclusão.
- **Fonte**: decisão 2 do 09.6 em [09-relatorio-de-decisoes.md](./09-relatorio-de-decisoes.md) (403, 404, `last_admin_role`, `role_in_use` na exclusão) e `Grants.java`, `changedRole` e `deletedRole`.

### Reusar o método da exclusão como está, ou generalizá-lo (21/12/2026, 20:35)

- **Questão**: como aplicar a mesma regra do último papel na edição sem recusar o que a issue não pede recusar.
- **Opções**: 1) generalizar o método privado para `requireRoleManagerRemains(Role changed, Set<Permission> remaining)`: recusa só se o papel tem `roles:manage`, o que sobra dele não tem e nenhum outro papel do espaço tem; a exclusão passa o conjunto vazio, com o comportamento de hoje; ganha: uma regra num lugar só, e a renomeação que mantém `roles:manage` segue permitida; perde: o método da exclusão muda de assinatura, e o `DeleteRoleTest` e o `WorkspaceRoleDeletionTest` entram na validação como regressão; 2) chamar o `requireNotLastRoleManager(current)` como está na edição; perde: recusaria até renomear o último papel mantendo `roles:manage`, o que o critério de aceite não pede; 3) duplicar a checagem no `changedRole`; perde: duas cópias da mesma regra, que divergem.
- **Escolhida**: 1.
- **Por quê**: A regra fica num lugar só e a renomeação que mantém `roles:manage` segue permitida, enquanto chamar o método como está recusaria até essa renomeação e duplicar a checagem criaria duas cópias que divergem.
- **Fonte**: `Grants.java` (`requireNotLastRoleManager`, `changedRole`, `deletedRole`) e o critério "editar um papel quando outro ainda tem `roles:manage` continua permitido" da issue.

### Mensagem do erro na edição (21/12/2026, 20:35)

- **Questão**: a edição reaproveita o texto da exclusão ou ganha um próprio.
- **Opções**: 1) o mesmo texto, "Este é o último papel que administra papéis neste espaço"; ganha: um texto só para o mesmo código, como a issue pede ("o mesmo erro"), e a tela só exibe o que o servidor manda; perde: o texto fala em "último papel", e não em "tirar a permissão"; 2) texto próprio na edição; perde: dois textos para um código, e a issue diz "o mesmo erro".
- **Escolhida**: 1.
- **Por quê**: Um texto só para o mesmo código cumpre o "mesmo erro" que a issue pede, e a tela só exibe o que o servidor manda.
- **Fonte**: a issue e `AccessError.lastAdminRole` em `Grants.java`.

### O painel e o BFF não mudam de código (21/12/2026, 20:35)

- **Questão**: a tela de papéis precisa de código novo para mostrar a recusa na edição.
- **Opções**: 1) não mudar o painel nem o BFF, e cobrir a tela com um teste novo; ganha: o diálogo de edição já mostra qualquer 409 do `access` (`roles-panel.tsx`, `accessErrorMessage`), e o BFF repassa o corpo (`access_routes.go`); as instruções de quem orquestrou a entrega também proíbe mudar o painel; perde: nada; 2) tratar o código `last_admin_role` na tela; perde: duplica o texto do servidor no painel, e a exclusão não faz isso.
- **Escolhida**: 1.
- **Por quê**: O diálogo de edição já mostra qualquer 409 do `access` e o BFF repassa o corpo, então tratar o código na tela duplicaria no painel o texto do servidor.
- **Fonte**: o mapa e a crítica (seção 2), e as instruções de quem orquestrou a entrega.

### O fake do e2e fica como está (21/12/2026, 20:35)

- **Questão**: estender o fake do `access` do e2e com a edição de papel nesta issue.
- **Opções**: 1) não: teste de unidade do painel mais a recusa coberta no `access`; ganha: escopo mínimo, e o e2e não tem nenhum teste que chame o PUT de papel; perde: o e2e segue sem cobrir a edição de papel, lacuna que já existe; 2) handler do PUT, método no `AccessWorld`, regra em `role-rules.ts` e cenário novo; ganha: cobre o fluxo de ponta a ponta; perde: cresce o escopo e o e2e precisa do Floci para validar.
- **Escolhida**: 1; a lacuna sai como achado do Escoteiro, ao fim da entrega.
- **Por quê**: Mantém o escopo mínimo, porque o e2e não tem nenhum teste que chame o PUT de papel, e a lacuna que já existe sai como achado do Escoteiro.
- **Fonte**: `apps/frontend/backoffice-e2e/AGENTS.md` (só as operações que a tela exercita têm handler), a crítica do mapa (seção 3) e as instruções de quem orquestrou a entrega ("O fake do e2e não muda").

### O 409 do PUT no OpenAPI e como regenerar o contrato (21/12/2026, 20:35)

- **Questão**: como documentar a resposta nova do PUT no OpenAPI.
- **Opções**: 1) um `@APIResponse` 409 em `updateRole`, no molde do `deleteRole`, com a descrição dos dois motivos (`last_admin_role` e `conflict` por versão), e o `openapi.yaml` regenerado pelo build do `access`; ganha: o contrato fica certo e o diff é só um bloco `409`; perde: documenta também o `conflict`, uma omissão antiga, que aparece no diff; 2) documentar só o `last_admin_role`; perde: deixa o PUT incompleto, porque o `Roles.save` já devolve `conflict`; 3) editar o `openapi.yaml` à mão; perde: o arquivo é gerado no build (`application.properties`), e a mão diverge do build.
- **Escolhida**: 1.
- **Por quê**: O contrato fica certo com um diff de só um bloco `409`, enquanto documentar só o `last_admin_role` deixaria o PUT incompleto e editar o `openapi.yaml` à mão divergiria do build que o gera.
- **Fonte**: `WorkspaceRolesResource.java` (o 409 do DELETE), `Roles.java` (a guarda de versão) e `application.properties` (`quarkus.smallrye-openapi.store-schema-directory`).

### Documentação da rota e o passo do smoke (21/12/2026, 20:35)

- **Questão**: o que mais descreve o PUT do papel e precisa acompanhar o 409.
- **Opções**: 1) o `README.md` do `access`, o `docs/guides/permissoes-por-rota.md` e um passo no `smoke-local.sh`, no molde do passo da exclusão; ganha: a documentação e o smoke dizem o que a rota faz (a regra do projeto manda atualizar a documentação na mesma entrega); perde: o passo do smoke só roda com o Floci e não é validado nesta entrega; 2) só o código e os testes; perde: o README e o guia de permissões ficariam com a rota sem o erro novo.
- **Escolhida**: 1; o passo do smoke só é conferido por `bash -n`, e isso fica nos problemas em aberto.
- **Por quê**: A documentação e o smoke passam a dizer o que a rota faz, como a regra do projeto manda atualizar na mesma entrega, enquanto só o código e os testes deixariam o README e o guia sem o erro novo.
- **Fonte**: `docs/` e `README.md` descrevem os 409 da exclusão, e a rule `process-enforcement` ("atualize na mesma entrega a documentação que a descreve").

### Como validar (21/12/2026, 20:35)

- **Questão**: que comandos rodar nesta entrega, dado que a esteira inteira é de quem orquestra.
- **Opções**: 1) uma rodada só, pelo `heavy-run` e pela trava, com o `spotlessApply` dos dois projetos Java, os testes das classes que mudei e das de regressão do método compartilhado, e o teste do painel; ganha: segue a rule `agent-orchestration` (cada agente roda uma vez, no fim, só o que mudou); perde: lint, typecheck, build, e2e e Sonar ficam sem rodar aqui; 2) rodar `affected` de lint, test e build; perde: é de quem orquestra, e roda a máquina além do limite.
- **Escolhida**: 1.
- **Por quê**: Segue a rule `agent-orchestration`, em que cada agente roda uma vez, no fim, só o que mudou, e o `affected` de lint, test e build é de quem orquestra e levaria a máquina além do limite.
- **Fonte**: as instruções de quem orquestrou a entrega e a rule `agent-orchestration`.

### A corrida entre papéis diferentes fica de fora (21/12/2026, 20:35)

- **Questão**: duas edições, ou uma edição e uma exclusão, de dois papéis que têm `roles:manage`, cada uma lendo o outro como ainda válido, podem deixar o espaço sem nenhum.
- **Opções**: 1) não tratar e reportar; ganha: a lacuna é a mesma da exclusão de hoje, e corrigir pede controle de concorrência no nível do espaço, uma decisão de arquitetura do mantenedor; perde: a invariante vale por pedido, e não sob concorrência; 2) tratar nesta issue; perde: cresce o escopo e invade uma decisão que a issue não pede.
- **Escolhida**: 1; sai como achado do Escoteiro.
- **Por quê**: A lacuna é a mesma da exclusão de hoje, e corrigi-la pede controle de concorrência no nível do espaço, uma decisão de arquitetura do mantenedor que a issue não pede.
- **Fonte**: o mapa da #75 (riscos 1 e 2) e `Roles.java` (a guarda de versão protege só o próprio papel).

### Quais casos o `GrantsTest` e o `UpdateRoleTest` cobrem (21/12/2026, 20:39)

- **Questão**: (escolha feita ao escrever os testes e registrada logo depois, neste lote de 20:39) o mapa propõe, para o `GrantsTest`, quatro casos, e o quarto ("ator sem permissão recebe `FORBIDDEN` antes do conflito") não exercita a ordem: sem `roles:manage` o `require` já recusa, antes de qualquer checagem do último papel.
- **Opções**: 1) o caso do mapa como está; ganha: segue o mapa; perde: não prova a ordem entre o `requireAll` e o 409, e o `refusesToManageRolesWithoutThePermission` já cobre o 403 sem `roles:manage`; 2) um caso em que o ator tem `roles:manage` pelo único papel que o tem e pede, na edição, uma permissão que ele não tem (`BOARDS_DELETE`), que só o `requireAll` das permissões novas recusa, antes do 409; ganha: prova a ordem 403 antes de 409 que o relatório registrou; perde: o cenário exige uma lista própria de papéis (`over(...)`), que o teste já usava no `changesARoleKeepingItsVersion`.
- **Escolhida**: 2, com os outros três casos do mapa (recusa do último papel, renomeação que mantém a permissão, tirar de um papel enquanto outro a tem); no `UpdateRoleTest`, três casos: a edição que tira de um papel com outro mantendo, a recusa do último com conferência de que nada foi gravado (o papel Administrador volta igual, com a mesma versão) e a gestora que se rebaixa enquanto o Administrador existe.
- **Por quê**: O caso do mapa não provaria a ordem entre o `requireAll` e o 409, e o caso em que o ator pede uma permissão que não tem prova a ordem 403 antes de 409 que o relatório registrou.
- **Fonte**: `Grants.changedRole` (a ordem das checagens) e `InMemoryRoles.save` (a versão sobe a cada gravação).

### Quais casos o `WorkspaceRoleUpdateTest` cobre (21/12/2026, 20:39)

- **Questão**: que cenários da rota de edição valem um teste novo, no molde do `WorkspaceRoleDeletionTest`.
- **Opções**: 1) três casos como administrador da plataforma: a recusa `409 last_admin_role` com o papel intacto, a renomeação que mantém as permissões (200) e a remoção da permissão do Administrador depois de criar outro papel com `roles:manage` (200); ganha: cobre o que o critério de aceite pede na rota, com a mesma fixture da exclusão; perde: não cobre o membro sem `roles:manage`; 2) acrescentar o membro sem `roles:manage` recebendo 403; perde: o `PermissionMatrixTest` já cobre a permissão do PUT e o `GrantsTest` cobre a ordem, e o caso exigiria duas anotações de segurança só para repetir isso.
- **Escolhida**: 1.
- **Por quê**: Os três casos cobrem o que o critério de aceite pede na rota, com a mesma fixture da exclusão, e o 403 do membro sem `roles:manage` já está coberto pelo `PermissionMatrixTest` e pelo `GrantsTest`.
- **Fonte**: `WorkspaceRoleDeletionTest.java` e `PermissionMatrixTest` (a linha do PUT de papel).

### O teste do painel (21/12/2026, 20:39)

- **Questão**: qual papel e que conferências o teste novo de `workspace-screen.spec.tsx` usa para a recusa `last_admin_role` na edição.
- **Opções**: 1) editar o papel "Gestor", o único com `roles:manage` em `LEGAL_DETAILS`, desmarcar "Gerenciar papéis", e conferir o alerta com o texto do servidor, que o `updateRole` recebeu as permissões sem `roles:manage`, que o diálogo continua aberto e que o espaço não foi recarregado; ganha: reproduz o caso real da issue e prova que o diálogo não fecha nem recarrega; perde: nada; 2) só conferir o texto do alerta, como o teste do 403; perde: não prova que o diálogo fica aberto, que é o que o usuário vê.
- **Escolhida**: 1.
- **Por quê**: Reproduz o caso real da issue e prova que o diálogo não fecha nem recarrega, que é o que a pessoa vê e o que só conferir o texto do alerta não prova.
- **Fonte**: `workspace-screen.spec.tsx` (o teste de edição com 403) e `access-test-kit.tsx` (`LEGAL_DETAILS`, `accessFailure`).

### Texto nas tabelas do README do `access` e do guia de permissões (21/12/2026, 20:39)

- **Questão**: o que acrescentar à linha do PUT de papel, sem reformatar a tabela inteira.
- **Opções**: 1) no README, os dois 409 (`last_admin_role` e `conflict`), que cabem na célula; no guia, só o `last_admin_role`, que cabe na célula (a linha da exclusão lista os erros dela sem o `conflict`); ganha: o Biome não realinha as outras linhas, e o diff fica numa linha por arquivo; perde: o guia não cita o `conflict` do PUT, como a linha da exclusão também não cita; 2) os dois 409 nos dois arquivos; perde: no guia, o texto passa da largura da célula e o Biome teria de realinhar as outras linhas da tabela, que têm a largura da célula mais larga.
- **Escolhida**: 1.
- **Por quê**: O Biome não realinha as outras linhas e o diff fica numa linha por arquivo, enquanto os dois 409 no guia passariam da largura da célula.
- **Fonte**: `docs/guides/permissoes-por-rota.md` (a linha do DELETE) e `apps/backend/access/README.md`.

### O passo do smoke (21/12/2026, 20:39)

- **Questão**: onde e como o `smoke-local.sh` confere a recusa na edição.
- **Opções**: 1) logo depois da recusa da exclusão do último papel (a mesma `admin_role_id`, já lida, e o mesmo ator): um PUT do Administrador só com `boards:read`, esperando 409 e `last_admin_role`; ganha: usa só o que o script já tem, no molde do passo vizinho; perde: o passo só roda com o Floci e o `access` implantado, e não rodo isso nesta entrega; 2) não mexer no smoke; perde: o script diz que cobre cada rota com os erros dela (`README.md`), e a edição ficaria sem a recusa.
- **Escolhida**: 1; conferido só por `bash -n` e `shellcheck`, e o que falta (rodar com o Floci) vai para os problemas em aberto.
- **Por quê**: Usa só o que o script já tem, no molde do passo vizinho, e o script diz que cobre cada rota com os erros dela, então a edição não pode ficar sem a recusa.
- **Fonte**: `apps/backend/access/scripts/smoke-local.sh`, os passos da exclusão do último papel.

### Como regenerar o `openapi.yaml` (21/12/2026, 20:39)

- **Questão**: que comando regenera o contrato do `access` na rodada de validação.
- **Opções**: 1) `./gradlew :access:quarkusBuild`, no mesmo comando dos testes; ganha: é o comando que o plugin do Nx executa no `build` JVM do serviço (`resolve-java-targets.ts`), e a configuration padrão grava o `openapi/openapi.yaml` (`store-schema-directory`), sem montar o grafo do Nx; perde: não passa pelo alvo `build` do Nx; 2) `pnpm nx build access`; perde: monta o grafo do Nx, com o plugin do Gradle, e a rodada fica mais pesada, sem mudar o que é gerado.
- **Escolhida**: 1.
- **Por quê**: É o comando que o plugin do Nx executa no `build` JVM do serviço e grava o contrato sem montar o grafo do Nx, que deixaria a rodada mais pesada sem mudar o que é gerado.
- **Fonte**: `tools/serverless/src/languages/java/resolve-java-targets.ts:36-37` e `application.properties` do `access` (`store-schema-directory=openapi`, vazio no perfil de teste).

### A forma do comando de validação (21/12/2026, 20:44)

- **Questão**: como rodar, numa rodada só, o `spotlessApply`, os testes Java, o `quarkusBuild` e o teste do painel, dentro do `heavy-run` e da trava.
- **Opções**: 1) um script no scratchpad que encadeia quatro etapas, cada uma com o código de saída impresso (`biome check --write` dos Markdown e do spec, `spotlessApply` dos dois projetos Java, uma chamada do Gradle com os testes das classes e o `quarkusBuild`, e o `pnpm nx test backoffice -- espaco/workspace-screen.spec.tsx`), em segundo plano e com log e marcador de fim; ganha: o `spotlessApply` termina antes de compilar os testes, uma falha não esconde a outra, e o filtro do Vitest evita os parênteses de `(painel)`; perde: o script é um arquivo à parte da linha de comando das instruções de quem orquestrou a entrega; 2) uma linha só de `heavy-run '... && ...'` em primeiro plano; perde: com a fila da trava e do `heavy-run`, o timeout de 10 minutos de uma chamada pode matar a rodada no meio, e o `spotlessApply` e a compilação ficariam na mesma chamada do Gradle, sem ordem garantida.
- **Escolhida**: 1, com `NX_DAEMON=false`, `CI=true` (o alvo `test` do Vitest é inferido com `testMode: watch`, e sem TTY ele roda uma vez) e `GRADLE_OPTS=-Dorg.gradle.daemon=false`, e o `--no-daemon` no Gradle.
- **Por quê**: O `spotlessApply` termina antes de compilar os testes e uma falha não esconde a outra, enquanto uma linha só em primeiro plano arriscaria o timeout de 10 minutos no meio da rodada e deixaria a ordem sem garantia.
- **Fonte**: as instruções de quem orquestrou a entrega, a rule `agent-orchestration` e `nx.json` (`@nx/vitest`, `testMode`).

### Ver o resultado do Vitest depois da rodada (21/12/2026, 20:49)

- **Questão**: a rodada do Vitest saiu com código 0, mas o Nx escondeu a saída (`Re-run with --output-style=static to inline logs`), e eu precisava saber se o teste novo rodou.
- **Opções**: 1) repetir o mesmo comando com `--output-style=static`, que o Nx atende lendo a saída do cache local (o hash é o mesmo, sem rodar o Vitest de novo); ganha: mostra o arquivo `workspace-screen.spec.tsx` com 20 testes passando, um a mais que antes, sem nova carga; perde: precisa de mais uma chamada pelo `heavy-run`; 2) rodar com `--skip-nx-cache`; perde: está proibido pela rule `agent-orchestration` e repetiria a carga; 3) aceitar só o código de saída; perde: não prova que o teste novo entrou na contagem.
- **Escolhida**: 1.
- **Por quê**: O Nx atende lendo a saída do cache local, sem nova carga, e mostra que o teste novo entrou na contagem, o que aceitar só o código de saída não prova, e o `--skip-nx-cache` é proibido pela rule `agent-orchestration`.
- **Fonte**: a saída do Nx (`Nx read the output from the cache instead of running the command for 2 out of 2 tasks`) e `Tests 20 passed (20)`.

### O contrato regenerado (21/12/2026, 20:49)

- **Questão**: o `openapi.yaml` regenerado pelo `quarkusBuild` traz só o que a mudança pede?
- **Opções**: 1) conferir o `git diff` do arquivo e aceitar só se for o bloco `409` do PUT; ganha: a deriva antiga ou de outro modo de build apareceria; perde: nada; 2) aceitar o arquivo sem conferir; perde: um hunk estranho passaria no PR.
- **Escolhida**: 1.
- **Por quê**: Conferir o `git diff` faz aparecer uma deriva antiga ou de outro modo de build, que aceitar o arquivo sem conferir deixaria passar no PR.
- **Fonte**: `git diff` de `apps/backend/access/openapi/openapi.yaml`: 7 linhas acrescentadas, todas do bloco `"409"` do `PUT /workspaces/{id}/roles/{roleId}`, com a descrição "Último papel que administra papéis (last_admin_role) ou papel alterado (conflict)".

### Como dividir os commits (21/12/2026, 20:50)

- **Questão**: quantos commits e com que escopo, dado que o repositório pede um scope por projeto Nx e as instruções de quem orquestrou a entrega manda um commit por projeto.
- **Opções**: 1) cinco commits: `fix(access-core)` (o `Grants` e os dois testes do núcleo); `fix(access)` (o `@APIResponse`, o `openapi.yaml`, o teste da rota, o README do `access` e o passo do smoke, todos dentro de `apps/backend/access`); `test(backoffice)` (o spec do painel); `docs(docs)` para o guia de permissões; e o `docs(docs)` do plano e do relatório; ganha: cada commit tem um projeto e um tipo, e o guia, que não é de nenhum projeto Nx, sai com o scope `docs`; perde: o guia fica separado do README, que descrevem a mesma rota; 2) o guia junto do commit do `access`; perde: o scope `access` não cobre `docs/guides` e o commit mistura dois escopos.
- **Escolhida**: 1.
- **Por quê**: Cada commit tem um projeto e um tipo, e o guia, que não é de nenhum projeto Nx, sai com o scope `docs`, porque o scope `access` não cobre `docs/guides`.
- **Fonte**: as instruções de quem orquestrou a entrega, a seção Git do `AGENTS.md` da raiz (o `scope` é o nome de um projeto Nx ou `docs`) e `git status`.

### O que fica de fora e vira Escoteiro (21/12/2026, 20:50)

- **Questão**: o que descobri e não entra na entrega.
- **Opções**: 1) listar no retorno: o fake do e2e sem o handler do PUT de papel, a corrida entre papéis diferentes que têm `roles:manage`, e a rota de criação de papel (`post .../roles`), que também não está no fake; ganha: o mantenedor decide; perde: nada; 2) incluir no escopo; perde: invade a regra de escopo do `AGENTS.md` e as instruções de quem orquestrou a entrega ("o fake do e2e não muda").
- **Escolhida**: 1.
- **Por quê**: O mantenedor decide o que entra, e incluir no escopo invadiria a regra de escopo do `AGENTS.md` e as instruções de quem orquestrou a entrega.
- **Fonte**: `access-handlers.ts` (só o `delete` de papel), `Roles.java` (a versão protege só o próprio papel) e as instruções de quem orquestrou a entrega.

### O corpo dos commits depois da recusa do commitlint (21/12/2026, 20:52)

- **Questão**: o primeiro `git commit` do `access-core` foi recusado pelo `commitlint` (`body-max-line-length`: uma linha do corpo passava de 100 caracteres), depois de o `pre-commit` rodar.
- **Opções**: 1) quebrar o corpo em linhas de até 100 caracteres e repetir o mesmo commit, sem mudar nada do que estava na área de preparação; ganha: cumpre o `commitlint.config.mjs` sem contornar o hook; perde: nada; 2) tirar o corpo e deixar só o assunto; perde: o motivo da mudança some do histórico; 3) `--no-verify`; perde: proibido pelo `AGENTS.md`.
- **Escolhida**: 1, e os outros três commits já saíram com o corpo quebrado em 100 caracteres.
- **Por quê**: Cumpre o `commitlint.config.mjs` sem contornar o hook e mantém o motivo da mudança no histórico, e o `--no-verify` é proibido pelo `AGENTS.md`.
- **Fonte**: a saída do `commitlint` (`body's lines must not be longer than 100 characters`).

### Pós-merge (22/12/2026, 01:20)

- A issue entrou no PR #99, o lote 1, com a #75, a #76, a #77, a #93, a #87 e a #86. A esteira, o smoke do `access` (104 verificações) e o e2e (322 verdes) rodaram na máquina; a análise do Sonar do PR ficou com o gate OK, cobertura nova de 100%, duplicação 0% e nenhum achado.
- O PR entrou na `main` por rebase às 01:20 (`2dcc6565e`), com 27 commits e os checks verdes, e a issue fechou com o `Target date` de 22/12/2026. Os alertas do `minimatch` (#32, #34 e #38) e do `terser` (#35) estão `fixed`.
- As worktrees do lote foram para a lixeira, e as branches locais foram apagadas.
