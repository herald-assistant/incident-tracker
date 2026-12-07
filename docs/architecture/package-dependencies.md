# Package Dependencies

## Cel

Ten dokument definiuje docelowy ownership warstw i dozwolony kierunek
zaleznosci. Jest kontraktem dla nowych klas, refaktorow, testow
architektonicznych oraz ekstrakcji wspolnych mechanizmow.

Nie jest raportem liczby importow ani historia migracji pakietow. Aktualny kod
ma zblizac sie do ponizszego modelu, a jawny drift trafia do `../plans/`, nie
do definicji architektury.

## Uwierzytelnianie wychodzących API

`integrations.httpauth` udostępnia neutralne porty Basic/Bearer/OAuth2/OIDC/SCRIPT.
System Assistant posiada katalog i HTTP API logowania, a OpenAPI/SDK/MCP
przekazują jawne wiązanie wykonania poza argumentami modelu. Dane formularzy
są jawne w kontrakcie API i eksporcie, a na dysku chronione przez DPAPI; stan OIDC jest pamięciowy. Nie zmienia to
logowania do TDW ani GitHub PAT. [Kontrakt](http-api-authentication.md).

## Model rozszerzalnosci

System Assistant zachowuje ten sam kierunek: `features.systemassistant`
komponuje `aiplatform`, `agenttools.openapi`, `integrations.openapi` i
`localworkspace.storage` oraz `localworkspace.analysisruns` dla transkryptu
i wspólnego indeksu historii. Porty importu, wyboru operacji i wykonania są w root integracji,
modele w `contract`, parser/schema w `service`, RestClient w `adapter.rest`.
Neutralny `agenttools.openapi.mcp.OpenApiMcpEndpoint` nie jest globalnym
`McpSyncServer` beanem; feature-owned konfiguracja tworzy osobny endpoint
tylko po włączeniu feature'a. Nie ma importów sibling feature'ów ani logiki
System Assistant w platformie. [Runtime](system-assistant-runtime-flow.md).

Plikowy wynik HTTP należy do `integrations.openapi.contract.OpenApiFile`.
Neutralny `agenttools.content.ToolContentCallback`/`ToolContentResult` przenosi
tekst i binaria do SDK oraz MCP; nie zależy od providera ani feature'a.
`common.documents` posiada współdzielony renderer PDF i odczyt tekstu/obrazów
DOCX, bez storage, HTTP i semantyki sesji. Platforma mapuje gotowy wynik na SDK,
bez logiki OpenAPI lub rozpoznawania formatu pliku.

Produkt jest platforma AI-augmented system analysis. Dedykowane feature'y
skladaja reusable capability, ale zadna warstwa reusable nie zna konkretnego
feature'a.

```text
feature analityczny
  -> platforma AI
  -> reusable tools
  -> integracje
  -> systemy zewnetrzne

feature analityczny
  -> deterministic context/evidence
  -> integracje

feature analityczny
  -> local workspace
```

Incident Analysis, Flow Explorer, Change Verification, Config Drift Viewer,
UI Explorer, UX Inspector i Release summary sa rodzenstwem. Zaden z nich nie jest generycznym
core dla pozostalych.

`features.releasesummary` posiada kolektor diff, interpretacje Liquibase przez
AI, walidator raportu, prompt/policy, job i adapter lokalnej historii.
Neutralne `GitLabRepositoryRefPort`, `GitLabRepositoryHistoryPort` i
`GitLabRepositoryComparisonPort` należą do
integracji. Porownanie potwierdza kompletna liste zmian przez metadane obu
drzew ze wspolnego tree service, niezaleznie od ograniczen patchy compare.
Zachowuje sciezki, blob/gitlink ID i tryby, bez odczytu tresci plikow.
Feature-owned ReleaseSummaryDiffCollector wybiera zmiany przez konfigurowalny
contains any of (`release-summary.diff.path-contains-any`, domyslnie
`sql,changelog`) po obu sciezkach. ReleaseSummaryPreparation uzupelnia brakujace wybrane diffy przez GitLabRepositoryReadPort,
GitLabVerifiedRepositoryFilePort i JGit, a neutralne
GitLabInstructionContextPort.discoverApplicable dobiera instrukcje po applyTo
na target SHA. Dotychczasowe discovery pozostaje bez zmian dla GitLab Source
i Change Verification. Prompt i evidence zawieraja tylko manifest wybranych zmian i ich roznice,
instrukcje i captured opctx; verified reads oraz instrukcje zachowuja provenance
w dotychczasowym prywatnym runtime bez zmiany publicznego kontraktu V1. Narzedzia
posiadają scope wielu rewizji i opcjonalny captured read session katalogu,
bez wiedzy o Liquibase. Platforma uruchamia przekazany `CopilotRunRequest`
i report tools. Feature po walidacji dopisuje dynamiczne DB_DETAIL_* do
wlasnej session-bound listy dozwolonych sekcji, bez rozszerzenia polityki
platformy. Kontrakt wyniku odroznia kompletna liste Git od AI_ASSESSED.
Wspólne selecty, renderer raportu, fragmenty Markdown i agregacja usage są
wspólnymi mechanizmami frontendu. [Runtime](release-summary-runtime-flow.md)
opisuje konsumentów i kierunek przepływu.
Operational Context Assistance jest kolejnym feature-owned use case'em:
sklada neutralny katalog, ograniczony odczyt GitLaba i platforme AI, ale jego
job, draft i decyzje operatora nie przechodza do `integrations`, `agenttools`
ani `aiplatform`. `integrations.operationalcontext` posiada neutralna walidacje
oraz warunkowy batch zapis kilku dokumentow katalogu z recovery po przerwaniu
procesu. Neutralny katalog GitLab read tools mieszka w `agenttools`, a
ograniczony odczyt i nawigacja repozytorium w `integrations.gitlab`.

