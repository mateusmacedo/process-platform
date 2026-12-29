# GH-254: relatório de decisões

Plano: [GH-254-painel-em-modo-producao.md](./GH-254-painel-em-modo-producao.md). Vale para as oito issues do tema, #254 a #261.

## O que o mantenedor decidiu

### Escopo do tema (28/12/2026, antes desta sessão)

- **Questão**: o que entra no painel em modo produção.
- **Opções**: não registradas na fonte.
- **Escolhida**: as oito issues, em duas etapas, com a prova do CloudFront decidindo se a segunda segue. **Fonte**: descrição da milestone 33.

### Onde fica o plano (28/12/2026, 10:23)

- **Questão**: o pedido dizia "na pasta docs, como em desenvolvimentos passados", e os planos passados estão em `plans/backend/`.
- **Opções**: 1) `plans/backend/`: fica junto dos anteriores e no índice; perde: não é a pasta citada; 2) `docs/`: é a pasta citada; perde: separa este plano dos demais e muda a rule `decision-report` e o `docs/README.md`.
- **Escolhida**: 1.

### Autorizações no Git e no GitHub (28/12/2026, 10:24)

- **Questão**: o que fica autorizado neste tema sem nova pergunta.
- **Opções**: 1) commit, push, PR e merge por rebase, só com os checks verdes e o Sonar em A; perde: o mantenedor não revisa cada PR antes da `main`; 2) até o PR pronto, com o merge dele; perde: a entrega para em cada PR; 3) só commits locais; perde: a esteira não roda.
- **Escolhida**: 1.

### Critério das escolhas (28/12/2026, 10:23)

- **Questão**: com que critério seguir pelos caminhos recomendados.
- **Escolhida**, nas palavras dele: "seguir ate finalizar a entrega adotando os caminhos que levem o produto sempre para um grau de maturidade, robustez, performance, qualidade, segurança e outros aspectos enterprise sob velocidade de entrega, simplicidade, facilidade de manter ou qualquer outra justificativa que não esteja de acordo com principios de tornar um produto de alto nivel; registrando como manda a regra do projeto". Lido assim: entre dois caminhos, vence o mais maduro, robusto e seguro, mesmo que demore mais.
- **O que ela não muda**: o escopo das issues e a decisão de seguir ou parar depois da #259, que a issue reserva ao mantenedor.

## O que foi escolhido pelo caminho recomendado

### Um plano e um relatório para o tema (28/12/2026, 10:28)

- **Questão**: a rule pede plano e relatório por issue de trabalho transversal, e o tema tem oito issues que dependem umas das outras.
- **Opções**: 1) um plano e um relatório, com o nome da primeira issue, como a GH-117 guardou o tema da observabilidade; 2) um par por issue: perde: dezesseis arquivos com a mesma base e decisões repetidas.
- **Escolhida**: 1. **Por quê**: as decisões atravessam as issues (porta, saúde, versão, configuração), e quem retoma lê um lugar só. **Fonte**: `GH-117-observabilidade-no-floci.md` e rule `decision-report`.

### Três pacotes de PR (28/12/2026, 10:28)

- **Questão**: como dividir oito issues em PRs.
- **Opções**: 1) três pacotes: painel sozinho, painel no Floci e borda; 2) um PR por issue: perde: oito esteiras, contra a rule `local-ci-first`; 3) um PR por etapa: perde: a #254, a #255 e a #258 esperariam a #262, de outra sessão, e o PR juntaria aplicação e infraestrutura.
- **Escolhida**: 1. **Por quê**: cada pacote volta atrás sozinho, e o primeiro não depende de ninguém. **Fonte**: "bloqueada por" das issues e rule `local-ci-first`.

### Divisão com a milestone 34 (28/12/2026, 10:24)

- **Questão**: duas sessões mexem no painel e no env `backoffice` ao mesmo tempo.
- **Opções**: 1) dividir os arquivos e pôr a #262 antes do pacote 2; 2) fazer uma milestone depois da outra: perde: o pacote 1, que não cruza com a outra, ficaria parado.
- **Escolhida**: 1, aceita pela outra sessão. **Por quê**: a #256 parte do teste de saúde e do smoke da #262. **Fonte**: mensagens entre as sessões e critério de aceite da #256.

### Como a configuração chega ao navegador (#255, 28/12/2026, 10:33)

- **Questão**: os quatro valores deixam de ser gravados no build, e as telas continuam pré-montadas.
- **Opções**:
  1. O servidor lê na partida e entrega a configuração como promessa a um provedor do React; cada ponto que mostra um valor espera por ela dentro de um `Suspense`. Ganha: um pedido só, sem variável global, com a casca pronta no build. Perde: as rotas saem `◐` (casca pré-montada, com a parte da configuração na hora do pedido) em vez de `○`.
  2. Uma rota `/config.js`, carregada antes do resto. Ganha: as rotas seguem `○`. Perde: um pedido a mais que segura a tela, uma variável global, e o título da aba, que o Next escreve no servidor, fica sem o nome do painel, o que muda a tela (fora do escopo da issue).
  3. Trocar marcadores nos arquivos prontos quando o contêiner sobe. Perde: a imagem deixa de ser a mesma depois de subir, e o sistema de arquivos não pode ser só de leitura.
- **Escolhida**: 1. **Por quê**: é o caminho que a documentação do Next indica para variável lida em execução (`connection()`), e o único que mantém o título da aba sem remendo. **Fonte**: `environment-variables.md` e `generate-metadata.md` da 16.4.6; build de base de 28/12/2026, com as 18 telas `○`.
- **Conferido no build** (28/12/2026): as 18 telas saem `◐` (HTML pronto com partes na hora do pedido). No texto do HTML de `/`, `/quadro` e `/entrar`, antes e depois, só saem o nome do painel, o ambiente e o título da aba; menu, cabeçalho, trilha e rodapé continuam na casca. Um build com `APP_NAME=NomeDaMaquinaDeBuild` não gravou esse valor em nenhum arquivo da saída. **O que fica diferente**: o título da aba passa a chegar no fim da mesma resposta, e não no HTML pronto.

### Nome das variáveis da configuração (#255, 28/12/2026, 10:33)

- **Questão**: o Next grava no JavaScript o valor de toda variável com o prefixo `NEXT_PUBLIC_`, também no código do servidor.
- **Opções**: 1) nomes sem o prefixo: `APP_NAME`, `APP_STAGE`, `APP_VERSION` e `INTEGRATION_EVENTS_ORIGIN`; perde: quem já tem um `.env.local` precisa trocar os nomes; 2) manter os nomes e ler por índice (`process.env[nome]`), que o Next não troca; perde: basta alguém escrever do jeito comum para o valor voltar ao build, sem aviso.
- **Escolhida**: 1. **Por quê**: o nome passa a dizer a verdade (não é gravado no build), e o erro da opção 2 seria silencioso. **Fonte**: `environment-variables.md` da 16.4.6 e `nx.json` (as variáveis entram na chave do cache do build e saem de lá).

### Marca do menu desenhada em React (#255, 28/12/2026, 10:40)

- **Questão**: a marca do menu era um SVG em texto, com o nome do painel colado dentro, e o `CIcon` o põe na página sem escapar.
- **Opções**: 1) desenhar o mesmo SVG em componentes do React, que escapam o nome; perde: `icons/brand.ts` vira `brand.tsx`, com outra forma; 2) manter o texto e escapar o nome à mão; perde: função própria de escape para manter.
- **Escolhida**: 1. **Por quê**: o nome agora vem do ambiente em execução, e um `<` ou `&` nele viraria marcação na página. **Fonte**: `icons/brand.ts` e `@coreui/icons-react` (`dangerouslySetInnerHTML`).

### Versão no relato da tela de falha geral (#255, 28/12/2026, 10:40)

- **Questão**: a tela que substitui o layout raiz quando ele falha fica fora do provedor da configuração, e o relato de erro dela precisa da versão.
- **Opções**: 1) a escuta guarda a última versão que a aba conheceu, e a tela de falha usa essa; sem nenhuma, vai `unknown`; 2) relatar sempre sem versão; perde: o erro mais grave seria o único sem a versão.
- **Escolhida**: 1. **Fonte**: `global-error.tsx` e o padrão que o BFF aceita (`client_event_report.go`, letras, números e `._+-`).

### Onde a imagem do painel é construída (#254, 28/12/2026, 10:38)

- **Questão**: o `Dockerfile` constrói o painel ou só copia o que o Nx já construiu na máquina.
- **Opções**: 1) construir dentro do `Dockerfile`, com as versões do `pnpm-lock.yaml`; perde: repete a instalação e o build (o cache das camadas cobre a repetição); 2) copiar o `.next/standalone` da máquina; perde: a imagem depende do que estiver na pasta, inclusive de um `.env.local` lido no build, e o `.dockerignore` deixa `.next` de fora de propósito.
- **Escolhida**: 1. **Por quê**: a mesma revisão dá a mesma imagem em qualquer máquina. **Fonte**: `run-worker/Dockerfile` e `backoffice-bff/Dockerfile`, que também constroem dentro, e o `.dockerignore`.

### Base da imagem do painel (#254, 28/12/2026, 10:38)

- **Questão**: sobre o que o servidor roda.
- **Opções**: 1) `gcr.io/distroless/nodejs24-debian12:nonroot`: sem shell nem gerenciador de pacotes, usuário 65532; perde: não dá para abrir um terminal no contêiner; 2) `node:24-bookworm-slim`, a do painel de desenvolvimento: traz shell, `npm` e `apt`, que o servidor não usa e que aumentam o que há para atacar e corrigir.
- **Escolhida**: 1, fixada por digest, com o build na `node:24-bookworm-slim` (mesmo Debian 12). **Por quê**: é a família do BFF e do `activity-worker`. **Fonte**: Dockerfiles dos dois, guia de imagens e digests lidos por `docker buildx imagetools inspect`.

### Porta e saúde da imagem do painel (#254, 28/12/2026, 10:38)

- **Questão**: porta padrão da imagem e o que `GET /health` responde.
- **Opções de porta**: 1) 3000, a do Next; 2) 8080, a do BFF; perde: no ECS o Floci reaproveita endereços IP, e um teste de saúde na mesma porta e no mesmo caminho pode passar com o contêiner errado (#262).
- **Escolhida**: 3000, trocável por `PORT`. A ligação com o balanceador é do pacote 2.
- **Saúde**: `200` com `{"status":"ok"}` e `Cache-Control: no-store`, montado a cada pedido, para uma borda com cache nunca responder no lugar do servidor. Fica fora da barreira de login e não chama o BFF: com o BFF fora do ar, reiniciar o painel não resolve nada.
- **Conexões**: a imagem fixa `KEEP_ALIVE_TIMEOUT` em 65 s, acima dos 60 s de espera do ALB. Com os 5 s padrão do Node, o painel fecharia a conexão que o balanceador ainda ia usar, e o pedido sairia como 502. **Fonte**: `server.js` do standalone (lê `PORT`, `HOSTNAME` e `KEEP_ALIVE_TIMEOUT`) e módulo `alb` (sem `idle_timeout`, padrão de 60 s).

### Identificação da imagem do painel (#254, 28/12/2026, 10:38)

- **Questão**: a tag das imagens só olha os arquivos do backend; mudar o painel não mudaria a tag dele.
- **Opções**: 1) o `image-tag.sh` recebe o projeto e usa os arquivos dele; sem projeto, segue como hoje; 2) somar os arquivos do painel à lista comum; perde: mexer numa tela trocaria a tag de todos os serviços e os implantaria de novo.
- **Escolhida**: 1. **Fonte**: `tools/container/image-tag.sh` e os envs `backoffice` e `services`, que o chamam sem argumento.

### Teste da imagem na esteira (#254, 28/12/2026, 10:38)

- **Questão**: como provar os critérios de aceite da imagem, agora e nas próximas mudanças.
- **Opções**: 1) um teste que constrói a imagem, a sobe sem rede e sem porta publicada, confere cada critério e a remove, como alvo do Nx e como passo do job `E2E`, que já é obrigatório; perde: alguns minutos na esteira quando o painel muda; 2) conferir à mão uma vez; perde: a próxima mudança pode quebrar a imagem, e isso só apareceria na implantação.
- **Escolhida**: 1. **Fonte**: `infra/terraform/modules/observability-stack/scripts/test-redaction.sh`, que já testa contêiner com `--rm --network none`, e o ruleset da `main`.

### Configuração inválida encerra o processo (#255, 28/12/2026, 10:59)

- **Questão**: o primeiro desenho lançava o erro no `register`, e o teste da imagem mostrou que o Next **não** encerra: ele registra o erro, continua no ar e responde 500 a tudo.
- **Opções**: 1) registrar a linha em JSON e encerrar com código 1; 2) deixar o 500 para o teste de saúde do balanceador derrubar; perde: o motivo some no meio dos reinícios e a partida não é impedida, como a issue pede.
- **Escolhida**: 1. **Fonte**: contêiner com `APP_STAGE=producao`, no ar por 9 minutos respondendo 500 em `/health`; `start-server.js` da 16.4.6.
- **Correção no teste**: ele passou por engano, porque o contêiner só saiu quando eu o parei. Agora exige a saída com código 1 em até 30 s.

