# Incident Analysis Runtime Flow

Initial i follow-up mogą doczytać historię kodu przez `gitlab_list_repository_commits`
i `gitlab_read_commit_diff`, przy istniejącym group/branch/application scope.
Potwierdzone SHA i parent SHA są dostępne przez dotychczasowe file/chunk reads.
Jedna jawna allowlista zawiera też report patch/chunk; coverage i konfiguracja
nadal określają dostępność capability. Zwykłe pytanie nie zmienia raportu.
Guidance historii jest w opisach tools, bez dopisku w prompcie rozmowy.
Kontrakt i luki: [historia kodu GitLab](gitlab-code-history-tools.md).

Ten dokument opisuje aktualny przeplyw pierwszego feature'a platformy:
analizy incydentu dla job API, evidence pipeline i providera AI opartego o
Copilot SDK.

Nie opisuje calego produktu ani runtime Flow Explorera i Change Verification.
Kolejne feature'y, np. functional logic explorer i natural-language data
diagnostics, powinny reuse'owac
`aiplatform`, `agenttools`, `integrations` i shared/operator API, ale miec
wlasny runtime flow i result contract.

## 1. Publiczne wejscia

```http
POST /api/analysis/jobs
GET /api/analysis/jobs/input-options
GET /api/analysis/jobs/{analysisId}
POST /api/analysis/jobs/{analysisId}/chat/messages
GET /analysis/ai/options
```

Job request dla UI jest multipart/form-data. Niesie `source`, opcjonalny opis
obserwowanego problemu `problemDescription` (maksymalnie 4000 znakow),
opcjonalne preferencje wykonania AI (`model`, `reasoningEffort`) oraz
wejscie wymagane przez wybrane zrodlo logow:

- `source=ELASTICSEARCH` wymaga `correlationId` i kompletnej konfiguracji
  Elasticsearch/Kibana,
- `source=CSV_UPLOAD` wymaga `logFile`; CSV jest walidowany i mapowany
  deterministycznie przed utworzeniem joba.

Opis jest dostepny dla obu zrodel. Pusty tekst albo tekst zlozony z samych
bialych znakow jest pomijany; nie zastepuje wymaganego wejscia logow i nie
wyznacza `environment`, `gitLabBranch` ani `gitLabGroup`.

`GET /api/analysis/jobs/input-options` zasila UI informacja, czy sciezka
Elasticsearch jest dostepna. CSV upload pozostaje dostepny niezaleznie od
konfiguracji Elasticsearch/Kibana. Pozostale scope'y sa ustalane przez backend:

- `environment` z evidence runtime/deployment,
- `gitLabBranch` z deployment context,
- `gitLabGroup` z konfiguracji,
- DB scope z resolved environment i konfiguracji database tools.

Przed uruchomieniem AI feature buduje tez hidden allowliste GitLaba z
kanonicznych systemow dopasowanych w operational context evidence. Obejmuje
ona wszystkie wykryte `internal-service` majace code-search scope, rowniez gdy
CSV lub evidence zawiera wiele neutralnych CRM service/container/deployment
names. Ta allowlista jest domyslnym zakresem, gdy AI nie poda
`applicationNames`; nie jest jednak sufitem dla jawnego rozszerzenia analizy.
Jawnie podane `applicationNames` moga wskazac dodatkowy CRM system tylko
wtedy, gdy istnieje on w operational context i ma `codeSearchScope`.

Operational context tools nie dostaja `correlationId`, `environment`,
`gitLabGroup` ani `gitLabBranch` jako model-facing input. Czytaja neutralny
katalog z `integrations.operationalcontext`; jedynym argumentem operatorskim
poza parametrami browse/search/detail jest opcjonalny `reason`.

Wybor modelu i `reasoningEffort` trafia tylko do konfiguracji sesji AI. Nie
jest evidence, nie zmienia `environment`, `gitLabBranch`, `gitLabGroup` ani
hidden `ToolContext`.

`GET /analysis/ai/options` jest osobnym shared/operator API do pobrania
katalogu modeli dla UI. Nie jest krokiem incident job flow. Fasada w
`api.aioptions` mapuje platformowy katalog modeli z
`aiplatform.copilot.runtime.options` na generyczne DTO aplikacji. Platformowy
provider uzywa `CopilotClient.listModels()` i cache'uje wynik; jesli SDK jest
chwilowo niedostepne, zwraca tylko skonfigurowane domysly. Neutralne
preferencje requestu mieszkaja w `shared.ai`.

`POST /api/analysis/jobs/{analysisId}/chat/messages` jest dostepny dopiero po
`COMPLETED`. Request niesie tylko tresc wiadomosci operatora. Scope follow-up
(`correlationId`, `environment`, `gitLabBranch`, `gitLabGroup`) pochodzi z
zakonczonego joba i ukrytego requestu AI zapisanego po finalnej analizie.

Status PAT Copilota jest dostepny przez shared/operator API:

```http
GET /api/auth/github/status
```

Operator zapisuje fine-grained PAT (`github_pat_`) w Workspace Settings.
Backend odczytuje go stamtad przy kazdym nowym uruchomieniu i kontynuacji.
Frontend nie dostaje tokena poza ekranem ustawien ani SDK-specific typu.

`AnalysisJobFacade` przed utworzeniem joba sprawdza, czy aktualny PAT jest
dostepny. `AnalysisAiAuthRef` pozostaje niejawna, nietajna referencja do
Workspace Settings; do background flow nie trafia token. Follow-up chat
reuse'uje `authRef` zapisany w `InitialAnalysisRequest`, ale runtime zawsze
odczytuje aktualny PAT z Workspace Settings.

Pozostale shared/operator wejscia, np. `/api/database/*`,
`/api/operational-context/*`, GitLab/Elasticsearch helper endpoints i route'y
Tool Workbench (`/database`, `/operational-context`, `/elastic`, `/gitlab`,
`/jira`, `/confluence`), nie sa krokami incident runtime flow. To osobne
fasady nad reusable capability albo widoki utrzymaniowe dla operatora.

## 2. Orkiestracja wysokiego poziomu

`AnalysisOrchestrator` wykonuje flow:

1. dostaje od job service feature-owned `AnalysisLogInput`,
2. tworzy `AnalysisContext`,
3. uruchamia deterministic evidence collector,
4. buduje `InitialAnalysisRequest`,
5. wywoluje `InitialAnalysisProvider.prepare(request)`,
6. zapisuje `prepared.prompt()` w stanie joba,
7. uruchamia `InitialAnalysisProvider.analyze(prepared, listener)`,
8. mapuje odpowiedz AI, tool evidence, tool feedback i activity trace do
   response/job state,