Mala `common.PlatformSourceCodeProperties` posiada wymagany
`platform.source-code.default-branch`. Feature'y oraz shared/operator UI config
moga ja konsumowac bez importowania siebie nawzajem; nie powstaje
feature-specific wlasciciel wspolnego defaultu.
`common.RepositoryPathTreeRenderer` formatuje juz pobrane typowane sciezki
repozytorium jako neutralny diagram, uzywany przez initial prompty UX Inspectora
i Operational Context Assistance. Nie pobiera danych ani nie importuje GitLaba,
platformy AI lub feature'ow.

## Docelowe warstwy backendu

### `integrations`

Warstwa posiada:

- properties i konfiguracje klientow zewnetrznych,
- porty, adaptery REST i capability services,
- request/result DTO konkretnej integracji,
- techniczne wyjatki i lokalne zachowania zewnetrznego systemu.

Kazda integracja systemowa trzyma bezposrednio w swoim pakiecie wylacznie
publiczne interfejsy portow. Publiczne modele i bledy rozpoznawane przez
konsumentow naleza do `contract`, a implementacje, konfiguracja i techniczne
modele do odpowiednich podpakietow. Konsumenci poza integracja importuja porty
oraz `contract`; jedynymi wyjatkami konfiguracji sa konkretne properties
aktualizowane przez `api.workspacesettings.WorkspaceSettingsService`.
Port wykonania OpenAPI przyjmuje własny `contract.OpenApiExecution` oraz
`OpenApiArguments`. Binding zawiera operację i captured profil neutralnego
HTTP Auth; root portu nie importuje ani nie ujawnia bezpośrednio typu profilu
innej integracji. Callback i REST reuse'ują ten sam binding.
Przy wysyłce plików feature wiąże oryginały z turą. Callback rozwiązuje referencje według pozycji binarnych z importera i przekazuje wybrane `OpenApiFile` w `OpenApiArguments` poza JSON-em. Kodowanie HTTP należy do adaptera REST.
`IntegrationPackageBoundaryTest` sprawdza wszystkie obecne integracje systemowe,
ich konsumentow oraz inwentarz katalogow, aby nowy system wymagal jawnego
objecia testem.

`integrations.support.http` jest wspolna infrastruktura klientow REST, nie
integracja systemowa, wiec nie podlega regule portow w root. Zawiera
`IntegrationRestClientBuilderFactory` i `IntegrationHttpProperties`. Fabryki
klientow Confluence, Dynatrace, GitLab i Jira oraz transport OpenAPI i
OAuth2/OIDC korzystaja z niej, zachowujac
dotychczasowa polityke TLS i klucz konfiguracji
`integrations.http.ignore-ssl-errors`. Nie zmienia ona globalnych ustawien TLS
JVM. Obie wartości flagi używają JDK HttpClient; lokalny SSLContext z
X509ExtendedTrustManager zmienia wyłącznie weryfikację TLS. Nie ma Apache,
transportu HttpURLConnection ani globalnego przypięcia fabryki Springa.
OpenAPI/Auth zachowują PATCH, limity i brak redirectów. Wbudowany retry GET
JDK jest dopuszczony; aplikacja nie implementuje retry operacji biznesowej.

W `integrations.confluence` pakiet glowny zawiera tylko publiczny
`ConfluencePagePort`. Publiczny wynik odczytu strony lezy w `contract`, adapter
REST w `adapter.rest`, a properties i fabryka klienta w `config`. Konsumenci
zaleza od portu i kontraktu. `api.workspacesettings.WorkspaceSettingsService`
jest waskim wyjatkiem: aktualizuje `ConfluenceProperties` w runtime.
`IntegrationPackageBoundaryTest` egzekwuje te granice dla Confluence.

W `integrations.dynatrace` pakiet glowny zawiera tylko publiczny
`DynatraceIncidentPort`. Zapytanie i wynik evidence leza w `contract`, adapter
REST w `adapter.rest`, a properties i fabryka klienta w `config`. Port udostepnia
status skonfigurowania, wiec incident evidence provider nie importuje
konfiguracji. `api.workspacesettings.WorkspaceSettingsService` pozostaje waskim
wyjatkiem, poniewaz aktualizuje properties w runtime. Test granic pakietow
egzekwuje te regule rowniez dla Dynatrace.

