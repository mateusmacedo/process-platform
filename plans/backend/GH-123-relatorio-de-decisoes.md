# GH-123: relatório de decisões

Plano: [GH-123-traces-outras-apis.md](./GH-123-traces-outras-apis.md). As decisões do tema estão no [relatório da #117](./GH-117-relatorio-de-decisoes.md) e as da base no [relatório da #122](./GH-122-relatorio-de-decisoes.md).

## O que o mantenedor decidiu

- Seguir pelos caminhos recomendados até todas as issues do tema entrarem na `main`, com cada escolha registrada (22/12/2026, 20:13).

### Todo o código primeiro, e uma verificação só no fim (23/12/2026, 13:38)

"processo esta muito lento ainda, colocar todo o codigo na main e fazer as verificações apenas no final corrigindo de uma unica vez". Vale para o que resta do tema: #123, #134, #124 e #125.

## O que foi escolhido pelo caminho recomendado

### Como a rota de fora abre trace novo (23/12/2026)

- **Questão**: o span do servidor nasce no tracer do Vert.x, antes de qualquer filtro, e a rota de eventos do `integration` é chamada por sistema de fora.
- **Opções**: 1) o propagador da lib não extrai o contexto quando o caminho casa com a configuração `processplatform.tracing.untrusted-paths`: ganha: poucas linhas, mesma forma do `tenant-paths` do OIDC, vale para a flag de amostragem; perde: código na lib; 2) filtro JAX-RS: não troca o pai, que já foi definido; 3) desligar o trace da rota: perde o trace da entrada.
- **Escolhida**: opção 1, com o caminho normalizado pela função que o roteador usa primeiro (`HttpUtils.normalizePath` do Vert.x). O caminho que não der para normalizar, ou que continue codificado, também abre trace novo.
- **Por quê**: falha para o lado seguro. Só o `integration` tem rota chamada de fora: nas outras APIs toda rota vem do BFF.

### Webhook de saída (23/12/2026)

- **Questão**: o cliente Vert.x de uma aplicação com a extensão injeta `traceparent`, mesmo sem trace ativo (`InstrumenterVertxTracer.sendRequest` abre um trace novo). Hoje o `integration-consumer` não tem a extensão, e nenhuma lib que ele usa a traz.
- **Opções**: 1) `setTracingPolicy(IGNORE)` já no `VertxWebhookSender`, com teste que liga um tracer de verdade no consumidor: ganha: a #124 não precisa lembrar; perde: dependência de teste no consumidor; 2) só quando o consumidor ganhar a extensão: perde o critério da issue e o teste passaria vazio.
- **Escolhida**: opção 1.
- **Por quê**: o `sendRequest` devolve nulo com `IGNORE` (bytecode do `quarkus-opentelemetry` 3.40.1.2).

### Busca das chaves no provedor de identidade (23/12/2026)

- **Questão**: a chamada do `quarkus-oidc` ao JWKS sai do cliente Vert.x e leva `traceparent`.
- **Opções**: 1) aceitar; 2) filtrar a injeção por destino na lib: ganha: nada sai para o provedor; perde: mecanismo novo, também para o `run`, porque o `quarkus-oidc` não expõe a política de trace (sem referência a `TracingPolicy` nos jars `quarkus-oidc` e `quarkus-oidc-common`).
- **Escolhida**: opção 1.
- **Por quê**: o cabeçalho leva só identificadores aleatórios, e o destino é o provedor de identidade da própria plataforma. As chamadas ao AWS SDK não são instrumentadas.

### Atributos com identificadores (23/12/2026)