9. zamyka prepared analysis.

Prepared analysis gwarantuje, ze prompt widoczny w UI/debug jest tym samym
promptem, ktory poszedl do Copilota.

`AnalysisJobFacade` po utworzeniu `AnalysisJobState` zapisuje pierwszy
snapshot lokalnego runu w local workspace jako `QUEUED`, a listener progresu
nadpisuje ten sam `runs/<analysisId>/run.json` kolejnymi snapshotami. Dzieki
temu operator moze zamknac UI i wrocic do ostatniego znanego stanu, o ile
backend dalej dziala. Nie jest to durable worker queue: po restarcie backendu
plik pozostaje historia UI/exportu, ale sam background job nie jest wznawiany.

Ownership jest po stronie kodu, ktory wywolal `prepare(request)`.
`AnalysisOrchestrator` uzywa try-with-resources i zamyka prepared analysis po
zakonczeniu kroku AI. `analyze(prepared, listener)` oraz gateway SDK nie
zamykaja obiektu przekazanego przez caller.

## 3. Evidence pipeline

Evidence collector pracuje na `AnalysisContext` i zwraca liste
`shared.evidence.AnalysisEvidenceSection`.

Typowy przebieg:

1. log evidence w sekcji `elasticsearch/logs`:
   - REST search Elasticsearch/Kibana po `correlationId`, albo
   - uploaded CSV entries po walidacji i mapowaniu,
2. deployment context resolution,
3. po deployment context mozliwy rownolegly fan-out:
   - Dynatrace runtime signals,
   - GitLab deterministic resolved code evidence,
4. operational context matching,
5. opcjonalne sekcje uzupelniajace.

Provider evidence powinien izolowac adapter-specific modele. Na granicy AI
zostaja tylko generyczne DTO z `shared.evidence`: `AnalysisEvidenceSection`,
`AnalysisEvidenceItem` i `AnalysisEvidenceAttribute`.

Nazwa sekcji `elasticsearch/logs` pozostaje wspolnym kontraktem downstream,
nawet gdy logi przyszly z CSV. Dzieki temu deployment context, Dynatrace,
GitLab deterministic, operational context, prompt i coverage nie rozgaleziaja
sie po zrodle logow.

## 4. Przygotowanie Copilota

`CopilotIncidentInitialPreparationService` buduje
`CopilotInitialAnalysisPreparation`. Ten adapter implementuje
`InitialAnalysisPreparation` i zawiera neutralna techniczna sesje
`CopilotPreparedSession`.

Preparation obejmuje:

- wyliczenie `CopilotIncidentEvidenceCoverageReport`,
- zbudowanie `CopilotIncidentToolAccessPolicy`,
- zaladowanie runtime skills, z `incident-analysis-orchestrator` jako
  preferowanym starterem diagnostyki oraz dedykowanymi skillami kontraktu
  wyniku i narzedzi,
- zbudowanie platformowego requestu sesji,
- dekorowanie opisow tools,
- wyrenderowanie manifestu, digestu i evidence artifacts z efektywna lista
  tools oraz sekcja `runtimeSkills`,
- osadzenie artifact contents inline w promptcie,
- dolaczenie platformowego `CopilotRunAuth` bez danych tokena,
- zastosowanie requestowych preferencji AI (`model`, `reasoningEffort`) albo
  fallback do properties,
- zebranie metryk preparation.

Serwis preparation sklada zaleznosci, ale nie zawiera juz calej logiki
renderingu i konfiguracji SDK:

- `CopilotIncidentToolAccessPolicyFactory` buduje initial coverage-aware policy oraz
  follow-up policy ze scope'u zakonczonej analizy,
- `CopilotIncidentPromptRenderer` renderuje incident prompt initial,
  report-first result contract, fallback JSON contract, available capability
  groups, centralna instrukcje uzycia feedbacku tooli, gdy
  `record_tool_feedback` jest dostepny, i embedded artifacts. Gdy operator
  podal opis problemu, renderer dodaje osobny paragraf oznaczony jako
  obserwacja do sprawdzenia wobec evidence,
- `CopilotIncidentToolSessionContextFactory` tworzy incidentowy
  `CopilotToolSessionContext`: run id, session id i hidden tool context dla
  initial/follow-up,
- `CopilotIncidentSessionConfigRequestFactory` sklada incidentowe parametry
  sesji: enabled tools, available tool names, model selection i komunikat
  odmowy tooli,
- `CopilotSessionConfigRequest` wylicza effective available tools i zawsze
  dodaje built-in tool `skill`, zeby model mogl ladowac skille ze wspolnego
  katalogu platformy przez mechanike Copilot SDK,
- `CopilotIncidentRunRequestFactory` tworzy neutralny `CopilotRunRequest` z
  run reference, `sessionTarget`, promptu, session config request i artifact
  contents,
- `CopilotIncidentInitialRunAssembler` sklada
  `CopilotIncidentInitialRunAssembly`, ktory niesie neutralny
  `CopilotRunRequest` z `initialReport` oraz osobny snapshot metryk
  preparation,
- `CopilotIncidentFollowUpRunAssembler` wymaga `copilotSessionId`, wybiera
  `sessionTarget=EXISTING` i zwraca neutralny `CopilotRunRequest` z sama
  trescia wiadomosci operatora jako promptem,
- `CopilotRunPreparationService` jest neutralnym wejsciem runtime:
  `CopilotRunRequest -> CopilotPreparedSession`,
- `CopilotPreparedSessionFactory` mapuje request na techniczna sesje, a
  `CopilotSessionConfigFactory` buduje client options, `SessionConfig`,
  `ResumeSessionConfig`, permission handler, hooks i disabled skills.

`CopilotSessionConfigFactory` pobiera aktualny PAT przez
`aiplatform.copilot.runtime.auth.CopilotAccessTokenResolver` dopiero podczas
tworzenia `CopilotClientOptions`. Resolver czyta Workspace Settings niezaleznie
od wartosci `CopilotRunAuth`. Client options zawsze dostaja jawne
`githubToken` oraz `useLoggedInUser=false`; runtime nie korzysta z lokalnych
credentiali GitHub CLI/Copilot CLI.

