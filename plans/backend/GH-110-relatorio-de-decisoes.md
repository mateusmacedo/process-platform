# GH-110: relatório de decisões

Relatório da issue [#110](https://github.com/mateusmacedo/process-platform/issues/110), no formato do [relatório da entrega 01](./01-relatorio-de-decisoes.md). O plano é o [GH-110-nome-do-projeto.md](./GH-110-nome-do-projeto.md). Neste arquivo, "o nome antigo" é o do template de onde o repositório nasceu.

## Decididas pelo mantenedor

| Data e hora      | Questão                                              | Escolha                                                                                                                                                         |
| ---------------- | ---------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 22/12/2026 14:13 | O nome antigo no pacote Java                         | Sai: o projeto se desvinculou do template                                                                                                                       |
| 22/12/2026 14:15 | Pacote Java base                                     | O nome do projeto com `dev.`, em vez de `dev.mmda`, `com.mmda` ou `io.github.<conta>`                                                                           |
| 22/12/2026 14:15 | Só o pacote Java ou tudo                             | Tudo, não importa o trabalho; nada além disso é aceito                                                                                                          |
| 22/12/2026 14:16 | O que pode ficar                                     | Só as referências de origem, não importa o que tenha que mudar                                                                                                  |
| 22/12/2026 14:56 | O ambiente antigo do Floci                           | Apagar tudo e recriar o que for necessário: nada velho fica, ambiente limpo                                                                                     |
| 22/12/2026 15:57 | Os testes de integração contra o Floci nesta entrega | Rodar uma vez, depois dos smokes e antes do e2e                                                                                                                 |
| 22/12/2026 16:45 | Como terminar                                        | Seguir até a entrega estar na `main`, com commit, push, PR e merge, pelos caminhos recomendados e com registro, sem novas pausas. A #110 é a única issue aberta |

## Escolhidas pelo assistente, pelo caminho recomendado

### Forma do pacote Java (22/12/2026, 14:15)

- **Opções**: 1) `dev.processplatform`: um segmento só, mesma profundidade de pastas; perde o hífen do nome. 2) `dev.process.platform`: separa as palavras, como o gerador de libs faz com o nome da lib; ganha um nível de pasta e se confunde com o serviço `process` (`dev.process.platform.process.core`). 3) `dev.process_platform`: preserva a separação; o sublinhado foge do uso comum em pacote Java.
- **Escolhida**: 1.
- **Por quê**: pacote Java não aceita hífen, e o gerador de serviços do repositório já junta as palavras do nome (`tools/serverless/README.md`). Nenhum arquivo usava `processplatform` antes.

### Forma do nome nos recursos (22/12/2026, 14:18)

- **Opções**: 1) `process-platform`, o nome do repositório: sem tradução entre repositório e recurso; 6 caracteres a mais em cada nome. 2) `procplat` ou outra sigla: cabe em qualquer limite; é mais um nome para aprender.
- **Escolhida**: 1.
- **Por quê**: os nomes do Floci foram medidos com os 6 caracteres a mais e cabem: ALB com 22 de 32, banco com 31 de 63, maior bucket com 45 de 63 e maior fila com 49 de 80.

### Métricas e nome exibido (22/12/2026, 14:20)

- **Opções**: 1) `ProcessPlatform` nas métricas e `Process Platform` no texto: segue o padrão de inicial maiúscula que já existia. 2) `process-platform` nos dois: uma forma só; muda o estilo do namespace das métricas.
- **Escolhida**: 1.
- **Por quê**: mantém a convenção existente, e só o nome muda.

### Planos, relatórios e ADRs antigos (22/12/2026, 14:20)

- **Opções**: 1) trocar o nome também no histórico escrito: o termo sai de tudo; um comando antigo passa a citar um nome que não existia na data. 2) preservar o histórico: fiel à época; deixa o termo em dezenas de arquivos.
- **Escolhida**: 1.
- **Por quê**: o mantenedor só abriu exceção para as referências de origem.

### Como executar a troca (22/12/2026, 14:20)

