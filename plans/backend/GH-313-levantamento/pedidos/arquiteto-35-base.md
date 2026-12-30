# Pedido ao arquiteto: ferramentas da IA, API e fila da base (#276, passos 1.4.5, 1.5 e 1.6)

Trabalhe em `.claude/worktrees/GH-276` (só leitura do código) e escreva nela o desenho, em `plans/backend/GH-275-levantamento/desenho-base-api.md`. Valem as `regras-comuns.md`, com essa pasta no lugar da `GH-322`.

Leia: `plans/backend/GH-275-operacao-assistida.md`, `GH-275-partes/01-base.md` inteiro, as entradas 19 e 56 a 77 do `GH-275-relatorio-de-decisoes.md`, o ADR 0065, o núcleo que já existe em `apps/backend/assistance/core` e a lib de inferência em `packages/`.

Critério: entre duas opções, vence a mais robusta, segura e completa. O que o mantenedor já decidiu não se reabre.

## 1. Ferramentas de leitura (1.4.5)

- O consumidor da fila não tem o token da pessoa, e a ferramenta precisa respeitar a permissão dela **no momento da consulta**, e não só na criação do pedido. Compare ao menos: executar as consultas antes de enfileirar; credencial de máquina que consulta a permissão da pessoa a cada chamada; e a ferramenta rodar dentro do pedido da pessoa. Diga o que acontece se a permissão for retirada, ou o espaço excluído, com a sugestão em andamento.
- Cada ferramenta decora um serviço de aplicação: diga a forma do decorador, quem registra, o esquema de entrada e de saída, os limites (chamadas por sugestão, tamanho da resposta, prazo) e a lista das ferramentas de cada intenção.
- Conteúdo devolvido por ferramenta é dado, e nunca instrução: diga como isso é garantido e testado.
- O que a ferramenta devolve passa pela mesma lista de campos permitidos ao fornecedor.

## 2. Terraform (1.5) e API e consumidor (1.6)

- Tabela, chaves, validade (1 dia para a sugestão, 400 dias para o registro de uso), fila, DLQ, parâmetros no SSM e permissões mínimas de cada função.
- Rotas, estados, erros com `code`, idempotência pela lib da chave do pacote do acesso, e o teto de US$ 10 por espaço e mês: como o gasto é reservado antes da chamada e acertado depois, sem passar do teto com pedidos simultâneos.
- Entrega repetida da fila não chama o fornecedor duas vezes sem necessidade nem cobra duas vezes; diga o que acontece com a queda entre a resposta do fornecedor e a gravação.
- Cancelamento com a chamada em andamento.
- Espaço excluído: o que o `assistance` faz com o evento `workspace.deleted.v1` e com a conferência no momento do efeito (ADR 0046 na worktree `GH-322`, e a checagem `check-workspace-deletion`).
- Fornecedor lento, fora do ar, com limite estourado ou com resposta fora do esquema.

## 3. Como a tela recebe o retorno (pergunta do mantenedor, 30/12/2026)

O ADR 0065 tem o `202`, a leitura do estado e o cancelamento, mas não diz como a tela fica sabendo. Desenhe, a partir da recomendação dada a ele:

- **Aviso pelo canal de tempo real que já existe** (ADR 0045, `use-board-realtime.ts` e o SSE do BFF), só com o identificador e a etapa, nunca com o conteúdo; consulta periódica, com intervalo crescente e teto, quando o canal cai. Confira se o canal de hoje serve a um aviso por pessoa, e não por quadro, com a permissão conferida.
- **Etapas reais**, gravadas pelo serviço: na fila, lendo o processo, consultando (com o nome da ferramenta em linguagem de tela), montando a proposta, conferindo as regras. Sem porcentagem inventada. Diga onde a etapa é guardada e como a entrega repetida da fila não a faz andar para trás.
- **Tela livre**: tempo decorrido, cancelar, continuar editando, sair e voltar (inclusive recarregar) sem perder nem repetir o pedido; mais de um pedido ao mesmo tempo.
- **Desfecho**: antes e depois, ou o motivo da falha com nova tentativa; resposta obsoleta é descartada com aviso.
- **Acessibilidade**: a etapa é anunciada sem mover o foco, e sem repetir a cada segundo.
- **Construção à vista (definição do mantenedor, 30/12/2026)**: "o feedback visual não pode ser atômico"; o fluxo inteiro surgir de uma vez "é chocante". A proposta aparece em partes, conforme a IA as produz: entendimento do pedido, esqueleto das etapas, um bloco por vez já ligado ao anterior e com o trecho de origem, dúvida perguntada no bloco em que surge, e cada bloco de "em rascunho" a "conferido". Mudança em fluxo existente: uma por vez, com antes e depois no próprio bloco.
  - **O que aparece em partes** (mantenedor, 30/12/2026): "à medida que o agente for devolvendo é para ir aparecendo os elementos e ligações, bem como a parametrização". O bloco pode surgir só com nome e tipo e completar-se à vista: ligações, responsável, prazo, campos do formulário, condições dos ramos, também no painel de propriedades quando ele está selecionado. Diga a menor parte que faz sentido sozinha e a ordem delas.
  - **Contrato**: a sugestão vira uma sequência de partes numeradas e gravadas; quem reconecta pede a partir da última que viu, sem repetir nem pular. Compare a resposta estruturada em partes do fornecedor com a geração em etapas (esqueleto, depois cada trecho), em custo, tempo e robustez. Confira na documentação do LangChain4j, da OpenAI e da Anthropic, com a fonte, o que cada um entrega em partes com esquema.
  - **Conferência**: cada parte é conferida no servidor antes de sair (esquema, tipos permitidos, ligações, texto de fora como dado), e o conjunto no fim. Ajuste do fim mostra o que mudou e por quê; bloco não some sem explicação.
  - **Controle**: pausar, parar e ficar com o que já existe, desfazer tudo. Nada entra no rascunho antes de aplicar, e aplicar continua um passo só do desfazer. Diga o que é cobrado quando a pessoa para no meio.
  - **Movimento**: a câmera acompanha sem salto, a posição do que já apareceu não muda a cada bloco, e quem pede menos movimento (`prefers-reduced-motion`) vê as mesmas partes sem animação. Leitor de tela ouve um resumo por parte.
  - **Proibido**: animar como se fosse construção algo que já estava pronto. Fornecedor que não entrega a resposta em partes é chamado em etapas menores, para o retorno continuar real.
- **Observabilidade**: tempo por etapa, tempo até a pessoa ver o resultado, cancelamentos por etapa e quedas do canal.

## 4. O que cada desenho traz

O mesmo do `arquiteto-pacotes-2-3.md`: estado atual com `arquivo:linha`, contrato, dado, segurança, observabilidade, desempenho, passos por papel com lista exclusiva de arquivos, volta atrás, e as questões com opções e recomendação.

Retorno: `plans/backend/GH-275-levantamento/retornos/arquiteto-35-base.md`, na `GH-276`.

## O que pode rodar, e por quê

Só leitura e escrita dos documentos pedidos. Nada de build, teste, container nem git que muda estado: a máquina aguenta uma validação pesada por vez, e quem controla a fila é quem orquestra. Se precisar de uma prova, escreva qual. Contornar a restrição por outro caminho é descumpri-la; seus comandos são conferidos no registro.
