# AGENTS

## Cel repo

To repo rozwija aplikacje Spring Boot jako platforme do AI-augmented system
analysis. Incident tracker po `correlationId` jest pierwszym dedykowanym
feature'em, ale nie docelowa granica produktu.

Glowne zalozenie platformy:

1. feature zbiera albo przygotowuje kontekst z systemow zewnetrznych,
2. AI interpretuje ten kontekst w swoim kontrakcie odpowiedzi,
3. AI moze dociagac dodatkowy kod, operational context, logi albo dane przez
   reusable tools,
4. aplikacja zwraca wynik zrozumialy dla operatora/analityka oraz jawne
   ograniczenia widocznosci,
5. kolejne feature'y korzystaja z tych samych warstw platformy, tools i
   integracji bez zaleznosci od incident analysis.

Przyklady docelowych feature'ow poza incident analysis:

- flow explorer: jak request/use case przechodzi przez system, komponenty,
  endpointy, kolejki, bazy danych i integracje,
- functional logic explorer: pytania o logike funkcjonalna konkretnego use
  case'u,
- natural-language data diagnostics: bezpieczne pytania o dane systemu w DB
  jezykiem naturalnym.

## Nazwy feature'ow Delivery

Nowe nazwy produktowe i dotychczasowe nazwy implementacji oznaczaja te same
feature'y. Przy wyszukiwaniu kodu uzywaj ponizszego mapowania:

| Nazwa w UI | Poprzednia nazwa | Obecne identyfikatory implementacji |
| --- | --- | --- |
| Behavior Change Assessment | Delivery Complexity Assessment | `delivery-complexity-assessment`, `features.deliverycomplexityassessment`, `DeliveryComplexityAssessment*`, `DeliveryAssessment*` |
| Technical Change Assessment | Delivery Scope Complexity | `delivery-scope-complexity`, `features.deliveryscopecomplexity`, `DeliveryScopeComplexity*`, `DeliveryScope*` |
| Delivery Trends | Delivery Complexity Trends | `delivery-complexity-trends`, `DeliveryComplexityTrends*`, `AssessmentTrend*` |

Identyfikatory techniczne nadal wystepuja w katalogach, trasach, API,
konfiguracji, kontraktach eksportu i nazwach skilli `*-evaluator` obu
assessmentow. Sa biezacymi identyfikatorami, a nie aliasami kompatybilnosci.
Nie tworz drugiego feature'a na podstawie nowej nazwy ani nie mieszaj obu
assessmentow. UI uzywa Complexity Points (CP); Behavior zachowuje pola
`deliveredStoryPoints` / `totalDeliveredStoryPoints`, a Technical `finalScore`
/ `totalComplexityPoints`. Wspolna etykieta CP nie oznacza wspolnej skali.
Wszystkie trzy ekrany maja status Dostepne.

## Najpierw przeczytaj

Przed wieksza zmiana zacznij od:

1. `docs/AGENTS.md`
2. `docs/architecture/product-direction.md`
3. `docs/architecture/system-overview.md`
4. `docs/architecture/key-decisions.md`
5. `docs/architecture/incident-analysis-runtime-flow.md` dla zmian Incident
   Analysis
6. `docs/architecture/package-dependencies.md`
7. `docs/architecture/operational-context-model-tools-and-usage.md`
   oraz `docs/operational-context-assistance-diagnostics.md` przy diagnozie
   lub zmianie asysty Operational Context
8. `docs/architecture/codex-continuation-guide.md`
9. `docs/architecture/analysis-feature-delivery-playbook.md` przy tworzeniu
    feature'a oraz zmianach L1-L3 istniejacego feature'a lub mechanizmu
    wspolnego
10. `docs/architecture/config-drift-viewer-runtime-flow.md`
    dla zmian Config Drift Viewer
11. `docs/architecture/change-verification-runtime-flow.md`
    dla zmian Change Verification
12. `docs/architecture/delivery-complexity-assessment-runtime-flow.md`
    dla zmian Behavior Change Assessment (`delivery-complexity-assessment`)
13. `docs/architecture/delivery-scope-complexity-runtime-flow.md`
    dla zmian Technical Change Assessment (`delivery-scope-complexity`)
14. odpowiedni dokument z `docs/needs/` i zatwierdzony plan z `docs/plans/`
    dla realizowanej zmiany
15. `docs/architecture/ui-explorer-runtime-flow.md`
    dla zmian UI Explorera
16. `docs/architecture/ux-inspector-runtime-flow.md`
    dla zmian UX Inspectora albo TDW Browser Tools
17. `docs/architecture/release-summary-runtime-flow.md`
    dla zmian Release summary, discovery Liquibase i raportu wdrożeniowego
18. [Standard UI i kontrolek](docs/architecture/frontend-ui-standards.md)
    dla zmian frontendu, formularzy i wspolnych komponentow

## Najwazniejsze niezmienniki

