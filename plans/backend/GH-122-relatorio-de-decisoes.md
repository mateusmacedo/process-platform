# GH-122: relatório de decisões

Plano: [GH-122-traces-http-bff-run.md](./GH-122-traces-http-bff-run.md). As decisões do tema estão no [relatório da #117](./GH-117-relatorio-de-decisoes.md).

## O que o mantenedor decidiu

- Seguir pelos caminhos recomendados até todas as issues do tema entrarem na `main`, com cada escolha registrada (22/12/2026, 20:13).

## O que foi escolhido pelo caminho recomendado

### Onde se prova que o dado sensível não vaza (23/12/2026, 02:25)

- **Questão**: a lista de atributos permitidos fica no Collector, então o span em memória do serviço ainda tem a query e o caminho com ids. O critério da issue fala em "ausência nos spans".
- **Opções**: 1) ler o critério como "span que chega ao Tempo": token, cookie, cabeçalho e corpo se provam no serviço; query e id, no teste do Collector e no smoke; 2) limpar também na origem: ganha: o dado nem sai do serviço; perde: a mesma lista mantida em Java e em Go.
- **Escolhida**: 1. **Por quê**: mantém um ponto só de limpeza, que é a decisão da #117. **Fonte**: desenho da #122; `internal/semconv/server.go` do `otelhttp` 0.73.0.

### Rota de retorno do login (23/12/2026, 02:25)

- **Questão**: a query de `/auth/callback` leva o código do OAuth, e o `otelhttp` a grava crua.
- **Opções**: 1) deixar a rota sem trace; 2) confiar no corte do Collector.
- **Escolhida**: 1. **Por quê**: credencial não sai do serviço, nem até o Collector. Perde-se o trace do login, que o log já cobre. **Fonte**: desenho da #122; `internal/semconv/client.go` do `otelhttp` 0.73.0.

### Dependência entre serviço e pilha, os dois em L4 (23/12/2026, 02:25)

- **Questão**: o ADR 0009 não deixa um serviço de L4 depender de outro de L4, com exceção do BFF, e o endereço do Collector é publicado por um env de L4.
- **Opções**: 1) registrar a exceção no ADR 0009: endereço opcional, nada falha sem ele; 2) publicar o endereço por uma camada de baixo, antes de a pilha existir: perde: o parâmetro existiria com a pilha fora do ar.
- **Escolhida**: 1. **Por quê**: a regra existe para um serviço não quebrar pela falta de outro, e aqui a falta só desliga o trace. **Fonte**: ADR 0009, regra das camadas.

### Onde mora a configuração comum de Java (23/12/2026, 02:25)

- **Questão**: a #123 leva o mesmo às outras cinco APIs.
- **Opções**: 1) dentro da `rest-errors`: perde: liga a extensão nas seis APIs já nesta entrega; 2) dentro do `run`, movendo depois: perde: refaz locks e checksums na #123; 3) lib nova `tracing`.
- **Escolhida**: 3. **Por quê**: cada API entra quando for a vez dela, e nada é movido depois. A rule `file-organization` pede dois consumidores, e o segundo já tem issue aberta. **Fonte**: desenho da #122.

### Como o serviço se desliga sem endereço (23/12/2026, 02:25)

- **Questão**: no Quarkus, endereço vazio não desliga nada; a extensão passa a enviar para `localhost:4317`.
- **Opções**: 1) a lib calcula `quarkus.otel.sdk.disabled` pela ausência do endereço; 2) um segundo parâmetro no SSM, com padrão `true`: ganha: sem código; perde: duas chaves que podem discordar.
- **Escolhida**: 1. **Por quê**: uma chave só. Se a fonte de configuração não funcionar no executável nativo, vale a 2. **Fonte**: desenho da #122; `OTelExporterRecorder.java` do Quarkus 3.40.1.

### Branch sobre a da #118 (23/12/2026, 02:25)

- **Questão**: a #122 usa o log e o filtro que a #118 ainda não levou à `main`.
- **Opções**: 1) esperar o merge; 2) começar sobre a ponta da #118 e rebasear na `main` antes do primeiro push.
- **Escolhida**: 2. **Por quê**: o trabalho anda enquanto a esteira da #118 roda, e a branch só vai ao remoto já sobre a `main`.