- **Questão**: confirmar que nenhum id chega ao Tempo pelo nome do span ou por atributo.
- **Opções**: 1) conferir a configuração do Collector e testar no serviço o nome e a rota do span como modelo; 2) limpar também na origem (recusada na #122).
- **Escolhida**: opção 1.
- **Por quê**: o Collector só deixa passar os atributos da lista (`url.path` e `url.full` ficam de fora) e refaz o nome com método e `http.route`.

### Como o teste do webhook prova a ausência do cabeçalho (23/12/2026)

- **Questão**: o consumidor do `integration` não tem a extensão, e um teste sem tracer passaria com ou sem a correção.
- **Opções**: 1) `testImplementation project(':tracing')` no consumidor, um `@QuarkusTest` com o `Vertx` da aplicação e um caso de controle em que o cabeçalho chega: ganha: usa o tracer de verdade, sem dependência nova no repositório; perde: locks do consumidor mudam; 2) tracer escrito no teste: testaria o próprio duplo; 3) só conferir `getTracingPolicy()`: não mostra o que o destino recebe.
- **Escolhida**: opção 1.
- **Por quê**: o teste falha se o `IGNORE` sair.

### Troca de abordagem no teste do webhook (23/12/2026)

- **Questão**: com `project(':tracing')` no consumidor, o build de teste do Quarkus falha: a extensão traz o bean `Vertx` do `quarkus-vertx`, que colide com o produtor `UseCases.vertx()` do consumidor.
- **Opções**: 1) teste JUnit sem Quarkus, com um `Vertx` que recebe um `VertxTracer` do próprio teste, que respeita a política como o do Quarkus: ganha: sem dependência nem lock novo, com caso de controle; perde: o tracer não é o do Quarkus; 2) remover o produtor `Vertx` do consumidor: muda a produção para servir ao teste, e o consumidor é da #124; 3) `io.vertx:vertx-opentelemetry`: dependência direta nova.
- **Escolhida**: opção 1.
- **Por quê**: o que se prova é que o cliente do webhook entrega `IGNORE` ao tracer; o efeito do `IGNORE` no Quarkus foi conferido no bytecode. A #124 precisa tratar o produtor `Vertx` se levar a extensão aos consumidores.

### O que os testes das APIs têm em comum (23/12/2026)

- **Questão**: seis APIs repetiriam o `access` falso, a captura da linha de log e a montagem do `traceparent`.
- **Opções**: 1) `FakeAccess`, `RequestLines` e `Traces` nas `testFixtures` da lib, com o perfil de teste em cada API: ganha: uma cópia só, sem dependência nova na lib; perde: o perfil, de poucas linhas, se repete; 2) também o perfil na lib: exige `quarkus-junit` como dependência direta da lib.
- **Escolhida**: opção 1, e o teste do `run` passou a usar as fixtures.
- **Por quê**: menos código sem mudar o que a lib exporta para produção.

### Chamada ao `access` no teste do `integration` (23/12/2026)

- **Questão**: o `InMemoryGrants` (`@Mock`) substitui o adaptador que chama o `access`.
- **Opções**: 1) excluir o `InMemoryGrants` só no perfil de trace (`quarkus.arc.exclude-types`): ganha: o cliente REST real participa do teste; perde: uma linha de configuração no perfil; 2) chamar o cliente REST direto no teste: não prova o caminho do pedido.
- **Escolhida**: opção 1.
- **Por quê**: o critério é o pedido do painel aparecer num trace só.

### Gerador `service-java` do tipo `http` (23/12/2026)

- **Questão**: o gerador pode usar a lib?
- **Opções**: 1) pôr `project(':tracing')` e a variável opcional nos templates; 2) deixar a API nova para quem a criar.
- **Escolhida**: opção 1.
- **Por quê**: a lib já está no `settings.gradle` da raiz, e nada no repositório impede o uso.

### Validação (23/12/2026)

- **Questão**: como fechar a validação sem rodar a esteira.
- **Opções**: 1) um comando na trava: `spotlessApply` e `test` com `-Pcoverage` da lib, das seis APIs e do consumidor do `integration`, o teste do `nx-serverless`, o Biome nos arquivos mudados e as três checagens de instruções; 2) só os testes de trace: não cobre o que a dependência nova muda nas outras suítes.
- **Escolhida**: opção 1. Passou.
- **Por quê**: a extensão nova entra no classpath de todos os testes das APIs.

### Testes iguais nas cinco APIs (23/12/2026)

- **Questão**: os testes de rota, log e Collector sem resposta têm a mesma forma nas cinco APIs.
- **Opções**: 1) deixar os testes em cada API, com os apoios nas fixtures: ganha: sem dependência nova na lib; perde: a forma se repete; 2) classe base de teste nas fixtures: exige JUnit e REST Assured como dependências diretas delas.
- **Escolhida**: opção 1, confirmada na revisão da entrega.
- **Por quê**: dependência direta nova precisa de aprovação.