- System Assistant (`system-assistant`, `features.systemassistant`) jest
  konfigurowalnym chatem operacyjnym: jedna sesja SDK na rozmowę (NEW, następnie EXISTING), bieżące instrukcje
  profilu w system message i natywny SkillProvider z zasobami przyjętej tury, bez initial AnalysisReport.
  Przy tworzeniu i wznawianiu sesji używa `CUSTOMIZE` z natywną sekcją narzędzi i katalogiem
  skilli. Reguła równoległości obejmuje niezależne odczyty i jawnie zlecone zmiany.
  YAML-e, skille i profile mają jeden aktualny zapis, bez rewizji i archiwum.
  Profil zawiera przypisania do wspólnych katalogów, bez kopii treści.
  Pierwsza przyjęta wiadomość przypisuje rozmowie stałe profileId, odtwarzane z historii.
  Każda tura rozwiązuje bieżące zasoby tego profilu; braki są pomijane,
  bez blokowania profilu i bez fallbacku do całego katalogu.
  Zmiana działa od następnej przyjętej tury. Feature jest domyślnie wyłączony
  i nie ustawia ani nie waliduje adresu nasłuchiwania TDW. Docelowe API HTTP(S)
  mogą wskazywać dowolny poprawny host; nie dodawaj reguł loopback-only ani
  założeń o fikcyjnych danych. Auth API obsługuje Basic, Bearer, OAuth2, OIDC i SCRIPT przez pary API–Auth przypisane w profilu asystenta;
  API i eksport zawierają jawne pola, a lokalny plik `system-assistant/store` chroni Windows DPAPI. Załączniki PNG/JPEG/WebP/GIF/BMP, PDF i DOCX są trwale zapisane przy runie rozmowy, poza eksportem; SDK dostaje blob tylko w wiadomości, do której przypisano plik. Upload jest dostępny wyłącznie podczas idle, bez limitów TDW i walidacji kompatybilności modelu. Parser/REST należy
  do `integrations.openapi`, callbacki i neutralny MCP do `agenttools.openapi`.
  Nie dodawaj tej semantyki do globalnego Copilot runtime lub skill root.
  Rozmowy mają trwały transkrypt V1 we wspólnej historii. localRunId
  przywraca kontekst i wiadomości; kolejna tura nadal używa bieżącej
  konfiguracji i wznawia zapisaną sesję SDK. Panel
  osadzony nie pokazuje toku AI/kosztów; pełny ekran używa standardowego aside.
  Kontrakt opisuje `docs/architecture/system-assistant-runtime-flow.md`.

- `POST /api/analysis/jobs` jest kanonicznym publicznym startem analizy;
  przyjmuje `source`, dla `ELASTICSEARCH` wymagany `correlationId`, dla
  `CSV_UPLOAD` multipart `logFile`, opcjonalny opis objawu
  `problemDescription` oraz opcjonalne preferencje AI (`model`,
  `reasoningEffort`). Zastane aliasy `/analysis/**` sa mechanizmem poprzedniego
  kontraktu do usuniecia przy zmianie tej granicy, zgodnie z polityka ponizej.
- `gitLabBranch` i `environment` sa wyprowadzane z evidence, glownie z logow
  Elasticsearch.
- `gitLabGroup` pochodzi z konfiguracji aplikacji, nie z evidence.
- Glowny flow jest `AI-first`, nie `rule-based`.
- Evidence pipeline pozostaje deterministyczny na `AnalysisContext`, ale po
  kroku deployment context Dynatrace i GitLab deterministic moga byc pobierane
  rownolegle z tego samego snapshotu contextu.
- GitLab ma trzy rozne capability:
  - generyczny adapter i source resolve,
  - deterministic resolution deployment context i code references jako evidence
    provider,
  - AI-guided fetching przez tools.
- Skill Copilota jest runtime resource aplikacji, nie plikiem w `.github`.
- Runtime skille Copilota w `src/main/resources/copilot/skills` utrzymuj po
  polsku. Nazwy skilli, nazwy tooli, pola JSON, klasy, endpointy i inne
  identyfikatory techniczne zostaja w oryginalnym brzmieniu, ale opisy,
  procedury, playbooki, przyklady i zasady pisz po polsku.
- Publiczny wynik initial incident analysis ma aktualny kontrakt:
  `detectedProblem`, `affectedProcess`, `affectedBoundedContext`,
  `affectedTeam`, `functionalAnalysis`, `technicalAnalysis`, `confidence`,
  `visibilityLimits`, `prompt`, `usage`. Nie przywracaj starych pol
  `summary`, `recommendedAction`, `rationale`, `affectedFunction` ani
  `evidenceReferences`.
- `functionalAnalysis` ma byc sekcja dla analityka biznesowo-systemowego i ma
  korzystac z operational context do osadzenia incydentu w systemie, procesie,
  bounded context, regule biznesowej, integracjach i handoffie.
- `technicalAnalysis` ma byc zgodne z runtime skillem
  `incident-technical-handoff` i zawierac konkretny material do naprawy,
  weryfikacji albo przekazania poza analizowany system.
- Operational context uzywa `system` jako kanonicznego bytu katalogowego.
  Dane deployment/runtime/service names sa wlasciwosciami i sygnalami systemu,
  a nie osobnym bytem referencyjnym. Nie przywracaj relacji ani DTO typu
  osobny komponent uruchomieniowy.
- Operational context tools sa neutralna capability pod prefixem `opctx_`.
  Definicje tooli nie moga niesc semantyki incident trackera; incidentowe
  zasady uzycia mieszkaja w feature policy/guidance oraz skillu Copilota.
- Operational Context utrzymuje relacje jednostronnie, a odczyt zwraca mape
  incoming/outgoing z oryginalnym kierunkiem, znaczeniem i provenance.
  Reuse `OperationalContextNavigationPort`; nie odtwarzaj relacji osobno
  w search, tools i feature'ach. Posredni link nie ustanawia ownershipu
  ani authorization scope. Jawne bounded-context `references.systems`
  pozostaje faktem niezastepowalnym przez participants integracji.
- Asysta AI przy utrzymaniu Operational Context jest feature-owned pod
  `features.operationalcontextassistance`. AI przygotowuje tylko typowany
  draft bez mutation tools. Dostaje pelny snapshot dziewieciu aktywnych
  dokumentow i reguly maintenance; opcjonalnie wybrany projekt GitLab jest
  przypiety do commita, a inne projekty w skonfigurowanej glownej grupie sa
  czytane przez ten sam neutralny katalog tooli po osobnym przypieciu rewizji.
  Zapis wybranego zestawu wymaga jednego
  podgladu, jawnej decyzji operatora i warunkowej operacji batch maintenance.
