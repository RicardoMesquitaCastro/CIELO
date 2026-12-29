# FullStack | Portabilidade de descontos — Full Stack

Projeto de portfólio de **Ricardo Mesquita Castro** · React + TypeScript · Java 21 + Spring Boot · PostgreSQL / H2

Implementei uma aplicação full stack para simular a portabilidade de descontos futuros, do registro da autorização até a confirmação assíncrona e a auditoria da operação. O objetivo é demonstrar integração entre frontend, backend e persistência, com tratamento explícito de falhas e prevenção de duplicidade.

> **Demonstração educacional:** todos os dados e serviços financeiros são fictícios. Este é um projeto de desafio técnico, sem vínculo com instituições financeiras nem uma integração financeira em produção.

## Veja o projeto em dois minutos

| Evidência | Resultado registrado |
| --- | --- |
| Testes automatizados | **24 aprovados** (17 backend + 7 frontend) |
| Cenários integrados | **5**: confirmação, rejeição, timeout, indisponibilidade e resposta inesperada |
| Build e análise estática | Build TypeScript/Vite e lint concluídos com sucesso |
| Rastreabilidade | Protocolo, histórico de eventos e estado da operação |
| Requisitos do PP04 | 26/28 itens comprovados na avaliação histórica; os dois restantes tratavam de publicação e envio externo |

**[Abrir o HTML de demonstração offline](Portabilidade_Demo_Offline.html)** · **[Matriz de requisitos e testes](docs/testing/PP04.md)** · **[Documentação da API](backend/README.md)**

Para experimentar a demonstração, baixe o HTML pelo botão de download do GitHub e abra-o no seu navegador. Ela simula a interação de forma local, sem executar Java, PostgreSQL ou a API real do projeto. Para executar a aplicação full stack, siga as instruções abaixo.

## O que demonstro tecnicamente

| Competência | Aplicação neste projeto |
| --- | --- |
| Frontend | React, TypeScript, componentes responsivos, validação, cliente HTTP e atualização periódica de operações |
| Backend | Java 21, Spring Boot, REST, Bean Validation, JPA/Hibernate, processamento assíncrono |
| Dados | PostgreSQL no perfil padrão; H2 em memória no demo e nos testes; transações e restrições de unicidade |
| Resiliência | Idempotência, controle de concorrência, reenvio com backoff e distinção entre falha de integração e rejeição de negócio |
| Integridade | HMAC SHA-256 na integração simulada; atualização da conta somente após confirmação |
| Qualidade | JUnit, Spring Boot Test, Node Test Runner, Oxlint, matriz de conformidade e documentação reproduzível |

## Arquitetura e fluxo

```mermaid
flowchart LR
    U["Usuário"] --> F["React + TypeScript"]
    F -->|"HTTP / JSON"| A["API Spring Boot"]
    A --> D[("JPA / H2 ou PostgreSQL")]
    A --> C["Central Mock interna"]
    C -->|"Protocolo e resultado assíncrono"| A
    A -->|"Estado e histórico"| F
```

1. Registro a autorização do beneficiário por convênio e consulto sua agenda.
2. Seleciono parcelas elegíveis e informo uma conta de destino fictícia.
3. O backend valida e reserva as parcelas, registra a operação e aciona a Central Mock.
4. O protocolo permite acompanhar a confirmação, a rejeição ou as falhas; a mesma chave de idempotência evita duplicidade.
5. A conta de destino é efetivada somente quando a confirmação é persistida; o histórico acompanha as etapas.

### Evidências e limites

Os resultados acima são os registros históricos do PP04; não são medições de produção ou uma nova execução dos testes. A Central Mock é interna e mantém os protocolos em memória; os testes usaram H2, não PostgreSQL. Não realizei integração com serviços financeiros reais.


## Como executo

Uso Java 21, Node.js 22.17 ou superior e npm. Na primeira execução, preciso de acesso aos repositórios públicos de dependências Maven e npm. Em dois terminais PowerShell, parto da raiz do repositório.