### Uma linha por erro, e sem o texto do erro (#258, 28/12/2026, 10:59)

- **Questão**: além de chamar o `onRequestError`, o Next escreve o mesmo erro no console, em texto solto, até duas vezes e com a mensagem crua. O critério pede uma linha e nenhum token.
- **Opções**:
  1. O painel assume o console do servidor: o que o Next escreve vira uma linha em JSON, e o erro que o `onRequestError` já registrou não se repete. Perde: um arquivo pequeno para manter, que depende de o Next escrever pelo `console`.
  2. A biblioteca `next-logger`, que faz a mesma troca com o `pino`. Perde: é dependência nova (precisa da escolha do mantenedor), e a repetição do erro continua.
  3. Filtrar no Collector. Perde: o token já saiu do contêiner, e em outro ambiente o filtro pode não existir.
- **Escolhida**: 1. **Fonte**: log do contêiner com um pedido de cabeçalho `next-router-state-tree` inválido (três registros do mesmo erro).
- **O texto do erro fica fora da linha**: vão o nome do erro, o `digest` (o código que a tela mostra à pessoa), os quadros da pilha e a rota como modelo. Opção descartada: escrever o texto e apagar dele os valores do pedido; perde: um erro de leitura de JSON traz só um pedaço do valor, que a busca exata não acha. É a mesma regra do relato de erro do navegador no BFF.

### Cabeçalhos de segurança do painel (#258, 28/12/2026, 11:00)

- **Questão**: onde escrever os cinco cabeçalhos e com que valores.
- **Onde**: 1) `headers()` do `next.config.js`, que vale para telas, estáticos e `public/`; 2) no `proxy.ts`; perde: ele não passa pelos estáticos; 3) no balanceador; perde: só existe no ambiente com ALB, e a imagem sozinha ficaria sem eles. **Escolhida**: 1.
- **Valores**: `Strict-Transport-Security: max-age=63072000; includeSubDomains` (dois anos, sem `preload`, que é um cadastro público e difícil de desfazer); `X-Content-Type-Options: nosniff`; `Referrer-Policy: same-origin`, porque o endereço das telas leva o id de cards e execuções; `Permissions-Policy` sem câmera, microfone, localização, pagamento e USB, que o painel não usa; e `Content-Security-Policy: frame-ancestors 'none'` com `X-Frame-Options: DENY` para navegador antigo. A política de scripts continua fora, como diz a issue.
- **Ambiente local**: revisto às 11:59, na entrada "`Strict-Transport-Security` nunca sai para o `localhost`".

### Alerta de erro do servidor do painel (#258, 28/12/2026, 11:00)

- **Questão**: o que dispara o alerta e onde ele aparece.
- **Opções**: 1) qualquer linha `ERROR` do painel nos últimos 15 minutos, com um gráfico novo no dashboard `Tempo real e BFF`; 2) só os erros de pedido (`onRequestError`); perde: o erro fora de um pedido e a partida recusada ficariam sem aviso; 3) dashboard próprio; perde: um dashboard para um gráfico só.
- **Escolhida**: 1, no formato do `incidente-aberto`. **Fonte**: `grafana-alerts.yaml` e `grafana-dashboard-realtime.json`.

### Código do erro na linha de log (#258, 28/12/2026, 11:07)

- **Questão**: sem o texto do erro, a linha de um erro fora de um pedido só trazia o nome `Error` e a pilha, e quem lê não sabia o que houve.
- **Opções**: 1) acrescentar o código do erro, o do Node (`ECONNREFUSED`) ou o que o Next dá a cada erro dele (`E394`), só no formato de letras maiúsculas e números; 2) escrever o texto do erro com uma lista de trocas; descartada acima; 3) deixar como estava; perde: a investigação começa pela pilha de código compilado.
- **Escolhida**: 1.
- **Aceito como está**: as cinco primeiras linhas da partida do Next (`Ready`, endereço e versão) saem em texto, porque ele as escreve antes de chamar o `register`. Não trazem dado de pedido nem nível.

### Erro provocado no teste da imagem (#258, 28/12/2026, 11:07)

- **Questão**: o critério pede um erro provocado no servidor, e a imagem não tem rota que falhe.
- **Opções**: 1) mandar um cabeçalho de navegação do Next mal formado (`next-router-state-tree`), que o servidor não trata e responde 500; 2) uma rota de teste dentro da imagem; perde: código de teste em produção; 3) só o teste de unidade; perde: não prova o que o Next escreve por conta própria.
- **Escolhida**: 1. **Resultado**: `pnpm nx docker:test backoffice`, 10 casos em 31 s, inclusive uma linha só por erro, com o `requestId` e sem o token falso, e os cinco cabeçalhos em tela, estático, favicon e redirecionamento.

### `docker:run` que o Nx criaria sozinho (#254, 28/12/2026, 11:08)

- **Questão**: com o `Dockerfile`, o plugin `@nx/docker` passou a inferir no painel um `docker:run` que chama `docker run` no host, o que a rule `floci-only` proíbe. O alvo certo, que sobe no ECS do Floci, é da #256.
- **Opções**: 1) deixar o painel fora do plugin (`exclude` no `nx.json`), com os alvos de imagem declarados no `package.json`; 2) declarar um `docker:run` provisório que só falha; perde: um alvo que não faz nada até o pacote 2; 3) deixar o inferido; perde: fere a rule, e a checagem não o vê porque ele não está escrito em arquivo nenhum.
- **Escolhida**: 1. **Fonte**: `nx show project backoffice --json`.

### Quando o teste da imagem roda na esteira (#254, 28/12/2026, 11:08)

- **Questão**: o passo do `ci.yml` e a mudança que só toca `tools/container`.
- **Opções**: 1) `nx affected -t docker:test`, com `tools/container` e o `.dockerignore` entre as entradas do alvo, e a rodada completa no `release.yml`; 2) rodar em todo PR; perde: minutos em mudança que não toca o painel; 3) só no release; perde: a imagem quebrada só aparece na hora de publicar.
- **Escolhida**: 1.

### Como o e2e do CI sobe o painel (#254, 28/12/2026, 11:11)

- **Questão**: declarei um alvo `start` que sobe o standalone, e a checagem `check-floci-only` o reprovou. Exceção nova nela é decisão do mantenedor.
- **Opções**: 1) o `playwright.config.mts` constrói o painel e chama o script do standalone direto, só no CI, sem alvo do Nx; 2) pedir a exceção; perde: uma porta aberta para subir o painel no host; 3) voltar ao `next start`; perde: o e2e deixa de provar o servidor que vai para produção, e o Next avisa que ele não serve ao standalone.
- **Escolhida**: 1. A exceção que já existia para esse arquivo saiu, porque ninguém mais chama o `start`, e o script recusa rodar sem a variável `CI`.
- **Por quê**: o e2e passa a provar o mesmo servidor que a imagem leva, e a regra de não subir servidor no host continua sem exceção.
- **Fonte**: saída do `node tools/ai/check-floci-only.mjs` sobre o `package.json` do painel, às 11:05.

### O alerta leva à linha do log, e não a um gráfico novo (#258, 28/12/2026, 11:14)

- **Questão**: com o alerta e o gráfico novo, a definição da tarefa do Grafana chegou a 66.211 caracteres e passou do limite de 64 KiB do ECS; o `terraform test` do módulo reprovou.
- **Opções**: 1) sem gráfico novo: o alerta abre o dashboard Logs, onde está a linha com a rota, o `requestId` e o código; 2) comprimir os dashboards na variável de ambiente; ganha: acaba com o limite; perde: reescreve boa parte dos testes do módulo, fora do escopo da issue; 3) encurtar textos de outros dashboards; perde: mexe no que não é desta entrega e só adia.
- **Escolhida**: 1. Troca a decisão anterior, que punha um gráfico no `Tempo real e BFF`.
- **Por quê**: quem recebe o alerta quer a linha, e não a contagem.
- **Fonte**: `terraform test` do módulo `observability-stack`, com o tamanho da definição medido pela mensagem do teste.
- **A reportar ao mantenedor**: a definição do Grafana já estava a menos de 1 KB do limite; o próximo dashboard precisa da opção 2.

### Montagem assíncrona no teste do layout inteiro (#255, 28/12/2026, 11:41)

- **Questão**: com a configuração lida por `use`, o teste do layout do painel ficava em "Carregando suas permissões…". O `act` síncrono do `render` da Testing Library larga na fila de teste o trabalho que sobra quando um componente chama `use`, e a sessão chega sem a tela mudar.
- **Opções**: 1) montar dentro de um `act` aguardado, só nesse arquivo; 2) entregar a configuração como valor, e não como promessa; perde: o layout raiz espera por ela e as telas deixam de sair prontas do build, o que a issue pede para manter; 3) aumentar o tempo do teste; não resolve: com 4,5 s a tela continuava parada.
- **Escolhida**: 1. A causa é só do ambiente de teste.
- **Fonte**: a mesma árvore montada sem o `act`, com o agendador do navegador, chega à página com a promessa já cumprida e com ela pendente por 200 ms; com o `render` síncrono, não chega.

### `Strict-Transport-Security` nunca sai para o `localhost` (#258, 28/12/2026, 11:59)

- **Questão**: o `headers()` do Next vale também no `next dev` e na imagem que sobe no Floci, os dois em `https://localhost:3000`. O navegador guarda a regra por nome, em qualquer porta: por dois anos, `http://localhost:4566` (o login do Floci) e todo outro projeto da máquina seriam forçados para HTTPS, e uma correção no código não apaga o que o navegador guardou.
- **Opções**: 1) confiar no certificado autoassinado, que faz o navegador ignorar o cabeçalho; perde: basta alguém marcar o certificado como confiável; 2) mandar só com `NODE_ENV=production`; perde: a imagem de produção também sobe em `localhost`; 3) mandar por pedido, em todo endereço menos `localhost`, com o `missing` do `headers()`; 4) passar o cabeçalho para o balanceador; perde: a imagem sozinha fica sem ele.
- **Escolhida**: 3.
- **Por quê**: é a única que continua certa se o certificado passar a ser confiável, e a imagem segue uma só. A conferência nos navegadores deixa de ser necessária: o cabeçalho não chega a eles.
- **Fonte**: `curl` sem `-k` em `https://localhost:3000/entrar` recusado com "self-signed certificate (18)"; comparação do endereço sem a porta em `prepare-destination.js` do Next 16.4.6.

### Texto da página lido por analisador no teste da imagem (#254, 28/12/2026, 11:59)

- **Questão**: o CodeQL reprovou o PR com três achados na função que tira as marcações da página por expressão regular.
- **Opções**: 1) ler a página com o `jsdom`, que a raiz já declara; 2) procurar o rodapé direto no HTML; perde: o React põe comentários no meio do texto, e o teste passa a depender disso.
- **Escolhida**: 1.
- **Por quê**: corrige a causa com o que o repositório já tem, sem calar a ferramenta.
- **Fonte**: alertas 4, 5 e 6 do CodeQL no PR #268.

### Prova da troca de versão no Floci antes de desenhar (#257, 28/12/2026, 12:29)

- **Questão**: a documentação do Next diz que ele não encaminha pedidos por versão. Com duas versões no mesmo grupo do balanceador, a página de uma pode pedir o arquivo à cópia da outra e receber 404, o que contraria "nenhum pedido falha".
- **Opções**: 1) provar antes, no Floci, com um serviço temporário (`poc-panel`) e uma regra que só vale para `poc.localhost`, removidos no fim; 2) construir a troca gradual e descobrir na conferência final; perde: o desenho pode ter de ser refeito com o código já na `main`.
- **Escolhida**: 1. O que se mede: se a afinidade por cookie do balanceador funciona de verdade, como o ECS do Floci troca as cópias e se algum pedido falha durante a troca.
- **Fonte**: `deploymentId.md` do Next 16.4.6, "Next.js does not route on `?dpl=`"; o Floci devolve os atributos de afinidade do grupo, o que não prova que os aplica.
- **Resultado (12:37)**: 12 clientes navegando sem parar, cada um pedindo a página e, 400 ms depois, um arquivo que só existe na versão dela. Metade guarda o cookie de afinidade.

| Troca                                                    | Com afinidade                                                             | Sem afinidade |
| -------------------------------------------------------- | ------------------------------------------------------------------------- | ------------- |
| Só a troca gradual do ECS                                | 4 erros 404 em 1.504 pedidos, todos no segundo em que a cópia antiga saiu | 33 em 1.478   |
| Com os estáticos da versão anterior dentro da cópia nova | **0 em 1.286**                                                            | 4 em 1.290    |

- **O que a prova mostrou**: nenhuma página falhou em nenhuma das trocas, só arquivos. O Floci aplica a afinidade por cookie, o `dependsOn` com `SUCCESS` e o volume da tarefa. A cópia em drenagem não recebe pedido novo, nem com o cookie, e por isso a afinidade sozinha não basta. O serviço temporário, a regra e o grupo foram removidos.