- UX Inspector initial context zawiera nieblokujacy component source pack:
  komponenty wybranej sciezki target -> komponent widoku oraz wszystkie
  odkryte komponenty, ktorych selector pasuje do runtime `componentBoundaryTags`.
  Przekazuje relacje tylko pomiedzy nimi oraz ich pelne zweryfikowane pliki TS
  i zewnetrzne HTML. Capture zachowuje pelny lancuch przodkow DOM oraz
  wszystkie rozpoznane custom-element boundaries, bez
  `ANCESTORS_TRUNCATED` dla nowego wyboru elementu.
  Pack przekazuje tez kompaktowy effective route chain wybranego widoku i
  maksymalnie jeden przygotowany slice bezposredniej klasy bazowej komponentu
  widoku; nie dolacza pelnego route subtree, pelnego pliku klasy bazowej ani
  dalszych poziomow dziedziczenia.
  Deterministyczny preflight jest target-first: rozpoznaje komponent widoku i
  runtime `componentBoundaryTags`, nie buduje przed AI pelnego screen
  reachability graphu ani rekurencyjnego grafu dependencies. Pozostaly kod jest
  dostepny przez celowany research neutralnymi repository tools.
  Brak dopasowanego
  targetu, component boundary albo pojedynczego pliku jest jawna luka dla
  modelu i nie zatrzymuje sesji AI; statyczny graph nie jest dowodem runtime
  ancestry.

## Turbo wazne: docelowy model rozszerzalnosci

Tego nie wolno zgubic przy refaktorach, nowych feature'ach ani pracy agentow:
incident analysis jest pierwszym dedykowanym feature'em, ale repo ma pozostac
otwarte na kolejne analizy i inne sposoby ekspozycji tych samych capability.

Docelowy kierunek warstw:

1. adaptery/integracje sa reusable capability do systemow zewnetrznych,
2. tools/MCP sa reusable warstwa narzedzi nad adapterami,
3. Copilot SDK jest aktualna platforma uruchamiania AI, ktora korzysta z tools,
4. analiza incydentow jest dedykowanym feature'em skonfigurowanym na platformie,
5. kolejne analizy, np. flow explorer, functional logic explorer,
   natural-language data diagnostics, dokumentacja albo generowanie
   scenariuszy, maja korzystac z tej samej platformy i shared capability bez
   zaleznosci od feature'u incydentowego.

Zasady granic:

- `integrations.*` nie moze zalezec od `analysis.*`, `agenttools.*`,
  `aiplatform.*` ani `features.*`. Adaptery
  maja byc mozliwe do reuse'u przez evidence pipeline, tools/MCP i zwykle
  endpointy REST. Produkcyjny i testowy root `analysis.*` jest zamkniety; nie
  dodawaj tam nowych klas, testow ani lokalnych instrukcji.
- Tools/MCP nie powinny zalezec od dedykowanej analizy incydentow ani od
  szczegolow providera Copilot. Maja byc mozliwe do podpiecia pod dowolny loop
  agenta albo inna platforme AI.
- Copilot SDK runtime jest platform adapterem AI: przygotowuje sesje,
  allowliste tools, hidden context, execution i capture jako
  mechanike runtime. Docelowo ma dostawac te parametry od feature'a, a nie
  sam wybierac incident prompt, skille albo tools.
- Nie utrzymujemy niewidocznego magazynu telemetryki sesji Copilota w TDW.
  Usage/token/cost pozostaje widoczne w job state/UI, a tool evidence w toku
  analizy. Diagnostyka procesu CLI jest domyślnie wyłączona. Po włączeniu zapisuje jeden JSONL na sesję
  SDK, z `capture-content=true`. Eksporter `otlp-http` udostępnia
  alternatywną wysyłkę do Agent Scanner. Konfigurację i rollback opisuje
  `docs/copilot-sdk-otlp-agent-scanner.md`.
- Dedykowane feature'y analityczne dostarczaja prompt, evidence, opcjonalne skille,
  hidden tool context, polityke uzycia capability i kontrakt odpowiedzi.
  Feature moze zalezec od platformy, tools i adapterow; platforma, tools i
  adaptery nie moga zalezec od feature'a.
- Nie kazde HTTP API jest feature'em. Cross-screen endpointy dla frontendu i
  operatora, np. katalog opcji AI albo stabilne fasady nad adapterami, powinny
  byc traktowane jako shared/operator API pod `api.*`. Endpointy konkretnego
  use case'u zostaja przy `features.<feature>.api`.
- `common` i neutralne kontrakty nie sa miejscem na wszystko. Wyciagaj tam
  tylko male, stabilne elementy, ktore faktycznie sa wspolne dla kilku
  capability albo feature'ow.
- Widoki feature'ow oraz ich zasilanie powinny reuse'owac wspolne modele,
  komponenty i mechanizmy UI/UX dla powtarzalnych elementow pracy operatora:
  przebieg runu, tok pracy AI, tool evidence, follow-up chat, import/export,
  usage/cost i inne przekrojowe fragmenty analizy. Feature-specific pozostaje
  glowny request, prompt, policy i kontrakt merytorycznego rezultatu, ale
  drobniejsze elementy wyniku tez powinny korzystac ze spojnych komponentow i
  wzorcow prezentacji, zeby dodanie nowego feature'a nie wymagalo od
  uzytkownika nauki nowego interfejsu dla znanych czynnosci.
- Usuwajac cykle importow, preferuj przeniesienie kontraktu do warstwy, ktora
  jest jego wlascicielem. Nie lam granic tylko po to, zeby szybciej zamknac
  compile-time graph.

## Niezmienniki Copilot SDK i optymalizacji

- `analysis.ai.model-provider.mode` wybiera dostawcę modeli dla całego TDW przy starcie.
  Feature korzysta ze wspólnej gotowości, katalogu i konfiguracji sesji.
  W trybie `openai-compatible` katalog pochodzi z `GET {base-url}/models`, a limity
  natywnego okna i poziomy reasoning effort z konfiguracji deploymentu.
  Reguły `models.list` i dynamicznego tieru poniżej dotyczą trybu `copilot`.
  Konfigurację, kontynuacje i rollback opisuje `docs/architecture/model-provider.md`.