### Versões das dependências (23/12/2026)

- **Questão**: que versões fixar no BFF e no `run`.
- **Opções**: 1) as últimas estáveis (`otel` 1.48.0 e `otelhttp` 0.73.0, conferidas com `go list -m -versions`) e a `quarkus-opentelemetry` do BOM 3.40.1.2; 2) uma versão anterior do SDK Go: sem ganho conhecido.
- **Escolhida**: 1. **Por quê**: são as já aprovadas e as mais recentes. **Fonte**: `go list -m -versions`; `gradle.properties`.

### Chamadas do BFF sem pedido rastreado (23/12/2026)

- **Questão**: o fluxo de tempo real e o retorno do login ficam sem span, mas as chamadas deles ao `access` e aos donos das mudanças abririam traces soltos, no BFF ou no serviço chamado.
- **Opções**: 1) um provedor `NeverSample` só para a consulta de mudanças (desenho): perde: a chamada ao `access` nessas rotas vira um trace solto; 2) um filtro no transporte que só rastreia com span pai: perde: o `run` amostra a consulta de mudanças por conta própria; 3) um amostrador só, pai primeiro, que na raiz grava apenas span de servidor.
- **Escolhida**: 3. **Por quê**: um provedor e um transporte, e toda chamada sem pai sai com `traceparent` não amostrado, que o serviço respeita. **Fonte**: desenho da #122; `sdktrace.ParentBased`.

### Variações do caminho do retorno do login (23/12/2026)

- **Questão**: o filtro por caminho exato deixaria passar `//auth/callback` ou `/auth/callback/`, com o código do OAuth na query.
- **Opções**: 1) comparar `path.Clean(r.URL.Path)`; 2) comparar o caminho cru.
- **Escolhida**: 1. **Por quê**: custa uma chamada e fecha as variações. **Fonte**: `net/http.ServeMux`, que redireciona caminho não canônico com a query.

### Valor que a chave do SDK entrega (23/12/2026)

- **Questão**: a `TracingSwitch` pode publicar só `sdk.disabled=true` sem endereço (desenho) ou o valor nos dois sentidos.
- **Opções**: 1) só `true` na falta do endereço: ganha: não passa por cima do `application.properties`; perde: o Quarkus pode guardar como padrão o `true` visto no build, sem endereço, e o serviço não ligar no runtime; 2) `true` ou `false` conforme o endereço: o ambiente segue vencendo.
- **Escolhida**: 2. **Por quê**: não depende do que o build gravou. Perde-se desligar o SDK pelo `application.properties`; a variável `QUARKUS_OTEL_SDK_DISABLED` continua valendo. **Fonte**: desenho da #122; `TracingSwitchTest`.

### Como os testes Java leem os spans (23/12/2026)

- **Questão**: capturar spans sem dependência nova.
- **Opções**: 1) um `SpanExporter` escrito à mão nos `testFixtures` da lib; 2) `opentelemetry-sdk-testing` e Awaitility: perde: duas dependências diretas novas.
- **Escolhida**: 1. **Por quê**: são poucas linhas e servem à #123. **Fonte**: desenho da #122.

### Escopo dos locks e checksums (23/12/2026)

- **Questão**: os comandos da rule `services-java` regravam locks e checksums de todos os projetos.
- **Opções**: 1) rodar só em `tracing` e `run`; 2) rodar o comando inteiro: perde: mexe nos arquivos de projetos em que outra sessão trabalha.
- **Escolhida**: 1. **Por quê**: só os dois projetos ganharam dependência. **Fonte**: rule `services-java`, seção de dependências.

### Captura dos spans como processador, e não exportador (23/12/2026)

- **Questão**: com um `SpanExporter` de teste, a suíte passou sem nenhum aviso de envio falho para a porta fechada: o exportador OTLP do Quarkus é substituído, e o caso do Collector fora do ar não era exercitado.
- **Opções**: 1) um `SpanProcessor` de teste, que convive com o envio; 2) manter o exportador e excluir o bean num segundo perfil: perde: mais uma classe de teste no `run`.
- **Escolhida**: 1. **Por quê**: os mesmos testes passam a rodar com o envio de verdade contra a porta fechada. **Fonte**: resultado da rodada de testes; `OTelExporterRecorder` do Quarkus 3.40.1.2.

