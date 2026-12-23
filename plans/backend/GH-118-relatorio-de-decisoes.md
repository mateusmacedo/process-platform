# GH-118: relatório de decisões

Decisões da [correlação dos logs](./GH-118-correlacao-dos-logs.md), na ordem em que aconteceram. As da abertura do tema estão no [relatório da GH-117](./GH-117-relatorio-de-decisoes.md).

## Decididas pelo mantenedor

| Quando           | Questão     | Decisão                                                                                                                    |
| ---------------- | ----------- | -------------------------------------------------------------------------------------------------------------------------- |
| 22/12/2026 20:13 | Como seguir | Seguir até todas as issues entrarem na `main`, pelos caminhos recomendados, registrando tudo como manda a regra do projeto |

## Escolhidas pelo caminho recomendado

### Medir antes de mudar o código (22/12/2026, 20:22)

- **Questão**: a issue dizia que na Lambda o id da invocação tomava o lugar do id do BFF, mas um log do `process` trazia o id do BFF.
- **Opções**: 1) seguir a issue; 2) chamar as APIs no Floci com um id conhecido.
- **Escolhida**: 2. **Resultado**: nas cinco APIs o id enviado voltou no erro, e na jornada ele chegou ao `board-consumer`. O diagnóstico estava errado nesse ponto; a issue, o plano e o escopo foram refeitos. **Fonte**: sonda e smoke da jornada com `X-Request-Id` fixo.

### Onde mora o código comum (22/12/2026, 20:31)

- **Opções**: 1) ampliar a `rest-errors`; 2) lib nova só para o pedido; 3) usar a `outbox`; 4) copiar em cada API.
- **Escolhida**: 1. **Por quê**: o ADR 0034 já deu à `rest-errors` a resolução do `requestId`, e as seis APIs dependem dela. A lib nova teria os mesmos consumidores; a `outbox` levaria mensageria ao `process`; a cópia estoura a duplicação do Sonar. Perde: o nome da lib fica mais estreito que o conteúdo. **Fonte**: parecer do agente `architecture`.

### `LogContext` fica na `outbox` (22/12/2026, 20:32)

- **Opções**: 1) extrair o `LogContext` para uma lib nova e unificar o `RequestCapture`, como sugeriu o parecer; 2) pôr o `requestId` no MDC pela `rest-errors` e deixar o resto como está.
- **Escolhida**: 2. **Por quê**: com o `requestId` em toda linha do pedido, a busca por um id já funciona nas seis APIs; o workspace e o cartão estão na linha do BFF com o mesmo id. A extração tocaria em mais projetos sem mudar o resultado.

### Log de acesso do Quarkus, e não um filtro próprio (22/12/2026, 20:32)

- **Opções**: 1) o log de acesso embutido, por configuração; 2) um filtro REST que escreve a linha.
- **Escolhida**: 1. **Por quê**: já existe na plataforma e cobre o 401 da autenticação e a rota inexistente, que um filtro REST não vê. A configuração fica na lib, porque usa chaves que a lib grava; o `application.properties` do serviço ainda vence. **Fonte**: guia HTTP do Quarkus 3.40 (atributos do log de acesso).

### Rota como modelo (22/12/2026, 20:33)

- **Opções**: 1) o caminho cru; 2) o caminho com os valores trocados pelos nomes dos parâmetros; 3) ler as anotações por reflexão.
- **Escolhida**: 2. **Por quê**: o caminho cru leva ids de pessoa e foge do que o BFF já faz (`routeOf`); a reflexão pede registro no executável nativo. Sem rota casada, sai `unmatched`, como no BFF.

### Repasse pelo padrão do MicroProfile (22/12/2026, 20:33)

- **Opções**: 1) `@RegisterClientHeaders` em cada cliente; 2) um filtro global da lib; 3) um `@HeaderParam` a mais em cada método.
- **Escolhida**: 1. **Por quê**: é explícito em cada cliente e não envia o id a um cliente externo que venha a existir, como o filtro global faria; o parâmetro a mais mudaria os métodos, os adaptadores e os testes. O filtro do pedido grava o id no cabeçalho antes do REST, então o gerado também é repassado.

### Formato aceito (22/12/2026, 20:34)