- Granica AI obecnego incident flow pozostaje waska: flow przekazuje do
  providera AI tylko `InitialAnalysisRequest` oraz
  `shared.evidence.AnalysisEvidenceSection`;
  nie wciskaj klas adapter-specific do prompt buildera ani kontraktu AI.
- Gdy kod Java SDK, bytecode albo lokalny artefakt `copilot-sdk-java` nie
  wyjasnia semantyki opcji Copilota, obowiazkowo sprawdz upstream
  `github/copilot-sdk`, szczegolnie `nodejs/README.md` oraz schemat/protokol
  pakietu npm `@github/copilot`. Java SDK jest wrapperem nad Copilot CLI i
  czesc zachowan, np. `infiniteSessions`, progi kompaktowania, workspace
  sesji albo domyslne wartosci, bywa lepiej opisana w dokumentacji Node/CLI
  niz w klasach Javy. Nie zgaduj defaultow ani zakresow parametrow bez takiej
  weryfikacji.
- `CopilotSkillRuntimeLoader` traktuje packaged katalog
  `src/main/resources/copilot/skills` jako immutable seed. Przy starcie dopisuje
  pod `${analysis.ai.copilot.copilot-home}/skills`, domyslnie
  `tdw-data/copilot/skills`, tylko brakujace pliki i nie nadpisuje istniejacej
  effective tresci. `SessionConfig.skillDirectories` i
  `ResumeSessionConfig.skillDirectories` domyslnie dostaja ten jeden wspolny
  root. Built-in tool `skill` jest domyslnie w effective allowliscie. Feature
  moze jawnie wylaczyc skills wraz z katalogami, gdy kompletna procedura jest
  osadzona w prompcie; pozostale neutralne tools moga wtedy pozostac w jawnej
  allowliscie i podlegaja zwyklemu hidden scope, policy oraz budzetowi.
- Feature nie przekazuje katalogow ani podzbioru nazw skilli do platformy.
  Gdy feature korzysta ze skilli, posiada ich tresc i workflow oraz wskazuje w
  prompcie, ktory starter albo skill follow-up warto zaladowac. Nie przywracaj
  selected roots, bezposrednich katalogow pojedynczych skilli ani selekcji per
  run.
- Docelowa platforma Copilot ma byc parametryzowana przez feature. Aktualnym
  pierwszym inputem runtime jest `CopilotRunRequest`; prompt, guidance do
  uzycia skilli, available tools, hidden context, evidence sink i response
  parser maja pochodzic od feature'a, a nie byc zakodowane jako stale
  zalozenia platformy.
- Incident flow nie uzywa SDK attachments jako zrodla evidence. System Assistant przekazuje pliki rozmowy jako SDK BlobAttachment w swoim adapterze AI. Artefakty
  incydentu sa renderowane jako logiczne pliki i osadzane inline w promptcie,
  a `MessageOptions` dostaje tylko `setPrompt(prompt)`.
- Nie zakladaj lokalnych sciezek plikowych dla artefaktow Copilota. Jesli
  zmieniasz delivery mode na SDK attachments, traktuj to jako jawna zmiane
  runtime z testami, dokumentacja i planem rollbacku.
- Sesja Copilota ma jawna allowliste tools przez `SessionConfig.availableTools`
  i `SessionHooks.onPreToolUse`; lokalny workspace, filesystem, shell i terminal
  pozostaja zablokowane w glownym flow analizy.
- GitLab i Database tools pozostaja session-bound przez hidden `ToolContext`.
  Model nie powinien podawac `gitLabGroup`, `gitLabBranch` ani `environment`
  dla tych ukrytych scope'ow. Elasticsearch nadal ma zastany jawny
  `correlationId` w model-facing schema; traktuj to jako drift do migracji, a
  nie wzorzec dla nowych tools.
- Operational context tools nie przyjmuja `correlationId`, `environment`,
  `gitLabGroup` ani `gitLabBranch` jako model-facing input. Moga miec tylko
  prosty operator-facing `reason`; scope katalogu pochodzi z konfiguracji
  aplikacji i adaptera `integrations.operationalcontext`.
- GitLab i Database tools moga miec tylko prosty operator-facing `reason` jako
  powod wywolania. Nie przywracaj dodatkowych model-facing parametrow
  eksploracyjnych, pytan diagnostycznych ani technicznych pseudo-heurystyk do
  user-facing evidence.
- `aiplatform.copilot.tools` jest platformowym rootem runtime tools:
  `CopilotSdkToolFactory`, invocation handler, hidden `ToolContext`, eventy
  invocation, policy contracts, session validation, logging invocation,
  description customization contract, session-bound tool evidence store,
  budget policy i budget state mieszkaja w platformie.
  Generyczne helpery aplikacyjne, np. `JsonPayloadReader`, trzymaj poza
  Copilotem w `pl.mkn.tdw.common`. Incident-specific GitLab/DB
  evidence mapping i Copilot-facing guidance opisow tools mieszkaja w
  `features.incidentanalysis.ai.copilot.tools`; podczas dalszej ekstrakcji do
  `aiplatform.copilot` zostawiaj w runtime tylko mechanike invocation.
- `aiplatform.copilot.tools.CopilotToolInvocationHandler` nie powinien
  zawierac logiki konkretnego toola. Walidacje i limity dodawaj jako
  `CopilotToolInvocationPolicy`, a logowanie i evidence capture
  jako listenery eventow invocation.
- GitLab i Elasticsearch tools sa fallback-only, gdy odpowiadajace evidence nie
  jest juz osadzone w artefaktach. Database tools sa opcjonalna capability
  AI-guided, nie providerem evidence.