W `integrations.jira` pakiet glowny zawiera tylko `JiraIssuePort`,
`JiraIssueSearchPort` i `JiraIssueStatusHistoryPort`. Publiczne modele
issue/search/status history leza w `contract`, oba adaptery REST w
`adapter.rest`, a properties i fabryka klienta w `config`. Konsumenci
zaleza od portow i kontraktu. `api.workspacesettings.WorkspaceSettingsService`
jest jedynym wyjatkiem dla konfiguracji, poniewaz aktualizuje properties w
runtime. `IntegrationPackageBoundaryTest` egzekwuje te granice dla Jiry.

W `integrations.elasticsearch` pakiet glowny zawiera tylko cztery porty:
`ElasticLogPort`, `ElasticLogSearchPort`, `ElasticLogCsvImportPort` i
`ElasticConnectionAvailabilityPort`. Publiczne modele oraz bledy rozpoznawane
przez API i feature leza w `contract`, HTTP w `adapter.rest`, import CSV w
`adapter.csv`, zlozone search i availability w `service`, techniczne kryteria
w `internal`, a konfiguracja w `config`. API, MCP i Incident Analysis zaleza od
portow oraz kontraktu. `api.workspacesettings.WorkspaceSettingsService` jest
jedynym wyjatkiem dla properties, poniewaz aktualizuje je w runtime.
`IntegrationPackageBoundaryTest` egzekwuje te granice dla Elasticsearch.

W `integrations.database` pakiet glowny zawiera tylko
`DatabaseDiagnosticPort` i `DatabaseSqlPolicyPort`. Typowane requesty,
wyniki, scope i operatory sa w `contract`. Routing, odczyt metadanych oraz
wykonanie zapytan JDBC mieszcza sie w `adapter.jdbc`; serwis diagnostyki,
SQL guard, masking i limiting sa w `service`, techniczne modele metadanych
w `internal.metadata`, a properties w `config`. API i MCP wywoluja port
diagnostyki; Incident Analysis odczytuje dopuszczenie raw SQL przez port policy.
Integracja nie tworzy globalnego `spring.datasource` i zachowuje readonly
execution.
`IntegrationPackageBoundaryTest` egzekwuje te granice dla Database.

W `integrations.operationalcontext` pakiet glowny zawiera wylacznie porty
odczytu katalogu, search, ownership, read models, walidacji, repository paths,
ustawien i maintenance. Publiczne modele katalogu, snapshotu, query,
mutacji i bledow leza w `contract`. Stateless query filtruje captured snapshot
bez ponownego odczytu storage. Neutralne implementacje search, ownership,
read models, walidacji i maintenance leza w `service`, lokalne YAML/storage
oraz atomic mover w `adapter.local`, techniczne typy snapshotu w `internal`,
a properties w `config`. API, tools i feature'y zaleza od portow i `contract`.
Warunkowy batch write nadal waliduje caly kandydat oraz publikuje wiele
dokumentow jako jedna logiczna decyzje z recovery. `IntegrationPackageBoundaryTest`
egzekwuje granice pakietu i importow konsumentow.

W `integrations.gitlab` pakiet glowny zawiera tylko porty. Waskie porty
repozytorium rozdzielaja project/code search, read, tree, revision, merge
requests i instruction inventory; porty zlozonych operacji obejmuja branch,
endpoint inventory, source resolve, OpenAPI, use case i frontend discovery.
`GitLabRepositoryPort` pozostaje kontraktem zgodnosci dla konsumentow
korzystajacych z kilku operacji. Publiczne modele, requesty, wyniki i bledy
leza w `contract` oraz jego podpakietach, REST w `adapter.rest`, properties
i fabryki w `config`, cache tree w `internal`, a serwisy w `service`.
Konsumenci poza integracja importuja porty i kontrakty; wyjatkiem jest
`api.workspacesettings.WorkspaceSettingsService`, ktory aktualizuje properties
w runtime. `IntegrationPackageBoundaryTest` sprawdza obie granice.

Adapter REST interpretuje `X-Gitlab-File-Path` jako zadana sciezke tylko wtedy,
gdy naglowek jest z nia identyczny albo przedstawia dokladnie jej bajty UTF-8
odczytane jako Latin-1. Nie dekoduje procentow ani nie zamienia plusow na
spacje. Inna wartosc pozostaje niezgodna dla verified read. Ta lokalna
interpretacja HTTP nie zmienia kontroli scope'u, rewizji, rozmiaru, hasha
ani kompletnej tresci w `GitLabVerifiedRepositoryFileReader`. Konsumenci
nadal odpowiadaja za swoja polityke niekompletnych zrodel.