- **Opções**: 1) script único e ordenado, com a prosa revista à mão: repetível e igual em todos os arquivos. 2) agentes editando por área: em paralelo; formas divergentes e risco de dois agentes no mesmo arquivo.
- **Escolhida**: 1, com agentes só para leitura, varredura e revisão, no máximo 3 por vez.
- **Por quê**: são 2.507 arquivos com uma regra mecânica (rule `agent-orchestration`).

### Dados do Floci (22/12/2026, 14:20)

- **Opções**: 1) recriar o ambiente com os nomes novos, com cópia de segurança antes: ambiente limpo, sem recurso antigo; os dados de teste não migram. 2) migrar tabela por tabela, segredo por segredo: preserva os dados; exige um migrador só para dados de teste locais.
- **Escolhida**: 1.
- **Por quê**: o ambiente é local e reproduzível pelo `local:provision` e pelos smokes; o mantenedor aceitou qualquer mudança necessária.

### Formas que a troca literal erraria (22/12/2026, 14:33, retornos das frentes de Java e de contratos)

- **Questão**: três textos cairiam na regra errada sem nenhum teste acusar, porque o valor e a asserção mudam juntos: a pasta fictícia `/home/dev/<nome>` do `dev_server_ecs.tftest.hcl` (cairia na regra da pasta Java), o `source` sem o `dev.` no `InboxEvents.java` do `task-consumer` e o nome com inicial maiúscula, que é namespace de métrica ou texto exibido.
- **Opções**: 1) regra própria para cada forma, antes da regra geral: o resultado sai certo do script. 2) corrigir à mão depois: menos regras; depende de alguém lembrar.
- **Escolhida**: 1.
- **Por quê**: o script continua repetível. O `InboxEvents.java` passa a usar a origem real, `dev.processplatform.run`.

### Endereço do receptor no smoke do `integration` (22/12/2026, 14:35, retorno da frente de infraestrutura)

- **Questão**: o `smoke-local.sh` fixa `172.20.0.1`, o gateway da rede Docker atual. A rede com o nome novo pode nascer em outra faixa, e o smoke falharia no receptor.
- **Opções**: 1) ler o gateway da rede no próprio script: vale em qualquer faixa; uma chamada ao Docker a mais. 2) fixar a sub-rede no compose: endereço previsível; pode colidir com outra rede da máquina. 3) só informar `SMOKE_RECEIVER_HOST` nesta entrega: nada muda no código; o smoke fica quebrado para o próximo que rodar.
- **Escolhida**: 1.
- **Por quê**: a troca de nome da rede é que quebra o valor fixo, então a correção faz parte dela.

### Ordem para recriar o Floci (22/12/2026, 14:35, retorno da frente de infraestrutura)

- **Opções**: 1) derrubar com os arquivos antigos, pelo checkout principal, e só depois subir com os novos: os filtros de limpeza ainda acham os containers. 2) subir o novo por cima: menos passos; falha por porta ocupada (4566, 8443, 8088 e 3000) e deixa o ambiente antigo órfão.
- **Escolhida**: 1. A cópia prevista dos volumes foi dispensada pelo mantenedor (22/12/2026 14:56).
- **Por quê**: os alvos `down` e `reset` filtram pelo nome. A subida segue a ordem do [guia de implantação](../../docs/guides/ordem-de-implantacao.md), e não só o `local:provision`, que falha num Floci vazio.

### Onde guardar a cópia de segurança (22/12/2026, 14:35)

- **Opções**: 1) `/tmp`, o padrão da máquina: 5 GB livres, para cerca de 4,5 GB de volumes. 2) `~/.cache/process-platform-backup`: 56 GB livres e sobrevive ao reinício; precisa ser apagada depois.
- **Escolhida**: 2, sem efeito: antes da execução, o mantenedor mandou apagar tudo (22/12/2026 14:56), e nenhum volume foi copiado. Só os cinco states do Terraform, pequenos, ficaram em `/tmp/claude-backups` e na lixeira.
- **Por quê**: os volumes não cabiam com folga em `/tmp`.

### Gênero do nome na prosa (22/12/2026, 14:40, retorno da frente de prosa)

- **Opções**: 1) masculino, "do Process Platform": é a forma que o `infra/terraform/README.md` já usava. 2) feminino, "da Process Platform", pela plataforma: soa natural; cria duas formas no repositório.
- **Escolhida**: 1.
- **Por quê**: segue o que já existia.