- Optymalizacje Copilota prowadz inkrementalnie: najpierw pomiar i kontrakt
  wyniku, potem budzety eksploracji, dopiero pozniej wieksze zmiany flow.
- Automatyczny wybor `long_context` jest wylaczna odpowiedzialnoscia
  `aiplatform.copilot.runtime.context`. Feature nie ustawia tieru i nie kopiuje
  metadanych modeli ani progow. Rozmiary okien i wsparcie tieru pochodza z
  dynamicznego `models.list`; konfiguracja `analysis.ai.copilot.context-tier`
  zawiera tylko zasady platformowe. Polityka moze ustawic tier przed
  create/resume lub wykonac jedna probe upgrade'u po `session.usage_info`;
  po runtime resume jawnie aktywuje tier waskim `session.options.update`, a
  wzrost rzeczywistego okna potwierdza dopiero kolejne `session.usage_info`;
  rollbackiem jest `analysis.ai.copilot.context-tier.enabled=false`.

- Oba assessmenty Delivery Complexity/Scope przyjmuja w start API/UI tylko
  projekt Jira i daty. Pary default/long-context model i reasoning effort
  pochodza z properties danego feature'a. Neutralny preflight platformy
  sprawdza pelny prepared prompt przed sesja jednostki; gdy default bez
  long context nie pomiesci materialu, wybiera skonfigurowana pare overflow.
  Wybor jest zapisywany per-unit w activity, historii i aktualnym V1 eksporcie.
  Dobor modelu nie zmienia promptow, skilli, scoringu ani one-shot procedury.

## Gdzie czego szukac

- `src/main/java/pl/mkn/tdw/features/incidentanalysis/job`
  Jobowy feature `POST /api/analysis/jobs`,
  `GET /api/analysis/jobs/{analysisId}` i follow-up chat.
- `src/main/java/pl/mkn/tdw/api/aioptions`
  Shared/operator API dla katalogu modeli i endpointu
  `GET /api/analysis/ai/options`, mapujace platformowy katalog Copilota na
  kontrakt HTTP dla UI.
- `src/main/java/pl/mkn/tdw/api/aiskills`
  Shared/operator API efektywnego katalogu runtime skilli dla ekranu
  `Platform / AI Skills`; oferuje walidowany zapis i restore pojedynczego
  `SKILL.md`, nie ujawnia sciezek storage i nie oferuje selekcji per feature.
- `src/main/java/pl/mkn/tdw/api/operationalcontext`
  Shared/operator API dla katalogu operational context uzywanego przez UI,
  tools, GitLab repository discovery i feature'y.
- `src/main/java/pl/mkn/tdw/features/incidentanalysis/evidence`
  Deterministyczne zbieranie evidence, `AnalysisContext` i jawny collector
  krokow, z rownoleglym fan-outem Dynatrace + GitLab po deployment context.
- `src/main/java/pl/mkn/tdw/features/incidentanalysis/evidence/provider`
  Konkretne kroki pipeline evidence oparte o adaptery i wczesniej zebrany
  `AnalysisContext`.
- `src/main/java/pl/mkn/tdw/integrations`
  Docelowa reusable warstwa capability adapters. Dynatrace, Elasticsearch,
  GitLab, operational context i Database mieszkaja juz w `integrations`.
- `src/main/java/pl/mkn/tdw/agenttools`
  Reusable tools/capability wspolne dla MCP wrappers i platform AI, np. hidden
  tool context keys, nazwy tools oraz przenoszone wrappery MCP nad
  integracjami. Operational context tools mieszkaja tu jako neutralne
  `agenttools.operationalcontext` / `agenttools.operationalcontext.mcp`.
  Adaptery nie powinny importowac `agenttools`.
- `src/main/java/pl/mkn/tdw/aiplatform`
  Neutralna platforma uruchamiania AI. Pierwsze wydzielone slice'y to
  `aiplatform.copilot.runtime` oraz `aiplatform.copilot.tools` z
  handler/context/events/policy/logging/evidence; nie moze importowac incident
  analysis.
- `src/main/java/pl/mkn/tdw/features`
  Dedykowane feature'y analityczne. `features.incidentanalysis.ai.initial` i
  `chat` zawieraja kontrakty AI incident flow,
  `features.incidentanalysis.flow` zawiera orkiestracje runtime analizy,
  `features.incidentanalysis.job` zawiera job API/state/follow-up chat, a
  `features.incidentanalysis.ai.copilot` zawiera incident prompt/artifacts/tool
  policy, coverage heurystyki, providery Copilota oraz GitLab/DB tool evidence
  capture.
- `src/main/java/pl/mkn/tdw/features/releasesummary`
  Diff-first porównanie dwóch commitów jednego repozytorium primary/priority 1
  na wybranym branchu, dobranych po datach Od/Do (Do włącznie, strefa przeglądarki).
  Podgląd zachowuje faktyczne daty, SHA i opisy; start blokuje zmianę doboru.
  Przygotowuje pełne encje Operational Context i potwierdzony manifest zmian Git.
  Evidence i initial prompt zawieraja tylko zmiany dopasowane przez
  `release-summary.diff.path-contains-any` (domyslnie `sql,changelog`)
  w starej lub nowej sciezce, bez rozrozniania wielkosci liter. Zmiany
  zawierajace `src/test` w dowolnej sciezce sa wykluczane w pierwszej
  kolejnosci, takze dla rename; brakujace wybrane diffy sa przygotowane przez verified reads obu
  istniejacych stron i JGit. Pasujace `.github/**/*.instructions.md` sa dobrane
  przez applyTo na target SHA. Bez skanowania zawartosci pozostalych modulow.
  AI interpretuje roznice i doczytuje celowane zaleznosci przez przypiete tools.
  Brak kompletnej listy zmian blokuje AI; brak patcha lub zaleznosci jest
  zadaniem badania albo jawna luka. Coverage semantyczne to AI_ASSESSED.
  Report-first GOAL_DRIVEN, checkpoint, historia, chat i eksport V1 pozostaja.
  Funkcjonalny cel wymaga dowodu albo jawnej luki. Tryb API jest poza zakresem.