`CopilotSdkModelOptionsProvider` mieszka w
`aiplatform.copilot.runtime.options`. Uzywa zaleznosci runtime do pobrania
katalogu modeli przez SDK, ale nie miesza tej metadanej z evidence ani
promptem incydentu. Cache katalogu jest powiazany ze skrotem aktualnego PAT,
aby po jego zmianie pobrac katalog ponownie. Endpoint `GET /analysis/ai/options` jest
shared/operator API w `api.aioptions`, mapujacym platformowe DTO na kontrakt
UI.

Runtime nie przekazuje evidence przez SDK attachments. Logical artifacts sa
fragmentami promptu.

Initial run tworzy scaffold `AnalysisReport` w feature-owned factory:
`CopilotIncidentReportFactory` dla Incident Analysis oraz
`FlowExplorerReportFactory` dla Flow Explorera. Ten sam `reportId` trafia do
`CopilotRunRequest.initialReport` i hidden `ToolContext`, ale nie jest
model-facing argumentem report tools.

## 4a. Follow-up chat po analizie

Po zakonczonej analizie `AnalysisJobFacade` moze dopisac pare wiadomosci
chatu: user message jako `COMPLETED` i assistant message jako `IN_PROGRESS`.
W tle uruchamiany jest osobny task, ktory wywoluje `AnalysisAiChatProvider`.

Follow-up runtime:

1. bierze `InitialAnalysisRequest` zapisany z poczatkowej analizy oraz ostatni
   zakonczony `copilotSessionId`,
2. odtwarza aktualny hidden scope, tools policy, available tools, skille,
   hooks, permission handler, model i `reasoningEffort`,
3. buduje neutralny `CopilotRunRequest` z
   `sessionTarget=EXISTING(copilotSessionId)`,
4. wysyla do wznowionej sesji Copilota tylko tresc wiadomosci operatora,
5. wystawia session-bound tools sensowne dla rozwiazanego scope'u:
   - Elasticsearch po aktualnym `correlationId`,
   - GitLab gdy jest `gitLabGroup` i `gitLabBranch`,
   - Database gdy jest resolved `environment`,
   - Operational Context zawsze, jesli capability jest zarejestrowana,
   - Tool quality feedback zawsze, jesli platformowy callback jest
     zarejestrowany,
6. publikuje GitLab/DB tool evidence, activity trace i tool feedback do aktualnej odpowiedzi
   chatu,
7. zapisuje odpowiedz albo blad w `chatMessages` joba.

Chat nie dodaje nowego providerowego kroku evidence i nie uruchamia ponownie
deterministycznego collectora. Nie ma fallbacku do nowej sesji ani ponownego
skladania pelnego promptu; gdy resume/send sie nie uda, odpowiedz chatu konczy
sie bledem, a zapis lokalny nie jest nadpisywany.

## 5. Artefakty incydentu

Kolejnosc artefaktow:

```text
00-incident-manifest.json
01-incident-digest.md
02-... evidence artifact
03-... evidence artifact
```

Manifest zawiera:

- `correlationId`, `environment`, `gitLabBranch`, `gitLabGroup`,
- `artifactFormatVersion`,
- `readFirst=00-incident-manifest.json`,
- `readNext=01-incident-digest.md`,
- `artifactPolicy.deliveryMode=embedded-prompt`,
- enabled/disabled tool groups,
- `toolPolicy.enabledToolNames`, czyli efektywna allowlista sesji, wlacznie z
  zawsze dostepnym built-in `skill`,
- `runtimeSkills`, czyli nazwe built-in toola `skill`, flage dostepnosci oraz
  preferowane przez incident workflow nazwy skilli bez lokalnych sciezek
  plikowych,
- `evidenceCoverage`,
- indeks artefaktow i ich `itemIds`.

Digest zawiera skompresowane fakty sesji, coverage, log signals, deployment,
operational code search scope, runtime, code highlights i znane luki evidence.
Operational code search scope pokazuje `codeSearchScopes`, projekty GitLaba,
role repozytoriow, `reason`, `readFor` oraz search boundary
`searchMode/pathPrefixes` z operational context. Te dane okreslaja, ktore
repozytoria nalezy przeszukiwac razem dla dopasowanego systemu, procesu albo
bounded contextu i czy search ma objac cale repo, czy tylko wskazane prefixy.
Konkretne klasy, endpointy i pliki sa odkrywane przez GitLab tools.

`itemId` sa stabilne tylko w renderingu Copilota. Nie zmieniaja publicznego
kontraktu `AnalysisEvidenceItem`.

## 6. Coverage evaluator

`CopilotIncidentEvidenceCoverageEvaluator` czyta generyczne evidence przez helpery
widoku i zwraca:

- `IncidentElasticEvidenceCoverage`,
- `IncidentGitLabEvidenceCoverage`,
- `IncidentRuntimeEvidenceCoverage`,
- `IncidentOperationalContextCoverage`,
- `IncidentDataDiagnosticNeed`,
- `environmentResolved`,
- liste `IncidentEvidenceGap`.

Przyklady luk:

- `MISSING_LOGS`,
- `MISSING_STACKTRACE`,
- `TRUNCATED_LOGS`,
- `MISSING_CODE_CONTEXT`,
- `MISSING_FLOW_CONTEXT`,
- `DB_ENVIRONMENT_UNRESOLVED`,
- `FUNCTIONAL_CONTEXT_GROUNDING_RECOMMENDED`,
- `TECHNICAL_ANALYSIS_GITLAB_RECOMMENDED`,
- `DB_CODE_GROUNDING_NEEDED`,
- `DB_DIAGNOSTIC_NEEDED`.

Coverage nie diagnozuje root cause. Jego rola to powiedziec, czy AI ma
wystarczajacy material i ktore tools mozna uzasadnic.

## 7. Coverage-aware tool policy

`CopilotIncidentToolAccessPolicy` filtruje tools na podstawie coverage.
Produkcyjna sciezka tworzy ja przez `CopilotIncidentToolAccessPolicyFactory`, ktora
uzywa `CopilotIncidentEvidenceCoverageEvaluator` i przekazuje do policy gotowy
`CopilotIncidentEvidenceCoverageReport`.

Elasticsearch tools:

- wlaczone tylko przy kompletnej konfiguracji Elasticsearch/Kibana i wtedy,
  gdy brakuje logow, stacktrace albo logi sa obciete,
- niewystawiane Copilotowi, gdy konfiguracja Elasticsearch/Kibana jest
  niekompletna, niezaleznie od coverage gaps,
- wylaczone, gdy log evidence jest wystarczajace.

GitLab tools:

- wlaczone, gdy brakuje code evidence albo flow context,
- wlaczone przy luce `TECHNICAL_ANALYSIS_GITLAB_RECOMMENDED`, zeby model zrobil
  focused GitLab lookup i napisal `technicalAnalysis` jako Technical Handoff v1,