### Troca de versão com afinidade e estáticos da versão anterior (#257, 28/12/2026, 12:37)

- **Questão**: o critério é "nenhum pedido falha", e só a troca gradual não o cumpre.
- **Opções**: 1) só o `deploymentId`; perde: ele recarrega a página na navegação seguinte, mas não acha o arquivo que a cópia não tem; 2) a afinidade por cookie no balanceador; perde: 4 falhas no momento em que a cópia antiga sai; 3) a afinidade e, na tarefa nova, os estáticos da versão anterior, copiados por um container inicial da imagem anterior para um volume da própria tarefa; custa: dois containers que rodam e saem antes de o painel subir; 4) os estáticos das versões num bucket; perde: depende da #260, que só existe se o mantenedor decidir seguir depois da #259; 5) azul e verde no balanceador; perde: sai da troca gradual que a issue pede, e a aba antiga continua sem os arquivos quando a versão anterior é desligada.
- **Escolhida**: 3, junto com o `deploymentId`.
- **Por quê**: das testadas (só a troca gradual, com e sem afinidade, e as duas com os estáticos da anterior), é a única que zerou as falhas, sem sair do escopo da issue. As opções 4 e 5 não foram medidas. O Next descreve o mesmo princípio: manter os arquivos das versões na mesma pasta. A imagem continua imutável e a volta usa o mesmo mecanismo, com as duas identificações trocadas.
- **Limite**: vale para a versão imediatamente anterior. Uma aba aberta há duas versões ou mais recarrega na navegação seguinte, pelo `deploymentId`.
- **A refazer antes de construir**: as imagens da prova não tinham o `deploymentId`. Com ele, o identificador do build passa a ser constante, e os arquivos de `static/<build>/` das duas versões ficam com o mesmo nome.
- **Refeita às 12:58, com o `deploymentId`**: ida e volta entre duas imagens de código diferente, o cliente pedindo todos os arquivos JavaScript citados na própria página. **Com afinidade: 0 falhas em 7.501 pedidos.** Sem afinidade: 12 em 7.124, todas na ida, com a página nova pedindo o arquivo novo à cópia antiga.
  - Nenhum arquivo de mesmo nome tem conteúdo diferente entre as duas versões, então as duas cabem na mesma pasta. O identificador do build ficou constante, e os arquivos dele são iguais.
  - A volta usou a imagem anterior como estava, sem novo build.
  - Os copiadores rodaram com o UID 65532, sem root: a imagem precisa ter uma pasta desse usuário declarada como volume (`/assets`).
  - O copiador da versão nova espera o da anterior, para o arquivo da nova prevalecer se um nome coincidir.
- **Roteiro da prova**: [`prova-da-troca-de-versao.md`](./GH-254-levantamento/prova-da-troca-de-versao.md).
- **Fonte**: a prova acima; `self-hosting.md` ("Version Skew" e "Immutable Assets") e `deploymentId.md` do Next 16.4.6; `filesystem.js` do Next, que lista os estáticos uma vez, na partida.

### Achados da primeira análise do Sonar no PR (#254 e #258, 28/12/2026, 12:10)

- **Questão**: o quality gate reprovou o PR #268 por sete achados: a promessa ignorada na instrumentação (que baixou a nota de confiabilidade), a barra invertida no `matcher` do `proxy.ts`, a ordem dos ganchos de um teste, dois de shell e dois `docker:S8431`. A cobertura do código novo ficou em 99,4%.
- **Opções**: 1) corrigir os cinco primeiros na causa e marcar os dois `docker:S8431` como aceitos, pela exceção do ADR 0015; 2) tirar o tag das imagens base; perde: contraria a rule `security` e o Renovate deixa de propor a versão nova.
- **Escolhida**: 1. A função de log do erro passou a não devolver nada, em vez de ganhar um `void` na frente.
- **Por quê**: a exceção é a única do repositório, decidida pelo mantenedor em 11/12/2026, e o comentário é o mesmo das outras imagens.
- **Fonte**: `check-pull-request.sh` no commit `084aca43`; ADR 0015, "Exceção documentada"; rule `ci-quality`.

### A identificação da imagem entra no build do painel (#257, 28/12/2026, 12:43)

- **Questão**: o `deploymentId` precisa ser a identificação da imagem. Ela pode ser lida na partida, como o resto da configuração, ou só no build?
- **Opções**: 1) no build, por um argumento que o `image.sh` preenche com a tag; custa: o `next build` roda de novo a cada tag nova, com a instalação ainda em cache; 2) na partida, com `experimental.runtimeServerDeploymentId`; perde: opção experimental, ligada pelo Next só na hospedagem dele, e as telas pré-montadas continuam com o valor do build.
- **Escolhida**: 1, e o build falha sem o argumento.
- **Por quê**: a tag já identifica o conteúdo e não muda com o ambiente, então a imagem continua uma só para todos. Uma tela pré-montada com identificação diferente da do servidor recarregaria sem parar.
- **Fonte**: `base-server.js:336-346` do Next 16.4.6 (sem a opção, o servidor troca o `NEXT_DEPLOYMENT_ID` da partida pelo do build) e `config.js:731`.

### Nenhum `apply` de Terraform desta worktree (#256 e #257, 28/12/2026, 12:43)

- **Questão**: o state local é um arquivo na pasta de cada env do checkout, ignorado pelo git. Nesta worktree ele não existe, e a outra sessão aplica os mesmos envs.
- **Opções**: 1) aplicar só do checkout principal, com o código na `main`, na conferência final; 2) apontar o state do checkout principal a partir daqui; perde: cada sessão desfaria no Floci o que a outra aplicou; 3) copiar o state; perde: dois states do mesmo recurso.
- **Escolhida**: 1. O que precisar de prova antes usa recurso temporário criado pela AWS CLI e removido em seguida.
- **Por quê**: um recurso tem um dono e um state só.
- **Fonte**: `infra/terraform/README.md`, linhas 45 e 48; `find` dos `terraform.tfstate`, que só existem no checkout principal.

### O teste do `SIGTERM` deixa de correr contra o tempo (#254, 28/12/2026, 12:48)

- **Questão**: na segunda rodada da esteira, 8 de 100 pedidos do teste da imagem caíram com `ECONNRESET` no encerramento. Na primeira rodada e na máquina, o mesmo teste passou.
- **Causa**: o teste mandava o sinal quando o primeiro pedido respondia, e no runner, mais lento, parte dos outros ainda não tinha sido lida. O Next chama o `server.close()`, que espera os pedidos em andamento e fecha a conexão em que nenhum começou.
- **Opções**: 1) abrir os pedidos pela metade, confirmar que o servidor já os leu e só completá-los depois do sinal; 2) repetir o teste ou aceitar alguns erros; perde: esconde uma regressão de verdade; 3) esperar um tempo fixo antes do sinal; perde: continua uma corrida, só que mais rara.
- **Escolhida**: 1.
- **Por quê**: o teste estava errado, e não o painel: cobrava do servidor um pedido que ele não tinha recebido. Na implantação, quem evita esse caso é o balanceador, que para de mandar pedidos à cópia antes do sinal; a prova da troca de versão não perdeu nenhuma página.
- **Fonte**: log do job `E2E` (execução 52326231952); `start-server.js:318-384` do Next 16.4.6; prova da troca de versão, acima.

### Ordem dos merges com o PR da entrada pelo painel (28/12/2026, 13:05)

- **Questão**: os PRs #268 e #269 estão abertos ao mesmo tempo, e o segundo a entrar repete a esteira.
- **Opções**: 1) entra primeiro o #269, a um job de ficar verde, e o #268 faz o rebase; 2) entra primeiro o #268, que ainda precisa de uma rodada inteira.
- **Escolhida**: 1, combinada com a outra sessão.
- **Por quê**: é a ordem que gasta menos rodadas no total.
- **Fonte**: mensagem da outra sessão às 13:04; `gh pr checks` dos dois PRs.

### Os dois modos do painel são dois serviços, e um deles fica com zero cópias (#256, 28/12/2026, 13:05)

- **Questão**: `pnpm nx dev backoffice` e `pnpm nx docker:run backoffice` usam o mesmo endereço, um por vez, e a troca não pode apagar dado. Hoje os módulos `dev-server-ecs` e `service-ecs` dariam o mesmo nome ao serviço e ao log.
- **Opções**: 1) criar um serviço e destruir o outro a cada troca; perde: o Terraform não garante a ordem entre os dois, o nome repetido falha na criação e o log do modo desligado é apagado; 2) os dois serviços sempre existem, com nomes próprios (`backoffice` e `backoffice-dev`), o modo desligado com zero cópias e a regra do balanceador apontando para o grupo do modo ligado; custa: um grupo e uma definição de tarefa parados; 3) dois envs do Terraform; perde: dois donos para a mesma regra do balanceador.
- **Escolhida**: 2.
- **Por quê**: nada é destruído na troca, os logs dos dois modos ficam, e a religação é rápida (11 s na prova, com a imagem já no ECR).
- **Fonte**: prova no Floci às 13:03 com um serviço temporário (ligar o balanceador num serviço que já existe, zerar as cópias e religar); `modules/service-ecs/main.tf` e `modules/dev-server-ecs/main.tf`.

### Quem decide o modo e a versão é o que está no ar (#256 e #257, 28/12/2026, 13:05)

- **Questão**: o `apply` do env roda por vários caminhos (`dev backoffice`, `docker:run backoffice`, `docker:run backoffice-bff`). Nenhum pode trocar o modo sem ser pedido, e a troca de versão precisa saber qual é a anterior.
- **Opções**: 1) um programa lê no ECS o modo ligado, a versão no ar e a anterior a ela, e o comando só diz o que quer mudar; 2) variáveis do Terraform preenchidas à mão; perde: quem esquece a variável troca o modo ou perde a versão anterior; 3) um arquivo local com o estado; perde: diverge do que está no ar e não vale para outro checkout.
- **Escolhida**: 1.
- **Por quê**: uma fonte só, a mesma que o balanceador usa. Sem pedido, o modo e a versão ficam como estão; com o painel ainda fora do ar, o modo é o de desenvolvimento, como hoje.
- **Fonte**: `apps/backend/backoffice-bff/project.json` (`docker:run` chama o mesmo `apply`); `package.json` do painel; o padrão de `data.external` já usado para a tag da imagem.

### Saúde do balanceador por um caminho com o nome do serviço (#256, 28/12/2026, 13:05)

- **Questão**: o painel, o BFF e os workers escutam na 8080 e respondem em `/health`. Um IP reaproveitado passaria por saudável no grupo errado, nos dois sentidos (#262).
- **Opções**: 1) um caminho com o nome do serviço: `/health/backoffice` no painel e `/health/backoffice-bff` no BFF, com o `/health` mantido; 2) portas diferentes; perde: distingue o painel do BFF, mas não o BFF dos workers, que também usam a 8080, nem o painel do Grafana, na 3000; 3) o `/favicon.ico`, como no modo de desenvolvimento; perde: prova o arquivo, e não o servidor, e o BFF não tem um equivalente.
- **Escolhida**: 1. O modo de desenvolvimento continua com o `/favicon.ico`, que não compila tela.
- **Por quê**: só quem é o serviço responde pelo nome dele, qualquer que seja a porta.
- **Fonte**: `cmd/backoffice-bff/router.go:21`; `modules/service-ecs/variables.tf` (porta 8080 por padrão); issue #262.

### Troca de abordagem: o próprio env grava no SSM o modo e a versão que entraram no ar (#256 e #257, 28/12/2026, 13:26)

- **Questão**: a entrada "Quem decide o modo e a versão é o que está no ar" previa um programa que lê o ECS. A leitura mostrou que ela é ambígua durante uma troca e depois de o ECS reverter (`taskDefinition` e `deployments[]` divergem), e que o env já lê o contrato SSM inteiro no `plan`.
- **Opções**: 1) o env grava `backoffice/panel-release/{mode,image-tag,previous-image-tag}` depois que a troca estabiliza, e a aplicação seguinte parte dali; a conta fica num módulo sem recursos, com teste; 2) o programa que lê o ECS; perde: código próprio para interpretar o estado de uma troca; 3) o data source `aws_ecs_service`; perde: falha quando o serviço ainda não existe.
- **Escolhida**: 1.
- **Por quê**: usa o contrato que o repositório já tem (ADR 0004), sem programa novo. A gravação vem depois da espera: uma troca que falha não muda o registro, e a versão anterior continua sendo a última que funcionou.
- **Fonte**: `envs/local/backoffice/main.tf` (`aws_ssm_parameters_by_path`); revisão do desenho feita nesta data.

### O comando só termina com a troca estável, e falha se o ECS reverter (#257, 28/12/2026, 13:26)

