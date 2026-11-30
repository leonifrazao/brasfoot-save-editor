# Brasfoot Save Editor

Editor desktop para saves `.s22` do Brasfoot, construido em Java 17, Spring Boot e Swing + FlatLaf. O projeto abre um save local, mantem os dados em uma sessao em memoria, permite editar informacoes importantes do jogo e pode substituir o save atual ou gravar uma copia com outro nome.

## Visao Geral

O Brasfoot Save Editor nasceu para facilitar ajustes em saves do Brasfoot sem depender da interface original do jogo. A aplicacao trabalha diretamente com os objetos serializados por meio de Kryo e das classes carregadas do `.exe` ou `.jar` selecionado pelo usuario, expondo uma UI desktop para navegar e alterar times, jogadores, tecnicos, ligas e paises.

Principais objetivos do projeto:

- abrir saves `.s22` locais;
- carregar o `.exe` ou `.jar` do Brasfoot escolhido pelo usuario, sem distribuir arquivos proprietarios do jogo;
- visualizar os dados carregados em tabelas organizadas;
- editar campos ja mapeados e validados no save;
- aplicar alteracoes em lote para cenarios de teste ou customizacao;
- escolher entre substituir o arquivo atual ou salvar uma copia com outro nome;
- manter a regra de negocio isolada da interface por uma arquitetura em camadas/hexagonal.

## Downloads Oficiais