- wlaczone w focused toolset przy luce `DB_CODE_GROUNDING_NEEDED`, zeby model
  sprobowal znalezc encje/repozytorium/tabele/relacje w kodzie przed DB
  discovery,
- dla znanego projektu/pliku zostaje focused toolset:
  `gitlab_list_available_repositories`, `gitlab_find_class_references`,
  `gitlab_find_flow_context`, `gitlab_read_repository_file_outline`,
  `gitlab_read_repository_file_chunk`,
  `gitlab_read_repository_file_chunks`,
- `gitlab_list_available_repositories` zwraca repozytoria GitLaba dostepne w
  biezacym session group z operational context: `projectName`, `gitLabPath`,
  krotki summary oraz sygnaly dopasowania, m.in. aliases, systems,
  boundedContexts, processes i integrations. Zwraca tez `codeSearchScopes`,
  czyli gotowe grupy repozytoriow z rolami, priorytetami, `reason`, `readFor`
  oraz `searchMode/pathPrefixes`; `projectName` z odpowiedzi jest inputem dla
  pozostalych GitLab tools, a `pathPrefixes` ogranicza
  search/flow/class-reference tools,
- wszystkie GitLab tools przyjmuja opcjonalne `applicationNames`; pusta lista
  lub brak pola uzywa wszystkich systemow z hidden allowlisty sesji, a jawna
  lista wybiera systemy do danego callu. Moze rozszerzyc zakres poza domyslny
  evidence scope tylko dla CRM systemow istniejacych w operational context i
  majacych `codeSearchScope`,
- code-search scope wywolania jest unia scope'ow aktywnych systemow. Dzieki
  temu repozytorium wspierajace dla jednego systemu moze byc przeszukiwane
  szeroko, jezeli jest `primary` dla innego systemu nalezacego do tej samej
  sesji,
- broad search zostaje dla braku deterministic GitLab evidence,
- `gitlab_find_flow_context` przyjmuje focused `keywords`, bez osobnych
  parametrow klasy/metody/pliku.
- gdy operational context wskazuje `codeSearchScopes`, `codeSearchProjects`
  albo kilka repo dopasowanego systemu, Copilot ma traktowac te projekty jako
  jeden scope kodu systemu i wykonac focused probe takze po
  bibliotekach/shared repozytoriach zanim uzna klase za niedostepna. Jezeli
  repozytoria w scope maja rozne `pathPrefixes`, Copilot wykonuje osobne
  focused calle per repozytorium/granica.

DB tools:

- wlaczone przy resolved environment i `IncidentDataDiagnosticNeed=LIKELY/REQUIRED`,
- discovery-only przy `POSSIBLE`,
- wylaczone przy braku resolved environment,
- `db_execute_readonly_sql` pozostaje domyslnie disabled.

Operational Context tools:

- neutralna capability `opctx_` z katalogowym browse/search/detail:
  `opctx_get_scope`, `opctx_list_entities`, `opctx_search`,
  `opctx_get_entity`,
- wlaczone w initial session, gdy operational context evidence jest
  `NONE`/`PARTIAL` albo coverage ma luki `MISSING_FLOW_CONTEXT`,
  `FUNCTIONAL_CONTEXT_GROUNDING_RECOMMENDED`,
  `TECHNICAL_ANALYSIS_GITLAB_RECOMMENDED` lub `DB_CODE_GROUNDING_NEEDED`,
- wlaczone w follow-up session zawsze, jesli Spring tool callbacki sa
  zarejestrowane,
- sluza do kontekstu, ownershipu, scope GitLaba/DB i handoffu; prompt i skill
  zabraniaja traktowania samego katalogu jako dowodu root cause.

Tool quality feedback:

- platformowy tool `record_tool_feedback` mieszka w
  `aiplatform.copilot.tools.feedback`,
- jest wlaczany w initial i follow-up niezaleznie od GitLab/DB/Elastic/opctx
  policy, jesli callback jest zarejestrowany w runtime,
- nie przyjmuje `analysisId`, `correlationId`, `environment`, `gitLabGroup`
  ani `gitLabBranch`; scope sesji pochodzi z hidden `ToolContext`,
- nie zuzywa exploration budgetu i nie jest targetem feedbacku dla samego
  siebie,
- nie jest deterministic evidence, root-cause inputem ani quality gate'em.

Prompt instruuje model, zeby uzywal tools tylko dla luk z
`evidenceCoverage.gaps`. Dla `FUNCTIONAL_CONTEXT_GROUNDING_RECOMMENDED` model
ma oprzec `functionalAnalysis` na dolaczonym operational context albo wykonac
focused lookup katalogu. Dla `TECHNICAL_ANALYSIS_GITLAB_RECOMMENDED` model ma
wykonac mala, focused probe GitLab tools przed finalna odpowiedzia, jesli
GitLab tools sa wlaczone. Dla `DB_CODE_GROUNDING_NEEDED` model ma przed
pierwsza proba DB table/column/schema-table query uzyc operational context do
targetowania systemu/repozytorium oraz deterministic GitLab evidence albo
wykonac focused GitLab tool call; gdy to niemozliwe, DB discovery jest jawnym
fallbackiem z limitation w `reason`.

## 8. Session config i blokady lokalne

`CopilotPreparedSession` niesie `SessionConfig` utworzony przez
`CopilotSessionConfigFactory`. Gateway wykonuje przygotowana konfiguracje
sesji i nie przebudowuje policy ani promptu. Do logowania runtime uzywa
neutralnego `runReference`; incident assembler przekazuje tam obecny
`correlationId`.

Effective available tools sa wyliczane z `CopilotSessionConfigRequest`.
Built-in `skill` jest zawsze dodawany do allowlisty. Przy starcie
`CopilotSkillRuntimeLoader` waliduje wszystkie packaged skille i odtwarza ich
pelny mirror pod `${analysis.ai.copilot.copilot-home}/skills`.
`CopilotSessionConfigFactory` przekazuje ten sam pojedynczy root do
`SessionConfig` i `ResumeSessionConfig`; feature request nie niesie katalogow
ani listy wybranych skilli. Ten sam effective zestaw tools trafia do hooks
`onPreToolUse` i manifestu, zeby prompt/debug/export nie rozjezdzal sie z tym,
co realnie widzi Copilot SDK.