- **Questão**: hoje o `apply` volta antes de a troca terminar e dá sucesso mesmo quando a versão nova não sobe.
- **Opções**: 1) esperar no `apply` (`wait_for_steady_state`) e conferir no smoke que a versão no ar é a pedida; 2) só o smoke; perde: o registro da versão seria gravado antes da prova.
- **Escolhida**: 1, só para o painel de produção.
- **Por quê**: sem a espera, o tempo medido da volta seria o do comando, e não o da troca.
- **Fonte**: provider `hashicorp/aws` 6.75.0 do `.terraform.lock.hcl`.

### A imagem de produção só é compilada por quem pede produção (#256, 28/12/2026, 13:26)

- **Questão**: o `dependsOn` do Nx é estático. Se o `apply` do env dependesse da imagem do painel, o `dev backoffice` e o `docker:run backoffice-bff` compilariam a produção a cada vez, e a volta deixaria de ser sem build.
- **Opções**: 1) o push da imagem fica só no `docker:run backoffice`; sem versão registrada, o serviço de produção não é criado; 2) o `apply` depende das duas imagens; perde: minutos de build em todo comando.
- **Escolhida**: 1. A volta roda um alvo próprio, que mantém a imagem do BFF que está no ar.
- **Por quê**: cada comando faz só o que diz, e não existe serviço apontando para uma imagem que nunca foi publicada.
- **Fonte**: `project.json` do env e `package.json` do painel.

### A primeira aplicação do pacote 2 é a do modo de desenvolvimento (#256, 28/12/2026, 13:26)

- **Questão**: hoje o serviço, o log e a família de tarefa `backoffice` são do modo de desenvolvimento, que passa a se chamar `backoffice-dev`. Na mesma aplicação, o Terraform não garante que o nome antigo saia antes de o serviço de produção nascer com ele.
- **Opções**: 1) a primeira aplicação depois do merge é o `dev backoffice`, que só renomeia; a de produção vem em seguida; 2) `depends_on` entre os dois módulos; perde: cada troca de modo adiaria os data sources do módulo e registraria uma definição de tarefa nova sem mudança; 3) outro nome para a produção; perde: o nome do serviço, do log e do alerta deixaria de ser o do projeto.
- **Escolhida**: 1.
- **Por quê**: é uma migração de uma vez só, no único ambiente que existe. O log do modo de desenvolvimento é recriado nessa vez, com o nome novo.
- **Fonte**: `modules/dev-server-ecs/main.tf:60,71,141`; `modules/service-ecs/main.tf:101,108,171`.

### O BFF passa a ser só do balanceador, sem nome no Cloud Map (#256, 28/12/2026, 13:26)

- **Questão**: com as rotas no balanceador, o painel deixa de chamar o BFF, e ninguém mais lê o `backoffice-bff/http/address`.
- **Opções**: 1) tirar o registro no Cloud Map e o parâmetro, e trocar a regra do grupo de segurança para aceitar só o balanceador; 2) manter os dois; perde: um caminho até o BFF sem uso e aberto a todo serviço de container.
- **Escolhida**: 1.
- **Por quê**: privilégio mínimo: só quem precisa alcança o BFF.
- **Fonte**: `git grep` do parâmetro e da saída (só o env `backoffice` e a documentação os citam); `envs/local/platform/main.tf:123`.

### Prova do módulo num root descartável, com state próprio (#256 e #257, 28/12/2026, 13:26)

- **Questão**: a prova anterior usou a API do ECS. Falta saber se o provider atualiza o serviço no lugar (balanceador, afinidade, volume) e se a espera acusa a troca que falha.
- **Opções**: 1) um root descartável no scratchpad, com nomes `poc-*` e state próprio, contra o Floci; 2) descobrir na conferência final; perde: o erro apareceria com o código já na `main`.
- **Escolhida**: 1. Continua valendo que nenhum env do repositório é aplicado a partir desta worktree.
- **Por quê**: prova o módulo de verdade sem tocar o state dos envs.
- **Fonte**: entrada "Nenhum `terraform apply` desta worktree", acima.

### O Collector passa a ler o log do painel (#256, 28/12/2026, 13:26)

- **Questão**: a lista de grupos de log do Collector não tem `/ecs/backoffice`: o log do painel e o alerta da #258 nunca chegariam ao Loki. O prefixo `/ecs/backoffice` também casa com o do BFF.
- **Opções**: 1) um prefixo só, `/ecs/backoffice`, para o painel, o modo de desenvolvimento e o BFF; 2) uma entrada por serviço; perde: a do painel casaria com o grupo do BFF e cada linha dele entraria duas vezes.
- **Escolhida**: 1.
- **Por quê**: cobre os três sem repetir linha; o nome do serviço continua saindo do nome do grupo.
- **Fonte**: `modules/observability-stack/variables.tf:123`; `config/collector.yaml:128`.

### Uma linha de log por pedido atendido pelo painel, com a versão (#257, 28/12/2026, 13:26)

- **Questão**: o critério pede que o log mostre qual versão atendeu, e o servidor do Next não escreve linha nenhuma por pedido.
- **Opções**: 1) os canais de diagnóstico do Node (`http.server.request.start` e `http.server.response.finish`), assinados na partida; 2) uma linha no `proxy.ts`; perde: não vê o status, a página de entrar nem os estáticos; 3) um servidor próprio na frente do Next; perde: sai do servidor oficial do modo standalone; 4) só a versão na linha da partida e nas de erro; perde: não diz quem atendeu o pedido que deu certo.
- **Escolhida**: 1. A saúde fica de fora, e o arquivo estático só entra quando falha.
- **Por quê**: é da biblioteca padrão, vê o status final e a duração, e o 404 de um estático é o sinal de uma troca mal feita. A documentação do Node marca esses canais como não estáveis: a versão do Node é fixada por digest, e o teste da imagem cobre a linha.
- **Fonte**: documentação do Node 24, `diagnostics_channel`, "Built-in Channels".

### Tirar um serviço do Cloud Map sem parar a aplicação no meio (#256, 28/12/2026, 13:44)

- **Questão**: a prova do módulo falhou ao ligar o balanceador num serviço que estava no Cloud Map: o Terraform apagou o nome antes de atualizar o serviço do ECS, e o provider recusou (`ResourceInUse: The service contains registered instances and cannot be deleted`). A aplicação do BFF na `main` faria o mesmo.
- **Opções**: 1) `create_before_destroy` no nome do Cloud Map, que põe a remoção depois da atualização do serviço, e esperar a troca do BFF estabilizar, para a tarefa antiga já ter saído do nome; 2) manter o BFF também no Cloud Map; perde: sobra um nome que ninguém usa e que a regra de rede já não deixa alcançar; 3) `force_destroy` no nome; perde: vale só depois de uma aplicação anterior que o grave no state, e tira do nome tarefas que ainda atendem; 4) um passo à mão antes da aplicação; perde: a troca deixa de ser um comando só.
- **Escolhida**: 1.
- **Por quê**: é a ordem certa (quem usa sai antes do que é usado), vale para qualquer serviço que passe ao balanceador, e o BFF ganha a mesma garantia do painel: o comando falha se a versão nova não sobe.
- **Fonte**: saída da aplicação no root descartável; esquema do provider `hashicorp/aws` 6.75.0 (`aws_service_discovery_service.force_destroy`); `modules/service-ecs/main.tf:204`.

### A #258 fecha com o segundo PR, e não com o #268 (28/12/2026, 13:50)

- **Questão**: o #268 está verde e traz o código da #258, mas o primeiro critério dela (o erro provocado aparece uma vez no Loki, com o `requestId`) depende do painel compilado no ECS e do Collector lendo o log dele, que são da #256.
- **Opções**: 1) tirar o `Closes #258` do #268 e pô-lo no PR do pacote 2; 2) fechar agora e conferir no fim; perde: a issue fica fechada com um critério que ninguém viu funcionar.
- **Escolhida**: 1. A #254 e a #255 fecham com o #268: os critérios delas são provados pelo teste da imagem, pelo e2e contra o servidor standalone e pela saída do build.
- **Por quê**: a rule `scope-confirmation` só dá por concluído o item provado.
- **Fonte**: critérios de aceite da #258, da #254 e da #255; esteira do #268 em `f11d0c8db` (13 checks verdes) e Sonar do PR (notas em A, cobertura nova 99,4%, duplicação 0%, nenhum achado aberto).

### A versão só é registrada depois de responder pela origem pública (#257, 28/12/2026, 13:56)

- **Questão**: na prova com uma imagem que não sobe, nenhum pedido falhou (0 em 8.278), porque as cópias antigas continuaram atendendo, mas a aplicação terminou com sucesso: as tarefas novas caem e renascem, o provider viu por um instante duas em execução e deu a troca por estável. O Floci não desfaz a troca (o serviço ficou em `IN_PROGRESS`), e o registro passaria a apontar para uma versão que nunca atendeu.
- **Opções**: 1) um passo dentro da aplicação, entre a rota e o registro, que pede `/entrar` pela origem do painel até receber 20 respostas seguidas da versão nova, e falha se não receber; 2) o provider `hashicorp/http` com condição sobre a resposta; perde: dependência nova, e um pedido só não prova nada com o balanceador alternando; 3) gravar o registro por script depois do smoke; perde: o registro ganha um segundo dono; 4) confiar só no `wait_for_steady_state`; perde: é o que falhou.
- **Escolhida**: 1, com `terraform_data` e o mesmo script que o smoke usa.
- **Por quê**: prova o que a pessoa vê, e não o que o orquestrador acha; com a falha, o registro continua na versão boa, e aplicar de novo a firma. A espera do provider fica, porque na AWS o ECS desfaz a troca e o comando falha antes.
- **Fonte**: prova no root descartável (`aws ecs describe-services`: `PRIMARY`, `IN_PROGRESS`, 1 de 2 em execução, com a aplicação em `saida 0`); volta à versão boa por uma aplicação nova, em 31 s, sem pedido perdido (0 em 2.686).

### Prova do módulo: o que ficou demonstrado (#256 e #257, 28/12/2026, 13:56)

- **Questão**: o que a prova no root descartável cobre, e o que fica para a conferência na `main`.
- **Opções**: não se aplica; é o registro do resultado.
- **Escolhida**: segue o desenho, com os dois consertos acima.
- **Por quê**: ligar o balanceador e tirar o nome do Cloud Map num serviço existente não o recria; afinidade, volume e copiadores não deixam diferença no plano seguinte; a troca de versão, com duas pessoas com afinidade e duas sem, não perdeu pedido (0 em 3.072), inclusive nos arquivos que só a versão anterior tem. Fica para a `main`: a aba aberta na versão antiga, com o navegador, e a volta à versão anterior pelo comando.
- **Fonte**: saídas das aplicações no Floci 2.7.0 com o provider `hashicorp/aws` 6.75.0, de 13:42 a 13:55.

### A imagem do painel passa a levar um script e um volume (#257, 28/12/2026, 13:59)

- **Questão**: a tarefa precisa juntar os estáticos da versão nova e os da anterior, e quem os tem são as imagens. O teste da imagem proibia qualquer arquivo de `scripts/`.
- **Opções**: 1) um script de Node na própria imagem (`scripts/copy-static.mjs`), rodado pela tarefa com cada uma das duas imagens, e a pasta `/assets` declarada como `VOLUME`, com o dono do processo; 2) uma imagem auxiliar com shell; perde: mais uma imagem para manter e atualizar, e o disco do ECS chegaria com dono root; 3) copiar a partir de um volume persistente entre versões; perde: um dado com vida própria só para isso.
- **Escolhida**: 1. O teste deixa de proibir a pasta inteira e passa a exigir que o único arquivo dela na imagem seja esse; o código-fonte e o `.env` continuam proibidos.
- **Por quê**: a promessa do teste era a imagem não levar arquivo do repositório por descuido, e a lista exata a mantém. O `VOLUME` é o que dá à pasta o dono sem privilégio.
- **Fonte**: `apps/frontend/backoffice/Dockerfile`; `scripts/image.spec.mjs`; teste da imagem com 15 de 16 casos verdes antes do ajuste.

### O plano sobre o state do ambiente no ar, antes do push (#256, 28/12/2026, 14:20)

- **Questão**: a prova do módulo partiu de um state vazio, e o ambiente no ar já tem o serviço e o grupo de log `backoffice`, nomes que passam a ser do painel compilado.
- **Opções**: 1) `terraform plan` sobre uma cópia do state, fora do repositório, com o repositório ECR novo simulado, porque só o env `platform` novo o cria; 2) descobrir na aplicação, com o código já na `main`; perde: uma colisão de nome pararia o ambiente no meio e pediria outro PR.
- **Escolhida**: 1. A cópia foi descartada depois da leitura e nada foi aplicado.
- **Resultado**: no modo de desenvolvimento, 8 a criar, 2 a alterar e 6 a destruir, sem nenhum recurso novo chamado `backoffice`; a role e o target group mudam de endereço pelo `moved`, sem recriar; e o parâmetro `backoffice-bff/http/address` sai sem trava e sem outro consumidor. Pedir produção direto sobre o state atual criaria o serviço `backoffice` na mesma aplicação que remove o antigo: confirma a decisão de aplicar antes o modo de desenvolvimento.
- **Por quê**: a transição acontece uma vez só, neste ambiente, e a ordem a resolve. Amarrar um módulo ao outro no código deixaria um custo permanente para um caso que não volta.
- **Fonte**: saída do `terraform plan` nos dois modos; `envs/local/backoffice/panel.tf` (bloco `moved` e `count` do `panel_production`).