### Registros que citam coisas fora do repositório (22/12/2026, 14:40, retorno da frente de prosa)

- **Questão**: a troca literal inventaria caminhos e objetos que nunca existiram: a pasta do checkout, o cache de trabalho, um perfil do SonarQube Cloud e dois volumes do Docker.
- **Opções**: 1) reescrever a frase sem o nome próprio: o registro continua verdadeiro. 2) trocar o nome assim mesmo: uniforme; afirma algo falso.
- **Escolhida**: 1, em seis frases, uma por documento.
- **Por quê**: o nome sai sem falsear o registro.

### Como impedir a volta do nome (22/12/2026, 14:42)

- **Opções**: 1) checagem própria, `tools/ai/check-legacy-name.mjs`, no `pnpm lint` e no CI, no modelo da `check-floci-only.mjs`: acusa arquivo e linha, inclusive nos planos e ADRs. 2) regra escrita, sem checagem: nada a manter; depende de leitura. 3) regra de lint do Biome: ferramenta pronta; não cobre Java, Go, HCL nem Markdown.
- **Escolhida**: 1. O termo é montado por partes, para nem a checagem o citar, e a exceção vale só para a referência de origem no `README.md` e no ADR 0026.
- **Por quê**: o gerador e a cópia de um serviço antigo trariam o nome de volta sem ninguém notar.

### Crítico da varredura interrompido (22/12/2026, 14:40)

- **Opções**: 1) parar o agente que criticaria a varredura e revisar o diff real depois da troca. 2) esperar o crítico antes de trocar: mais uma leitura; ele leria a árvore antiga, já coberta pelas cinco frentes.
- **Escolhida**: 1.
- **Por quê**: a revisão do que mudou de verdade vale mais do que a do que mudaria.

### Prova de que a troca é só a troca (22/12/2026, 14:45)

- **Opções**: opções não registradas na fonte; as alternativas não foram pesadas.
- **Escolhida**: aplicar as mesmas regras à versão da `main` e comparar com a árvore nova, arquivo por arquivo. Resultado final (22/12/2026 16:56): nenhum arquivo perdido, 18 com diferença só de espaço (formatadores), 51 com conteúdo alterado à mão ou por quebra de texto e 7 novos; os demais são idênticos ao antigo com o nome trocado.
- **Por quê**: ler 2.500 arquivos não acha um erro; ler os 76 que sobram, sim.

### Alcance da limpeza do Docker (22/12/2026, 14:56)

- **Opções**: 1) apagar só o que casa com os nomes antigos deste projeto (containers, volumes, redes e imagens), conferindo a lista antes: não toca em outros projetos da máquina. 2) `docker system prune` com volumes: um comando só; apagaria imagens e volumes de outros projetos. 3) os alvos `down` e `reset` do código antigo: caminho do repositório; deixam o volume `temporal-data`, as imagens e as redes.
- **Escolhida**: 1. Saíram 24 containers, 22 volumes (inclusive os das provas da GH-39, que esperavam decisão), 2 redes e as 92 imagens. As 20 imagens sem nome que ficaram foram identificadas uma a uma: 4 são de outro projeto da máquina e 16 são imagens públicas fixadas por digest.
- **Por quê**: "nada velho" se refere ao ambiente deste projeto.

### Achados da revisão adversarial (22/12/2026, 15:00, retorno das três lentes e dos verificadores)

- **Opções**: 1) corrigir todos os confirmados na mesma entrega: nenhuma pendência; mais arquivos. 2) corrigir só os que quebram: diff menor; deixa registro falso e checagem furada.
- **Escolhida**: 1. A exceção de origem da checagem passou a aceitar só as duas formas exatas, porque a anterior deixava passar imagem e repositório irmão; o destino do link simbólico é conferido; a saída e a entrada de linha de comando comuns às checagens viraram o `tools/ai/check-cli.mjs`; e os relatórios da GH-39 e da 03 deixaram de citar objetos do Docker que nunca existiram com o nome novo.
- **Refutados**: a falta de exceção para dependência de terceiros nos lockfiles, que é o comportamento pedido; e dois ADRs (0002 e 0004) com trechos desatualizados antes desta entrega, que vão ao mantenedor como achado fora do escopo.
- **Por quê**: a rule `github-tracking` pede a correção de todo achado na causa.