Platforma rejestruje `tool_output_read_chunk` w każdej sesji Copilota, przy
create i resume, również przy wyłączonych skillach. W `largeOutput` TDW
wskazuje katalog `${analysis.ai.copilot.copilot-home}/tool-outputs`. CLI
stosuje domyślny próg 20 KiB, zapisuje większe wyniki w tym katalogu i podaje
modelowi ścieżkę.

Tool przyjmuje `path` i opcjonalny `cursor` albo `jsonPointer`. Limit całej
odpowiedzi po serializacji wynosi 8192 B UTF-8. Model może doczytywać kolejne
strony przez `nextCursor` bez sztywnego limitu na turę. `jsonPointer` wybiera
pojedynczą wartość JSON. Przy błędzie parsowania lub zbyt dużej wartości
model może wrócić do odczytu tekstowego przez kursor.

Wspólny katalog jest granicą dostępu. Zwykły plik
w tym katalogu jest dostępny po podaniu ścieżki, także między sesjami. Odczyt
spoza katalogu, przez symlink lub Windows junction jest odrzucany.
CLI zarządza cyklem życia plików. Gdy plik jest niedostępny po wznowieniu,
odpowiedź `OUTPUT_UNAVAILABLE` pozwala modelowi ponowić potrzebne, dozwolone
wywołanie odczytowe u źródła.

TDW rejestruje odczyt zgodnie z ogólnymi zasadami activity i logowania tooli.
Aktywność, logi, transkrypt Copilota i jawny OTLP z `capture-content=true`
mogą zawierać ścieżkę i podgląd wyniku.
Test `CopilotToolOutputCliTest` uruchamia rzeczywiste CLI i deterministyczny
provider na loopback z fikcyjnymi danymi CRM. Przy
`TDW_COPILOT_OUTPUT_CLI_TEST=true` uruchom
`mvn -q '-Dtest=CopilotToolOutputCliTest' test`. Opcjonalny `COPILOT_CLI_PATH`
pozwala wskazać binarkę wdrożeniową.

Execution gateway subskrybuje `session.on(...)` i mapuje SDK events na
neutralne `shared.ai.AnalysisAiActivityEvent`. Te eventy sa user-visible:
pokazuja turny, usage/context/cache snapshots, tool execution lifecycle,
compaction/truncation i bledy sesji bez uzalezniania UI od typow Copilot SDK.

`SessionHooks.onPreToolUse` blokuje lokalny workspace/filesystem/shell/terminal
w glownym flow analizy. Integracyjne tools sa wywolywane przez Spring tool
callbacks. GitLab i DB dostaja scope przez hidden `ToolContext`; Elastic nadal
ma zastany model-facing `correlationId`, mimo ze jest ograniczany policy sesji
i calkowicie usuwany z allowlisty, gdy brakuje konfiguracji
Elasticsearch/Kibana.

Model nie powinien podawac jawnie scope'ow takich jak `correlationId`,
`gitLabGroup`, `gitLabBranch` czy `environment`. Aktualnie GitLab i DB tools
spelniaja to przez hidden `ToolContext`; Elastic MCP tool nadal ma jawny
parametr `correlationId` i powinien byc traktowany jako znany drift do
migracji, a nie wzorzec dla nowych tools. Operational context tools sa nowym
wzorcem neutralnym: nie przyjmuja incident scope'u jako input, tylko katalogowe
parametry typu `type`, `query`, `id`, `include` i prosty `reason`.

`record_tool_feedback` jest podobnym session-bound narzedziem platformowym:
model nie podaje publicznego scope'u analizy, tylko wskazuje target tool/call i
jawna ocene wyniku dla operatora.

Report tools sa platformowym, session-bound mechanizmem zapisu wyniku:
`report_get_current`, `report_update_header`, `report_upsert_section`,
`report_patch_section` i `report_update_meta`. Scope raportu pochodzi z hidden `ToolContext`:
`reportId`, `reportFeature` i `allowedReportSectionIds`. Model nie podaje
`reportId`, a `report_upsert_section` odrzuca sekcje spoza allowlisty feature'a.
Kazdy tool zwraca modelowi zwarty manifest aktualnego stanu zamiast pelnej
kopii raportu. `report_get_current(sectionId)` zwraca dodatkowo pelne body
jednej dozwolonej sekcji, a `report_patch_section` wymaga aktualnego digestu
oraz jednoznacznego starego fragmentu. Manifest zawiera identyfikatory i kolejnosc sekcji, fingerprinty
tresci, liczniki metadata oraz strukturalny wynik kompletności. Dzieki temu
`report_get_current` potwierdza zapis bez uruchamiania large-output fallbacku
SDK. Pelne body sekcji pozostaja w session-bound store.

Execution gateway rejestruje `CopilotPreparedSession.initialReport()` w
`CopilotReportSessionStore` przed `sendAndWait`, zwraca ostatni snapshot w
`CopilotExecutionResult.report()` i zawsze usuwa aktywny raport w `finally`.
Jezeli feature nie przekaze `initialReport`, runtime zachowuje poprzedni tryb i
`report()` w wyniku pozostaje `null`.

## 9. Tool factory

`aiplatform.copilot.tools.CopilotSdkToolFactory` konwertuje Spring tools na
definicje Copilota.

Po refaktorze factory robi tylko rejestracje definicji i jest glowna klasa
wejsciowa platformowego pakietu `aiplatform.copilot.tools` dla preparation:

- customizacja opisow przez platformowy
  `aiplatform.copilot.tools.description.CopilotToolDescriptionCustomizer`,
- parsowanie input schema,
- utworzenie `ToolDefinition` z handlerem wykonania.

`aiplatform.copilot.tools.CopilotToolInvocationHandler` obsluguje runtime
invocation:

- generyczne `CopilotToolInvocationPolicy` przed i po callbacku,
- budowe hidden `ToolContext`,
- wywolanie Spring `ToolCallback`,
- publikacje eventu `Started` i terminalnego `Finished` z outcome
  `COMPLETED`, `REJECTED` albo `FAILED`,
- parsowanie wyniku callbacka,
- normalizacje kontrolowanego rejection na wynik zwracany do SDK.

Walidacje session id robi `CopilotToolSessionValidationPolicy` w
`aiplatform.copilot.tools.policy.session`; budzet robi
`CopilotToolBudgetPolicy` w `aiplatform.copilot.tools.policy.budget`.

Side-effecty tool invocation sa subskrybowane przez Spring event listeners:

- `aiplatform.copilot.tools.logging.CopilotToolInvocationLoggingListener`
  loguje request/result preview,