### O script de cópia ganha teste no Vitest, além do da imagem (#257, 28/12/2026, 14:20)

- **Questão**: o Sonar mede `scripts/copy-static.mjs`, e o teste da imagem, que o roda dentro do container, não gera cobertura.
- **Opções**: 1) teste no Vitest com o `node:fs` simulado, e os scripts do painel no conjunto medido; 2) excluir a pasta da medição; perde: esconde código de produção da meta de cobertura.
- **Escolhida**: 1.
- **Por quê**: o teste da imagem prova o resultado, e o do Vitest prova o que o script pede e que uma cópia que falha não aparece no log como feita.
- **Fonte**: `sonar-project.properties` (`sonar.sources` e `sonar.coverage.exclusions`); `vitest.config.mts`; 2 testes verdes.

### Achados da análise do Sonar no PR #271 (#256 e #257, 28/12/2026, 15:09)

- **Questão**: o portão passou, com as notas em A e 98,4% de cobertura nova, e a análise reprovou por seis achados abertos: cinco `shell:S7684` nos nomes `TF_VAR_*` exportados pelo roteiro de volta e um `typescript:S1135`, que leu a palavra "todo" de um comentário em português como tarefa pendente.
- **Opções**: 1) passar os valores ao Terraform por `-var` e reescrever a frase; 2) marcar os achados como falsos; perde: contraria a rule `ci-quality`.
- **Escolhida**: 1. As correções vão no mesmo push do rebase sobre o PR da #266, para gastar uma rodada só.
- **Por quê**: o `-var` deixa à vista, na própria linha do comando, o que a volta pede, sem variável de ambiente sobrando.
- **Fonte**: análise do PR #271 no SonarCloud; `panel-rollback.sh`; `request-log.ts`.

### Testes do e2e que só passam na repetição (#254 e #256, 28/12/2026, 15:09)

- **Questão**: a outra sessão viu seis testes instáveis numa esteira do PR #270, já com o servidor standalone do #268. Dois (foco no diretório e no construtor de formulários) já eram instáveis antes. Os quatro de importar contrato são novos: falham sempre na primeira tentativa, logo depois de escolher o arquivo, e passam na repetição, que liga o trace.
- **O que foi conferido**: a duração do e2e não mudou (9:59 com `next start`, 10:37 e 9:28 com o standalone), e o código da janela não descarta a resposta. A esteira não guarda o contexto do erro nem mostra os instáveis quando o alvo passa.
- **Opções**: 1) reproduzir na conferência da etapa 1, com o painel compilado no Floci e o e2e local contra ele, e corrigir a causa antes de fechar a milestone; 2) segurar o #271 até achar a causa; perde: o painel compilado que a reprodução precisa só vai ao ar com ele; 3) aumentar o tempo do teste; perde: esconde a corrida.
- **Escolhida**: 1. A milestone não fecha sem a causa.
- **Por quê**: o defeito, se for do standalone, já está na `main` desde o #268, e o #271 não o muda.
- **Fonte**: esteiras 52349036332, 51931836242, 52341678055 e 52332732337; `use-contract-import.ts` e `use-contract-reading.ts`.

### Causa dos testes instáveis de importar contrato (#256, 28/12/2026, 15:37)

- **Questão**: a entrada "Testes do e2e que só passam na repetição" deixou a causa para a conferência no Floci. Deu para achá-la antes, com a janela real empacotada numa página local e o Playwright clicando e escolhendo o arquivo na sequência.
- **O que foi medido**: o `CModal` do CoreUI 5.13.1 monta o conteúdo no lugar em que foi escrito e, no passo seguinte, o recria dentro do `body` (`CConditionalPortal`, que guarda o destino num efeito). O arquivo posto no `<input>` da primeira cópia se perde: 17 perdas em 100 aberturas, todas com o arquivo preso num `<input>` já fora da página. A falha não vem do servidor standalone nem do painel compilado.
- **Opções**: 1) o localizador da janela, no apoio do e2e, só aceita a cópia definitiva, que é filha direta do `body`; 2) alterar o CoreUI com um patch do pnpm; ganha: cada janela monta uma vez só; perde: um patch de terceiro para manter, em 19 janelas do painel, fora do escopo da milestone; 3) uma espera fixa no teste; perde: esconde a corrida e volta em máquina lenta.
- **Escolhida**: 1. A montagem em dobro das janelas é relatada ao mantenedor como melhoria.
- **O que ficou de fora**: os dois testes de foco (`access-directory.spec.ts` e `process-form-builder.spec.ts`) pareciam ter a mesma origem, e a medição não confirmou: 0 teclas perdidas em 100, porque o Playwright refaz o foco quando o elemento sai da página. A mudança que os incluía foi desfeita. Eles já eram instáveis antes desta entrega e vão ao mantenedor como achado.
- **Por quê**: a janela dura milissegundos e uma pessoa não a alcança; quem a alcança é o teste. Com o localizador novo foram 0 perdas em 200.
- **Fonte**: `CConditionalPortal.tsx` e `CModal.tsx` do `@coreui/react` 5.13.1; medição de 15:37 com Chromium 1254.

### A troca da definição da tarefa de desenvolvimento trava no Floci (#256, 28/12/2026, 15:37)

- **Questão**: a outra sessão aplicou a `main` às 15:24 e a tarefa nova do painel de desenvolvimento não subiu: a velha seguia no ar, e o `next dev` recusa abrir a mesma pasta duas vezes. O comando terminou como certo, porque a velha respondia.
- **Causa**: o serviço pede mínimo de 0% e máximo de 100%, e o Floci 2.7.0 só para a tarefa velha antes quando as duas publicam a mesma porta do host (`reconcileService`, em `EcsService.java`), o que não acontece aqui.
- **Opções**: 1) recriar o serviço quando a definição muda (`replace_triggered_by`), já que apagar o serviço para as tarefas dele (`deleteService`); 2) parar a tarefa por `aws ecs stop-task` no alvo `dev`; perde: fica fora do Terraform, e quem roda só o `apply` cai no mesmo laço; 3) publicar uma porta fixa no host só para o Floci parar a velha; perde: ocupa porta e depende de um detalhe do emulador.
- **Escolhida**: 1, no módulo `dev-server-ecs`, que só existe no ambiente local.
- **Por quê**: vale para todo caminho que aplica o env e também corrige o falso "deu certo": sem a tarefa velha, o smoke só passa com a nova.
- **Fonte**: mensagem da sessão friday às 15:36; `EcsService.java` do Floci na tag 2.7.0; `infra/terraform/modules/dev-server-ecs/main.tf`.

### O aviso do Next em desenvolvimento sobre o metadado (#255, 28/12/2026, 16:07)

- **Questão**: com o #268 na `main`, o `next dev` acusa em toda tela "Next.js encountered uncached data in generateMetadata()", porque o título do painel passou a sair do ambiente do servidor, lido na hora do pedido. As telas respondem 200, o build passa e a esteira não vê o aviso.
- **Opções**: 1) o componente marcador do guia do Next (`connection()` dentro de um `<Suspense>` no layout), que declara a leitura na hora do pedido como intencional; 2) `'use cache'` no metadado; perde: gravaria na imagem o nome do ambiente em que ela foi construída, o que a #254 e a #255 tiraram; 3) ignorar; perde: um aviso fixo esconde os avisos de verdade.
- **Escolhida**: 1, no próximo PR da milestone, e não no #271.
- **Por quê**: o painel compilado não é afetado. O painel já tem pontos dinâmicos dentro de `<Suspense>` e o aviso apareceu assim mesmo, então a correção só entra provada: o painel de desenvolvimento do Floci sobe montando a worktree, e a tela tem de ficar sem aviso.
- **Fonte**: mensagem da sessão friday às 16:06; `generate-metadata.md` ("With Cache Components") e `dynamic-rendering-validation.js` do Next 16.4.6; `src/app/layout.tsx`.

### De onde sai a conferência final (#256, #257 e #258, 28/12/2026, 17:01)

- **Questão**: o state dos envs mora só no checkout principal, que precisa ir para a `main` nova, e a sessão que conduz a entrega é isolada na worktree dela.
- **Opções**: 1) sair da worktree, atualizar o checkout principal só com avanço direto, aplicar e conferir de lá, e voltar; 2) o mantenedor atualiza a pasta; perde: a entrega espera por ele; 3) aplicar da worktree apontando para o state do checkout principal; perde: a pasta principal fica com código antigo e state novo, e um `apply` feito de lá desfaria a troca.
- **Escolhida**: 1, pelo mantenedor. Alteração local encontrada lá é avisada antes de qualquer mudança.
- **Por quê**: um state só, com o código exato da `main`.
- **Fonte**: resposta do mantenedor em 28/12/2026; entrada "Nenhum `apply` de Terraform desta worktree", acima.

### Três defeitos achados ao aplicar o #271 no ambiente que já existia (#256, 28/12/2026, 17:15 a 17:25)

- **Questão**: a primeira aplicação no checkout principal parou três vezes.
  1. O env `backoffice` lê as imagens do ECR, e o provider dele não tinha o endpoint `ecr`: o pedido `ListImages` saiu para a AWS de verdade, com as credenciais fictícias `test`, e foi recusado (`UnrecognizedClientException`). Nada foi lido nem gravado lá.
  2. Com o repositório do painel sem nenhuma imagem, `image_ids` vem nulo e o plano quebra (`Iteration over null value`). É o caso de todo ambiente novo em que a pessoa começa pelo modo de desenvolvimento.
  3. O nome do BFF no Cloud Map não saiu (`ResourceInUse`): o `create_before_destroy` de um recurso que deixou o código vale pelo que está no state, e o state desta máquina é anterior a ele.
- **Opções**: a) corrigir um defeito por vez, com um PR para cada; b) contornar na execução, terminar a conferência com o código da `main` e juntar tudo num PR só.
- **Escolhida**: b. Contornos: `AWS_ENDPOINT_URL` apontando para o Floci cobre o serviço sem endpoint; a imagem do painel foi enviada antes; o nome do BFF sai do state (`terraform state rm`, com cópia do state antes), a aplicação normal atualiza o serviço e o nome é apagado no Floci em seguida.
- **Por quê**: os dois primeiros são defeitos do código e ganham correção na causa; o terceiro é uma migração única, porque só este ambiente existia antes do #271. A rule `local-ci-first` manda corrigir numa rodada só.
- **Fonte**: saída do `terraform plan` e do `apply` às 17:15, 17:16 e 17:20; `providers.tf` do env; guia "Custom Service Endpoints" do provider da AWS.

### O tempo real multiplica as partidas a frio e derruba o próprio canal (#256, 28/12/2026, 17:30 a 18:25)

- **Questão**: a jornada pelo painel compilado não terminava. Com a máquina calma (carga 3), o passo da execução levava a carga a 75 e a 107, e a tela recebia `502` e `500`. O critério da #256 pede o tempo real "sem atraso nem corte".
- **O que foi medido**: em 45 minutos, o Floci criou 223 containers de função e só 118 terminaram a partida. A partida mais rápida foi de 4,6 s (`run`) a 7 s (`board`). O BFF consulta `/changes` a cada 2 s e desiste em 1,5 s; a consulta abandonada não para a função, e a seguinte abre outra instância. Cinco falhas, 10 s, encerram o canal; o navegador reconecta em 3 s (12 conexões num minuto) e o ciclo recomeça. Os `500` são o prazo de 5 s da consulta de permissões ao `access`, estourado pela mesma carga. O Floci guarda 4 instâncias ociosas por função, destrói as outras e também a que passa de 10 s para partir.
- **É regressão do #271?** Não: o prazo e o ciclo são da entrega do tempo real (ADR 0045). A tela compilada só expõe mais, porque pede tudo de uma vez.
- **Opções**: 1) espera crescente no núcleo do BFF para o dono que falhou, sem mudar o prazo da consulta nem o ciclo dos outros donos; perde: um dono que volta é percebido até 16 s depois, e um dono fora do ar encerra o canal em cerca de 40 s, e não em 10 s; 2) aumentar o prazo da consulta para cobrir a partida; perde: um dono lento atrasa os avisos de todos, o que o ADR 0045 evitou de propósito; 3) subir o teto de instâncias quentes e o prazo de partida no Floci; perde: memória (perto de 200 MB por instância, numa máquina com 3,5 GB livres) e deixa o defeito para a AWS; 4) só relatar, por ser anterior; perde: o critério "sem corte" fica sem prova.
- **Escolhida**: 1. A #256 reabre com este defeito e os dois da aplicação (endpoint do ECR e lista nula de imagens).
- **Por quê**: ataca a causa, vale também na AWS (partida a frio de Java passa de 1,5 s) e é a prática para falha transitória: retentativa com espera crescente. A mudança cabe em `watch.go`, com teste.
- **Fonte**: log do Floci e do BFF de 17:15 a 18:00; `internal/core/watch.go`, `cmd/backoffice-bff/main.go` e `realtime_stream.go`; `EmulatorConfig.java` do Floci 2.7.0; ADR 0045.