- **Opções**: 1) só limitar o tamanho; 2) até 64 caracteres entre letras, números, ponto, hífen e sublinhado.
- **Escolhida**: 2, no Java, no BFF e no gerador Go. **Por quê**: o valor vai para o log e para os fatos gravados, e o `integration` o recebe de fora; UUID, ULID e os ids gerados pelo BFF cabem. Com regras diferentes, um lado trocaria o id que o outro aceitou.

### Rota lida da rota casada, e não do caminho (22/12/2026, 20:36)

- **Questão**: trocar cada valor do caminho pelo nome do parâmetro, a escolha das 20:33, erra quando um id é igual a um trecho fixo e deixa passar um valor com `/` codificado.
- **Opções**: 1) manter a troca de valores; 2) ler o modelo da rota que o RESTEasy Reactive casou.
- **Escolhida**: 2; substitui a escolha das 20:33. **Por quê**: o modelo é exato e nenhum valor do caminho chega ao log. Perde: `CurrentRequestManager` não é API pública do Quarkus, e uma atualização pode mudá-lo; o teste com o serviço no ar acusa. **Fonte**: `javap` do `resteasy-reactive` 3.40.1.2.

### Onde testar a lib com o serviço no ar (22/12/2026, 20:36)

- **Opções**: 1) subir o Quarkus dentro da `rest-errors`, com uma dependência de teste nova; 2) testar no `task`, que já tem o Quarkus de teste e um cliente REST.
- **Escolhida**: 2. **Por quê**: não traz dependência e exercita o cliente de verdade contra um servidor HTTP. A lib mantém os testes unitários. O teste pegou um erro que o mock escondia: o filtro de resposta recebe um invólucro do pedido, e a primeira versão respondia 500 a tudo. **Fonte**: `RequestCorrelationTest`.

### Linhas de resultado do stream do `board` (22/12/2026, 20:48)

- **Questão**: a jornada mostrou duas linhas do `board-consumer` sem o id, fora da lista da issue.
- **Opções**: 1) deixar para a parte das mensagens; 2) corrigir aqui.
- **Escolhida**: 2. **Por quê**: são linhas por mensagem de um consumidor, que o critério de aceite cobre, e o `LogContext` já documenta que a continuação reabre o contexto. **Fonte**: `LogContext.within` e a busca nos logs da jornada.

### Achados da revisão do diff (22/12/2026, 21:26)

- **Questão**: a revisão por dois ângulos, com cada achado conferido no código por outro revisor, trouxe cinco pontos, todos de severidade baixa.
- **Aviso de admissão disputada sem as chaves**: 1) deixar; 2) reabrir o `LogContext` também nele. Escolhida: 2, com teste das três linhas de resultado (`OutboxFactsLogContextTest`), porque só uma delas era conferida.
- **Contrato do `integration` antigo**: 1) editar à mão; 2) regenerar pelo build. Escolhida: 2, como o README do serviço manda.
- **Guia sem as exceções da busca**: 1) deixar só no plano; 2) dizer no guia. Escolhida: 2, porque quem investiga lê o guia.
- **API nova do gerador sem a `rest-errors`**: 1) pôr a lib no gerador; 2) dizer no `AGENTS.md` que ela é acrescentada à mão. Escolhida: 2. **Por quê**: a falta é anterior à #118, e o gerador muda lockfiles e testes próprios; fica como oportunidade a relatar.
- **Fonte**: retorno dos revisores e `DeliveriesHandler.java`, `OutboxFacts.java` e `files/http/build.gradle__tmpl__`.

### Falhas vistas logo depois do deploy (22/12/2026, 22:35)

- **Questão**: oito erros 500 no `process` e 28 falhas de repasse no BFF entre 22:07 e 22:13 podiam ser regressão.
- **Opções**: 1) atribuir à carga da máquina e seguir; 2) comparar a partida a frio da `main` e da branch lado a lado.
- **Escolhida**: 2. **Por quê**: o Floci não tinha logs de antes para comparar. As duas versões partem em 4,9 s, o que descarta uma partida mais lenta e deixa como inferência a rajada de partidas a frio contra o limite de 10 s do BFF. A comparação não exercitou a chamada do `process` ao `access`. **Fonte**: sete rodadas intercaladas em funções provisórias, já apagadas, e a repetição do smoke do BFF.