`integrations.gitlab.service.frontend` jest przykladem takiej reusable capability:
wyszukuje jeden produkcyjny lancuch Angular
`bootstrapApplication(...) -> provideRouter(...)`, buduje route graph przez
targeted reads przez porty repozytorium, a screen reachability rozwija
effective route chain wybranego ekranu, routowane poddrzewo view targets, BFS
osiagalnych komponentow oraz kanoniczny rejestr faktycznie uzytych zaleznosci.
Resolver selected route/view subtree pozostaje prywatnym seedem reachability;
template'y osiagalnych komponentow sa zachowywane jako evidence. Integracja nie
udostepnia pelnego screen source context ani traversal wszystkich importow.
Symbol slices zachowuja tylko osiagalne deklaracje i potrzebne importy, a
nieosiagniety frontier jest jawnym zadaniem dalszego targeted research.
Integracja nie zna UI Explorer, API, Copilota ani kontraktu raportu. Nie
listuje calego repository i nie ma inventory fallbacku. Statyczne heurystyki
zwracaja typed diagnostics, semantyczne coverage i source revision
rozstrzygnieta dla refa bez metadanych pliku; nie uruchamiaja ani nie kompiluja
badanego frontendu. Lokalny resolver moze targeted odczytac `tsconfig*.json`,
rozwiazac ograniczone aliasy `baseUrl`/`paths`, importy, re-exporty i statyczne
modele tras. Dla extensionless module specifier zachowuje deterministyczne
`module.ts` przed `module/index.ts`, zatrzymuje sie po pierwszym trafieniu,
cache'uje resolution i obsluguje direct dynamic import jako default-export
lazy target. Obsluguje tez local lazy factory przez named/default import oraz
statyczne splaszczenie literalnych pol `routes` przez `reduce/flatMap`.
Traversal domyka `children/loadChildren` przed targetami widokow,
zeby koszt szerokiego katalogu komponentow nie odcinal dalszej topologii tras.
Budzet pozostaje twardo ograniczony, a wyczerpanie lacznego limitu zatrzymuje
dalsze odczyty bez kaskady wtornych diagnostics.
Nie jest to generyczny TypeScript runtime ani powod do
przenoszenia logiki parsera do feature'a.

Ten sam adapter ma byc mozliwy do wywolania przez evidence provider, tool,
shared/operator API albo kolejny feature.

`features.uiexplorer.catalog` jest feature-owned composition boundary nad
Operational Context i `integrations.gitlab`: rozwiazuje system do
jednego primary repository, przekazuje ukryty GitLab scope do integracji i
mapuje wynik na publiczny katalog bez danych repository. Publiczne DTO w
`features.uiexplorer.api` i `contract` nie importuja klas integracji.

`features.uiexplorer.context` jest feature-owned pipeline nad wybranym
katalogowym ekranem. Rozwiazuje hidden repository scope przez katalog
frontendu, ponownie szuka widoku na branchu bez porownania SHA, wywoluje neutralny screen
reachability builder i mapuje wynik BFS na wewnetrzny kontekst, coverage
aktywnych sekcji oraz publiczne `AnalysisEvidenceSection`. Route chain,
component slices i deduplikowane dependency slices zasilaja logical artifacts;
research gaps steruja dalszym targeted research i nie sa automatycznie
mapowane na biznesowe `visibilityLimits`. Publiczne evidence nie ujawnia
hidden repository scope i nie importuje kontraktow integracji.

`features.uiexplorer.ai.preparation` jest feature-owned granica przygotowania
AI. Buduje logical artifacts v9 z requestem, katalogowym ekranem, czytelnym
outline reachability, warstwowym source materialem w porzadku BFS/discovery,
coverage i kontraktami wyniku. Grupowanie deduplikuje tylko identyczne importy
i body w obrebie jednego pliku; wszystkie odmienne body, slice refs, symbole,
metody, relacje i omission markers pozostaja w artefakcie. Klasyfikuje opis
uzytkownika i source slices jako untrusted evidence,
renderuje kazdy artifact w feature prompcie dokladnie raz w kolejnosci pracy
oraz dodaje starter guidance wskazujace trzy runtime skills.
Preflight widoczny w UI pokazuje dokladna tresc promptu i rozmiary artefaktow.
Reuse'uje jedynie neutralny model
`CopilotRenderedArtifact` i mapper tresci z `aiplatform`; nie uruchamia sesji,
nie wybiera tools i nie dodaje semantyki UI Explorer do platformy.