### Painel sem permissão de montar o repositório no Floci recriado (22/12/2026, 15:31)

- **Questão**: num Floci vazio, o `infra-local-backoffice:apply` falhou com `volumes[].host.sourcePath is rejected by default`. O `up` e o `reset` passam `FLOCI_ECS_HOST_VOLUME_ROOTS` ao subir o Floci, mas o comando seguinte, `docker compose run floci-bootstrap`, roda sem a variável, e o Compose recria o Floci com ela vazia. O hash da configuração do container em uso era o da versão sem a variável. Os dois comandos são iguais aos da `main`; por que o painel de lá estava no ar com eles não pôde ser medido, porque o container antigo já tinha sido apagado; a explicação provável está no relatório da GH-53, que registra aquele Floci recriado à parte, com a variável num arquivo fora do repositório.
- **Opções**: 1) `--no-deps` no `run`: não toca no Floci, que o `up --wait` acabou de deixar pronto; muda uma opção em dois lugares. 2) repetir a variável no `run`: mesma configuração, sem recriar; duplica uma expressão longa e volta a falhar na próxima variável. 3) pôr a variável no `.env`: o arquivo não é versionado, e cada worktree precisaria do seu.
- **Escolhida**: 1.
- **Por quê**: ataca a causa, que é o `run` mexer em quem já está de pé. Sem isso, o ambiente limpo pedido não sobe pelo caminho documentado.

### Testes de integração no Floci (22/12/2026, 15:52, segunda leitura do fechamento)

- **Questão**: o alvo `test` exclui a tag `floci`, e o CI não tem Floci; as classes `Floci*Test`, que citam tabela, pool e barramento pelo nome, só tinham sido compiladas.
- **Opções**: 1) rodar o `flociTest` dos oito projetos Java e os testes de integração do `activity-worker` contra o ambiente novo: prova os nomes nos adaptadores; mais tempo de fila. 2) confiar nos smokes: já passam pelos mesmos recursos; não cobrem todos os adaptadores.
- **Escolhida**: 1, confirmada pelo mantenedor (22/12/2026 15:57).
- **Por quê**: é a única checagem que exercita esses nomes em todos os adaptadores, e o ambiente já está de pé. Os testes são dos nossos adaptadores; o Floci só faz o papel da AWS.

### Pool do Cognito fixo nos testes do `integration` (22/12/2026, 16:15)

- **Questão**: 5 dos 19 testes de integração do `integration` falharam no ambiente novo com `User pool us-east-1_a69739861 does not exist`. Três classes de teste traziam o identificador do pool escrito no código desde 18/12/2026, e ele nasce de novo a cada ambiente. O código de produção lê o pool do SSM e está certo.
- **Opções**: 1) achar o pool pelo nome, como o `FlociCognito` do `access`: vale para qualquer ambiente; uma classe de apoio nova. 2) trocar pelo identificador novo: uma linha em cada classe; quebra de novo na próxima recriação. 3) deixar como está e só relatar: nada muda; o teste não roda em nenhum ambiente limpo.
- **Escolhida**: 1.
- **Por quê**: foi a recriação do ambiente nesta entrega que expôs o defeito, e o padrão já existe no repositório.

### Como rodar os testes de integração de cada projeto (22/12/2026, 16:08)

- **Fato**: `board`, `integration` e `process` exigem `-Pruntime=container`, e o `run-worker` só roda pelo `scripts/prove-start.sh`, que cria os dados da prova. A primeira rodada os chamou sem isso e os quatro falharam antes de testar; foram repetidos pelo caminho documentado no README de cada um.

### Teste do "para cada" do `run-worker` quebrado desde 15/12 (22/12/2026, 16:17)