### Como conferir que o envio está ligado no teste Java (23/12/2026)

- **Questão**: com a porta fechada, a suíte não mostra nenhum aviso, o que não distingue envio falho de envio desligado.
- **Opções**: 1) uma rodada única do `TracingTest` com um receptor local no lugar da porta fechada, desfeita depois; 2) um receptor no próprio teste: perde: o caso do Collector fora do ar.
- **Escolhida**: 1. **Por quê**: prova o caminho sem mudar o teste. O receptor recebeu quatro `POST /v1/traces`. **Fonte**: saída da rodada.

### O que ficou fora desta etapa (23/12/2026)

- **Questão**: o desenho cita o guia de observabilidade e sugere um grupo do Renovate para o OpenTelemetry.
- **Opções**: 1) deixar o guia para depois do merge da #121 e o Renovate como sugestão; 2) editar os dois aqui: perde: o guia ainda não existe nesta branch e o `renovate.json` muda na #121.
- **Escolhida**: 1. **Por quê**: evita conflito com a outra branch. **Fonte**: desenho da #122; árvore da branch da #121.
- **Depois do merge da #121** (05:22): o guia ganhou quem gera trace e como ligar, e o `renovate.json`, o grupo `opentelemetry-go`, porque o SDK e as instrumentações de Go pedem versões que andam juntas.

### Prazo e retentativa do envio no Go (23/12/2026)

- **Questão**: com o Collector fora do ar, a descarga do desligamento espera a retentativa do exportador.
- **Opções**: 1) retentativa no padrão e prazo de 3 s na descarga; 2) desligar ou encurtar a retentativa (`WithRetry`, `WithTimeout`): ganha: menos espera; perde: descarta spans numa falha passageira.
- **Escolhida**: 1. **Por quê**: o envio é em lote e não toca o pedido, e o prazo já limita o desligamento. **Fonte**: teste do Collector fora do ar; prova da #117.

### Tratador de erro global no BFF (23/12/2026)

- **Questão**: o SDK de Go escreve o erro de envio com `log.Print`, fora do log JSON.
- **Opções**: 1) registrar `otel.SetErrorHandler`, o único estado global; 2) deixar o padrão.
- **Escolhida**: 1. **Por quê**: o SDK não aceita o tratador por provedor, e o contrato de serviço pede JSON no stdout. **Fonte**: `otel` 1.48.0, `handler.go`.

### Linha das decisões adiadas no overview (23/12/2026)

- **Questão**: a linha adiava o OpenTelemetry para quando um serviço chamasse outro, o que passa a existir aqui.
- **Opções**: 1) trocar pela descarga por invocação, que segue adiada; 2) apagar a linha.
- **Escolhida**: 1. **Por quê**: o que resta em aberto continua registrado. **Fonte**: ADR 0052.

### `terraform validate` do env `backoffice` (23/12/2026)

- **Questão**: a worktree não tem o env inicializado.
- **Opções**: 1) só `terraform fmt -check`, com o `plan` na implantação; 2) `init` e `validate` aqui: perde: baixa providers e módulos numa etapa que não implanta.
- **Escolhida**: 1. **Por quê**: o `apply` da implantação confere. **Fonte**: limites desta etapa.

### Nome da lib Java: `tracing` (23/12/2026, 05:12)

- **Questão**: a lib nasceu como `rest-tracing`, e o desenho da #124 a usa também nos consumidores de fila, que não têm REST.
- **Opções**: 1) manter `rest-tracing`: nada a mudar agora, e o nome mente em cinco consumidores e no worker; 2) `tracing`, com o pacote `dev.processplatform.tracing`: ganha: um nome que serve a todos; perde: uma troca de nome antes do primeiro envio.
- **Escolhida**: 2 (correção na revisão). **Por quê**: antes do envio custa minutos; depois da #123 mexeria em seis `build.gradle` e nos locks. **Fonte**: desenho da #124.

### Aviso de uso da API no primeiro pedido (23/12/2026, 05:57)