`features.uiexplorer.ai.readiness`, `report`, `chat` i `copilot` posiadaja runtime
konkretnego feature'a: readiness aktywnych sekcji, initial `AnalysisReport`,
hidden repository/report scope, default-deny allowliste, goal-driven targeted
GitLab fallback bez feature'owego limitu call count oraz zlozenie
`CopilotRunRequest`. Preferowany route tool przyjmuje bezpieczny screen
`sliceRef`; TypeScript tool przyjmuje naturalny plik/typ albo dokladny import,
opcjonalne `memberNames` i `reason`. Repository/branch i rejestr
dozwolonych targetow pozostaja w hidden context. Generyczny search/read jest
fallbackiem tylko dla luki bez gotowego route lub TypeScript targetu.
Assembler buduje dodatkowo krotkie durable system instructions z kanonicznego
report contract oraz wybranego ekranu/brancha. Neutralny runtime
mapuje je na SDK, ale nie importuje ani nie interpretuje kontraktow UI
Explorera. Duze source artifacts nie sa w tym kanale duplikowane.
Scope/ref/path validation, limity pojedynczego transferu i platformowy timeout
pozostaja technicznymi zabezpieczeniami. Provider reuse'uje neutralne
preparation/execution z `aiplatform`, frontend tools z `agenttools` i
platformowe report tools. Zapisany raport jest walidowany wobec deterministic
oraz captured tool evidence i deterministycznie projektowany na
`UiExplorerResultResponse`; finalna odpowiedz tekstowa nie jest kontraktem
wyniku. Follow-up `chat` wznawia te sama sesje z biezacym raportem i
repository scope na wybranym branchu; report tools moga go zmienic
po jawnej prosbie operatora. `features.uiexplorer.job`
uruchamia ten provider asynchronicznie, przechowuje atomowy snapshot krokow,
evidence, activity, usage, result i report oraz mapuje kontrolowane stany
terminalne. `features.uiexplorer.job.localworkspace` posiada feature codec i
sanitizer, prywatny continuation snapshot oraz history chat handler, mapuje
terminalny snapshot na neutralny `LocalAnalysisRunRecord` i zapisuje go przez
`LocalAnalysisRunStore`. Neutralny `LocalAnalysisRunOperationGuard` chroni
caly turn i delete. Shared History API oraz
`localworkspace` nie importuja UI Explorer. Platforma, tools i integracje nie
importuja tych pakietow. `features.uiexplorer.job.export` posiada odrebny
portable contract i odczytuje feature-owned local envelope tylko jako fallback
po restarcie. `features.uiexplorer.job.importing` waliduje i sanitizuje
niezaufany portable payload, po czym zapisuje nowy read-only run przez port
persistence feature'a; nie importuje shared `api.analysisruns`. Wspolne
`shared.ai.chat` posiada wylacznie neutralny stan wiadomosci i capture
evidence/activity/feedback, uzywany także przez Incident i Flow.

`frontendcatalog` posiada neutralne rozpoznanie zarejestrowanego frontendu z
Operational Context, katalog widokow nad `integrations.gitlab` oraz
trwaly cache publicznego neutralnego katalogu po zakonczonym discovery. Cache
zalezy od `localworkspace.storage`, jest kluczowany przez repository scope,
ref i limity oraz obsluguje jawny scoped refresh. Publiczny katalog zachowuje
`dataCollectedAt` na cache hit i aktualizuje go przy refresh. Pakiet nie importuje
feature'ow, API, tools ani platformy AI. UI Explorer mapuje ten katalog na
swoj publiczny kontrakt przez adapter, a UX Inspector korzysta z niego bez
importowania UI Explorera.

`features.uxinspector` posiada capture v1, pamieciowy snapshot i REST ingress,
target resolution, source binding,
kanoniczny prompt, feature-owned builder czteropoziomowego drzewa nazw sciezek
oraz jego neutralne formatowanie przez `common`,
narzędzia `uxi_*` przypisane do wybranego elementu oraz politykę odczytu
repozytoriów w skonfigurowanej grupie GitLab i jej podgrupach. Z katalogu
Operational Context pobiera wzorce URL, które pomagają AI wybrać repozytorium
backendu. Narzędzia trasy i symboli TypeScript działają w wybranym frontendzie.
Pakiet odpowiada też za raport z jedną sekcją, job oraz import i eksport.
Typowane DTO capture i opcjonalnych
blokow, lokalny scisly Jackson, Bean Validation oraz sanitizery pozostaja
wewnatrz feature'a. Wspolny reader koperty stosuje ten sam preflight capture
przy imporcie, eksporcie zapisanego runu i continuation; nie zmienia globalnego
ObjectMappera ani kontraktow shared DTO raportu.
Feature posiada skill store-grounding oraz manifest HTTP; neutralny snapshot
i tools historii HTTP sa w `localworkspace.analysisruns`, a formatowanie JSON
w `common`. Nie posiada feature-specific narzedzia do nawigacji lub czytania
pliku z repozytorium.
Moze zalezec od `frontendcatalog`, `integrations`, `agenttools`, `aiplatform`,
`shared`, `localworkspace` i `common`; zadna z tych warstw nie importuje UX Inspectora.
Publiczny kontrakt wyniku nie importuje integracji. Sibling guard zabrania
obu kierunkow zaleznosci pomiedzy UX Inspectorem i UI Explorerem.

Warstwa nie posiada:

- promptow i skilli,
- evidence pipeline,
- tooli ani MCP exposure,
- Copilot SDK runtime,
- job state i workflow feature'a.

### `agenttools`

Warstwa posiada:

- neutralne nazwy i kontrakty tools,
- Spring AI/MCP exposure capability,
- mapowanie session-bound hidden context do scope'u integracji,
- delegacje do `integrations`,
- neutralne input/output DTO potrzebne wielu runtime'om agenta.

`agenttools.gitlab.frontend.mcp` deleguje do
`integrations.gitlab` i wystawia route branch slice oraz TypeScript
symbol slice. Model nie wybiera repository ani refa. Route branch safe ref
zwraca wybrane poddrzewo kontenera. Dla TypeScriptu model kopiuje naturalny
plik/typ z artifactu albo wspolrzedne oryginalnego importu ze zwroconego kodu;
wrapper akceptuje je tylko wtedy, gdy wskazuja target z session-bound hidden
allowlisty, i pozwala ograniczyc wynik do dozwolonych `memberNames`. Screen Reachability pozostaje
deterministycznym inputem initial promptu i nie jest dublowany przez MCP.