- `aiplatform.copilot.tools.feedback.CopilotToolFeedbackInvocationListener`
  utrzymuje krotka historie zakonczonych wywolan i przechwytuje zakonczone
  wywolania `record_tool_feedback`, zeby zapis feedbacku szedl przez ten sam
  lifecycle eventow co capture GitLab/DB,
- `tools.gitlab.GitLabToolEvidenceCaptureListener` mapuje wyniki GitLaba do
  tool evidence,
- `tools.database.DatabaseToolEvidenceCaptureListener` mapuje wyniki DB do
  tool evidence.

`aiplatform.copilot.tools.context.CopilotToolContextFactory` buduje hidden
`ToolContext` na podstawie `CopilotToolSessionContext` i invocation.

`aiplatform.copilot.tools.events.CopilotToolInvocationEventPublisher` lapie
wyjatki listenerow i loguje ostrzezenie. Eventy sa wiec warstwa
obserwowalnosci/audytu, a nie druga sciezka wykonania toola.

Decorated descriptions sa guidance dla modelu, nie zmieniaja implementacji
adapterow.

## 10. Tool budget

Budzet jest session-bound:

1. gateway rejestruje session state,
2. invocation handler uruchamia `CopilotToolInvocationPolicy.beforeInvocation(...)`,
3. `CopilotToolBudgetPolicy` jako policy moze rzucic kontrolowany
   `CopilotToolInvocationRejectedException`,
4. callback Spring tool jest wykonany albo handler zwraca kontrolowany denied
   result do SDK,
5. po udanym callbacku handler uruchamia
   `CopilotToolInvocationPolicy.afterInvocation(...)` z raw result i publikuje
   terminalny event `Finished(COMPLETED)`,
6. gateway usuwa state w `finally`.

Domyslny tryb to `soft`: przekroczenia sa logowane, ale nie blokuja. `hard`
zwraca:

```json
{
  "status": "denied_by_tool_budget",
  "toolName": "...",
  "reason": "...",
  "instruction": "Stop further exploration and return the best grounded analysis with visibility limits."
}
```

`Finished(REJECTED)` jest traktowany jako odmowa przed faktycznym wykonaniem
toola. Budget state nadal zachowuje informacje o denialu do konca sesji.

Budzet ma osobne liczniki capability dla Elasticsearch, GitLaba, Database i
Operational Context. Domyslny Operational Context limit to 4 wywolania i
32 000 zwroconych znakow na sesje.

`record_tool_feedback` jest zwolniony z budzetu exploration, bo sluzy
operator-facing ocenie wyniku tools, a nie dociaganiu kolejnych danych.

## 11. Tool evidence capture

`aiplatform.copilot.tools.evidence.CopilotToolEvidenceSessionStore` zarzadza
sesja capture i publikuje dodatkowe sekcje evidence do job listenera. Samo
mapowanie wynikow jest subskrybowane z eventow tool invocation przez pakiety
capability:
`tools.gitlab` i `tools.database`.

Store nie zna JSON payloadow konkretnych tools. Udostepnia per-session
`SessionToolEvidence`, pilnuje kolejnosci `toolCaptureOrder`, scala albo
dopisuje itemy i publikuje zaktualizowana sekcje przez neutralny session-bound
sink. Copilot provider mapuje `shared.evidence.AnalysisAiToolEvidenceListener`
na ten sink przed wejsciem do execution gatewaya.

Kategorie:

- `gitlab/tool-fetched-code` dla file/chunk/chunks,
- `gitlab/tool-discovery` dla available repositories, search candidates, file
  outline, flow context i class references,
- `database/tool-results` dla DB tools.

Operational Context tools w V1 nie maja osobnej user-facing evidence capture
category. Sa widoczne w runtime activity trace jako tool calls, ale ich wynik
jest traktowany jako katalogowy grounding/scope guidance, nie jako dowod root
cause.

GitLab capture jest celowo prosty: user-facing evidence trzyma `reason` podany
przez model jako naglowek wpisu. Dla code reads zawiera plik/chunk, sciezke
pliku, tresc kodu i opcjonalny numer linii startowej. Dla discovery reads
zawiera uporzadkowane szczegoly lookupu: kandydatow plikow, grupy flow/class
references, outline pliku i rekomendowane dalsze odczyty. Techniczne pola
`toolName`, `toolCallId` i `toolArguments` sa utrzymywane jako atrybuty evidence,
ale glowny widok traktuje je jako szczegoly do JSON tooltipa.

DB capture jest rowniez celowo prosty: user-facing evidence zawiera `reason`
podany przez model oraz wynik toola jako `result`. Techniczne pola toola sa
widoczne w JSON tooltipie, a nie jako osobne badge'e/operator-facing pola. Nie
publikujemy juz osobnych pytan diagnostycznych, srodowiska, aliasu bazy ani
streszczen wyniku jako pol dla operatora.

## 11a. Tool quality feedback

`aiplatform.copilot.tools.evidence.CopilotToolEvidenceSessionStore` zarzadza
session-bound evidence capture oraz krotka historia zakonczonych tool
invocation potrzebna do rozwiazania targetu feedbacku. Gateway rejestruje ten
store raz z sinkiem z `CopilotPreparedSession`, razem z budget store, a usuwa
go w `finally` po zakonczeniu sesji.

Sam Spring tool `record_tool_feedback` jest zwyklym callbackiem bez zapisu do
job state. Zwraca zaakceptowany kontrakt wyniku, a listener po
`CopilotToolInvocationFinishedEvent` publikuje neutralna sekcje
`ai/tool-feedback` przez ten sam `AnalysisAiToolEvidenceListener`, ktory
obsluguje GitLab/DB tool evidence. `AnalysisJobState` rozpoznaje ta sekcje i
projektuje ja do `shared.ai.AnalysisAiToolFeedback` dla API/UI. Model moze
wskazac `targetToolCallId`, `targetToolName` albo pominac target; store wtedy
probuje rozwiazac target z krotkiej historii zakonczonych non-feedback
invocation w biezacej sesji.

Feedback trafia do:

- `toolFeedback` snapshotu joba dla initial analysis,
- `toolFeedback` konkretnej odpowiedzi assistant w follow-up chat,
- eksportu JSON analizy.

Nie ma w V1 trwalej historii ani automatycznej agregacji miedzy analizami.
Prompt renderer dodaje centralna instrukcje tylko wtedy, gdy feedback tool jest
dostepny. Nie duplikujemy tej wzmianki w kazdym skillu, bo tool moze byc
zarejestrowany platformowo i powinien dzialac niezaleznie od incidentowych
playbookow.

## 12. Report-first result contract