### Como validar a jornada sem esconder as falhas (#256, 28/12/2026, 17:35 a 18:20)

- **Questão**: o roteiro de uso repetia o pedido no `502` e aquecia as funções em paralelo, o que gerava os próprios `502`.
- **Opções**: 1) aquecer em série, inclusive o caminho assíncrono, com um processo descartável, e contar cada `502` e cada recarga no relato; 2) continuar com o aquecimento em paralelo; perde: esconde o defeito; 3) isolar a rede do navegador, porque o Chrome derruba pedidos (`ERR_NETWORK_CHANGED`) quando o host ganha uma interface, e cada container cria uma; perde: o sistema não permite sem privilégio, e a trava não será contornada.
- **Escolhida**: 1.
- **Por quê**: o relato precisa mostrar o que uma pessoa veria.
- **Fonte**: `uso1.log` a `uso13.log`; revisão externa do caminho às 17:55.

### As funções ficam quentes por uma hora no Floci (#256, 28/12/2026, 18:12)

- **Decisão do mantenedor**: "meu deus quantos containers no ar, configurar o floci para manter as lambdas no ar mais tempo para evitar isso".
- **O que foi medido**: 40 containers de função no ar, 4,4 GB, de 22 funções. Na rodada das 18:05, já com o BFF corrigido, `access` e `board` abriram 36 instâncias cada em cerca de 4 minutos, e 26 partidas passaram de 10 s. O tempo ocioso sozinho não evitaria isso: o Floci destrói a instância que não termina a partida no prazo (`warmPool.destroyHandle`), e o pedido seguinte parte do zero.
- **Opções**: 1) tempo ocioso de 3600 s, prazo de partida de 60 s e teto de 40 instâncias ociosas no total; perde: até uns 4,4 GB ocupados enquanto o ambiente está no ar; 2) só o tempo ocioso; perde: a multiplicação das partidas continua com a máquina ocupada; 3) nunca parar as ociosas (tempo 0); perde: sem limite de tempo, a memória só volta ao parar o ambiente; 4) sem o teto total; perde: memória que a máquina não tem (a validação pesada pede 3,5 GB livres).
- **Escolhida**: 1.
- **Por quê**: cumpre o pedido e ataca a causa da multiplicação; o teto dá um limite conhecido à memória. As três variáveis têm nome curto para mudar por máquina, como as vizinhas do compose.
- **Fonte**: `docker stats` às 18:13; `EmulatorConfig.java`, `WarmPool.java` e `LambdaExecutorService.java` do Floci 2.7.0; logs da rodada das 18:05.
- **Resultado medido (18:21, tudo já aquecido)**: 16 partidas e nenhuma perdida, contra 82 e 26 na rodada das 18:05. A jornada ainda para na execução: os 7 erros que os serviços registraram são o mesmo, "o access não respondeu com as permissões da pessoa", com o prazo de 5 s estourado. A configuração reduziu a multiplicação e não resolveu a dependência do `access`.
- **Completada às 18:35 com o teto de 8 por função**: a rodada das 18:21 abriu 8 cópias do `access` e 8 do `board` e terminou com 4 de cada. O Floci só devolve a instância ao grupo enquanto há menos de 4 ociosas (`WarmPool.release`), e a rajada seguinte partia do zero. O limite total de 40 continua.
- **Teto total de 40 para 32 (18:43)**: com 42 funções no ar (5,7 GB) sobraram 3,0 GB, e o `heavy-run` só começa com 3,5. A validação esperou seis minutos sem começar. Opções: manter 40 e parar o Floci antes de cada validação, o que impede a conferência pelo navegador; baixar o mínimo do `heavy-run`, proibido pela rule `agent-orchestration`; ou baixar o teto. Escolhido o teto de 32.
- **Configuração final (19:06): 8 por função e 40 no total**, depois de medir as três combinações:

| Por função | Total | Rodada        | Partidas      | Descartes pelo teto | Memória das funções | Jornada                                       |
| ---------- | ----- | ------------- | ------------- | ------------------- | ------------------- | --------------------------------------------- |
| 4          | 40    | 18:21 e 19:03 | 16 em 2 min   | 0                   | 3,7 GB              | todo quinto pedido simultâneo falha           |
| 8          | 40    | 18:33         | 24 em 3 min   | 16                  | 5,7 GB              | passou até a execução, a tarefa e o anexo     |
| 8          | 32    | 18:44         | 126 em 10 min | 69                  | não medida          | passou, com o editor sujeito a partida a frio |

- **Por quê**: com 4 por função, o Floci destrói a quinta instância ao fim de cada pedido. Às 19:03, com a máquina calma, o `access` partiu uma vez a cada 11 s, e um de cinco pedidos falhou em oito rodadas seguidas. Com 32 no total, o conjunto em uso não cabe, e até as varreduras de cada minuto partem do zero. O preço da escolha é a memória: com o ambiente cheio, a validação pesada pode esperar até ele ser parado, como a rule `local-ci-first` já pede.
- **O que nenhuma configuração resolve**: uma instância de Lambda atende um pedido por vez, e toda tela multiplica o `access`. A saída definitiva é o `access` no ECS, em entrega própria.
- **Jornada da #256 provada pelo painel compilado (28/12/2026, das 18:33 às 19:05)**: sem sessão vai a `/entrar`; entrada; quadro com tempo real entre abas (de 0,4 a 1,3 s); execução, tarefa e anexo com envio e download do mesmo arquivo (duas rodadas); editor com os blocos; oito telas e a gestão de acesso; saída sem cookie de sessão. As três últimas em um roteiro separado, sobre o espaço criado na rodada anterior.
- **Ligar o TLS do Floci para a prova da #259 quebra a entrada**: o emissor do Cognito passa a se anunciar em `https`, o BFF recusa a diferença e `/auth/session` responde 502. O TLS foi desligado às 18:18; a prova da #259 precisa de outro caminho.

### A jornada aquece também a simultaneidade (#256, 28/12/2026, 18:35)

- **Questão**: a jornada aquecia uma cópia por função, em série. A tela do card pede até 8 ao mesmo tempo, e a conferência media a partida das outras 7.
- **Opções**: 1) depois do aquecimento em série, uma rajada de 8 leituras simultâneas por serviço, com as falhas dela contadas no log; 2) repetir a jornada até passar; perde: esconde a falha; 3) aumentar o prazo de 5 s da consulta ao `access`; perde: muda o produto por causa do ambiente local.
- **Escolhida**: 1.
- **Por quê**: o critério da #256 é o uso pelo painel compilado. A partida a frio é um limite conhecido do ambiente local, registrado aqui, e a falha fora do aquecimento continua reprovando.
- **Fonte**: `WarmPool.java` do Floci 2.7.0; log da rodada das 18:21.
- **Troca de abordagem (18:33)**: a rajada de 8 de uma vez provocou 15 partidas do `run` e 15 do `task`, levou a carga a 55 e reprovou a própria jornada. O aquecimento passou a subir em degraus (2, 4 e 8 no `access` e no `board`; 2 e 4 no `run` e no `task`), e o degrau seguinte só começa quando o anterior responde sem falha.

### O `access` vai para o ECS depois desta entrega (28/12/2026, 18:30)

- **Decisão do mantenedor**: "Depois desta entrega", em resposta à pergunta dele mesmo ("acredito que o access deve se tornar um task ecs e não lambda, faz sentido?").
- **Complemento do mantenedor (18:36)**: "com milestone e issues proprias". A milestone e as issues são abertas quando a 33 não tiver mais issue aberta (rule `github-tracking`), com o escopo confirmado antes (rule `scope-confirmation`).
- **Opções**: 1) agora, só o `access`, com issue e ADR nesta milestone (era a recomendação); 2) agora, `access` e `board`; 3) depois desta entrega.
- **Escolhida**: 3.
- **O que fica valendo**: a mudança faz sentido e não entra na milestone 33. A prova da #256 segue com o `access` na Lambda e com o prazo de 5 s da consulta. O que a mudança pede quando for feita: a API no módulo `service-ecs`, com o Terraform como dono (ADR 0004); o endereço no mesmo parâmetro do SSM; novo deploy de quem o consulta; o `access-consumer` continua na Lambda.
- **Fonte**: resposta do mantenedor; ADR 0033 (consulta a cada comando); `apps/backend/access/build.gradle` (`-Pruntime=container`).

### A volta serve de segunda troca, com o `access` aquecido (#257, 28/12/2026, 19:19)

- **Questão**: a primeira troca sob navegação teve 18 respostas 502 em `/auth/session`, e o critério da #257 é nenhum pedido com falha.
- **Opções**: 1) repetir a troca com o `access` aquecido, usando a própria volta de versão, que também precisa do tempo medido; 2) aceitar o resultado, porque as falhas não vêm do painel; perde: o critério fica sem prova; 3) subir o prazo do BFF; perde: esconde a partida a frio e prende o navegador por mais tempo.
- **Escolhida**: 1.
- **Por quê**: o log do BFF mostra que a recusa veio do `access` (500 em `/me` e prazo vencido) e começou antes do `apply`. Na segunda troca, as 6.765 respostas foram 200.
- **Fonte**: `GH-254-levantamento/conferencia-da-etapa-1.md`; log do `backoffice-bff` das 19:15 às 19:17.

### O alerta é conferido sem ler a senha do Grafana (#258, 28/12/2026, 19:28)

- **Questão**: a tela de alertas do Grafana pede a senha, que é um segredo do ambiente.
- **Opções**: 1) medidas e log do próprio Grafana, que dizem quantos alertas estão ativos e qual regra enviou; 2) ler o segredo para entrar na tela; perde: expõe a senha na sessão, o que a proteção da máquina recusou.
- **Escolhida**: 1.
- **Por quê**: prova o disparo sem tocar no segredo. O que fica sem ver é a tela do alerta.
- **Fonte**: `grafana_alerting_alerts` e a linha `rule_uid=erro-servidor-painel ... Sending alerts` do log.

### O marcador no layout raiz não cala o aviso do Next (#255, 28/12/2026, 19:32 a 19:39)

- **Questão**: a correção escolhida às 16:07 (o componente marcador no layout raiz) foi posta à prova no painel de desenvolvimento do Floci, e o aviso continuou em todas as rotas visitadas.
- **O que foi tentado, sem efeito**: o marcador na página `/perfil`; o marcador num `template.tsx` do grupo; `instant = false` no layout raiz, com a prova de que o servidor lia o arquivo alterado.
- **Opções**: 1) isolar a causa com três conferências (a mesma opção numa página só; a página aparece no HTML do servidor?; uma rota de teste fora do grupo) e só então corrigir ou retirar; 2) seguir trocando o marcador de lugar; perde: já falhou quatro vezes sem dizer a causa; 3) deixar o marcador assim mesmo; perde: código sem efeito provado.
- **Escolhida**: 1. O marcador não entra no PR enquanto não houver prova.
- **Por quê**: o aviso é só de desenvolvimento e nenhum critério da #256 à #258 depende dele, então a investigação fica limitada a essas três conferências.
- **Fonte**: log do `next dev` no Floci; `dynamic-rendering-validation.js` do Next 16.4.6.

### O marcador sai da entrega, e o aviso do Next fica como pendência (#255, 28/12/2026, 19:43)

- **Questão**: o que fazer com o aviso "uncached data in generateMetadata()", que aparece só no modo de desenvolvimento.
- **O que as conferências mostraram**: nas 16 telas do painel, a página não está no HTML que o servidor monta, porque a barreira de sessão só a desenha no navegador; um marcador dentro dela nunca é visto. Fora do grupo, uma rota de teste com o marcador na própria página não gerou o aviso (faltou a mesma rota sem o marcador, para comparar). O marcador ao lado da barreira, no layout do grupo, e num `template.tsx` das telas de entrada também não teve efeito. `instant = false` numa página cala o aviso daquela página.
- **Opções**: 1) retirar o marcador e deixar o aviso relatado ao mantenedor; 2) `instant = false` em cada tela; perde: desliga a conferência de navegação do Next em vez de declarar a intenção, e esconde os avisos de verdade; 3) título fixo no código; perde: desfaz o nome do painel vindo do ambiente, que a #255 entregou; 4) tirar a barreira de sessão do caminho da montagem no servidor; perde: muda a entrada do painel, fora do escopo desta entrega.
- **Escolhida**: 1.
- **Por quê**: código sem efeito provado não entra. O painel compilado não é afetado, e a correção de verdade (a opção 4) é uma decisão de arquitetura, do mantenedor.
- **Fonte**: log do `next dev` no Floci, com a mensagem inteira de cada rota; `instant.md` e `generate-metadata.md` do Next 16.4.6; `src/app/providers.tsx`.

### A prova do CloudFront entra no mesmo pacote da #256 (#256 e #259, 28/12/2026, 19:46)