### Normalização do caminho (23/12/2026)

- **Questão**: casar o caminho como o roteador casa.
- **Opções**: 1) `HttpUtils.normalizePath` do Vert.x: ganha: a primeira etapa do roteador; perde: é classe de pacote interno (`impl`), que pode mudar numa atualização; 2) normalização própria: código a manter, com risco de divergir do roteador.
- **Escolhida**: opção 1.
- **Por quê**: uma mudança de assinatura quebra a compilação, e os casos de `UntrustedPathsTest` cobrem o comportamento.

### Rotas chamadas de fora (23/12/2026)

- **Questão**: quais rotas entram em `untrusted-paths`.
- **Opções**: 1) só a de eventos do `integration`; 2) todas as APIs abrirem trace novo: perde o trace do BFF.
- **Escolhida**: opção 1.
- **Por quê**: é a única rota com autenticação de máquina (segundo tenant OIDC, `quarkus.oidc.ingest.tenant-paths`, ADR 0048); os `serverless.yml` das demais não declaram outro chamador. O OIDC descrito acima foi inferido do bytecode, e não medido.

### Levar a branch para a ponta da #122 (23/12/2026)

- **Questão**: a base da branch era uma ponta antiga da #122, que depois recebeu a revisão e as correções do Sonar; três arquivos mudaram dos dois lados (`AGENTS.md` de `apps/backend`, `RecordedSpans` e o `TracingTest` do `run`).
- **Opções**: 1) aplicar a diferença em três vias sobre a ponta nova e resolver os três arquivos à mão: ganha uma base só, e o que a revisão exigiu fica nas seis APIs; perde a validação já feita, que roda de novo; 2) esperar a #122 entrar na `main` e só então juntar: a entrega fica parada.
- **Escolhida**: opção 1. No `TracingTest` do `run` ficou a versão com as fixtures, com os casos que a revisão da #122 pediu.
- **Por quê**: nada tinha sido enviado, então mudar a base não reescreve histórico público.

### Como os testes provam o Collector sem resposta (23/12/2026)

- **Questão**: nas cinco APIs, o teste usava uma porta fechada e passaria mesmo se nenhum envio acontecesse, o defeito que a revisão da #122 apontou no `run`.
- **Opções**: 1) o `FakeAccess` das fixtures recebe o envio, conta e nunca responde, e cada teste só mede o pedido depois de ver um envio pendente: ganha prova real nas seis APIs; perde um pedido a mais por teste; 2) manter a porta fechada nas cinco e a prova só no `run`: menos mudança, e cinco testes que não provam nada.
- **Escolhida**: opção 1.
- **Por quê**: o teste precisa falhar quando o comportamento some.
- **Fonte**: revisão da #122 e o `TracingTest` do `run`.

### Achados da revisão independente (23/12/2026)

- **Barra codificada com parâmetro de matriz** (bloqueava): `.../inbound-integrations/i-1%2Fevents;x=1` chegava à rota de eventos com o trace de fora como pai, porque o roteador decodifica o caminho inteiro quando há `;`. **Opções**: 1) tratar como de fora todo caminho que continue com `%` ou `;` depois de normalizado: ganha: fecha a classe do problema sem dependência nova; perde: uma chamada interna com id codificado abre trace novo; 2) decodificar como o roteador: exige uma classe de outra biblioteca e repete a regra dele. **Escolhida**: opção 1, com as URLs no `UntrustedPathsTest`. **Por quê**: na dúvida, o trace de fora não entra.
- **Pai escolhido por quem chama direto uma API**: o span nasce antes da autenticação. **Opções**: 1) registrar no ADR 0052 como limite; 2) recusar o contexto de quem não se autenticou: o tracer do Vert.x roda antes. **Escolhida**: opção 1. **Por quê**: o efeito fica na telemetria, e o log do pedido não depende da amostragem.
- **Rota repetida na configuração do `integration`**: `untrusted-paths` passa a ler o valor de `quarkus.oidc.ingest.tenant-paths`, para as duas não divergirem.
- **Teste do webhook**: o caso principal usa o construtor de produção; antes, repassava as opções pela costura de teste e continuaria verde se o construtor deixasse de usá-las.
- **Pedido sem caminho** (`CONNECT` em HTTP/2): conta como de fora, em vez de lançar erro.
- **Fonte**: revisão de código e bytecode das dependências, em 23/12/2026.