MCP jest tylko sposobem ekspozycji capability. Tool nie moze zakladac, ze
wywoluje go Incident Analysis albo Copilot SDK.
GitLab repository read tools wspoldziela rozstrzyganie exact/prefix sciezek;
fallback do kolejnego kandydata nastepuje tylko dla 404. Blad dostepu,
serwera lub transportu pozostaje jawnym bledem odczytu.

Warstwa nie posiada:

- promptow, skilli i response parserow,
- feature-specific heurystyk oraz evidence mapping,
- job state,
- mechaniki sesji konkretnego providera AI.

### `aiplatform`

Warstwa posiada neutralna mechanike uruchamiania AI:

- lifecycle i konfiguracje sesji providera,
- przygotowanie technicznego runtime z inputu feature'a,
- allowliste tools i blokady workspace,
- invocation handler, eventy, policy contracts i budzety,
- hidden context jako mechanizm,
- session-bound evidence store,
- model/options catalog,
- neutralna, konfigurowalna polityke context tier: estymowany preflight `AUTO`,
  feature-owned `LONG_CONTEXT_REQUIRED` oraz typed weryfikacje efektywnego tieru
  przed pierwszym `sendAndWait`; user-visible lifecycle koreluje zazadany tier,
  stan model RPC i rzeczywisty limit okna z `session.usage_info`, a kontrolowany
  runtime upgrade wykonuje co najwyzej jeden abort/resume tego samego
  `sessionId`, po resume jawnie aktywuje tier przez waskie
  `session.options.update` i nie wysyla ponownie initial promptu,
- user-visible usage i techniczne wykonanie requestu.

Feature przekazuje platformie prompt, guidance do uzycia skilli, available
tools, hidden context, policy, evidence sink i kontrakt obslugi odpowiedzi.
Platforma sama udostepnia wszystkim sesjom pelny katalog runtime skilli, ale
nie wybiera incidentowego workflow, promptu, tooli ani response contractu i
nie traktuje `correlationId` jako uniwersalnego inputu.

### `features.<feature>`

Feature posiada:

- publiczny request i result contract use case'u,
- API, job/run state i orchestration,
- deterministic context albo evidence pipeline,
- prompt, tresc skilli, guidance ich uzycia i result parser,
- feature-owned tool policy i hidden scope,
- mapowanie tool evidence na rezultat dla operatora,
- feature-specific persistence codec i UI mapping.

Feature moze korzystac z reusable warstw, ale nie importuje innego
`features.<sibling>`. Reuse podobnych fragmentow dwoch feature'ow zaczyna sie
od porownania semantyki i ownership; wspolny kod powstaje dopiero po
potwierdzeniu stabilnego kontraktu.

### `api`

`api.*` jest globalnym shared/operator API dla endpointow wspolnych wielu
ekranom albo bedacych stabilna fasada nad platforma i integracjami.

Feature-specific endpoint pozostaje przy `features.<feature>.api`.
Shared/operator API nie orkiestuje feature'a i nie jest importowane przez
feature. Globalny `ApiExceptionHandler` jest waskim composition boundary i
moze mapowac feature-specific exception na wspolny HTTP error contract; nie
upowaznia to pozostalych `api.*` do importowania flow, DTO ani services
feature'a.

### `shared`

`shared` posiada male, stabilne kontrakty uzywane przez co najmniej dwa
feature'y albo warstwy, np.:

- evidence,
- AI usage i activity,
- user-facing tool feedback,
- neutralne fragmenty run projection.

Nie jest magazynem przypadkowych DTO. Typ pozostaje przy swoim wlascicielu,
jezeli wspoldzielona jest tylko jego nazwa albo ksztalt, a nie semantyka.

### `common`

`common` posiada male helpery techniczne bez domenowego ownership, np.
bezpieczne parsowanie payloadu. Nie zawiera orchestration, kontraktow feature'a
ani integracji.

`common.documents.DocumentAttachmentPreparer` współdzieli preparację plików
między załącznikami System Assistanta i operator API File Reader. Renderuje PDF
przez `PdfPageRenderer`, przekształca BMP do PNG, a pozostałe formaty przekazuje
w postaci natywnej. Callback OpenAPI używa tego samego kodu do przygotowania PDF i obrazów.
Preparacja jest niezależna od SDK, sesji, storage i modelu. `DocxContentReader` zapewnia techniczny odczyt/pojedynczą walidację
dokumentu dla narzędzi OpenAPI i podglądu operatora.

### `localworkspace`

Warstwa posiada neutralny lokalny zapis:

- ustawien i token references,
- indeksu i kopert runow,
- bezpiecznych operacji na sciezkach i plikach.

