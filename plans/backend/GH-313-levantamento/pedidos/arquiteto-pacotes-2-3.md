# Pedido ao arquiteto: desenho dos pacotes 2 e 3 (#353, #325, #355 e #352)

Objetivo: backend, frontend, qa e devops escreverem os dois pacotes sem decidir nada de contrato, de dado ou de segurança por conta própria.

Valem as `regras-comuns.md`. Leia os pacotes 2 e 3 do `../../GH-313-antes-da-operacao-assistida.md`, as quatro issues inteiras, o `../desenho-acesso.md` (a lib da chave já foi desenhada lá) e o relatório de decisões, com o "Critério de escolha até o fim da entrega".

Só leitura do código. Escreva dois arquivos: `../desenho-pacote-2.md` e `../desenho-pacote-3.md`.

## Critério

Entre duas opções, vence a mais robusta, segura e completa. Prazo, simplicidade e facilidade de manter não justificam a mais fraca. Escopo confirmado não encolhe: item que não couber vira questão, com a prova.

## O que cada desenho traz

1. **Estado atual**, com `arquivo:linha`, e o que cada critério de aceite ainda não cumpre. O critério que não se reproduz leva a prova.
2. **Contrato**: rotas, campos, erros com `code`, permissões e idempotência. Compatível com o que já está gravado e com a versão anterior do código.
3. **Dado**: chaves da tabela, validade, volume, consulta e migração.
4. **Tela**: rota, estados de carregando, vazio e erro, teclado e leitor de tela.
5. **Segurança**: quem pode, o que não pode vazar em log, medida e trace, e abuso possível.
6. **Observabilidade** por camada: o que a base registra sozinha e o que se escreve.
7. **Desempenho**: chamadas por tela, consultas por pedido e limites.
8. **Passos por papel**, com a lista exclusiva de arquivos de cada um, a ordem e o que pode correr em paralelo.
9. **Como voltar atrás** e a ordem de implantação.
10. **Questões**, com opções, recomendação e o que ganha e perde cada uma.

## Pontos que não podem faltar

- **2.1**: o dado de exemplo pode trazer dado pessoal. Diga quem vê o conjunto, por quanto tempo ele fica e o que acontece quando o formulário muda.
- **2.2**: voltar a uma revisão com outra pessoa editando ao mesmo tempo, e revisão antiga que cita algo que não existe mais (conexão, processo filho, papel).
- **2.4**: o que a repetição devolve quando o primeiro pedido ainda está em andamento, e chave repetida com corpo diferente.
- **2.5**: a medida nunca leva texto digitado, endereço completo nem identificador de pessoa.
- **3.1**: todas as expressões que citam um campo de escolha, inclusive as de subprocesso, correlação e automação. Processo já publicado continua valendo.
- **3.2**: todos os tipos dentro do grupo, no `process`, no `run`, no `task` e no painel, com arquivo por linha e conferência por API por linha, sem estourar os limites.
- **3.3**: a exceção leva permissão própria, justificativa e registro, e o caminho sem ela não existe por nenhuma rota.
- A milestone 35 usa a simulação, os formulários e as revisões do rascunho: diga o que ela pode chamar e o que não deve reescrever (partes 02 a 04 em `plans/backend/GH-275-partes/`, na worktree `GH-276`).