- `src/main/java/pl/mkn/tdw/features/configdriftviewer`
  Feature porownania runtime configuration pomiedzy branchami: named GitLab
  source, deterministyczny parsing/diff, sanitizowana druga opinia AI,
  ograniczony `DEEP`, job API, historia/import-export i report.
- `src/main/java/pl/mkn/tdw/features/changeverification`
  Feature rule-first review zmiany wzgledem regul Jira/Confluence i instrukcji
  repozytorium: source discovery, Copilot prompt/tools policy, scisly ledger,
  deterministyczna decyzja i report oraz breaking import/export v6/v5.
- `src/main/java/pl/mkn/tdw/features/operationalcontextassistance`
  Feature prowadzacej asysty AI na ekranie Operational Context: trzy tryby
  operatora, jeden glowny projekt GitLab przypiety do commita, opcjonalny
  odczyt innych projektow w skonfigurowanej grupie, typowany draft, roboczy
  review w historii oraz read-only preview i warunkowy zapis calego zestawu.
- `src/main/java/pl/mkn/tdw/features/deliverycomplexityassessment`
  Feature oceny dostarczonej zlozonosci: typed Jira JQL i status history,
  Delivery Units issue-MR, pelne inline evidence zwrocone przez integracje,
  rownolegle sesje Copilota, deterministyczny scoring oraz czastkowy zapis w
  Analysis History.
- `src/main/java/pl/mkn/tdw/features/deliveryscopecomplexity`
  Technical Change Assessment: niezalezny feature score x scope: wlasny skill, kontrakt
  `0-200`, job, historia/import-export i UI bez importow do drugiego
  assessmentu.
- `src/main/java/pl/mkn/tdw/features/uxinspector`
  Focused analiza jednego elementu wskazanego przez Browser Tools: capture v1
  zapisywany jednym POST i odczytywany po ID przed startem,
  deterministic target resolution, session-bound tools, one-section report,
  job, historia i import/export v1.
- `src/main/java/pl/mkn/tdw/frontendcatalog`
  Neutralny katalog zarejestrowanych frontendow i widokow, konsumowany przez
  UX Inspector oraz mapowany przez adaptery UI Explorera.
- `src/main/java/pl/mkn/tdw/shared/evidence`
  Neutralny model evidence wspolny dla pipeline, flow, job UI i AI:
  `AnalysisEvidenceSection`, `AnalysisEvidenceItem`, `AnalysisEvidenceAttribute`
  oraz listener aktualizacji tool evidence.
- `src/main/java/pl/mkn/tdw/shared/ai`
  Neutralne DTO preferencji wykonania AI, usage/token/cost oraz wspolne
  kontrakty zasilajace UI przebiegu pracy i follow-up chatu dla feature'ow.
- `src/main/java/pl/mkn/tdw/api`
  Globalny kontrakt bledow HTTP i docelowe miejsce na shared/operator API
  niezalezne od jednego feature'a. Nie przenos tu orchestration feature'a,
  promptow, evidence pipeline ani job state.
- `src/main/java/pl/mkn/tdw/common`
  Male helpery wspolne dla calej aplikacji.
- `frontend`
  Zrodlowy workspace Angular dla operatora: feature workspaces, Tool
  Workbench, ustawienia oraz podglad i edycja effective `/ai-skills`.
- `src/main/resources/static`
  Wygenerowany produkcyjny bundle Angulara serwowany przez Spring Boot.
- `frontend/public/browser-tools`
  Statyczny installer, demo, loader, capture protocol v1 i efemeryczny runtime
  Browser Tools. Stary `/tdw-inspector/**` nie ma aliasu ani redirectu.
- `src/main/resources/copilot/skills`
  Skille Copilota pakowane do runtime. Incidentowe playbooki uzycia tools, np.
  operational context, sa zasobami tutaj, a nie logika neutralnych tooli.
- `src/main/resources/operational-context`
  Niezmienny seed katalogu. Efektywna kopia uzywana przez runtime jest w
  `${tdw.workspace.directory}/operational-context`; system pozostaje
  kanonicznym targetem relacji i code-search scope'ow.

## Zasady rozwoju

### Spojnosc frontendu

- Obowiazujacy standard opisuje
  [frontend-ui-standards.md](docs/architecture/frontend-ui-standards.md).
  Sprawdz go oraz lokalne `frontend/**/AGENTS.md` przed zmiana UI.
- Formularze, filtry i edytory reuse'uja `form-field`, `choice-select`
  i `text-field`; para model/reasoning uzywa `ai-execution-controls`.
  Wspolne komponenty posiadaja prezentacje, ekran posiada dane, walidacje
  biznesowa i request. Nie tworz lokalnego wariantu znanej kontrolki.
- Utrzymuj neutralne powierzchnie, lzejsza typografie oraz wspolne tokeny
  i mixiny. Para AI ma wysokosc 58 px, a focus formularza jeden wewnetrzny
  obrys. Szczegoly i wyjatki sa w kanonicznym standardzie.
- Zmiana ostylowania nie upowaznia do zmiany ukladu, funkcjonalnosci ani
  konfiguracji AI feature'a. Propozycje kolejnych widokow nie sa stanem
  wdrozonym, dopoki nie zostana zaimplementowane i zweryfikowane.