- **Questão**: o `run` escreve uma vez por processo o aviso `io.opentelemetry.usage`, no meio do primeiro pedido.
- **Opções**: 1) calar só essa categoria na lib, com o motivo acima da linha: ganha: log sem alarme falso; perde: um uso errado nosso da API também não avisa; 2) deixar o aviso: perde: cada partida a frio parece um defeito; 3) trocar a versão do Quarkus: fora do escopo.
- **Escolhida**: 1. **Por quê**: quem consulta o contexto nulo é a propagação de contexto do próprio Quarkus, e não o código dos serviços. **Fonte**: bytecode de `OpenTelemetryMpContextPropagationProvider` (3.40.1.2) e de `Span.fromContext` (1.62.0).

### Medida de partida a frio com cliente HTTP direto (23/12/2026, 05:50)

- **Questão**: a primeira medida chamava a função pela linha de comando da AWS, cuja partida custa cerca de 3 s por chamada e escondia a diferença.
- **Opções**: 1) chamar o Floci por HTTP, em rodadas intercaladas; 2) descontar o custo do cliente: perde: o custo varia com a carga.
- **Escolhida**: 1 (troca de abordagem). **Por quê**: mede só a função, e o intercalado divide a carga da máquina entre os três casos. **Fonte**: resultado da primeira rodada, descartado.

### Achados da revisão do código (23/12/2026, 06:10)

- **Questão**: a revisão não achou defeito de comportamento, mas apontou três avisos (texto falso sobre o conteúdo do span, nenhum teste do `run` desligado, nenhum teste do envio em Go) e três sugestões (IP e `User-Agent` fora da ADR, teste do Collector que só recusa a conexão, exceção da configuração sem registro).
- **Opções**: 1) corrigir os seis nesta entrega; 2) corrigir só os avisos: perde: o teste do Collector fora do ar segue sem provar que o envio está fora do pedido.
- **Escolhida**: 1. **Por quê**: todos se confirmam no código e custam pouco agora, antes de a #123 copiar o modelo. **Fonte**: retorno da revisão da #122.

### O que segue sem prova (23/12/2026, 06:15)

- **Questão**: a revisão listou o executável nativo com a extensão e o respeito do Floci ao `stopTimeout` como não conferidos.
- **Opções**: 1) registrar como limite; 2) construir o nativo agora: perde: o build nativo não é usado por nenhum deploy e pede mais memória do que o limite das validações.
- **Escolhida**: 1. **Por quê**: nenhum dos dois faz parte dos critérios de aceite da issue. **Fonte**: critérios da #122.

### Espera dos testes pelo span (23/12/2026, 08:45)

- **Questão**: a análise local do Sonar no PR #132 recusou o `Thread.sleep` do `TracingTest` (`java:S2925`): o teste esperava um tempo fixo pelo span e, para afirmar que não havia span, pelo mesmo tempo.
- **Opções**: 1) Awaitility nas fixtures da lib `tracing`, com `RecordedSpans.await`; ganha: uma espera só, usada também pelas APIs da #123; perde: uma dependência de teste a mais nos locks de quem usa as fixtures; 2) `wait`/`notifyAll` no processador em memória: perde: concorrência escrita à mão para o que a biblioteca já faz.
- **Escolhida**: 1. A ausência de span passa a ser afirmada depois que o span de um pedido posterior chega, sem tempo fixo. **Por quê**: o Awaitility já é usado nos testes do `integration` e do `board-consumer`, com a versão do BOM do Quarkus. **Fonte**: achado do Sonar; `apps/backend/integration/build.gradle`.

### Cobertura do encerramento do BFF (23/12/2026, 08:45)

- **Questão**: a cobertura do código novo ficou em 89,7%, abaixo da meta de 90%, e o `serve` do BFF, que descarrega os traces no fim, não tinha teste.
- **Opções**: 1) testar o `serve` inteiro, com porta livre e SIGTERM de verdade; 2) separar só a descarga numa função e testá-la: perde: não prova que a descarga acontece no encerramento.
- **Escolhida**: 1. **Por quê**: é o contrato que o container precisa cumprir, e o caminho não tinha teste antes desta entrega. **Fonte**: medida do Sonar no PR #132; `apps/backend/backoffice-bff/cmd/backoffice-bff/runtime.go`.