Baixe a versão mais recente do editor. [Última release](https://github.com/leonifrazao/brasfoot-save-editor/releases/latest)

- `brasfoot-save-editor-windows.zip` é o pacote recomendado para Windows. Inclui um runtime compacto Java 17 x64 para o editor e a conexão com processos de 64 bits, além do runtime de conexão Java 8 x86 para processos de 32 bits. Extraia o ZIP e execute `brasfoot-save-editor.exe`.
- `brasfoot-save-editor.jar` é a versão multiplataforma. Requer Java 17 e pode ser executada com `java -jar brasfoot-save-editor.jar`.

Para obter as alterações mais recentes da `master`, abra uma execução bem-sucedida da CI e baixe o artefato `brasfoot-save-editor`. Ele contém o JAR e o ZIP para Windows com Java 17. [Execuções da CI na master](https://github.com/leonifrazao/brasfoot-save-editor/actions/workflows/ci.yml?query=branch%3Amaster)

O editor nao inclui arquivos do Brasfoot. Ao abrir o programa, clique em `Selecionar Brasfoot` e escolha o `.exe` ou `.jar` da sua propria instalacao do Brasfoot antes de abrir o save `.s22`.

## Capturas De Tela

### Tela Principal

![Tela principal do editor](docs/tela_principal.jpg)

### Dados Carregados

![Save carregado no editor](docs/dados_carregados.jpg)

### Jogadores

![Tela de jogadores](docs/jogadores.jpg)

## Funcionalidades

- Abertura de arquivos `.s22` por seletor de arquivo da interface Swing.
- Revisão de alterações, desfazer/refazer, releitura do save e gravação por substituição com backup ou em uma cópia.
- Listagem e filtro de times por nome, ID, apelido, pais, divisao ou estadio.
- Edicao de times: nome, apelido, pais, divisao, nivel, dinheiro, reputacao, estadio, setores do estadio e parametros taticos.
- Edição em lote de times, com ações para enfraquecer todos os clubes ou os de um país, ou melhorar todos. Cada ação permite preservar os clubes humanos.
- Listagem de jogadores por time, com acesso ao elenco a partir da aba Times.
- Edição de jogadores com atributos básicos, contrato, habilidades, estrelas, potencial e desenvolvimento experimentais, número da camisa, mercado e lesões.
- Edicao em lote de jogadores do time selecionado: idade, forca geral, energia, pais, habilidades individuais e estrelas.
- Edicao de tecnicos: nome, time, tecnico humano, confianca da diretoria e confianca da torcida.
- Transferências de jogadores entre dois elencos e de técnicos entre clubes, com busca enquanto se digita.
- Edição de datas de rodadas futuras e fases de mata-mata compatíveis com o save.
- Visualizacao de ligas/campeonatos e edicao de linhas da tabela: pontos, vitorias, empates, derrotas, gols pro e gols contra.
- Visualizacao e filtro de paises, com edicao do nivel/forca do pais.
- Logs estruturados em JSON Lines para diagnostico local.
- Testes de dominio, services e regras arquiteturais com ArchUnit.

## Como Funciona O Fluxo De Save

1. O usuario escolhe o `.exe` ou `.jar` do Brasfoot na interface.
2. O editor carrega as classes `best.*` do arquivo selecionado em runtime.
3. O usuario escolhe um arquivo `.s22` na interface.
4. O `SessionService` le o arquivo e cria uma sessao com UUID.
5. O adapter `KryoSaveAdapter` desserializa o payload usando `SaveFileService` e Kryo.
6. O estado do save fica em memoria por meio de `CurrentSessionAdapter` e `SaveContext`.
7. Os services de aplicacao alteram apenas os campos mapeados no dominio.
8. Ao salvar, escolha substituir o arquivo aberto ou criar uma copia nova no diretorio do save original.

O envelope do save e detectado automaticamente: saves antigos sem compressao continuam aceitos, e saves do Brasfoot 2026 (GZIP) mantem a compressao e recebem uma copia do arquivo `.info` associado quando ele existir.

Se a leitura do `.s22` falhar e houver um `.sbck` do Brasfoot ao lado, o editor oferece abrir uma cópia recuperada. A sessão usa o novo `.s22` e preserva o arquivo selecionado e o backup.

**Aplicar alterações** atualiza a sessão em memória. Use **Desfazer** e **Refazer** na barra superior para percorrer o histórico da sessão. **Recarregar save** relê o arquivo aberto e pede confirmação quando houver alterações pendentes.

**Salvar…** abre a revisão das mudanças. Ao criar uma cópia, o nome segue o padrão `brasfoot-save-<uuid>` e mantém a extensão original quando ela existir. Ao substituir o arquivo aberto, o editor cria um backup do save anterior na pasta `backups/` ao lado do original.

## Leitura ao vivo da JVM

Ao iniciar o programa, escolha **Normal** para abrir um `.s22` ou **Live Editor** para trabalhar com a carreira aberta no Brasfoot. No modo Live, escolha o processo `javaw.exe` e clique em **Conectar**. A captura abre nas mesmas abas de Times, Jogadores, Técnicos, Transferências, Ligas, Países e Calendário.

No modo Live, **Aplicar e salvar** atualiza o arquivo da carreira carregada e guarda a versão anterior em `sav/backups`. Edições de força, energia e habilidades de jogadores entram direto na carreira aberta. A revisão já indica **Recarregar e salvar** quando o lote precisa de recarga. Se a carreira avançar depois da captura, reconecte ao jogo antes de aplicar. O ZIP do Windows inclui os runtimes de conexão, selecionados pela arquitetura do processo.

A força dos jogadores aceita inteiros de 1 a 2.147.483.647. Na aba Jogadores do modo Live, **Congelar força atual** restaura o valor escolhido sempre que ele mudar durante a sessão. Uma edição de força aplicada nesse jogador passa a ser o novo valor congelado. **Descongelar** libera a evolução normal. O congelamento termina ao recarregar ou trocar a carreira no Brasfoot.

O adaptador `JvmLiveGameAdapter` implementa `LiveGamePort`. O agente captura o estado da JVM, e o editor o carrega no mesmo fluxo de edição usado pelos saves locais.

```java
var snapshot = liveGamePort.read(Path.of("C:/caminho/do/jdk"), pid, "identificador-do-clube");
```

Informe o PID da JVM do Brasfoot e um JDK com a API Attach da mesma plataforma e arquitetura do processo. Para um Brasfoot com Java 8 de 32 bits no Windows, use um JDK Windows de 32 bits. O agente é compilado para Java 8 pelo Maven. Quando há um único clube controlado por humano, passe `null` para selecioná-lo. Também é possível passar o nome exato ou o identificador do clube.

A leitura usa os campos mapeados do Brasfoot 22/23 e do Real Brasfoot 2026. Uma JVM com outro layout recebe um diagnóstico de incompatibilidade. O teste `JvmLiveGameAdapterTest` usa um processo Java separado com uma carreira sintética e funciona sem arquivos do jogo.

## Arquitetura

O projeto segue uma organizacao inspirada em arquitetura hexagonal, separando dominio, casos de uso, portas, adapters e UI.

```text
src/main/java/br/com/saveeditor/brasfoot
|-- application
|   |-- ports/in      # contratos de entrada e casos de uso
|   |-- ports/out     # portas para estado, leitura, escrita e dados do jogo
|   |-- services      # orquestracao dos casos de uso
|   `-- shared        # respostas e resultados compartilhados
|-- debug             # ferramentas locais para investigacao de saves/bytecode
|-- domain            # modelos, estado do save, enums e validacoes
|-- infrastructure
|   `-- adapters      # adapters Swing, arquivo/Kryo e estado em memoria
|-- presentation      # presenter, view contract e modelos de tela
|-- service           # servicos legados/infra para Kryo e dados do jogo
`-- util              # constantes e utilitarios de reflexao/string/console
```

### Camadas Principais

- `domain`: entidades e regras do save, como `Team`, `Player`, `Manager`, `League`, `SaveContext` e enums mapeados do Brasfoot.
- `application`: services e portas que coordenam leitura, atualizacao e escrita sem depender diretamente da UI.
- `presentation`: `BrasfootPresenter`, modelos de tela e contrato `BrasfootDesktopView`.
- `infrastructure`: implementacoes concretas para Swing, Kryo e armazenamento de sessoes em memoria.
- `debug`: utilitarios para investigar saves reais, classes obfuscadas do Brasfoot e campos ainda nao confirmados.

A interface desktop e Java Swing + FlatLaf. O Spring Boot e usado como container de injecao de dependencias, mas a aplicacao roda com `WebApplicationType.NONE`: nao existe API REST nem frontend web.

## Tecnologias

| Tecnologia | Uso |
| --- | --- |
| Java 17 | linguagem principal |
| Spring Boot 3.2.1 | injecao de dependencias e bootstrap da aplicacao desktop |
| Swing + FlatLaf | interface grafica desktop |
| Kryo 4.0.2 | desserializacao/serializacao dos saves |
| Lombok | reducao de boilerplate em modelos |
| ArchUnit | validacao de regras arquiteturais nos testes |
| Logback + logstash encoder | logs estruturados em JSON Lines |
| Nix | ambiente reprodutivel de desenvolvimento |

## Requisitos

- Para usar o ZIP Windows: nenhum requisito adicional; o runtime Java 17 vai embutido.
- Para usar o JAR multiplataforma: Java 17.
- Para desenvolvimento: Java 17 e Maven. Swing vem incluido no Java; FlatLaf e baixado pelo Maven.
- Para desenvolvimento local: bibliotecas auxiliares em `lib/` (`asm`, `reflectasm` e `minlog`). O Maven resolve `objenesis` como dependência.
- Um `.exe` ou `.jar` do Brasfoot instalado pelo usuario, selecionado pela interface ao iniciar o fluxo de uso.

A interface usa Swing com FlatLaf e nao requer bibliotecas graficas nativas adicionais.

Arquivos auxiliares locais esperados pelo `pom.xml` para desenvolvimento:

- `lib/asm-5.1-es.jar`
- `lib/reflectasm-1.11.5.jar`
- `lib/minlog-1.3.0.jar`

## Como Executar

### Usando Release Windows

1. Baixe `brasfoot-save-editor-windows.zip` na seção [Downloads Oficiais](#downloads-oficiais).
2. Extraia o ZIP.
3. Execute `brasfoot-save-editor.exe`.
4. Clique em `Selecionar Brasfoot` e escolha o `.exe` ou `.jar` da sua instalacao do Brasfoot.
5. Clique em `Abrir save` e escolha o save `.s22`.

### Usando JAR Multiplataforma

Baixe `brasfoot-save-editor.jar` na seção [Downloads Oficiais](#downloads-oficiais) e execute o comando abaixo.

```bash
java -jar brasfoot-save-editor.jar
```

### Usando Ambiente Local

Execute os testes:

```bash
mvn test
```

Abra a aplicacao desktop:

```bash
mvn spring-boot:run
```

### Usando Nix

Se o ambiente local nao tiver Java ou Maven instalados, use o `shell.nix` do projeto.

Entrar no shell:

```bash
nix-shell
```

Executar testes dentro do shell:

```bash
mvn test
```

Abrir a aplicacao dentro do shell:

```bash
mvn spring-boot:run
```

Tambem e possivel executar comandos diretamente:

```bash
nix-shell --run "mvn test"
```

```bash
nix-shell --run "mvn spring-boot:run"
```

## Guia Rapido De Uso

1. Inicie a aplicacao.
2. Clique em `Selecionar Brasfoot`.
3. Selecione o `.exe` ou `.jar` da sua instalacao do Brasfoot.
4. Clique em `Abrir save`.
5. Selecione um arquivo `.s22` do Brasfoot.
6. Aguarde o carregamento das abas de times, tecnicos, ligas e paises.
7. Selecione um registro em uma tabela para preencher o editor lateral.
8. Nas abas Times e Jogadores, selecione o registro e use `Aplicar alterações` no painel lateral. Nas outras abas, use o botão de edição da própria área.
9. Para jogadores, pesquise o time pelo nome e selecione-o para carregar o elenco.
10. Quando terminar, clique em `Salvar…` e escolha substituir o save aberto ou salvar com outro nome.
11. Teste o save no Brasfoot antes de continuar a partida.

## Abas Da Interface

### Times

Permite pesquisar times e editar informacoes estruturais do clube. Campos suportados incluem nome, apelido, pais, divisao, nivel, dinheiro, reputacao, estadio, setores do estadio, estilo de jogo, marcacao e foco dos ataques. Estilos e focos exclusivos do Real Brasfoot aparecem somente quando a biblioteca Real e detectada; no Brasfoot original, a lista e limitada aos valores disponiveis nessa versao.

Um clique no time abre o elenco em **Jogadores**. **Ver jogadores também** abre o elenco do clube selecionado. Para editar o clube, volte à aba Times e use o formulário lateral. A reputação é escolhida pelo nome, de **Municipal** a **Mundial**.

Use **Aplicar alterações** para atualizar o save em memória ou **Descartar alterações** para restaurar os valores. Ao trocar de registro, o editor guarda o rascunho. **Edição em lote** abre o formulário de ajustes e três ações rápidas.

- **Destruir todos...** reduz caixa, nível, reputação, capacidade do estádio e atributos dos elencos.
- **Destruir todos do país...** aplica a mesma redução aos times do país escolhido.
- **Melhorar todos...** eleva caixa e capacidade do estádio, aplica reputação Mundial e coloca força, energia e habilidades dos jogadores em 100.

Cada ação rápida pergunta se deve incluir ou preservar os times controlados por técnicos humanos.

### Jogadores

Os jogadores sao carregados por time; a busca mostra os times correspondentes enquanto o nome e digitado. A aba permite alterar dados basicos, contrato, caracteristicas, pais, estrelas e habilidades individuais como goleiro, velocidade, tecnica, passe, desarme, armacao e finalizacao.

Selecione um jogador no elenco para editar no painel lateral, com os mesmos controles de aplicar e descartar da aba Times. A janela de edição em lote atua sobre o elenco carregado e usa `-1` para manter valores numéricos. O comando `Salvar…` grava no arquivo as alterações já aplicadas.

**Evolução (experimental)** permite alterar potencial e potencial estimado na escala de 1 a 10 e desenvolvimento de 0 a 100. A tabela também mostra o potencial. A ficha inclui número da camisa, valor de mercado, preço pedido, opções de venda e empréstimo e a data de recuperação. Em **Lesão**, clique em **Remover lesão** e depois em **Aplicar alterações** para efetivar a remoção.

### Técnicos

Permite editar nome, time associado pelo nome, flag de tecnico humano e confianca da diretoria/torcida.

### Transferências

Em **Jogadores**, escolha os clubes de origem e destino. As duas tabelas mostram ID e nome, e você pode filtrar o elenco da origem. Selecione o jogador, confira o nome e o destino no resumo e clique em **Transferir jogador**. Os dois elencos se atualizam na hora. O ID mostrado é a posição no elenco e pode mudar após a transferência.

O valor, a data no histórico, o novo salário e o fim do contrato são opcionais. Uma transferência paga debita o destino e credita a origem. A data escolhida vale para o registro no histórico. Com os campos em branco, o negócio é gratuito, usa o dia atual do jogo e mantém salário e contrato. Jogadores emprestados precisam retornar antes da transferência.

Em **Técnicos**, pesquise por nome ou clube atual e escolha o destino. Se houver um técnico de computador no destino, ele pode assumir o clube de origem. Se o técnico transferido estava sem clube, o técnico substituído fica disponível. Clubes de outros técnicos humanos ficam protegidos. Os seletores de busca abrem a lista de resultados enquanto você digita.

Em **Mercado da IA…**, configure o bloqueio de compras e empréstimos entre clubes controlados pelo computador.

### Ligas

Lista as ligas encontradas no save e permite carregar a tabela de uma liga especifica. A edicao da linha recalcula `jogos` como `vitorias + empates + derrotas` para preservar coerencia basica da tabela.

Em **Regulamento**, edite o nome do campeonato e da divisão, o total de vagas de acesso e rebaixamento, as vagas de acesso por mata-mata e os rebaixamentos diretos. As vagas de acesso de uma divisão correspondem ao total de rebaixados da divisão de cima. O editor valida os formatos que promovem clubes em blocos e preserva as vagas dos mata-matas já sorteados. As vagas diretas compatíveis podem ser ajustadas até a virada da temporada.

Use **Premiações…** para ver o valor padrão e o atual de cada posição final e definir um valor personalizado. Em **Estaduais**, também estão disponíveis as premiações do mata-mata e a edição do nome da competição.

Em **Participantes…**, prepare as divisões nacionais do país para a próxima temporada. Escolha clubes e seus destinos, inclusive clubes fora das divisões, e defina a quantidade de vagas nos formatos de pontos corridos compatíveis com as datas do calendário. O jogo calcula os acessos e rebaixamentos, o editor aplica os ajustes na virada e o motor monta as partidas. A tela mostra a quantidade de rodadas prevista quando você altera o número de clubes.

Em **Participantes… → Editar fórmula…**, configure pontos corridos ou grupos iguais, com ou sem mata-mata. Quando houver eliminatórias, escolha a classificação geral, as vagas por grupo ou os melhores terceiros nos formatos compatíveis. As fases aceitam jogo único ou ida e volta e, a partir das semifinais, é possível disputar o terceiro lugar. A tela mostra os turnos que o motor oferece, quantas datas a fórmula precisa e a quantidade disponível. Por exemplo, 50 clubes podem jogar em cinco grupos de dez e classificar os 16 primeiros da tabela geral para o mata-mata. O mata-mata direto continua na aba **Copas**.

### Copas

Escolha uma copa para editar o nome gravado no save ou abrir **Premiações e formato…**. Cada fase exibe o valor padrão e o valor atual quando o formato do jogo permite identificar o pagamento. O editor identifica a fase pelo número de clubes na chave. Em copas nacionais, a opção de final em jogo único vale para finais que o Brasfoot ainda vai sortear.

Em **Participantes…**, inclua ou exclua clubes a partir do sorteio da próxima temporada. As copas nacionais de chave padrão aceitam os tamanhos compatíveis com o jogo. O formato especial da Copa do Brasil conserva suas 92 vagas e as 12 entradas diretas que o Brasfoot escolhe para a terceira fase.

O modo **Normal** mostra os valores-base da edição selecionada e pode preparar regras para a carreira `.s22`. O **Live** consulta a instalação em execução, incluindo os ajustes de premiação do Real Brasfoot, e ativa as mudanças no jogo. O perfil fica na pasta `.brasfoot-editor` ao lado do save. Ele é restaurado quando o Live Editor se conecta à mesma carreira.

Em **Participantes…**, clique em **Aplicar** e depois em **Salvar… → Salvar plano** na janela principal. O plano vale para o ano indicado na tela. Conecte o Live Editor antes de avançar para a próxima temporada se tiver preparado o plano no modo Normal. A temporada em andamento conserva seus clubes, partidas e resultados.

### Paises

Mostra os paises mapeados no save, com filtro por nome, grupo ou ID. Atualmente expoe a edicao do nivel/forca do pais.

### Calendário

Filtre por competição, selecione uma rodada futura ou fase compatível e escolha o novo dia. O editor verifica a ordem das rodadas, as datas reservadas do mata-mata e os conflitos de clubes no destino.

## Documentacao Tecnica

- `docs/field-mapping.md`: registro dos campos confirmados por save real, bytecode e reflexao.
- `scripts/save-debugger.sh`: script auxiliar para depuracao local de saves.
- `scripts/build.sh` e `scripts/build.bat`: compilam `jar`, `exe`, `exe-debug` ou `both`; sem argumento, mostram um menu de selecao.
- `scripts/build-windows-bundle.sh` e `scripts/build-windows-bundle.bat`: geram o bundle Windows com runtime Java embutido.

Para compilar, execute `scripts/build.sh` no Linux ou `scripts\\build.bat` no Windows. Escolha `jar`, `exe`, `exe-debug` ou `both` no menu, ou passe a opção como argumento. `exe` e `both` geram `target/brasfoot-save-editor-windows.zip` com o EXE e os runtimes em `runtime/` e `attach-jdk-x86/`. `exe-debug` gera `target/brasfoot-save-editor-windows-debug.zip`, que inclui também o JAR da aplicação e `run-debug.bat`. O JAR funciona no Linux e no Windows com Java 17.

O empacotamento baixa os JDKs do Amazon Corretto, confere o SHA-256 e usa o `jlink` do JDK 17 de build para gerar o runtime Windows com a API Attach. O Java 8 x86 é distribuído como JRE com `tools.jar` e a biblioteca nativa de conexão. [jlink](https://docs.oracle.com/en/java/javase/17/docs/specs/man/jlink.html) · [Corretto 17 x64](https://docs.aws.amazon.com/corretto/latest/corretto-17-ug/downloads-list.html) · [Corretto 8 x86](https://docs.aws.amazon.com/corretto/latest/corretto-8-ug/downloads-list.html)

O mapeamento de campos e uma parte sensivel do projeto porque o Brasfoot usa classes e atributos obfuscados. Por isso, novos campos devem ser confirmados com evidencia antes de serem expostos na UI.

O workflow [CI](https://github.com/leonifrazao/brasfoot-save-editor/actions/workflows/ci.yml) roda em push e pull request para `master` e `main`, ou sob demanda. Ele usa Java 17, executa `mvn -B verify` e disponibiliza o JAR e o ZIP Windows como artefatos da execução. Para repetir o build localmente no Nix, use `nix-shell --run 'mvn -B verify && bash scripts/package-windows-bundle.sh'`.

## Logs

Os logs sao gerados em `logs/brasfoot-save-editor.jsonl`, com rotacao diaria e por tamanho. O formato e JSON Lines, facilitando busca, filtragem e diagnostico de erros.

Configuracoes principais:

- arquivo ativo: `logs/brasfoot-save-editor.jsonl`;
- historico: ate 14 dias;
- tamanho maximo por arquivo: 10 MB;
- limite total: 200 MB;
- logger do projeto em `DEBUG` por padrao via `application.properties`.

## Testes

O comando principal de verificacao e:

```bash
mvn test
```

A suite cobre:

- validacoes de dominio;
- services de times, jogadores e tecnicos;
- dados do jogo;
- regras arquiteturais com ArchUnit.

## Cuidados E Limitacoes

- Sempre mantenha backup dos saves importantes antes de testar uma copia modificada.
- A substituicao do arquivo aberto exige confirmacao; ainda assim, mantenha backup dos saves importantes e valide o comportamento no jogo.
- Apenas campos ja mapeados devem ser alterados; campos obfuscados sem confirmacao podem corromper o save.
- O editor precisa carregar o `.exe` ou `.jar` do Brasfoot do usuario antes de abrir um save; sem isso a desserializacao pode falhar com erro de classe `best.*` nao encontrada.
- Este projeto nao distribui arquivos proprietarios do Brasfoot.
- Este projeto nao implementa servidor web, API REST ou frontend browser.

## Troubleshooting

### Erro Ao Abrir A Interface

No Windows, gere o pacote de diagnostico com `scripts\\build.bat exe-debug` e execute `run-debug.bat`; ele mostra a mensagem de erro no terminal. A interface Swing usa componentes Java multiplataforma.

### Erro Sobre Classes Do Brasfoot

Clique em `Selecionar Brasfoot` e escolha o `.exe` ou `.jar` da sua instalacao do Brasfoot. Esse arquivo e necessario para carregar classes obfuscadas do jogo usadas dentro do save.

### Save Nao Abre Ou Falha Ao Desserializar

Confirme se o arquivo e realmente um save `.s22` compativel com a versao esperada do Brasfoot. Saves de outras versoes podem ter estrutura diferente.

### Aplicacao Abre, Mas Nao Mostra Dados Esperados

Veja os logs em `logs/brasfoot-save-editor.jsonl` e confira a mensagem exibida na barra inferior da janela. Alguns dados dependem de mapeamentos ja confirmados no save.

## Estrutura De Pastas

```text
.
|-- docs/                 # imagens e documentacao de mapeamento
|-- lib/                  # dependencias auxiliares de runtime usadas no desenvolvimento
|-- logs/                 # logs estruturados gerados pela aplicacao
|-- scripts/              # scripts auxiliares de debug
|-- src/main/java/        # codigo principal
|-- src/main/resources/   # configuracoes de logging e Spring
|-- src/test/java/        # testes automatizados
|-- pom.xml               # build Maven e dependencias
`-- shell.nix             # ambiente de desenvolvimento com Java e Maven
```

## Contribuicao

Antes de alterar mapeamentos do save, registre a evidencia tecnica em `docs/field-mapping.md` ou em documento equivalente. Mudancas de dominio e services devem vir acompanhadas de testes quando possivel.

Fluxo recomendado:

1. Crie ou atualize testes para o comportamento alterado.
2. Execute `mvn test`.
3. Documente novos campos mapeados.
4. Teste manualmente com uma copia de save real.

O projeto tambem possui `CODE_OF_CONDUCT.md` para orientar interacoes de contribuicao.