Initial analysis uzywa generycznego `AnalysisReport` jako kanonicznego wyniku.
Prompt i runtime skille instruuja model, aby zapisywal wynik przez report
tools, a nie polegal na finalnej odpowiedzi tekstowej z `sendAndWait`.

Minimalny shape raportu:

```text
AnalysisReport
- reportId
- header
- subHeader
- markdownSummary
- sections[]
- meta
```

```text
AnalysisReportSection
- id
- title
- order
- markdown
- meta
```

`meta` raportu i sekcji niesie `references`, `visibilityLimits`,
`openQuestions`, `gaps`, `confidence` i `warnings`. Model raportu mieszka w
`shared.ai.report` i nie zna semantyki konkretnego feature'a.

Incident Analysis dopuszcza sekcje:

- `FUNCTIONAL_ANALYSIS`,
- `TECHNICAL_HANDOFF`.

Mapper incidentowy buduje z raportu obecny publiczny response:

```json
{
  "detectedProblem": "report.header",
  "affectedProcess": "meta reference type=process",
  "affectedBoundedContext": "meta reference type=boundedContext",
  "affectedTeam": "meta reference type=team",
  "functionalAnalysis": "section FUNCTIONAL_ANALYSIS markdown",
  "technicalAnalysis": "section TECHNICAL_HANDOFF markdown",
  "confidence": "report/section meta confidence",
  "visibilityLimits": ["report and section limits, gaps, warnings"]
}
```

Publiczny response aplikacji nadal nie przywraca starych pol wyniku.
`functionalAnalysis` ma tlumaczyc, gdzie incydent dzieje sie od strony systemu,
procesu, bounded contextu, reguly biznesowej i wysokopoziomowej architektury.
`technicalAnalysis` ma byc zgodne z runtime skillem
`incident-technical-handoff` i zawierac konkretne punkty wejscia, flow,
obserwacje techniczne, rekomendowana poprawke albo material do handoffu poza
analizowany system.

Flow Explorer dopuszcza `OVERVIEW` oraz aktywne sekcje goal/mode requestu, a
`FlowExplorerReportMapper` mapuje raport na `FlowExplorerAiResponse` uzywany
przez obecny UI.

JSON parser pozostaje tylko fallbackiem diagnostycznym dla initial analysis,
gdy report tools nie zapisza kompletnego raportu. Parser probuje caly content
jako JSON, potem fenced JSON block, a potem kompletny obiekt JSON osadzony w
tresci. Legacy labeled parser nie istnieje. Finalny tekst `sendAndWait` nie
jest zrodlem prawdy, gdy `CopilotExecutionResult.report()` zawiera kompletny
raport.

## 13. Response quality

Nie ma obecnie osobnego quality gate po parsingu odpowiedzi. Runtime zachowuje
prosty kontrakt: model ma zapisac raport przez report tools, feature mapper
mapuje `AnalysisReport` na publiczny response, a JSON parser jest fallbackiem
awaryjnym. Dodatkowe oceny jakosci nie sa liczone w tle, bo operator nie ma do
nich dostepu.

## 14. User-visible usage i activity

Nie ma obecnie osobnego registry niewidocznej dla operatora telemetryki sesji.
Platformowy eksport OTLP procesu Copilot CLI przekazuje surowe sygnaly do
osobnego Agent Scanner, widocznego dla operatora, gdy jest wlaczony.
Eksport jest domyślnie wyłączony. Po włączeniu domyślny eksporter zapisuje pliki sesji. Agent Scanner wymaga wyboru eksportera `otlp-http`.
Nie zmienia on `AnalysisAiUsage`, activity, job state ani kontraktu wyniku.
Execution gateway agreguje tylko zdarzenia SDK potrzebne do publicznego
`shared.ai.AnalysisAiUsage`:

- token usage z eventow `assistant.usage`: input/output, opcjonalne cache
  read/cache write/reasoning, liczba wywolan API, model,
  `copilotUsage.totalNanoAiu` i czas API,
- ostatni snapshot `session.usage_info`, czyli context token limit/current
  tokens/messages length.

Ten usage trafia do finalnego kroku `AI_ANALYSIS` i job state, a UI pokazuje
koszt i podzial tokenow tylko we wspolnym aside. Brak opcjonalnej metryki
w ktorymkolwiek wywolaniu jest widoczny jako brak danych, nie jako zero.
Reasoning jest podzbiorem output; suma tokenow to input + output. Dane,
ktorych operator nie widzi, nie sa obecnie utrzymywane jako osobny feature
runtime.

Oprocz agregowanego usage runtime publikuje `AnalysisAiActivityEvent`. To jest
jawny productized trace dla operatora: pokazuje komunikaty/rozumowanie AI,
lifecycle tools, context/cache snapshots i bledy sesji. UI nie pokazuje tych
eventow jako osobnej listy technicznej; merge'uje je z `toolEvidenceSections`
w jeden tok pracy analizy. `details` pozostaje JSON-ready payloadem w
rozwijanych szczegolach wpisu.

## 15. Job state i UI

Async flow zapisuje prepared prompt przed wykonaniem AI. Dzieki temu prompt
jest dostepny nawet wtedy, gdy execution failuje.

UI jest osadzony w shellu `Team Delivery Workspace`. `GET /` jest startowym
overview workspace'u z szybkim wejsciem do aktywnych feature'ow.
`Incident Analysis` dziala pod `/incident-analysis` jako feature w grupie
`Analysis Features`; ekrany `/elastic`, `/gitlab`, `/database` i
`/operational-context` sa `Tool Workbench`, czyli analysis-independent
widokami helper capability. Te route'y moga pomagac operatorowi w recznym
debugowaniu albo zbieraniu inputu, ale nie zmieniaja publicznego requestu
`POST /api/analysis/jobs` ani hidden scope'u sesji AI.