### Prova no Floci sem o BFF desta branch (22/12/2026, 22:47)

- **Questão**: o BFF só chega ao Floci pelo env `backoffice`, cujo state está em uso por outra entrega.
- **Opções**: 1) esperar a devolução; 2) aplicar por cima; 3) provar com o BFF da `main` e declarar o limite.
- **Escolhida**: 3. **Por quê**: a mudança do BFF só recusa ids fora do formato, e os testes a cobrem; aplicar por cima estragaria o trabalho de outra entrega. **Fonte**: combinado entre as sessões e `runtime_test.go`.

### Lista local de webhooks para o smoke do `integration` (22/12/2026, 22:42)

- **Questão**: o smoke só roda com o receptor local liberado no `integration-consumer`, e o deploy da prova não o liberava.
- **Opções**: 1) deixar o smoke de fora; 2) implantar com `WEBHOOK_LOCAL_ALLOWLIST`, rodar e reimplantar sem a lista.
- **Escolhida**: 2. **Por quê**: é o caminho que o próprio script pede, e a devolução deixa o ambiente como estava. **Fonte**: `apps/backend/integration/scripts/smoke-local.sh`.

### Linhas do `run-worker` sem as chaves (22/12/2026, 23:10)

- **Questão**: `Workflow iniciado` saía sem o id, e o critério de aceite pede o id nos consumidores. A leitura do código achou o mesmo nas linhas de resultado de três rotas da `run-inbox`.
- **Opções**: 1) declarar como limite e deixar para a parte do Temporal; 2) abrir as chaves na linha do resultado, como no `board-consumer`.
- **Escolhida**: 2. **Por quê**: a causa é a mesma do stream do `board` (a continuação assíncrona sai em outra thread), e a correção é a mesma. As duas passam a usar `LogContext.during`, na lib `outbox`, em vez de cada consumidor ter a sua cópia. **Fonte**: `InboxPoller.java`, `TemporalExecutionEngine.java` e os testes novos do `run-worker`.
- **Fica de fora**: as linhas do motor que saem sem o pedido por perto (`Workflow encerrado; o pedido não muda nada`), que já trazem a execução no texto. O motor recebe só a execução e a chave da entrega nessas chamadas, e levar a correlação até lá muda a porta do núcleo.

### E2e antes de marcar o PR como pronto (22/12/2026, 23:16)

- **Questão**: o `backoffice-e2e` é afetado, e o painel do Floci está montado a partir da worktree de outra entrega.
- **Opções**: 1) aplicar o env por cima; 2) dispensar o e2e; 3) abrir o PR em rascunho e rodar o e2e quando o env for devolvido.
- **Escolhida**: 3. **Por quê**: a rule `local-ci-first` não deixa marcar o PR como pronto com item que não rodou, e aplicar por cima estragaria o trabalho da outra entrega. **Fonte**: `pnpm nx show projects --affected --withTarget=e2e`.

### Causa dos 502 depois do deploy (23/12/2026, 00:05)

- **Questão**: a entrada das 22:35 deixou a partida a frio como inferência.
- **Opções**: 1) manter a inferência; 2) repetir o smoke logo depois de implantar e ler o log antes de ele expirar.
- **Escolhida**: 2. **Por quê**: o Floci guarda poucos eventos, e só a leitura imediata liga o 502 à função. As linhas de partida do Quarkus (9,8 a 10,6 s) coincidem com os quatro 502, e a rodada quente não teve nenhum 5xx. **Fonte**: logs do BFF, do `access` e do `board` às 23:58.

### BFF desta branch no Floci (22/12/2026, 23:55)

- **Questão**: a prova tinha usado o BFF da `main`, porque o env `backoffice` estava em uso.
- **Opções**: 1) manter o limite declarado; 2) aplicar o env depois de ele ser devolvido, com o state do checkout principal.
- **Escolhida**: 2, por `-state`, sem copiar o arquivo. **Por quê**: o e2e exige o painel de qualquer forma, e o state continua num lugar só. **Fonte**: `terraform plan`, que só trocava imagens e a pasta montada.

### Jornada parada depois da troca do `run-worker` (23/12/2026, 00:14)