Feature posiada codec swojej zawartosci i decyduje, czy zapis wspiera
kontynuacje. Local workspace nie importuje feature'ow i nie jest durable job
queue.
Magazyn `localworkspace.settings` szyfruje ustawienia konta Windows przez
DPAPI. JSON innych magazynów i szyfrogram ustawień korzystają ze wspólnej
podmiany pliku docelowego przez plik tymczasowy. Przy
`AccessDeniedException` podmiana jest ponawiana maksymalnie do pieciu prob,
z przerwa 50 ms pomiedzy probami. Trwaly blad jest propagowany, a przerwanie
oczekiwania konczy ponowienia i zachowuje flage przerwania watku. Plik
tymczasowy jest sprzatany takze po nieudanym zapisie.
`localworkspace.analysisruns.LocalAnalysisRunSnapshotWriter` buduje neutralny
rekord v1 i wpis indeksu z metadanych dostarczonych przez feature. Feature nadal
tworzy koperte eksportu, nazwe runu i stan kontynuacji.
Opcjonalne `LocalAnalysisRunStoreSnapshot` jest wspolnym polem `run.json`
oddzielonym od koperty eksportu. `localworkspace.analysisruns.tools` udostepnia
neutralne narzedzia `run_store_list_paths` i `run_store_read_value`, ktore
czytaja to pole po ID runu i JSON Pointer. Feature decyduje, kiedy snapshot
zapisac i czy dolaczyc tools do swojej sesji AI.

## Docelowy graf importow backendu

Strzalka oznacza, ze pakiet po lewej moze importowac pakiet po prawej:

```mermaid
flowchart LR
    FEATURES["features.*"] --> AIPLATFORM["aiplatform"]
    FEATURES --> AGENTTOOLS["agenttools"]
    FEATURES --> INTEGRATIONS["integrations"]
    FEATURES --> SHARED["shared"]
    FEATURES --> LOCALWORKSPACE["localworkspace"]
    FEATURES --> COMMON["common"]

    API["api"] --> AIPLATFORM
    API --> INTEGRATIONS
    API --> SHARED
    API --> COMMON
    API -. "global error mapping only" .-> FEATURES

    AIPLATFORM --> AGENTTOOLS
    AIPLATFORM --> SHARED
    AIPLATFORM --> COMMON

    AGENTTOOLS --> INTEGRATIONS
    AGENTTOOLS --> SHARED
    AGENTTOOLS --> COMMON

    INTEGRATIONS --> SHARED
    INTEGRATIONS --> COMMON

    LOCALWORKSPACE --> SHARED
    LOCALWORKSPACE --> COMMON
```

Dozwolone krawedzie sa waskie: obecność strzalki nie oznacza, ze kazdy pakiet
powinien importowac wszystkie typy warstwy docelowej.

## Zakazane kierunki backendu

```text
integrations -> agenttools
integrations -> aiplatform
integrations -> features.*
integrations -> api
integrations -> localworkspace

agenttools -> aiplatform
agenttools -> features.*
agenttools -> api
agenttools -> localworkspace

aiplatform -> features.*
aiplatform -> api
aiplatform -> integrations
aiplatform -> localworkspace

api -> features.* poza globalnym mapowaniem typow bledow
features.* -> api
features.<feature> -> features.<sibling>

shared -> integrations / agenttools / aiplatform / features.* / api
common -> integrations / agenttools / aiplatform / features.* / api
localworkspace -> features.* / api / aiplatform / agenttools / integrations
```

Produkcyjny i testowy root `analysis.*` jest zamkniety. Nowe klasy i testy
trafiaja do aktualnego wlasciciela kontraktu.

## Runtime ownership

Runtime ownership nie jest tym samym co graf importow. Strzalka ponizej
oznacza inicjowanie albo delegowanie wykonania; wynik moze wrocic do callera
bez tworzenia odwrotnej zaleznosci pakietowej.

```mermaid
flowchart LR
    UI["Operator UI"] --> FEATUREAPI["features.<feature>.api"]
    UI --> SHAREDAPI["api.*"]

    FEATUREAPI --> RUN["feature job/run orchestration"]
    RUN --> CONTEXT["feature context/evidence"]
    CONTEXT --> INTEGRATIONS["integrations"]

    RUN --> PREPARATION["feature AI preparation"]
    PREPARATION --> RUNTIME["aiplatform"]
    RUNTIME --> TOOLS["agenttools"]
    TOOLS --> INTEGRATIONS

    RUN --> WORKSPACE["localworkspace"]
    SHAREDAPI --> RUNTIME
    SHAREDAPI --> INTEGRATIONS
```

Feature pozostaje composition rootem swojego use case'u. Platforma i tools
wykonuja przekazana konfiguracje; nie rekonstruuja decyzji feature'a z nazw
tooli, evidence albo endpointu.

Config Drift Viewer realizuje ten graf bez dodatkowej warstwy
posredniej: feature posiada parsing/diff, orchestration, prompt, skille,
policy, persistence codec i API; korzysta z nazwanej integracji GitLab dla
repozytorium konfiguracji, neutralnego GitLaba i Operational Context dla
`DEEP`, platformy Copilot oraz `localworkspace`. Test architektoniczny blokuje
importy do sibling feature'ow i odwrotne zaleznosci reusable warstw. Dodatkowa
regula zabrania pakietowi
`features.configdriftviewer.ai` importowania operatorskiej
`deterministic.projection` z dokladnymi wartosciami oraz warstwy
`presentation`; adnotacje DEEP sa laczone dopiero poza granica AI.