### Base da prova no Floci (23/12/2026, 12:46)

- **Questão**: a #113 altera o `process` e o `task`, entra na `main` antes desta e ainda não entrou.
- **Opções**: 1) esperar a #113 na `main` e só então implantar; perde: a prova espera a esteira dela; 2) pôr a branch sobre a ponta da #113 e provar já com o código das duas, sem enviar até ela entrar.
- **Escolhida**: 2. **Por quê**: a árvore provada é a que vai para a `main`. No `build.gradle` do `task` ficam as duas dependências novas, e os locks foram regenerados pelo Gradle, sem mesclar linhas.

### Por qual BFF a prova passa (23/12/2026, 13:12)

- **Questão**: na primeira rodada as APIs gravaram os traces e o BFF não. O contêiner do BFF no ECS do Floci estava no ar desde antes de os traces dele entrarem.
- **Opções**: 1) aplicar o env `backoffice` com a imagem nova; perde: troca o painel que outra frente está usando; 2) a Lambda do BFF, com o mesmo binário, pelo caminho que o `smoke:local` já usa.
- **Escolhida**: 2. **Por quê**: prova o mesmo código sem tocar no que é de outra frente.
- **Resultado**: um `PUT` de vínculo gerou um trace com o BFF, o `board`, o `process` e o `access` (11 spans, só método, rota, status e esquema como atributos), sem id de negócio nem e-mail. A entrada externa com `traceparent` de fora abriu trace próprio, e o de fora não existe no Tempo; na rota interna do mesmo serviço, o contexto recebido continuou.
- **Fonte**: roteiro de prova no Floci, consulta ao Tempo pelo Grafana.

### Como juntar o que resta numa entrega só (23/12/2026, 13:40)

- **Questão**: o mantenedor pediu todo o código na `main` e uma verificação só, no fim. O ruleset da `main` recusa qualquer PR sem os seis checks verdes e em dia com ela, e nenhuma pessoa tem exceção.
- **Opções**: 1) um PR único com #123, #134, #124 e #125: ganha: uma esteira, uma rodada de correções e uma prova no Floci; perde: PR maior, e uma falha segura as quatro issues; 2) desligar a proteção da `main`, mesclar sem os checks e corrigir depois: ganha: o código entra antes; perde: a `main` pode ficar quebrada para as duas frentes, e a mudança da proteção não foi pedida; 3) um PR por issue: repete a esteira a cada merge.
- **Escolhida**: 1, reaproveitando o PR #137. **Por quê**: cumpre a verificação única sem mexer na proteção.
- **Consequência**: as rodadas da #124, da #125 e da #134 que estavam na fila foram canceladas. Os commits do meio podem não compilar sozinhos, porque os locks são regenerados uma vez, no fim.
- **Fonte**: ruleset da `main`, lido em 23/12/2026; ADR 0015.

### Sobre qual base montar a entrega única (23/12/2026, 14:01)

- **Questão**: o PR #139 (#114 e #115) entra na `main` antes deste, e os dois mexem no `board` e no `task`.
- **Opções**: 1) montar já sobre a ponta do #139: ganha: conflitos resolvidos e locks regenerados uma vez só; perde: se o #139 mudar, a pilha é movida de novo; 2) esperar o merge do #139: ganha: base definitiva; perde: o tempo da esteira dele parado; 3) ficar sobre a `main` atual: repete os conflitos e os locks depois do merge.
- **Escolhida**: 1. O PR só é enviado depois que o #139 estiver na `main`, para não levar os commits dele.
- **Conflitos resolvidos**: `build.gradle` do `board` e índice dos ADRs com os dois lados; `README.md` do `task` com as variáveis das duas entregas; locks do `task` com os da base, para regenerar; e o total de exemplos dos contratos, 257 mais 21, que dá 278.