- **Questão**: no `prove-start.sh`, 26 de 27 testes passaram e o `FlociForEachTest` falhou com `NullPointerException`. Ele varre a partição da tarefa e lê `form` em todo item, mas desde 15/12/2026 (`370b07715`) a mesma partição guarda o histórico (`ACTIVITY`, sem `form`). No arquivo, esta entrega só mudou o nome do pacote.
- **Opções**: 1) relatar ao mantenedor e provar o percurso com um filtro temporário, sem levar a correção: mantém o escopo; o teste segue quebrado até ser corrigido. 2) corrigir nesta entrega: uma linha; mistura um defeito antigo, sem relação com o nome nem com a recriação do ambiente. 3) só relatar: menos trabalho; o "para cada" fica sem prova no ambiente novo.
- **Escolhida**: 1.
- **Por quê**: o defeito não vem da troca nem da recriação, e a correção fora do escopo depende do mantenedor; a prova temporária cobre o que esta entrega precisa saber.

### Spotless recusado sem erro (22/12/2026, 16:25 e 16:41)

- **Fato**: o `spotlessCheck` do `integration` falhou com `There were 0 lint error(s)`. A pasta `build/spotless-clean` guardava uma cópia do `FlociProfile.java` gravada às 14:40, idêntica ao fonte, e a verificação incremental a contava como pendência. O `board-consumer` falhou do mesmo jeito na passada final; as 4 cópias pendentes no repositório eram idênticas aos fontes.
- **Opções**: 1) refazer a tarefa com `--rerun`: descarta o resíduo e formata de novo a partir dos fontes. 2) apagar a pasta `build`: mesmo efeito; refaz também o que está certo.
- **Escolhida**: 1, no `integration` e depois em todos os projetos: 27 tarefas refeitas e o `spotlessCheck` sem falha.
- **Por quê**: nenhum arquivo versionado estava fora do formato, e o CI parte de uma pasta limpa.

### Teste do e2e que estourou o tempo no painel recém-criado (22/12/2026, 16:38)

- **Questão**: na rodada completa, 321 de 322 testes passaram e o `process-activities.spec.ts:89` não achou o canvas em 5 s. O log do painel mostra a primeira compilação de `/processos` naquele momento (4,1 s); a carga da máquina estava entre 2 e 6 em 8 CPUs.
- **Opções**: 1) repetir só o arquivo, uma vez, com a rota já compilada: segue a regra da máquina para teste que estoura o tempo. 2) repetir a suíte inteira: mais 10 minutos, sem informação nova. 3) aumentar o limite do teste: muda o teste por causa do ambiente frio.
- **Escolhida**: 1. Passou, 3 de 3 em 7 s.
- **Por quê**: a falha é da compilação fria do servidor de desenvolvimento num ambiente recém-criado.

### Resultado no ambiente novo (22/12/2026, 15:33 a 16:38)

| Conferência                                                                                                                                        | Resultado                                                                                           |
| -------------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------- |
| Smokes (13 passos, com o `infra-local:validate`)                                                                                                   | Todos passaram                                                                                      |
| Testes de integração (`access`, `access-consumer`, `board`, `board-consumer`, `integration`, `integration-consumer`, `process`, `activity-worker`) | Todos passaram; o `integration` depois da correção do pool                                          |
| Testes de integração do `run-worker`                                                                                                               | 26 de 27 na primeira rodada; o `FlociForEachTest` passou com o filtro, que depois entrou na entrega |
| E2E no Chromium                                                                                                                                    | 321 de 322 na rodada completa; o restante passou na repetição do arquivo                            |
| Containers, volumes, redes, imagens e parâmetros SSM com o nome antigo                                                                             | Nenhum                                                                                              |

Passada final na árvore que vai para o commit (16:38 a 16:42): `format:check`, `pnpm lint`, `nx affected -t lint`, os testes do `integration`, `spotlessCheck` e `tools/lint-actions.sh`, todos sem falha.

### Consulta ao Floci na carga da classe de teste (22/12/2026, 16:43)

- **Questão**: a classe que acha o pool consultava o Floci num campo estático. O `test` do CI roda sem Floci, e o `:integration:test` local passou com ele no ar, o que não prova nada.
- **Opções**: 1) consultar só quando o perfil monta a configuração, e provar com o apoio apontado para uma porta fechada. 2) manter o campo estático e confiar na exclusão da tag: menos código; depende da ordem em que o JUnit e o Quarkus carregam as classes.
- **Escolhida**: 1. A prova falhou: o Quarkus pede a configuração de todo perfil na descoberta dos testes, mesmo dos que a tag exclui, e o CI teria quebrado. Troca de abordagem: o `flociTest` liga a propriedade `floci.available` (o primeiro nome, `integration.floci`, colidia com o prefixo da configuração do serviço, e o Quarkus o recusou), e sem ela o apoio devolve um texto de aviso, como o `FlociProfile` do `run-worker` já faz.
- **Por quê**: o `test` deixa de tocar a rede, e o padrão já existe no repositório.