- **Questão**: a jornada repetida parou com a execução reservada e sem tarefa por mais de 90 s.
- **Opções**: 1) tratar como regressão do código novo; 2) ler o histórico no Temporal antes de mexer no código.
- **Escolhida**: 2. **Por quê**: o histórico só tinha a tarefa agendada, sem ninguém para atendê-la. A versão corrente ainda era a antiga, porque o `pnpm nx promote run-worker`, que o README do worker pede depois do `apply`, não tinha sido rodado. **Fonte**: `temporal workflow show` e `worker deployment describe`.
- **Consequência reparada**: uma execução aberta desde as 15:52, anterior a este trabalho, ficou presa à versão antiga. Foi movida para a nova com `temporal workflow update-options`, o caminho do README, que se desfaz com `--versioning-override-behavior unspecified`.

### Push com o cache quente (23/12/2026, 00:40)

- **Questão**: o GitHub fechou a conexão durante o `pre-push`, que levou mais de 8 minutos, e nada chegou ao remoto.
- **Opções**: 1) pular o hook: proibido no repositório; 2) deixar o hook terminar e repetir o push, que então usa o cache das tarefas; 3) aumentar o tempo da conexão: perde: o limite é do servidor.
- **Escolhida**: 2. **Por quê**: mantém a barreira do hook e encurta a segunda rodada para segundos. **Fonte**: `Connection to github.com closed by remote host` no log do push, com o hook ainda rodando.
- **Revisto às 01:07**: a segunda tentativa também caiu. O cache cobriu só parte dos testes, e o hook levou 386 s. Por SSH, o git abre a conexão antes do hook e a deixa parada; por HTTPS, a de envio só abre depois dele. O push passa a ir por HTTPS, com a credencial do `gh` e o hook ativo. **Fonte**: os dois logs do push e `git ls-remote` pelo endereço HTTPS.

### Achados do Sonar no PR (23/12/2026, 02:00)

- **Questão**: a análise local do PR #128 passou no gate, com notas A, cobertura de 100% e duplicação de 0,46% no código novo, mas abriu 7 achados.
- **Seis `java:S1186`** (método vazio no capturador de log de três testes). **Opções**: 1) comentário dentro do método; 2) `ExtHandler` do JBoss LogManager, que já traz `flush` e `close` prontos. **Escolhida**: 2. **Por quê**: os métodos vazios deixam de existir, e o repositório não comenta dentro do corpo.
- **Um `java:S9068`** (`@Singleton` no `RequestIds`). **Opções**: 1) comentar por que é `@Singleton`; 2) `@ApplicationScoped`. **Escolhida**: 2. **Por quê**: nada exigia o `@Singleton`; a classe só registra o filtro na partida. **Fonte**: achados do PR #128 no SonarQube Cloud.

### Como validar o template do gerador Go (23/12/2026, 03:15)

- **Questão**: o formato aceito do id entrou também no template dos serviços Go, e os testes do `nx-serverless` só conferem o texto do arquivo gerado, sem compilá-lo.
- **Opções**: 1) confiar nesses testes; 2) gerar um serviço no repositório, testar e mandar para a lixeira; 3) rodar o gerador sobre uma árvore em memória e testar o resultado numa pasta temporária.
- **Escolhida**: 3. **Por quê**: compila e testa o Go gerado sem tocar no repositório durante a esteira. Os tipos `http`, `sqs`, `scheduled` e `worker` saíram formatados e passaram em `go vet` e `go test`. **Fonte**: `generator.spec.ts` e a saída dos testes.

### Último commit só com documentação (23/12/2026, 03:30)

- **Questão**: build, lint, typecheck, testes, e2e (338 de 338), `spotlessCheck` e Sonar (gate `OK`, notas A, 100% de cobertura no código novo, nenhum achado) passaram em `a6af6f422`, e este registro cria um commit depois dele.
- **Opções**: 1) deixar a decisão só no PR; 2) repetir a esteira inteira; 3) commit só em `plans/`, com a formatação conferida de novo e o `pre-push`.
- **Escolhida**: 3. **Por quê**: nenhum arquivo que o Sonar, o build ou o e2e leem muda, e a regra pede o relatório completo antes do merge.