No primeiro terminal, inicio o backend e a Central Mock, que roda no mesmo processo. Acrescento o diretório do PowerShell ao PATH desta sessão para o Maven Wrapper.

```powershell
cd backend
$env:Path = "$PSHOME;$env:Path"
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=demo"
```

O perfil `demo` usa H2 em memória com as opções padrão e cria 12 parcelas futuras fictícias para `BEN-DEMO` e `CONV-DEMO`, com 11 abertas e uma fechada. Para usar o perfil padrão, configuro um PostgreSQL local com `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` e inicio o backend sem o argumento do perfil.

No segundo terminal, instalo e inicio o frontend.

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

Abro `http://localhost:5173` ou a URL exibida pelo Vite, seleciono **Autorizar acesso** e escolho uma parcela aberta. Uso a conta fictícia preenchida e alterno os cinco cenários em **Cenário da Central Mock**. Uso parcelas diferentes para os cenários que confirmam ou reservam a parcela após uma falha. O Vite encaminha `/api` para `http://localhost:8080`. Posso definir `API_PROXY_TARGET` para mudar o destino em desenvolvimento e preview.

No build publicado, uso `/api` na mesma origem por padrão. Posso definir `VITE_API_BASE_URL` antes do build para mudar a base usada pelo cliente. Quando uso origens diferentes, configuro o servidor ou proxy de destino para permitir a origem do frontend.

## Decisões e limitações