### Divisão dos commits (22/12/2026, 16:46)

- **Opções**: 1) cinco commits por assunto (troca do nome, checagem, Floci, testes do pool, plano e relatório), com a árvore final igual à validada (`git write-tree`): o que está fora da troca fica fácil de ler e de reverter. 2) um commit só: mais simples; esconde quatro mudanças manuais entre 2.500 arquivos.
- **Escolhida**: 1. Nos arquivos com os dois tipos de mudança, o commit da troca leva só a saída do script.
- **Por quê**: o merge é por rebase, e cada commit fica no histórico.

### Correção do `FlociForEachTest` (22/12/2026, 16:46)

- **Questão**: com a ordem de seguir pelos caminhos recomendados, corrigir agora ou não.
- **Opções**: 1) corrigir em commit próprio nesta entrega: uma linha, já provada no ambiente novo; amplia um pouco o escopo. 2) abrir outra issue: escopo limpo; o teste segue quebrado, e uma linha pede branch, PR e esteira inteira.
- **Escolhida**: 1.
- **Por quê**: a rule `github-tracking` manda corrigir na causa o que as verificações da entrega acharem, e a prova já existe.

### Título da issue #110 (22/12/2026, 16:54)

- **Opções**: 1) trocar o título por "Extinguir o nome do template do repositório e do ambiente local": o nome sai da lista de issues; o corpo continua descrevendo o que foi trocado. 2) manter: nada a fazer; o nome antigo segue visível no Project.
- **Escolhida**: 1.
- **Por quê**: o mantenedor quer o nome fora de tudo que não seja referência de origem.

### Marca de quebra no commit da troca (22/12/2026, 17:00)

- **Opções**: 1) `refactor(workspace)`, com o aviso sobre o ambiente local no corpo: a troca não gera versão. 2) `refactor(workspace)!`: descreve a mudança dos nomes como quebra; o primeiro `nx release` levaria todos os serviços a uma versão principal.
- **Escolhida**: 1.
- **Por quê**: o repositório ainda não tem release nem consumidor fora dele, e a primeira versão principal é decisão do mantenedor.

### Teste do painel que falhou na análise local do Sonar (22/12/2026, 17:24)

- **Questão**: na primeira análise local do PR #111, com cobertura, falhou 1 de 4.382 testes do painel: `analysis-step.spec.tsx`, "marca o relatório como vencido". O arquivo não mudou nesta entrega (é de 20/12) e passou sozinho, com carga 2. O aviso do diálogo de confirmação também contém "A análise ficou vencida", e o teste achava esse texto um render antes de o painel com o botão "Reanalisar" aparecer.
- **Opções**: 1) corrigir o teste em commit próprio, esperando primeiro o botão, que só existe no painel: acaba com a corrida; amplia um pouco o escopo. 2) repetir a análise até passar: nada muda; o job `Análise` do CI roda os mesmos testes e pode falhar do mesmo jeito. 3) tirar o render intermediário do componente: muda código de produção que está certo para quem usa.
- **Escolhida**: 1.
- **Por quê**: a causa está na expressão ambígua do teste, e a rule `github-tracking` manda corrigir na causa o que as verificações acharem.
- **Fonte**: o log do `backoffice:test` da análise e `analysis-step.tsx`.

### Achado do Sonar na análise local (22/12/2026, 18:00)

- **Questão**: a segunda análise local do PR #111 passou nos testes e deu cobertura de 98,0% e duplicação de 0,9% no código novo, mas reprovou o gate por um achado de confiabilidade (`javascript:S3403`) no `isEntryPoint` do `check-cli.mjs`: pelos tipos do Node, `process.argv[1]` é sempre texto, e a comparação com `undefined` seria sempre verdadeira.
- **Opções**: 1) `Boolean(script)`, como o `isMain` de `tools/ai/github/cli.mjs`: mesma proteção, com a forma que o repositório já usa. 2) tirar a guarda: menos código; a checagem quebra quando o módulo é importado sem script (`node -e`). 3) importar o `isMain`: uma função a menos; a checagem passaria a carregar o cliente do GitHub.
- **Escolhida**: 1.
- **Por quê**: resolve a causa sem perder a proteção.

