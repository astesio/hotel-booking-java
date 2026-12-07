# API de reserva de hotel: guia passo a passo

As decisões de design estão no [README em inglês](README.md#design-decisions).

## 1. Antes de começar

Você precisa do **JDK 21** e do **Docker** rodando. O Maven não precisa ser instalado: o `./mvnw` baixa sozinho.

Em cada terminal novo, entre na pasta do projeto e aponte para o Java 21:

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21
```

## 2. Iniciar

```bash
docker compose up -d --wait                              # sobe o Postgres na porta 5433
./mvnw spring-boot:run -Dspring-boot.run.profiles=local  # sobe a API na porta 8089
```

Está pronto quando aparecer `Started HotelBookingApplication`.

| O quê | Onde |
|---|---|
| API | http://localhost:8089 |
| Swagger | http://localhost:8089/swagger-ui.html |
| Saúde | http://localhost:8089/actuator/health |
| Banco | `localhost:5433`; banco, usuário e senha: `hotel` |

## 3. Parar

- API: `Ctrl+C` no terminal dela.
- Banco: `docker compose stop`. Os dados continuam lá.
- Começar do zero: `docker compose down -v`. **Apaga os dados**; a próxima subida recria as tabelas e o hotel de exemplo.

## 4. Debugar no VS Code

1. Instale a extensão *Extension Pack for Java*: `code --install-extension vscjava.vscode-java-pack`
2. Abra **a pasta deste projeto** no VS Code, e não uma pasta acima dela.
3. Suba a API com a porta de debug aberta:
   ```bash
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local \
     -Dspring-boot.run.jvmArguments="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=localhost:5005"
   ```
4. Coloque um breakpoint em `BookingCreation.create`.
5. Em *Run and Debug*, escolha **Attach to API (port 5005)** e aperte F5.
6. Crie uma reserva pelo Swagger ou pelo Bruno. A execução para no breakpoint.

O perfil `local` mostra no terminal cada SQL executado.

## 5. Testes automatizados

```bash
./mvnw test                              # só os unitários, sem Docker
./mvnw verify                            # todos; sobe um Postgres próprio e descartável
./mvnw test -Dtest=BookingCreationTest   # uma classe de teste unitário
./mvnw verify -Dtest=NONE -Dsurefire.failIfNoSpecifiedTests=false -Dit.test=DeadlockIT   # uma classe de integração
```

## 6. Testar a API na mão

- **Swagger:** abra a página, escolha um endpoint e clique em *Try it out*.
- **Bruno:** *Open Collection*, escolha a pasta `bruno/`, selecione o ambiente `local` e rode na ordem (ou *Run* na
  coleção inteira). Ela reserva a única Family Suite e cancela no fim, então pode ser repetida.

## 7. Exercícios no banco

Abra **dois terminais** (A e B) e conecte os dois:

```bash
psql postgresql://hotel:hotel@localhost:5433/hotel
```

No terminal A, rode `\i manual-tests/00-preparar.sql` antes de cada exercício. Depois abra o arquivo no editor e
cole **um bloco por vez** no terminal indicado, `[A]` ou `[B]`.

| Arquivo | O que você vê acontecer | Onde está no Java |
|---|---|---|
| `01-explorar.sql` | Como as tabelas se ligam | entidades |
| `02-ultimo-quarto.sql` | Um terminal trava esperando o outro | `InventoryRepository.hold` |
| `03-deadlock.sql` | Um deadlock de verdade e a correção | `InventoryRepository.lockNights` |
| `04-lock-otimista.sql` | `UPDATE 0` por causa da versão | `Booking.version` |
| `05-idempotencia.sql` | A chave repetida espera e falha | `BookingCreation`, `BookingService.create` |
| `06-outbox-skip-locked.sql` | Dois relays sem repetir evento (pare a API antes) | `OutboxRelay` |
| `07-rollback-e-constraints.sql` | O banco recusando dados errados | `V1__schema.sql` |

`01` e `99-limpar.sql` podem rodar inteiros com `\i`. O `99` remove os dados do laboratório.

## 8. Problemas comuns

| Mensagem | O que fazer |
|---|---|
| `release version 21 not supported` | Faltou o `export JAVA_HOME=...` neste terminal |
| `Port 8089 was already in use` | Já há uma API rodando. Pare a outra com `Ctrl+C` |
| `Failed to configure a DataSource` | Faltou `-Dspring-boot.run.profiles=local` |
| `Connection to localhost:5433 refused` | O banco está parado: `docker compose up -d --wait` |