„Oprowadź mnie” w topbarze pokazuje źródła wejścia udostępnione w
bieżącej konfiguracji, preferencje AI, opis objawu oraz akcje startu i importu.
Nakładkę obsługuje wspólny [przewodnik po formularzu](frontend-ui-standards.md#przewodnik-po-formularzu-startowym).

`toolEvidenceSections` oraz `aiActivityEvents` sa osobnymi polami job response
i moga byc aktualizowane podczas sesji AI przez listenery. Sa jednak jednym
mechanizmem prezentacji w UI: frontend buduje z nich plaska liste pracy
`AI_ANALYSIS`. UI nie zalezy od typow Copilot SDK.

`toolFeedback` jest osobnym user-visible polem job response. Dla initial
analysis UI pokazuje panel "Feedback jakosci tooli" po analizie, a dla
follow-up chat kompaktowy blok przy konkretnej odpowiedzi assistant.
Import/export analizy zachowuje te dane; starsze eksporty bez `toolFeedback`
sa normalizowane do pustych list.

`report` jest opcjonalnym polem job response i trzyma ostatni snapshot
kanonicznego `AnalysisReport`. W MVP feature-specific `result` nadal istnieje
jako publiczny widok dla konkretnego ekranu, ale jest budowany z raportu, gdy
runtime zwroci kompletny snapshot. Local workspace i export/import zachowuja
`report` jako addytywne nullable pole; starsze eksporty bez raportu sa
normalizowane do `report = null`.

UI pokazuje feature-specific wynik w dotychczasowych komponentach oraz wspolny
`AnalysisReportPanelComponent` jako widoczna warstwe kanonicznego raportu, gdy
`report` istnieje.

Finalny krok `AI_ANALYSIS` moze niesc `usage` z generycznym
`shared.ai.AnalysisAiUsage`. Komponent kroku nie prezentuje kosztu;
szczegoly usage sa dostepne we wspolnym aside.

Lista pracy AI nie zagniezdza turnow. `assistant.message` i
`assistant.reasoning` sa wpisami opisujacymi tok myslenia AI, a powiazane
wywolania tools sa renderowane jako kolejne, rownorzedne wiersze z tym samym
statusem wykonania: loader, OK, blad albo info. `assistant.usage`,
`session.usage_info`, `session.truncation`, `session.compaction_complete`,
`session.context_changed` i `session.error` sa wstawiane zgodnie z timestampem.
Techniczne wejscie toola (`toolArguments`, `toolCallId`, `toolName`) oraz raw
event details trafiaja do rozwijanych szczegolow wiersza. Follow-up chat moze
miec wlasne `toolEvidenceSections` i `aiActivityEvents` przypisane do
wiadomosci asystenta.

Job request UI zawiera `source`, wejscie wybranego zrodla logow
(`correlationId` albo `logFile`), opcjonalny `problemDescription` oraz
opcjonalne preferencje AI (`model`, `reasoningEffort`). `gitLabGroup` pochodzi
z konfiguracji, a `environment` i
`gitLabBranch` sa wyprowadzane z evidence.

Job response zawiera tez `chatMessages`. UI pokazuje chat dopiero po
`COMPLETED`; dla wiadomosci chatu z `IN_PROGRESS` polluje ten sam endpoint
`GET /api/analysis/jobs/{analysisId}`. Importowany eksport analizy jest read-only,
bo lokalny backend nie ma odpowiadajacego mu stanu joba.

Job state przechowuje `InitialAnalysisRequest` z zakonczonej analizy, zeby
follow-up chat reuse'owal resolved scope i evidence bez publicznego requestu
scope'u od operatora.

Przed startem joba UI pobiera `GET /analysis/ai/options`. Select modelu i
`reasoningEffort` sa budowane z odpowiedzi backendu; jesli wybrany model nie
ma dostepnych effortow w SDK, UI nie wysyla `reasoningEffort`.

## 16. Najwazniejsze properties

```properties
analysis.database.enabled=false
analysis.database.connection-defaults.username=INCIDENT_TRACKER_RO
analysis.database.connection-defaults.password=${INCIDENT_TRACKER_DB_PASSWORD}
analysis.database.connections.dev.jdbc-url=jdbc:oracle:thin:@//db-dev.example.internal:1521/service
analysis.database.applications.crm-service.database-user=CRM_APP
analysis.database.applications.crm-service.application-patterns=crm-service,CRM_APP
analysis.database.environments.sandbox-1.connection=dev
analysis.database.environments.sandbox-1.application-user-suffix=_1

analysis.ai.copilot.working-directory=${TDW_COPILOT_WORKING_DIRECTORY:${user.home}/.tdw/copilot-workspace}
analysis.ai.copilot.skill-resource-project-directory=${user.dir}
analysis.ai.copilot.copilot-home=${tdw.workspace.directory:tdw-data}/copilot
analysis.ai.copilot.permission-mode=approve-all
analysis.ai.copilot.send-and-wait-timeout=5m
analysis.ai.copilot.client-stop-timeout=20s
analysis.ai.copilot.model-options-timeout=20s
analysis.ai.copilot.model-options-cache-ttl=10m
analysis.ai.copilot.skill-resource-root=copilot/skills
analysis.ai.copilot.telemetry.enabled=${TDW_COPILOT_OTLP_ENABLED:false}
analysis.ai.copilot.telemetry.exporter-type=${TDW_COPILOT_OTEL_EXPORTER_TYPE:file}
analysis.ai.copilot.telemetry.otlp-endpoint=${TDW_COPILOT_OTLP_ENDPOINT:http://127.0.0.1:8081}
analysis.ai.copilot.telemetry.capture-content=${TDW_COPILOT_OTLP_CAPTURE_CONTENT:true}
analysis.ai.copilot.telemetry.source-name=${TDW_COPILOT_OTLP_SOURCE_NAME:team-delivery-workspace}

analysis.ai.copilot.tool-budget.enabled=true
analysis.ai.copilot.tool-budget.mode=soft
analysis.ai.copilot.tool-budget.max-total-calls=16
analysis.ai.copilot.tool-budget.max-elastic-calls=1
analysis.ai.copilot.tool-budget.max-gitlab-calls=8
analysis.ai.copilot.tool-budget.max-gitlab-search-calls=3
analysis.ai.copilot.tool-budget.max-gitlab-read-file-calls=1
analysis.ai.copilot.tool-budget.max-gitlab-read-chunk-calls=6
analysis.ai.copilot.tool-budget.max-gitlab-returned-characters=80000
analysis.ai.copilot.tool-budget.max-db-calls=8
analysis.ai.copilot.tool-budget.max-db-raw-sql-calls=0
analysis.ai.copilot.tool-budget.max-db-returned-characters=64000
analysis.ai.copilot.tool-budget.max-operational-context-calls=4
analysis.ai.copilot.tool-budget.max-operational-context-returned-characters=32000
```

Database config uzywa shared connections + globalnego katalogu aplikacji z
`database-user`, jednym `application-patterns` i per-environment
`application-user-suffix`. Per-environment application mappings nie sa juz
osobnym kontraktem konfiguracji.

Nie ma runtime flagi wybierajacej legacy response labels. Aktualny initial
result jest report-first; JSON-only response contract pozostaje fallbackiem
diagnostycznym.