- Config Drift Viewer zachowuje prezentacje przypominajaca plik zrodlowy,
  wspolne paginowane zakladki i jeden kompaktowy naglowek wyniku.
  `Uwagi do porównania` korzystaja z jednego deterministycznego mappera
  dla ekranu i Share; kody pozostaja w diagnostyce. Przed zmiana sprawdz
  [lokalne zasady prezentacji](frontend/src/app/features/AGENTS.md#config-drift-viewer)
  oraz [runtime flow](docs/architecture/config-drift-viewer-runtime-flow.md).

### Kompatybilnosc przed pierwszym wdrozeniem

- Do pierwszego wdrozenia domyslnie nie zachowuj kompatybilnosci wstecznej.
  Utrzymuj ja tylko na jawne zadanie uzytkownika, ze wskazaniem konkretnego
  kontraktu i zakresu starszych wersji. Samo istnienie starego kodu, danych,
  testow lub dokumentacji nie jest takim zadaniem.
- Przy zmianie kontraktu albo mechanizmu usun w tej samej zmianie jego stare
  aliasy, migratory, fallbacki, rownolegle sciezki wykonania, nieaktualne
  pola, testy i dokumentacje poprzednich wersji. Usun tez lokalne dane i
  artefakty poprzednich wersji tego mechanizmu, zamiast dodawac ich odczyt lub
  migracje. Dotyczy to rowniez zastanych mechanizmow kompatybilnosci, gdy
  zmieniasz ich granice.
- Biezacy kontrakt, format zapisu oraz import/export maja pozostawac w wersji
  `1`; przed pierwszym wdrozeniem nie podbijaj numeru wersji po zmianie
  ksztaltu. Jezeli kod uzywa juz wyzszej wersji, sprowadz go do `1` wraz z
  najblizsza zmiana tego mechanizmu. Waliduj tylko aktualna wersje.
- Zmiana kontraktu nadal wymaga aktualizacji wszystkich konsumentow i testow
  biezacego zachowania. Wyjatek kompatybilnosci musi byc jawnie opisany w
  planie i przetestowany. Po pierwszym wdrozeniu zaktualizuj te instrukcje i
  kanoniczna dokumentacje przed zastosowaniem nowej polityki.

### Gdy dodajesz nowe zrodlo evidence

- Dodaj typowany adapter i modele w `integrations.<system>`.
- Dodaj `AnalysisEvidenceProvider` w `features.incidentanalysis.evidence.provider`.
- Provider powinien zwracac `shared.evidence.AnalysisEvidenceSection`.
- Nie dopisuj centralnego mappera "provider == X".

### Gdy dodajesz nowe capability AI

- Rozdziel strategie od danych konkretnego feature'a.
- Prompt ma niesc dane danego feature'a, a nie zalozenia platformy.
- Skill ma niesc stale zasady pracy z tools i evidence.
- Skill runtime ma byc po polsku, z zachowaniem technicznych identyfikatorow
  kontraktow, tooli i kodu.

### Gdy dodajesz nowy feature analityczny

- Zacznij od `docs/architecture/analysis-feature-delivery-playbook.md`.
- Opisz potrzebe w `docs/needs/`, przygotuj plan zgodny z `docs/AGENTS.md` i
  implementuj tylko kroki zatwierdzone przez uzytkownika.
- Utworz dedykowany pakiet `features.<feature>`.
- Nie reuse'uj `features.incidentanalysis.flow/job/evidence` jako generycznego
  core.
- Dostarcz wlasny request/response, prompt, opcjonalne skille, tool policy, hidden
  context i result contract.
- Reuse'uj `aiplatform`, `agenttools`, `integrations`, `shared` i `common`.

### Gdy rozwijasz istniejacy feature

- Sklasyfikuj zmiane jako L0-L3 wedlug
  `docs/architecture/analysis-feature-delivery-playbook.md`.
- Dla zmiany wymagajacej planu wskaz `Source need`, utrzymuj checkliste
  `[ ]` / `[x]` i respektuj bramki zatwierdzania z `docs/AGENTS.md`.
- Dla L1-L3 przygotuj baseline, conformance delta, liste konsumentow i
  adekwatna macierz testow przed implementacja.
- Zmiana nie moze dodawac architecture drift ani rozszerzac zasiegu
  istniejacego driftu.
- Traktuj zmiane publicznego requestu/wyniku/joba, promptu, skilli, tooli,
  policy, reportu, import/export, continuation, shared modelu/komponentu albo
  grafu zaleznosci co najmniej jako L1.

### Gdy dodajesz nowe integracje zewnetrzne

- Preferuj prosty adapter REST.
- Trzymaj konfiguracje w properties.
- Izoluj wyjatkowe zachowania lokalnie dla danej integracji.

## Czego nie robic

- Nie przenosic `correlationId` do headerow glownego flow.
- Nie przywracac `branch` jako pola requestu startu analizy.
- Nie dedukowac `gitLabGroup` z logs lub trace.
- Nie mieszac skilli z kodem Java.
- Nie robic globalnego "trust all SSL" dla calej aplikacji.
- Nie wciskac provider-specific klas adapterow bezposrednio do prompt buildera.

## Konwencje projektu

- Spring Boot `3.5.x`, Java `17`.
- DTO preferencyjnie jako `record`.
- Walidacja przez `@Valid` i `jakarta.validation`.
- Wstrzykiwanie zaleznosci przez Lombok `@RequiredArgsConstructor`.
- Klasy implementacyjne powinny miec przede wszystkim konstruktory wynikajace z
  runtime wiring, zwykle Lombokowe. Nie dodawaj recznych konstruktorow tylko po
  to, zeby uproscic testy; jesli test potrzebuje wygodniejszego skladania
  zaleznosci, utworz creator/builder w odpowiadajacym pakiecie testowym pod
  `src/test/java`.
- Gdy Spring ma rozstrzygac po nazwie beana, preferuj nazwe pola/parametru
  identyczna z nazwa beana zamiast lokalnego `@Qualifier`.
- HTTP po stronie integracji przez `RestClient`.
- Wspolne bledy API przez `ApiExceptionHandler`.
- Testy web przez `MockMvc`, testy integracyjne HTTP przez
  `MockRestServiceServer`.

## Bezwzgledna i nadrzędna zadada - anonimizacja testow i przykladow

- Nigdy nie kopiuj do testow, fixture'ow, mockow, snapshotow ani dokumentacji
  rzeczywistych danych organizacji lub klienta: nazw grup i projektow GitLab,
  adresow, nazw systemow i procesow, identyfikatorow, tresci logow, danych
  osobowych ani szczegolow domeny medycznej, ubezpieczeniowej anifinansowej.
  Czesciowa podmiana nazw nie jest anonimizacja; scenariusz ma byc w calosci
  fikcyjny.
- Domyslna i obowiazkowa domena dla nowych testow oraz przykladow domenowych
  to CRM: fikcyjna grupa `CRM`, systemy i procesy obslugi klienta oraz
  neutralne adresy, np. `gitlab.example.com`.
- Gdy modyfikujesz istniejacy test lub przyklad zawierajacy takie dane,
  zanonimizuj caly powiazany scenariusz, nie tylko dopisywane linie. Przed
  przekazaniem zmiany przejrzyj diff i przeszukaj testy oraz dokumentacje pod
  katem dawnych nazw, sciezek i terminow domenowych.

## Weryfikacja

Dobieraj weryfikacje do faktycznie zmienionych warstw. Nie uruchamiaj pelnego
builda backendu i frontendu tylko z przyzwyczajenia.

Klasyfikuj zakres po zmienionych kontraktach i konsumentach, nie tylko po
katalogach. Zmiana backendowego API albo DTO konsumowanego przez UI jest
zmiana wspolna, nawet jezeli diff nie zawiera plikow w `frontend/`.

- Dla zmian tylko w backendzie uruchamiaj adekwatne testy Maven, a przed
  przekazaniem zmiany co najmniej `mvn -q test`. Nie uruchamiaj `npm ci`,
  testow Angulara ani builda frontendu, jezeli zmiana nie dotyka kontraktu lub
  integracji z UI.
- Dla zmian tylko we frontendzie uruchamiaj
  `npm --prefix frontend test -- --watch=false` oraz
  `npm --prefix frontend run build`. Nie uruchamiaj calego builda ani calego
  zestawu testow backendu, jezeli zmiana nie dotyka kontraktu, routingu
  statycznych zasobow ani integracji z backendem. Celowany test backendowy,
  np. `FrontendPageTest`, pozostaje wymagany, gdy zmiana dotyka takiej granicy.
- Dla zmian wspolnych albo kontraktu backend-frontend uruchamiaj kolejno:
  `npm --prefix frontend test -- --watch=false`,
  `npm --prefix frontend run build`, a nastepnie
  `mvn -q -Pbackend-dev clean package`. Build Angulara zapisuje najpierw
  aktualny bundle w `src/main/resources/static`, a profil `backend-dev`
  pakuje go i uruchamia testy backendu bez ponownego `npm ci`, instalacji Node
  i builda UI. `clean` zapobiega pozostawieniu starych klas albo hashowanych
  chunkow w wynikowym JAR-ze.
- `npm ci` uruchamiaj, gdy brakuje lokalnych zaleznosci frontendu albo zmienily
  sie `frontend/package.json` lub `frontend/package-lock.json`; nie wykonuj go
  automatycznie w kazdej petli developerskiej.
- Pelny, czysty i reprodukowalny build `mvn -q clean package` uruchamiaj, gdy
  uzytkownik prosi o pelny build, wynikowym artefaktem jest finalny JAR/release,
  zadanie dotyka konfiguracji `frontend-maven-plugin`, instalacji Node,
  lifecycle pakowania lub kopiowania resources, plikow
  `frontend/package.json`, `frontend/package-lock.json`, `.npmrc`,
  `frontend/angular.json`, produkcyjnego `tsconfig` albo sposobu generowania i
  osadzania SPA, albo trzeba zweryfikowac stan bez lokalnych cache. Ta sciezka
  pozostaje kanoniczna dla CI/release, ale nie uruchamia testow Angulara; w
  CI/release wykonaj je osobno.
- Nie uzywaj domyslnie `clean` w zwyklej petli backendowej. Usuwa ono rowniez
  `target/frontend`, przez co kolejny pelny build musi ponownie zainstalowac
  Node. Uzyj `mvn -q clean test`, gdy usunieto lub przeniesiono klasy albo
  resources, zmieniono generated sources/package structure lub istnieje
  podejrzenie starego `target`.

## Lokalne AGENTS

Utrzymujemy lokalne instrukcje na poziomie bezposrednich podkatalogow, zeby
granice modulow byly czytelne i stabilne po refaktorach.

- `src/main/java/pl/mkn/tdw/integrations/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/incidentanalysis/evidence/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/incidentanalysis/job/AGENTS.md`
- `src/main/java/pl/mkn/tdw/agenttools/AGENTS.md`
- `src/main/java/pl/mkn/tdw/aiplatform/AGENTS.md`
- `src/main/java/pl/mkn/tdw/api/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/incidentanalysis/ai/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/incidentanalysis/flow/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/configdriftviewer/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/releasesummary/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/changeverification/AGENTS.md`
- `src/main/java/pl/mkn/tdw/features/operationalcontextassistance/AGENTS.md`
- `src/main/java/pl/mkn/tdw/shared/AGENTS.md`
- `src/main/java/pl/mkn/tdw/shared/ai/AGENTS.md`
- `operational-context-maintenance/AGENTS.md`
- `frontend/AGENTS.md`
- `frontend/src/app/AGENTS.md`
- `frontend/src/app/components/AGENTS.md`
- `frontend/src/app/features/AGENTS.md`
- `frontend/src/app/operational-context/AGENTS.md`