- **Questão**: a branch já tem as correções da #256, provadas no Floci, e falta a prova da #259.
- **Opções**: 1) fazer a prova agora e enviar um PR só, com `Closes #256` e `Closes #259`; 2) enviar a #256 já e a #259 depois; perde: duas esteiras completas para um pacote pequeno.
- **Escolhida**: 1.
- **Por quê**: a rule `local-ci-first` pede um PR por pacote, e a prova usa o mesmo ambiente que está no ar.
- **Fonte**: `.agents/rules/local-ci-first.md`, "Código primeiro, verificação uma vez no fim".

### Como o navegador chega por HTTPS à distribuição de prova (#259, 28/12/2026, 19:47)

- **Questão**: os cookies `__Host-` só valem em HTTPS. O HTTPS da distribuição pede `FLOCI_TLS_ENABLED=true`, e essa opção troca o endereço base do Floci para `https`. Com ele muda o emissor do Cognito, e o BFF recusa a entrada (502 em `/auth/session`).
- **Opções**: 1) duas rodadas: a jornada com um terminador TLS dentro do próprio roteiro de teste, que abre e fecha com ele e entrega à distribuição em HTTP; e, à parte, uma rodada curta com o TLS do Floci ligado, só para o certificado, o nome e as telas sem sessão; 2) TLS do Floci ligado e o emissor trocado no BFF e em todos os serviços; perde: muda a configuração de oito projetos por causa de uma prova; 3) opção do navegador que trata HTTP como seguro; perde: não passa por HTTPS em momento nenhum.
- **Escolhida**: 1.
- **Por quê**: cobre a jornada inteira atrás do CloudFront sem mexer na entrada, e o HTTPS da própria distribuição ainda é provado. O terminador é parte do teste, o que a rule `floci-only` permite.
- **O que a prova não vai mostrar**: a jornada com sessão e o HTTPS do Floci ao mesmo tempo.
- **Fonte**: `effectiveBaseUrl()` em `EmulatorConfig.java` e `tls.md` do Floci 2.7.0; `.agents/rules/floci-only.md`, "Servidor e cliente".

### O teto de instâncias quentes disputa memória com as validações (#256 e #259, 28/12/2026, 19:50 a 20:20)

- **Questão**: com as 40 instâncias quentes, sobraram de 1,6 a 2,6 GB na máquina de 14 GB, e o `heavy-run` só começa com 3,5 GB livres. Duas rodadas ficaram paradas na espera.
- **Opções**: 1) manter o teto e, quando faltar memória, parar as instâncias ociosas além de duas por função, que o Floci descarta e repõe sozinho; 2) baixar o teto; perde: com 32 no total, o Floci já descartava instâncias em uso o tempo todo; 3) baixar o limite do `heavy-run`; perde: tira a proteção da máquina, o que a rule `agent-orchestration` proíbe.
- **Escolhida**: 1.
- **Por quê**: o teto vale só enquanto o ambiente está em uso. Nas validações ele fica parado, como a rule `local-ci-first` já manda.
- **Fonte**: `free -m` e log do `heavy-run`; `WarmPool.java` do Floci 2.7.0 (a instância morta é descartada na retirada).

### A recomendação para a etapa 2 (#259, 28/12/2026, 20:28)

- **Questão**: seguir com a #260 (arquivos estáticos no S3) e a #261 (CloudFront na frente do painel) ou parar aqui. A decisão é do mantenedor.
- **Opções**: 1) seguir, com os limites escritos nos critérios das duas issues; 2) parar e deixar as duas para quando existir conta na AWS; perde: o painel chega à AWS sem a borda definida nem ensaiada.
- **Recomendada**: 1.
- **Por quê**: a condição do plano era a prova passar, e a jornada inteira passou. O custo é conhecido: o endereço e o emissor mudam num parâmetro, e os serviços são implantados de novo. O ganho aqui é ter a borda em código e ensaiada; velocidade e cache só aparecem na AWS.
- **Fonte**: `GH-254-levantamento/prova-do-cloudfront-local.md`.

### Seguir com a etapa 2 (#259, 28/12/2026, 21:19)

- **Decisão do mantenedor**: "Seguir com as duas (Recomendado)", em resposta à recomendação da #259.
- **Opções**: 1) seguir com a #260 e a #261; 2) só a #260; 3) parar e fechar a milestone.
- **Escolhida**: 1.
- **O que fica valendo**: os limites da prova do CloudFront entram nos critérios das duas issues. O primeiro risco a provar é o login em HTTPS do Floci, porque a #261 depende dele.
- **Fonte**: resposta do mantenedor; `GH-254-levantamento/prova-do-cloudfront-local.md`.

### As duas issues saem num pacote só (#260 e #261, 28/12/2026, 21:19)

- **Questão**: um PR por issue ou um PR para as duas.
- **Opções**: 1) um PR com as duas; 2) dois PRs; perde: duas esteiras, e a #260 sozinha põe na `main` um bucket que ninguém lê.
- **Escolhida**: 1.
- **Por quê**: a rule `local-ci-first` pede um PR por pacote, e só com a #261 os arquivos do bucket passam a ser usados.
- **Fonte**: `.agents/rules/local-ci-first.md`.

### Quem termina o HTTPS da borda no Floci (#261, 28/12/2026, 21:28)

- **Questão**: o navegador precisa de HTTPS no nome da distribuição, e o CloudFront do Floci só o oferece com o TLS ligado no Floci inteiro.
- **Opções**: 1) `FLOCI_TLS_ENABLED=true`; perde: o emissor do Cognito passa a `https`, e o `access` guarda cada pessoa em `IDENTITY#<emissor>#<sub>`. As pessoas do ambiente perderiam os espaços, e o `destroy` da borda não desfaria isso; 2) o balanceador termina o HTTPS no nome da distribuição e entrega ao CloudFront em `127.0.0.1:4566`; perde: um passo que não existe na AWS, marcado como contorno do Floci e isolado no env local.
- **Escolhida**: 2, a provar antes do resto do código.
- **Por quê**: o emissor, os serviços e os dados não mudam, e o `destroy` da borda desfaz tudo.
- **Fonte**: `EmulatorConfig.effectiveBaseUrl` e `ElbV2TargetResolver` do Floci 2.7.0; `AccessTable.java:66`; leitura das chaves da tabela do `access`.

### Nomes fixos na borda (#261, 28/12/2026, 21:28)

- **Questão**: como chamar a distribuição e a origem, se os dois nomes gerados mudam a cada criação.
- **Opções**: 1) nomes fixos: alias `backoffice.cloudfront.localhost.floci.io` e origem num nome fixo de `localhost.floci.io`; 2) nomes gerados, lidos do SSM; perde: a liberação da origem no compose é por nome exato, e pediria recriar o Floci depois de criar o balanceador.
- **Escolhida**: 1.
- **Por quê**: o ADR 0009 já manda usar um domínio conhecido em L1, e nunca o gerado.
- **Fonte**: `CloudFrontService.findByHost`, `ElbV2Service` (sufixo aleatório) e `allowedPrivateOriginHosts` do Floci 2.7.0; ADR 0009, "Ciclos e como evitá-los".

### O nome da borda passa a `backoffice.localhost` (#261, 28/12/2026, 21:39)

- **Questão**: qual nome fixo o navegador usa, revendo o alias da entrada "Nomes fixos na borda".
- **Opções**: 1) `backoffice.localhost`; ganha: todo nome em `.localhost` é a própria máquina, sem consultar DNS; perde: a máquina o resolve também em `::1`, onde a porta não está publicada, e o cliente precisa tentar o IPv4 em seguida; 2) `backoffice.cloudfront.localhost.floci.io`; perde: depende do DNS público de um terceiro para abrir o painel local.
- **Escolhida**: 1. O endereço é `https://backoffice.localhost:3000`, publicado por L1 em `backoffice/edge/{domain-name,base-url}`.
- **Por quê**: o painel não pode deixar de abrir porque a rede caiu. A origem continua num nome de `localhost.floci.io`, que só o Floci usa, dentro do container.
- **Fonte**: `getent ahosts backoffice.localhost` (`::1` e `127.0.0.1`); `curl` e `fetch` do Node responderam 200 pelo nome.

### Um certificado só, com os dois nomes (#261, 28/12/2026, 21:39)

- **Questão**: como o balanceador apresenta um certificado válido para o nome da borda.
- **Opções**: 1) o certificado de L1 passa a cobrir `localhost` e o nome da borda; perde: é emitido de novo uma vez, e quem o tinha aceitado no navegador aceita outra vez; 2) um certificado próprio da borda, anexado ao listener por SNI; perde: L5 mexe no listener de L1.
- **Escolhida**: 1.
- **Por quê**: o nome já é conhecido em L1, e o certificado continua com um dono só. O ARN no ACM não muda, então nenhum listener é recriado.
- **Fonte**: plano do env `platform` (`aws_acm_certificate.alb` atualizado no lugar).

### A borda tem um listener só dela no balanceador (#261, 28/12/2026, 21:39)

- **Questão**: como o balanceador só atende o painel quando o pedido vem do CloudFront.
- **Opções**: 1) um listener novo, usado só pela distribuição, que recusa com 403 o que não traz o cabeçalho secreto, e, no listener do painel, uma regra que recusa o acesso direto; 2) exigir o cabeçalho nas regras do painel e do BFF que já existem; perde: L4 passa a depender de um segredo de L5, e a dependência só aponta para baixo.
- **Escolhida**: 1.
- **Por quê**: as regras de L4 ficam como estão, e o `destroy` da borda devolve o endereço direto sem aplicar outra camada. L5 lê de L4, pelo SSM, os destinos do BFF e do painel e os caminhos do BFF.
- **Fonte**: ADR 0009 (sentido das dependências); `modules/service-route` e `modules/alb`.

### Quem lê o bucket dos arquivos estáticos (#260, 28/12/2026, 21:39)

- **Questão**: a política do bucket precisa liberar a distribuição, que nasce depois dele.
- **Opções**: 1) liberar o serviço do CloudFront só para as distribuições da própria conta; 2) liberar uma distribuição pelo ARN; perde: L2 passaria a ler L5, um ciclo; 3) a borda grava a política; perde: um recurso com dois donos.
- **Escolhida**: 1.
- **Por quê**: não há ciclo nem segundo dono, e fora da conta ninguém lê.
- **O que fica valendo**: a regra da rule `security` (permissão na role do serviço) não cobre este caso, porque quem lê é o serviço da AWS, sem role.
- **Fonte**: ADR 0004 e ADR 0009; `modules/s3-bucket`.

### Prazo dos arquivos que saíram da versão no ar (#260, 28/12/2026, 21:39)

- **Questão**: por quanto tempo o arquivo de uma versão anterior continua no bucket.
- **Opções**: 1) 30 dias desde que saiu da versão no ar, por etiqueta e regra do próprio S3; 2) apagar na publicação seguinte; perde: a aba aberta na versão antiga pede um arquivo que não existe mais; 3) um roteiro que apaga por data; perde: mais um código que apaga, no lugar de uma regra do serviço.
- **Escolhida**: 1.
- **Por quê**: o módulo já tem a expiração por etiqueta, usada nos anexos, e 30 dias é o prazo que ele já usa para a versão substituída de um objeto.
- **Fonte**: `modules/s3-bucket` (`expiring_tag`, `noncurrent_version_retention_days`).

### Registro de acesso da distribuição (#261, 28/12/2026, 21:39)

- **Questão**: a distribuição registra os pedidos ou basta o registro do balanceador.
- **Opções**: 1) registro próprio, num bucket próprio; perde: o registro padrão do CloudFront grava por ACL, e esse bucket precisa aceitá-la; 2) só o do balanceador; perde: o arquivo servido pelo S3 e o erro da própria borda não aparecem em lugar nenhum.
- **Escolhida**: 1, com `BucketOwnerPreferred` só nesse bucket.
- **Por quê**: a rule `observability-delivery` pede que se veja o que a borda atendeu e recusou.
- **O que fica valendo**: a documentação do CloudFront do Floci não fala do registro. Se ele não gravar aqui, isso entra na lista do que só a AWS prova.
- **Fonte**: documentação do CloudFront do Floci 2.7.0; ADR 0014.

### A borda provada de ponta a ponta, antes do resto do código (#261, 28/12/2026, 22:05)

- **Questão**: a entrada "Quem termina o HTTPS da borda no Floci" pedia a prova antes de seguir.
- **Resultado**: com o módulo e o env aplicados, o login, as telas do espaço, os comandos e a saída passaram pela borda (6 de 6 passos), e o tempo real ficou 75 s aberto, com 5 batimentos e maior silêncio de 15.012 ms. O endereço direto responde 403, o listener da origem recusa o pedido sem o cabeçalho e com o cabeçalho errado, o plano repetido não muda nada e o `destroy` (21 recursos) devolve o endereço direto.
- **Escolhida**: seguir com o desenho.
- **O que só a AWS prova**: o HTTPS até a origem, o registro de acesso da distribuição (o bucket dele ficou vazio), a compressão dos arquivos do S3 (saem sem ela no Floci) e a recusa da leitura direta do bucket.
- **Fonte**: aplicação dos envs `platform`, `data`, `backoffice` e `edge` a partir da branch, em 28/12/2026; roteiro da jornada no navegador; `infra/terraform/envs/local/edge/scripts/smoke.sh`.