### Quando enviar a entrega única (23/12/2026, 14:30)

- **Questão**: o #139 reprovou em `E2E` e em `Análise` e vai repetir a esteira. A decisão anterior mandava esperar o merge dele para enviar.
- **Opções**: 1) enviar já, em rascunho, sobre a ponta do #139: ganha: as falhas desta entrega aparecem enquanto o #139 é corrigido; perde: a esteira roda de novo depois do rebase, e as falhas do #139 aparecem aqui também; 2) esperar o merge: ganha: uma esteira só; perde: de 15 a 20 minutos parados, ou mais.
- **Escolhida**: 1, no lugar da anterior. O rebase para a `main` continua obrigatório antes do merge, e os commits do #139 somem do PR quando ele entrar.
- **Checagem local única**: formatação, instruções, `sync:check`, `lint` e `typecheck` passaram de primeira. A compilação achou dois erros, corrigidos juntos: o `CallerTrace` do `run-worker` e o teste de mensagens do `task-consumer`, que não conhecia o motor de expressões da #113.

### A rodada única de correções (23/12/2026, 15:12)

- **Resultado da esteira** (`cd2b69303`): `Checks`, `Format`, `actionlint` e `PR rules` verdes; quality gate aprovado, com 98,6% de cobertura no código novo e 0,2% de duplicação. O `E2E` reprovou por um teste do #139, e a `Análise`, por nove achados, um deles do #139.
- **Correção dos oito achados desta entrega**: o `ProcessApi` passa a receber o Vert.x pelo construtor, e não por campo (`java:S6813`); os métodos de teste chamados `record` ganham outro nome (`java:S6213`, em quatro classes); e dois ajustes de asserção e de referência de método (`java:S5785` e `java:S1612`).
- **Opções para o Vert.x nos testes do `ProcessApi`**: 1) uma instância real: cria threads que cada teste precisa fechar; 2) nulo com nome, porque sem trace em andamento o cliente não o usa: mais simples; perde: o teste não prova o caminho com trace, que é do `TracingTest`.
- **Escolhida**: 2.

### Um merge só com o #139, ou dois (23/12/2026, 15:20)

- **Opções**: 1) um merge só, pelo #137, fechando também as #114 e #115: ganha uma esteira, uns 18 minutos; perde: seis issues de duas milestones num PR, e uma falha segura as duas frentes; 2) dois merges, o #139 primeiro.
- **Escolhida**: 2. Propus a 1, e a outra frente, dona do #139, preferiu a 2.

### Quando implantar para a conferência final (23/12/2026, 15:25)

- **Opções**: 1) implantar já, a partir da ponta enviada, enquanto a esteira roda: ganha: o tempo da esteira; perde: se a árvore da `main` sair diferente, o que mudou é implantado de novo; 2) esperar o merge: sem repetição; perde: a implantação inteira parada.
- **Escolhida**: 1. A conferência continua sendo uma só: antes dela, a árvore implantada é comparada com a da `main`.

### Quais issues o PR único fecha (23/12/2026, 16:00)

- **Opções**: 1) fechar as quatro no merge: um passo a menos; perde: a #124, a #125 e a #134 fechariam com critérios de aceite ainda sem prova; 2) fechar só a #123, já provada no Floci, e deixar as outras três para o PR que registra a conferência: cada issue fecha com o critério cumprido; perde: um PR a mais, só de documentação, que já existiria para guardar o resultado.
- **Escolhida**: 2.

### O job que estourou o tempo (23/12/2026, 15:56)

- **Achado**: o `Checks` do commit `58ca94a84` parou no `Verificar sync`: 10 minutos em `Creating project graph nodes with @nx/gradle`, sem erro de código. O mesmo conteúdo tinha passado às 15:11.
- **Opções**: 1) refazer só o job, como manda a rule `local-ci-first`; 2) aumentar o tempo do passo: mexe no workflow e adia a causa, que é o download do Maven Central.
- **Escolhida**: 1. O passo depender da rede do Maven Central fica como achado para o fim do tema.