- Organizei o backend em autorização, agenda, operações e Central. Usei Spring MVC e Bean Validation para expor e validar a API, Spring Data JPA e Hibernate para persistir operações e eventos na mesma transação e Actuator para verificar a saúde local. Optei pelo driver PostgreSQL no perfil padrão e por H2 no demo e nos testes para reduzir a preparação. O demo perde os dados ao encerrar o processo.
- Usei React para compor a tela, TypeScript para representar os contratos da API e Vite para servir, encaminhar e gerar o build do frontend. Usei JUnit e Spring Boot Test para exercitar o backend com a aplicação e o banco, Node Test Runner para testar regras e o cliente HTTP e Oxlint para análise estática.
- Mantive a Central Mock dentro do backend para iniciar toda a demonstração com um processo Java. A simulação exercita a assinatura HMAC SHA-256 e as falhas previstas, com chamadas em memória. Uso a mesma chave de idempotência para recuperar a operação no banco e o protocolo na Central, em registros separados. No opt-in uso a mesma persistência para a API e a Central Mock. O UUID determinístico do par beneficiário e convênio impede duas inserções novas simultâneas, e preservo o identificador das autorizações antigas.
- Com mais tempo, eu persistiria a Central Mock para simular reinícios, acrescentaria conciliação das operações com resultado incerto e executaria a suíte também em PostgreSQL para comparar o comportamento transacional.
- Mantive os caminhos e os formatos existentes, com dois campos aditivos. A agenda informa a elegibilidade por data, estado e autorização do convênio. A resposta de operação inclui a conta efetivada somente no estado confirmado.
- Centralizei o acesso HTTP. Trato um 503 com operação registrada como uma resposta rastreável, mantenho a chave por conteúdo em `sessionStorage` e bloqueio envios concorrentes do formulário. A chave permanece disponível ao recarregar a mesma aba.
- Consulto as operações a cada 1,5 segundo enquanto houver pendências. O backend é a fonte da verdade para reservas e concorrência. Atualizo o histórico aberto quando a operação muda.
- O navegador usa a data local para exibir descontos futuros. O backend aplica a data local do servidor ao validar elegibilidade. A Central Mock mantém os protocolos em memória e uma falha que esgota as retentativas pode manter parcelas reservadas para conciliação. A carga fictícia mantém os registros existentes e cria as datas a partir do dia da primeira inclusão.
- Investiguei os avisos `Hook failed`. O Git local tinha apenas hooks de exemplo e nenhum caminho de hooks configurado. Encontrei hooks `SessionStart` e `PermissionRequest` do Codex apontando para um executável Python e scripts do JARVIS ausentes da Área de Trabalho. Essa é a origem mais provável dos avisos. Preservei a configuração e as proteções. [Documentação de hooks do Codex](https://learn.chatgpt.com/docs/hooks)
- Preservei a documentação existente. Consultei o [README do backend](backend/README.md) para os estados, endpoints e cenários da Central.

## Validação efetiva

No PP04 executei `.\mvnw.cmd clean test` em `backend` e `npm.cmd test`, `npm.cmd run build` e `npm.cmd run lint` em `frontend`. Aprovei 17 testes de backend e 7 de frontend. O build gerou `frontend/dist`, e o lint saiu com código zero. Validei a API da aplicação pelo proxy Vite com H2 e os cinco cenários da Central. Registrei comandos, resultados e critérios na [matriz PP04](docs/testing/PP04.md).

No checkpoint PP03, registrei as seguintes verificações.

- Executei `npm run build` e `npm run lint` com sucesso. O build gerou os arquivos em `frontend/dist`.
- Executei `npm test` com 7 testes aprovados e `mvnw.cmd clean test` com 16 testes aprovados. A suíte do backend usa H2.
- Validei o build no Edge com o proxy Vite e o Spring Boot local usando H2 e dados de demonstração. Conferi autorização, agenda, moeda, elegibilidade, duplo envio, reenvio com a mesma chave após perda da resposta, confirmação, rejeição, timeout da Central, indisponibilidade, resposta inesperada e histórico automático. Conferi a conta efetivada após recarregar a página e o layout em 1280 e 390 pixels.

## Evidências de desenvolvimento assistido por IA

Usei o ChatGPT e o Codex como ferramentas de IA. Orientei o trabalho com prompts que registram o checkpoint, os critérios e as restrições de cada etapa. Usei o Codex para inspecionar a base, implementar o fluxo, escrever testes e executar as verificações. Transcrevo os prompts PP02, PP03 e PP04 abaixo.

<details>
<summary>Consultar prompts completos PP02, PP03 e PP04</summary>

### Prompt PP02

````text
EXECUTAR PP02 — FINALIZAÇÃO DO BACKEND

Diretório autorizado: .

Branch: feature/portabilidade-assincrona

Checkpoint inicial: 1a02b48

OBJETIVO

Concluir os requisitos obrigatórios do backend do desafio de portabilidade, aproveitando a implementação existente.

1. CENTRAL MOCK
- Preservar HMAC SHA-256.
- Garantir idempotência na Central.
- Preservar geração imediata de protocolo e confirmação assíncrona.
- Simular confirmação, rejeição, indisponibilidade, timeout e resposta inesperada.
- Utilizar exclusivamente dados fictícios.

2. PROCESSAMENTO ASSÍNCRONO
- Implementar consulta automática das operações pendentes.
- Implementar retry com backoff e limite de tentativas.
- Impedir alterações indevidas de estados terminais.
- Diferenciar rejeição de negócio de falha de integração.
- Tratar reenvios após timeout sem duplicar operações.

3. IDEMPOTÊNCIA E CONSISTÊNCIA
- Garantir proteção contra solicitações simultâneas duplicadas.
- Rejeitar reutilização da mesma chave com conteúdo diferente.
- Utilizar transações para preservar consistência.
- Impedir portabilidade simultânea da mesma parcela.
- Validar titularidade, autorização, data futura e elegibilidade.
- Atualizar a conta de recebimento somente após confirmação.
- Liberar parcelas reservadas quando houver rejeição definitiva.

4. AUDITORIA E API
- Preservar histórico append-only.
- Registrar solicitação, protocolo, tentativas, respostas, falhas e transições.
- Disponibilizar consulta individual, listagem de operações e histórico.
- Retornar mensagens claras para consumo pelo frontend.

5. TESTES AUTOMATIZADOS
- Preservar os cinco testes existentes.
- Testar idempotência local e na Central.
- Testar solicitações concorrentes.
- Testar assinatura inválida.
- Testar confirmação, rejeição, timeout e indisponibilidade.
- Testar retry e transições de estado.
- Testar atualização da conta somente após confirmação.

RESTRIÇÕES

- Não extrapolar o escopo do desafio.
- Não utilizar serviços financeiros reais.
- Não adicionar infraestrutura desnecessária.
- Não modificar arquivos externos ao projeto.
- Não implementar o frontend nesta etapa.
- Não inserir credenciais reais.
- Preservar Java, Spring Boot e arquitetura modular existentes.
- Registrar decisões arquiteturais e utilização de IA de maneira factual.
- Priorizar simplicidade, manutenção e testabilidade.

EXECUÇÃO

Inspecionar, implementar, compilar, testar e corrigir eventuais falhas.

Executar mvnw.cmd clean test no diretório backend.

Autorizo a execução sequencial das etapas dentro do escopo, sem solicitar confirmações intermediárias quando as permissões da ferramenta permitirem.

Interromper somente diante de impedimento técnico, risco ou necessidade de extrapolar o escopo.

Se todos os testes passarem, executar git diff --check e criar o commit:

feat: complete asynchronous portability backend

Não realizar push.

RELATÓRIO FINAL

Apresentar somente:
- Requisitos atendidos.
- Arquivos modificados.
- Quantidade de testes aprovados.
- Falhas ou limitações existentes.
- Hash do commit.
- Tempo decorrido.
````

### Prompt PP03

````text
EXECUTAR PP03 — FINALIZAÇÃO DO FRONTEND

Diretório autorizado: .

Branch: feature/portabilidade-assincrona

Checkpoint: 07caec40b5dbde8bd7e6c9863fc87d013f6740ab

OBJETIVO

Implementar o frontend completo do desafio técnico de portabilidade utilizando React e TypeScript, integrado ao backend existente.

1. VERIFICAÇÃO INICIAL

- Verificar git status e checkpoint.
- Investigar a origem dos erros Hook failed, sem desativar mecanismos de segurança.
- Inspecionar os contratos reais da API implementada.
- Não inventar endpoints ou estruturas de resposta.

2. FUNCIONALIDADES

- Cadastro de autorização do beneficiário (opt-in).
- Consulta da agenda de descontos futuros.
- Exibição de valor, data, convênio e status.
- Seleção de parcelas elegíveis.
- Formulário de conta de recebimento de destino.
- Solicitação de portabilidade.
- Preservação da chave de idempotência durante reenvios da mesma solicitação.
- Acompanhamento automático das operações pendentes.
- Exibição dos estados pendente, confirmado, rejeitado e falhas de integração, conforme contratos existentes.
- Histórico de eventos por operação.
- Exibição da atualização da conta de recebimento após confirmação.

3. EXPERIÊNCIA DO USUÁRIO

- Interface profissional, limpa e responsiva.
- Feedback visual de carregamento.
- Validação dos formulários.
- Mensagens claras de sucesso e erro.
- Prevenção de duplo clique.
- Formatação monetária brasileira.
- Acessibilidade básica.
- Utilizar exclusivamente dados fictícios.

4. INTEGRAÇÃO

- Centralizar as chamadas HTTP.
- Configurar a URL da API por variável de ambiente ou proxy de desenvolvimento.
- Garantir comunicação entre frontend e backend.
- Disponibilizar dados fictícios suficientes para demonstrar todos os fluxos.
- Não utilizar serviços financeiros reais.

5. VALIDAÇÃO

- Testar os fluxos principais.
- Testar erros de integração.
- Testar prevenção de solicitações duplicadas.
- Testar acompanhamento assíncrono.
- Executar build do frontend.
- Executar lint e testes automatizados disponíveis.
- Reexecutar os testes do backend caso seja necessário modificá-lo.
- Executar git diff --check.

6. DOCUMENTAÇÃO

- Preservar a documentação existente.
- Criar ou atualizar o README principal na raiz do projeto.
- Escrever a documentação em primeira pessoa.
- Incluir integralmente os prompts PP02 e PP03 como evidências do desenvolvimento assistido por IA.
- Registrar resultados efetivos, decisões técnicas e limitações.
- Não inventar resultados.

RESTRIÇÕES

- Cumprir somente os requisitos obrigatórios e diferenciais do desafio.
- Preservar a arquitetura existente.
- Não adicionar complexidade desnecessária.
- Não modificar arquivos externos ao projeto.
- Não utilizar credenciais ou dados financeiros reais.
- Não realizar push.

EXECUÇÃO

Autorizo a execução sequencial de todas as etapas dentro do escopo, respeitando as permissões da ferramenta.

Interromper somente diante de impedimento técnico, risco ou necessidade de extrapolar o escopo.

Após aprovação das validações, criar o commit:

feat: complete portability frontend integration

RELATÓRIO FINAL

Apresentar somente:

- Requisitos atendidos.
- Arquivos modificados.
- Testes aprovados.
- Resultado do build.
- Falhas ou limitações.
- Hash do commit.
- Tempo decorrido.
````

### Prompt PP04

````text
EXECUTAR PP04 — VALIDAÇÃO FINAL E ENCERRAMENTO TÉCNICO

Diretório autorizado: .

Checkpoint: 8c4ce86af2076600a20658018f6740c74b661eea

OBJETIVO

Validar a entrega completa do desafio técnico de portabilidade, sem ampliar o escopo.

1. CONFORMIDADE

- Verificar individualmente todos os requisitos funcionais, não funcionais, técnicos e diferenciais do desafio.
- Utilizar a especificação original como referência. Caso não esteja disponível, declarar essa limitação.
- Produzir matriz de conformidade com requisito, implementação, evidência e status.
- Verificar especialmente a idempotência do opt-in e das operações de portabilidade, tanto localmente quanto na Central Mock.
- Corrigir somente lacunas relacionadas aos requisitos do desafio.

2. REPRODUTIBILIDADE

- Verificar se uma pessoa consegue executar o projeto seguindo exclusivamente o README.
- Validar os comandos de instalação e inicialização.
- Verificar o perfil demo sem dependência de serviços financeiros externos.
- Verificar a disponibilidade dos dados fictícios.
- Confirmar a ausência de credenciais reais e arquivos temporários no versionamento.

3. VALIDAÇÃO

- Executar a suíte completa do backend.
- Executar testes, build e lint do frontend.
- Verificar os fluxos integrados essenciais.
- Executar git diff --check.
- Não repetir verificações dispendiosas sem necessidade.
- Registrar evidências objetivas.

4. DOCUMENTAÇÃO FINAL

- Manter o README principal escrito em primeira pessoa.
- Preservar integralmente os prompts PP02 e PP03.
- Acrescentar o prompt PP04.
- Declarar explicitamente a utilização do ChatGPT e do Codex.
- Documentar arquitetura, bibliotecas, decisões, execução, testes e limitações.
- Explicar as decisões técnicas e seus respectivos trade-offs.
- Não declarar funcionalidades ou resultados sem evidências.

5. VERSIONAMENTO

- Verificar histórico e integridade do repositório.
- Não reescrever commits anteriores.
- Não realizar push.
- Caso existam alterações necessárias e validadas, criar o commit:

chore: validate and prepare challenge delivery

RESTRIÇÕES

- Não adicionar funcionalidades fora do desafio.
- Não alterar configurações globais do Codex.
- Não desativar hooks ou mecanismos de segurança.
- Não modificar arquivos externos ao projeto.
- Não utilizar dados ou serviços financeiros reais.
- Priorizar eficiência, eficácia e simplicidade.

Autorizo a execução sequencial das etapas dentro do escopo, respeitando as permissões da ferramenta.

RELATÓRIO FINAL

- Percentual de requisitos comprovadamente atendidos.
- Requisitos pendentes, se existentes.
- Total de testes aprovados.
- Resultado do build.
- Limitações.
- Comandos exatos para executar a aplicação.
- Hash final.
- Estado do Git.
- Tempo decorrido.
````

</details>

## Verificação antes de publicar

Consulte o [procedimento de verificação local](docs/PUBLICATION_CHECK.md) antes de preparar commits ou publicar uma versão.