Technical Change Assessment celowo posiada wlasna orchestration obok Behavior Change Assessment. Oba feature'y moga korzystac z tych samych neutralnych
integracji i platformy, ale nie importuja siebie wzajemnie. Powtorzenie
feature-owned lifecycle zapewnia niezaleznosc assessmentow:
usuniecie jednego algorytmu nie zmienia kontraktu drugiego.

Oba assessmenty korzystaja z neutralnego
`aiplatform.copilot.runtime.context.CopilotInitialContextModelSelector` przed
utworzeniem sesji jednostki. Feature posiada tylko pary model/effort w
properties i zapis decyzji w job state; estymator, limity katalogu oraz
wybor/wymaganie tieru pozostaja w platformie. Platforma nie rozpoznaje Jira,
MR ani nazw assessmentow. Capability jest jawnie wywolywana tylko przez
konsumentow posiadajacych konfiguracje overflow, bez zmiany pozostalych sesji.

## Frontend

Docelowy kierunek zaleznosci Angulara:

```text
app shell / routes
  -> features/<feature>
  -> components
  -> core

features/<feature> -> components + core
components -> core
core -> Angular/framework/external libraries
```

Zasady:

- `core` zawiera neutralne modele, serwisy, auth i shared state; nie importuje
  feature pages,
- `components` zawiera reusable elementy workflow operatora i nie importuje
  dedykowanych feature'ow,
- feature posiada request/result models, copy, page orchestration i
  feature-specific presentation,
- feature nie importuje komponentow ani modeli rodzenstwa,
- shell jest composition rootem routingu i nawigacji; nie przenosi semantyki
  jednego feature'a do wspolnego serwisu,
- `frontend/public/browser-tools` jest framework-neutralnym, statycznym shellem
  akcji uruchamianych na badanej stronie; nie importuje Angulara ani klienta
  API i przekazuje UX capture albo wskazowke widoku UI Explorera do
  dedykowanych receiverow feature'ow; wspolny matcher route/komponentu
  nalezy do frontendowego `core`,
- podobny wyglad nie jest wystarczajacym powodem ekstrakcji; wspolny komponent
  musi miec wspolna semantyke, input i lifecycle.

## Jak usuwac cykle

Usuwaj cykl przez przeniesienie kontraktu do jego rzeczywistego wlasciciela:

1. nazwij semantyke typu i wszystkich konsumentow,
2. wybierz najnizsza warstwe, ktora moze byc wlascicielem bez importu w gore,
3. przenies kontrakt i zaktualizuj wszystkich konsumentow,
4. dodaj test blokujacy powrot zlej krawedzi.

Nie przenos typow do `shared` albo `common` tylko po to, aby kompilacja
przeszla.

## Enforcement

`PackageDependencyGuardTest` lub rownowazne reguly maja:

- blokowac nowe klasy w zamknietym `analysis.*`,
- blokowac importy reusable warstw do `features.*`,
- blokowac zaleznosci sibling feature -> sibling feature,
- blokowac importy `integrations -> agenttools/aiplatform/api`,
- blokowac importy `agenttools -> aiplatform`,
- blokowac aplikacyjne zaleznosci z `shared` i `common`,
- byc wzmacniane inkrementalnie wraz z usuwaniem jawnego driftu.

Zmiana grafu zaleznosci jest zmiana architektoniczna. Wymaga aktualizacji tego
dokumentu, testu architektonicznego oraz zatwierdzonego planu zgodnego z
`../AGENTS.md`.

## Kryterium zgodnosci nowego feature'a

Nowy feature jest zgodny z architektura, gdy:

- ma wlasny request, result, prompt, skille i policy,
- sklada neutralny runtime zamiast kopiowac Incident Analysis,
- wybiera capability z `agenttools` i `integrations`,
- reuse'uje wspolne modele oraz UI tylko tam, gdzie semantyka jest wspolna,
- nie wymaga dodania swojej semantyki do platformy, tools ani sibling
  feature'a,
- jego usuniecie nie wymaga zmiany reusable warstw poza usunieciem
  niewykorzystywanych rozszerzen.

## Operational Context navigation

`integrations.operationalcontext.OperationalContextNavigationPort` udostepnia
read-only projekcje w `contract.OperationalContextNavigation`. Jej mechanika
mieszka w `service` nad istniejacym relation index. MCP, shared/operator API,
incident matching i Config Drift DEEP korzystaja z portu/kontraktu, bez
importowania implementation service. Code-search read model reuse'uje te
sama projekcje wewnatrz integracji. Feature-owned wagi i polityki pozostaja
u konsumentow; integracja nie importuje tools, API, feature'a ani Copilota.

`OperationalContextToolMapper` korzysta rowniez z istniejacego
`OperationalContextCodeSearchPort` do jednakowej projekcji scope'ow
wszystkich typow encji. Nie importuje buildera ani operator DTO. Repozytoria
i ich granice sa serializowane osobno per scope.

`agenttools.operationalcontext.mcp.OperationalContextToolDetailProjection`
jest stateless prezentacja AI: wybiera defaulty typow, grupuje indeks celow
i oddziela focused odczyty. Nie zmienia portow ani operator DTO i nie
przejmuje algorytmu wyboru scope'ow, ownershipu albo autoryzacji.