### Onde fica o pós-merge desta issue (22/12/2026, 18:00)

- **Opções**: 1) no comentário de fechamento da #110, com o plano já no estado "entregue pelo PR": o registro termina aqui, como na [#108](./GH-108-relatorio-de-decisoes.md). 2) uma issue só para o registro, como a #106 e a #108: tudo fica no repositório; pede outra branch, outro PR e outra esteira.
- **Escolhida**: 1.
- **Por quê**: a rule `github-tracking` manda relatar o fim do trabalho na issue.

### Envio que caiu depois do `pre-push` (22/12/2026, 17:38)

- **Questão**: o hook passou em 471 s, mas o `git push` saiu com 141: o GitHub fechou a conexão SSH, parada enquanto os testes rodavam.
- **Opções**: 1) repetir o push, com o resultado dos testes já no cache: 41 s; não evita a queda da próxima vez que o painel inteiro rodar. 2) mudar o `ServerAliveInterval` do SSH: resolve de vez; mexe na configuração da máquina, fora do repositório.
- **Escolhida**: 1.
- **Por quê**: basta para a entrega, e a configuração global é do mantenedor.

### Alcance da terceira análise local do Sonar (22/12/2026, 18:02)

- **Opções**: 1) `--analysis-only`, com a cobertura da rodada anterior e só a do `ai-instructions` refeita: 6 minutos; vale porque só o `check-cli.mjs` e o teste dele mudaram depois daquela rodada. 2) a análise inteira: 20 minutos para os mesmos números.
- **Escolhida**: 1. Resultado no `4cd029b51`: gate OK, as quatro notas em A, cobertura de 98,0%, duplicação de 0,9% e nenhum achado. O commit que só acrescenta este registro usa o mesmo modo.
- **Por quê**: os outros projetos não mudaram.

### Corpo do PR (22/12/2026, 18:09)

- **Questão**: o `gh pr edit` não gravou o corpo novo, por um erro da API de Projects clássico.
- **Opções**: 1) a mutação `updatePullRequest`, que os scripts de `tools/ai/github` já usam: grava o corpo. 2) deixar o corpo antigo: não cita o teste do painel e traz a contagem anterior.
- **Escolhida**: 1.
- **Por quê**: o corpo é o que o revisor lê, e o caminho já existe no repositório.

### Revisão antes do merge (22/12/2026, 18:12)

- **Questão**: depois de o PR ficar pronto, uma segunda leitura achou estas entradas em falta e as checagens de nome, do Floci e de instruções sem rodar depois da última edição do `check-cli.mjs`.
- **Opções**: 1) um commit só com o registro, depois do `pnpm lint` completo e da análise local: a esteira recomeça. 2) seguir com o PR como estava e registrar numa issue nova: poupa uma esteira; o relatório entraria incompleto na `main`.
- **Escolhida**: 1.
- **Por quê**: a rule `decision-report` não aceita entrega sem o relatório completo.

### Falha do `PR rules` na primeira esteira (22/12/2026, 18:12)

- **Questão**: o check acusou o título, mas o motivo era outro: o `commitlint` lê os scopes do grafo do Nx, e o Gradle do runner não baixou o plugin `io.quarkus` 3.40.1.2. O artefato responde 200 em `plugins.gradle.org`, e o job `Checks`, no mesmo commit, montou o grafo sem erro.
- **Opções**: 1) tratar como falha passageira de rede e rodar o check de novo, no push deste registro: nada muda no código. 2) pôr retentativa no `check-pr.mjs` ou no workflow: protege das próximas; muda a esteira numa entrega que não trata dela, por uma ocorrência só.
- **Escolhida**: 1.
- **Por quê**: a causa está fora do repositório, e a mesma falha passageira na #106 (HTTP 502 do SonarCloud) foi resolvida repetindo o job.