### Como publicar os arquivos estáticos (#260, 28/12/2026, 22:02)

- **Questão**: de onde saem os arquivos, com que ferramenta e em que momento.
- **Opções**: 1) um roteiro em Node que tira os arquivos da imagem publicada e usa o AWS CLI, em dois passos, enviar antes da troca e aposentar depois; 2) o mesmo com o SDK da AWS para JavaScript; ganha: menos processos; perde: é biblioteca nova no catálogo, que pede a escolha do mantenedor; 3) enviar a pasta do build; perde: ela pode não ser a da versão publicada, e a volta à anterior não teria de onde tirar os arquivos.
- **Escolhida**: 1.
- **Por quê**: o AWS CLI já é usado pelos roteiros do repositório, e a imagem é a única fonte igual na publicação e na volta. A primeira publicação enviou 60 arquivos em 16 s, e a repetição, nenhum.
- **O que fica valendo**: só se aposenta em nome da versão que está no ar, conferida no SSM, e a publicação para se faltar algum arquivo no bucket depois do envio.
- **Fonte**: `pnpm-workspace.yaml` (sem `@aws-sdk/*`); `tools/container/image.sh`; saída de `publish-static.mjs`.

### Como saber o que já foi aposentado (#260, 28/12/2026, 22:00)

- **Questão**: a expiração do S3 filtra por etiqueta, e a listagem do bucket não mostra etiquetas.
- **Opções**: 1) o objeto aposentado vai também para a classe de acesso infrequente, que a listagem mostra; perde: a AWS cobra no mínimo 30 dias nessa classe, o mesmo prazo da expiração; 2) ler a etiqueta de cada objeto; perde: uma chamada de cerca de 0,8 s por arquivo, em toda publicação; 3) um arquivo de controle no bucket; perde: mais um estado, que pode divergir do bucket.
- **Escolhida**: 1.
- **Por quê**: uma listagem basta, e o estado é o do próprio objeto. Copiar o objeto sobre ele mesmo também recomeça a idade dele, e o prazo conta da saída do ar.
- **Fonte**: prova no Floci com `copy-object`, `list-objects-v2` e `get-object-tagging`; tempo medido de 0,85 s por chamada.

### Quando o arquivo de nome fixo mudou (#260, 28/12/2026, 22:02)

- **Questão**: o `favicon.ico` troca de conteúdo sem trocar de nome.
- **Opções**: 1) guardar a SHA-256 nos metadados do objeto e comparar; 2) o ETag do S3; perde: é MD5, e pede calcular MD5 no roteiro; 3) a soma que o próprio S3 calcula; perde: o Floci não a devolve.
- **Escolhida**: 1, só para os arquivos fora de `_next/static`. O cache deles é de 5 minutos no navegador, e a publicação limpa na borda só os que mudaram.
- **Por quê**: o nome dos arquivos de `_next/static` já diz o conteúdo, e limpar `/*` jogaria fora um cache que não vence.
- **Fonte**: `head-object --checksum-mode ENABLED` no Floci sem a soma; `static-release.mjs`.

### O modo de desenvolvimento com a borda no ar (#261, 28/12/2026, 22:09)

- **Questão**: a borda encaminha ao painel compilado, e `pnpm nx dev backoffice` o desliga.
- **Opções**: 1) recusar na entrada, dizendo como remover a borda; 2) remover a borda sozinho; perde: apaga recursos sem a pessoa pedir; 3) a borda seguir o modo ligado; perde: a distribuição não serve ao desenvolvimento, cujos arquivos mudam a cada edição.
- **Escolhida**: 1.
- **Por quê**: a recusa sai em segundos e antes de qualquer mudança. Sem ela, a aplicação esperaria 5 minutos por uma tela que não responderia.
- **Fonte**: `scripts/refuse-development.sh`; `wait-for-panel.sh` (prazo de 300 s).

### Por qual endereço as conferências pedem o painel (#261, 28/12/2026, 22:09)

- **Questão**: com a borda no ar, `https://localhost:3000` responde 403, e os smokes e o e2e local o usavam.
- **Opções**: 1) usar o nome da borda, que responde com ela ou sem ela; 2) descobrir a cada vez se a borda está no ar; perde: um desvio em cada roteiro.
- **Escolhida**: 1, nos smokes do painel e do BFF, na espera da aplicação e no e2e local.
- **Fonte**: conferência dos dois casos em 28/12/2026 (200 pelo nome com a borda e depois do `destroy`).

### Em qual origem o BFF confia (#261, 28/12/2026, 22:22)

- **Questão**: a #261 pede o endereço de entrada, o retorno do login e a saída do Cognito apontados para a borda. O BFF ainda recebia a origem direta (`backoffice/panel/base-url`) nos dois ambientes de execução.
- **Opções**: 1) o BFF lê `backoffice/edge/base-url` no container e na Lambda; perde: a Lambda é implantada de novo uma vez; 2) manter a origem direta, porque a jornada passou pela borda; perde: passou só porque o `Host` do navegador chega intacto. Quem escreve na Lambda com a origem da borda recebe 403, e o smoke do BFF faz isso; 3) confiar nas duas; perde: mais uma origem aceita, sem necessidade, porque o acesso direto já é aceito por ter a mesma origem do `Host`.
- **Escolhida**: 1.
- **Por quê**: a origem declarada é a de quem usa o painel, e o nome da borda responde com ela e sem ela. O `backoffice/panel/base-url` continua sendo o endereço direto, o que a borda recusa.
- **Retorno do login e saída**: não há o que apontar. O cliente do Cognito não tem fluxo OAuth (`callback_urls` e `logout_urls` vazios), e entrar e sair são telas do painel, na própria origem.
- **Fonte**: `cmd/backoffice-bff/auth.go` (`crossOriginProtection`); `modules/cognito/main.tf`; `scripts/smoke-local.sh`, passo do anexo na Lambda.

### Onde se vê a recusa do acesso direto (#261, 28/12/2026, 22:22)

- **Questão**: o README do Terraform dizia que o Floci não entrega o registro de acesso do balanceador, e a recusa ficaria visível só na AWS.
- **Resultado**: a 2.7.0 entrega. As recusas da prova estão lá, com o status 403, a ação `fixed-response` e nenhum destino. O README passa a dizer isso, e o guia da observabilidade ganha o comando de consulta.
- **Fonte**: `s3://process-platform-local-alb-access-logs`, lido em 28/12/2026 (141.952 linhas).

### O que fazer com a revisão de segurança da borda (#260 e #261, 28/12/2026, 22:38)

A revisão não achou nada crítico nem alto. Sete achados, com o destino de cada um:

- **Registro da distribuição**: 1) entrega v2, por política e sem ACL, com o acesso ao próprio bucket também registrado; perde: três recursos a mais; 2) manter o registro por ACL e só acrescentar o registro de acesso do bucket. **Escolhida**: 1. **Por quê**: a ACL era a única exceção ao padrão dos outros buckets, e a v2 deixa escolher os campos: o endereço vai sem a consulta, e cookie nunca vai. **Fonte**: "Configure standard logging (v2)", na documentação do CloudFront; `modules/alb/main.tf`.
- **Troca do segredo do cabeçalho**: 1) o listener aceita até dois valores, e a distribuição manda o primeiro; a troca vira três aplicações sem recusa; 2) deixar para quando houver conta AWS; perde: o segredo só muda com queda. **Escolhida**: 1. **Por quê**: segredo que não se troca sem queda acaba não sendo trocado.
- **Arquivo novo em `public`**: 1) um teste do painel exige que todo arquivo de `public` esteja fora da barreira de login; 2) uma lista à mão na borda; perde: arquivo esquecido. **Escolhida**: 1. **Por quê**: o endereço direto e a borda tratam o arquivo do mesmo jeito, e publicar algo sem login vira uma mudança consciente no `proxy.ts`. Pasta com ponto na frente também deixa de ser publicada.
- **Protocolo da origem**: com o contorno do TLS desligado, a variável passa a exigir `https`.
- **Nota do security group**: corrigida. O Floci não filtra tráfego entre containers, e a barreira ali é o cabeçalho.
- **Arquivo com hash alterado no bucket**: 1) comparar também o tamanho; 2) comparar a soma MD5 da listagem; perde: soma fraca, e não protege, porque quem grava no bucket grava também o que a publicação confere. **Escolhida**: 1. **Por quê**: pega o envio cortado, que é a falha real.
- **BFF na Lambda pelo endereço do API Gateway**: anterior a este pacote e só alcança quem já tem sessão. Vai para o ADR 0009 como condição para a AWS.
- **Fonte**: retorno da revisão de segurança de 28/12/2026, 22:36.

### Prova das correções da revisão (#260 e #261, 28/12/2026, 22:52)

- **Troca do segredo**: seis aplicações seguidas, com 4.214 pedidos pela borda ao mesmo tempo, e nenhuma recusa.
- **Cache**: com sessão, `/`, `/quadro`, `/auth/session`, `/access/workspaces` e as listas de quadros e de processos saem com `no-store`. Só os estáticos saem com cache público.
- **BFF pela borda**: o smoke inteiro passou (66 conferências), com anexo, saída e a escrita na Lambda com a origem da borda.
- **Registro v2**: o Floci aceita a configuração e não grava o arquivo. A gravação só se prova na AWS.
- **Erro no caminho**: o provider do env `edge` não tinha o endpoint `logs`, e a primeira aplicação mandou duas criações (origem e destino do registro) para a AWS real, com a credencial fictícia `test`. A AWS recusou as duas (`UnrecognizedClientException`), e nada foi criado. O endpoint foi acrescentado. Os demais envs continuam sem uma proteção geral para serviço sem endpoint: vai para a lista de achados fora do escopo.
- **Fonte**: roteiros da prova e saída do `terraform apply` de 28/12/2026, de 22:42 a 22:52.

### Achados do Sonar no PR #274 (#260 e #261, 28/12/2026, 23:19)

O job `Análise` reprovou com quatro achados abertos e a nota de segurança em C; os outros checks passaram e a cobertura do código novo é 100%.

- **`shell:S7679` e dois `shell:S5332` no `smoke.sh` da borda**: corrigidos. O parâmetro ganhou nome, e o roteiro passou a montar o endereço da origem com o protocolo configurado (`origin_protocol`), em vez de `http://` escrito no texto: com o contorno do TLS desligado, o roteiro antigo pediria HTTP a uma origem HTTPS. Conferido no Floci: 14 conferências e plano repetido sem mudança.
- **`terraform:S6258` na distribuição** (falta `logging_config`): a regra só confere a presença desse bloco, que é o do registro antigo, e não conhece a entrega v2, que o módulo usa. Opções:
  - 1. manter a v2 e abrir uma exceção para este achado; ganha: registro por política, com os campos escolhidos; perde: mais uma exceção no ADR 0015, que só o mantenedor decide;
  - 2. voltar ao registro antigo; ganha: o Sonar passa sem exceção; perde: o bucket volta a aceitar ACL, e a consulta do endereço e o `Referer` entram no registro, sem como escolher os campos;
  - 3. escrever `logging_config { include_cookies = false }` junto da v2; perde: o provider não lê o bloco de volta quando o registro antigo e os cookies estão desligados, e todo plano mostra uma mudança (critério da #261), no Floci e na AWS. Com `ignore_changes` o plano fica limpo, mas o Terraform deixa de ver alguém ligar os cookies por fora: é calar a ferramenta.
  - **Tentada**: 3, sem `ignore_changes`, e desfeita ao ver o plano repetido com uma mudança. **Escolhida**: 1, pelo mantenedor (29/12/2026, 09:12), na opção recomendada. A exceção é deste achado, e não da regra, e está no ADR 0015 e na rule `ci-quality`.
- **Teste novo do módulo**: falha se a entrega v2 deixar de ser a desta distribuição.
- **Troca do segredo**: o passo a passo faltava no `README` do Terraform e foi escrito.
- **Fonte**: saída do job `Análise` do PR #274; `distribution.go` do provider 6.73.0, linhas 1127 a 1138; `AwsDisabledLoggingCheckPart.java` do `sonar-iac`, linha 172.

### Como provar "o bucket recusa leitura direta" (#260, 29/12/2026, 09:19)

- **Questão**: o Floci guarda a política do bucket e não a aplica. A recusa não aparece no ambiente local.
- **Opções**: 1) aceitar como prova o teste do Terraform (acesso público bloqueado, e leitura só para as distribuições da conta) e conferir a recusa no primeiro ambiente da AWS; perde: fica sem prova prática até lá; 2) manter a #260 aberta até existir conta na AWS; perde: a milestone fica aberta sem data.
- **Escolhida**: 1, pelo mantenedor (29/12/2026), na opção recomendada. A lista do que conferir na AWS está no ADR 0009.
- **Fonte**: resposta do mantenedor; `modules/s3-bucket/tests`.
