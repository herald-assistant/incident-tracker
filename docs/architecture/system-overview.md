# System Overview

Konfigurację modeli, katalogu i wznowienia sesji opisuje [Dostawca modeli AI w TDW](model-provider.md).

Historia kodu w istniejących follow-upach Incident Analysis, Flow Explorera,
UI Explorera, UX Inspectora i Release summary korzysta ze wspólnej capability
GitLab. Każdy z tych feature’ów ma jedną allowlistę dla initial i follow-up,
własny scope odczytu oraz guidance w opisach narzędzi; initial zawsze
poprzedza rozmowę. Zasady commit/diff/verified reads opisuje
[historia kodu GitLab](gitlab-code-history-tools.md).

## Uwierzytelnianie wychodzących API

`integrations.httpauth` udostępnia neutralne porty Basic/Bearer/OAuth2/OIDC/SCRIPT.
System Assistant posiada katalog i HTTP API logowania, a OpenAPI/SDK/MCP
przekazują jawne wiązanie wykonania poza argumentami modelu. Dane formularzy
są jawne w kontrakcie API i eksporcie, a na dysku chronione przez DPAPI; stan OIDC jest pamięciowy. Nie zmienia to
logowania do TDW ani GitHub PAT. [Kontrakt](http-api-authentication.md).

## Cel projektu

System Assistant (`system-assistant.enabled=false` domyślnie) używa
neutralnego importera/REST `integrations.openapi`, callbacków i osobnego MCP
`agenttools.openapi`. Chat-first feature `features.systemassistant` posiada
bieżącą konfigurację i wznawia tę samą sesję SDK od drugiej tury bez raportu analitycznego.
Trwałe rozmowy są zapisywane we wspólnej Analysis History. Pliki rozmowy są zapisywane w katalogu runu i dołączane jako SDK blobs przy wysłaniu wiadomości, do której należą; PDF jest renderowany w pamięci do obrazów wszystkich stron dla każdego modelu. Metadane pozostają poza eksportowanym transkryptem. Browser Tools
pozwala wybrać nową lub wcześniejszą rozmowę w osadzonym panelu bez pełnego TDW.
Kontynuacja zachowuje pierwotny kontekst, a narzędzia i skille pobiera z aktualnej
konfiguracji. Obecne analizy i globalny katalog
MCP pozostają odrębne. [Pełny runtime](system-assistant-runtime-flow.md).

Projekt rozwija platforme do AI-augmented system analysis. Aplikacja ma
laczyc deterministic context gathering, curated operational context, reusable
agent tools i sesje AI, zeby pomagac operatorom, analitykom i developerom
rozumiec systemy.

Pierwszym produkcyjnym feature'em jest analiza incydentu na podstawie logow:
pobranych z Elasticsearch po `correlationId` albo zalaczonych jako CSV z
Kibana/Elastic Discover. Historyczna nazwa repo i publiczne URL-e
`/analysis/*` pochodza z pierwszego startu po `correlationId`, ale docelowo
nie ograniczaja produktu do incident trackingu.

Docelowy kierunek platformy:

1. dedykowany feature definiuje publiczny request, evidence/source gathering,
   prompt, tools policy i result contract,
2. reusable integracje zbieraja dane z systemow zewnetrznych,
3. reusable tools udostepniaja kontrolowana eksploracje kodu, logow,
   operational context i danych,
4. platforma AI uruchamia sesje z allowlista tools, hidden contextem,
   budgetami, usage i eventami runtime,
5. feature zwraca wynik zrozumialy dla operatora/analityka oraz jawne
   ograniczenia widocznosci.

Obecny incident flow jest pierwsza realizacja tego modelu:

1. operator wybiera zrodlo logow: Elasticsearch po `correlationId` albo upload
   CSV i moze opcjonalnie opisac obserwowany problem,
2. aplikacja pobiera albo waliduje i mapuje logi do wspolnej sekcji evidence,
3. aplikacja wzbogaca evidence danymi z systemow zewnetrznych,
4. AI interpretuje evidence i weryfikuje opis operatora jako obserwacje,
5. AI moze dociagac dodatkowy kod z GitLaba i opcjonalnie zweryfikowac
   hipotezy danych przez Database tools,
6. aplikacja zwraca rozdzielony wynik: `functionalAnalysis` dla analityka
   biznesowo-systemowego oraz `technicalAnalysis` jako konkretny handoff do
   naprawy, weryfikacji albo przekazania dalej.

Dostepne obok Incident Analysis sa Flow Explorer, Change Verification,
Config Drift Viewer, Behavior Change Assessment i
Technical Change Assessment oraz Release summary. Release summary porównuje
dwa przypięte commity jednego primary repo wybranego systemu na jednym branchu,
dobrane z zakresu dat Od/Do w strefie operatora, zbiera Liquibase
i pełne encje Operational Context, a następnie uruchamia report-first AI.
Wynik, pokrycie, historia i read-only lub jawnie mutujący follow-up są opisane
w [runtime Release summary](release-summary-runtime-flow.md).

Frontendowy Delivery Trends laczy
lokalnie biznesowe CSV jednego z assessmentow i pokazuje addytywny trend bez
nowego backendowego API ani storage. Trend wymiarow wyjasnia, co napedza
zmiane: Scope jako addytywny rozklad, a Assessment jako profil `0-4` lub
wazony wklad do `score100`, bez udawania rozkladu DSP.
Backendowa podstawa UI Explorer udostepnia feature-owned kontrakt,
asynchroniczny job oraz neutralna capability GitLaba do graph-first
rozpoznawania Angular/Nx route/view catalog i screen reachability. Integracja
wyszukuje produkcyjny lancuch `bootstrapApplication(...) -> provideRouter(...)`,
przechodzi tylko po osiagalnych importach, `children` i lazy routes, domyka
topologie tras przed rozwijaniem targetow widokow oraz nie buduje repository
inventory. Extensionless import stosuje deterministyczna kolejnosc TypeScript
`module.ts` -> `module/index.ts`, zatrzymuje sie po pierwszym trafieniu i
cache'uje resolution. Bezposredni `loadComponent: () => import(...)` rozwiazuje
default export do rzeczywistego symbolu widoku. Local lazy factory
`() => ImportedComponent` obsluguje named i default import, a literalne tablice
`routes` splaszczane przez `reduce/flatMap` sa rozwijane statycznie bez
wykonywania TypeScriptu. Bezposredni `loadChildren: () => import(...)` moze
rowniez wskazac plik z anonimowa statyczna kolekcja
`export default [...] as Route[]` albo `satisfies Routes`; ta semantyka nie
obejmuje `loadComponent` ani kolekcji budowanych przez wywolania i transformacje.
Ograniczenia katalogu pozostaja twarde: domyslnie
200 000 znakow na plik i 2 000 000 lacznie, z jedna diagnostyka przyczynowa po
wyczerpaniu limitu lacznego. Odczyty katalogu uzywaja nazwy wybranego
brancha. Metadata commita z GitLaba nie przypina pozniejszych odczytow.
Feature-owned `GET /api/ui-explorer/screens` rozwiazuje repository/ref scope z
Operational Context i zwraca bounded katalog bez ujawniania danych GitLaba.
Kosztowny wynik route graph discovery jest utrwalany w local workspace pod
pelnym kluczem system/ref/repository/search scope/graph limits. Domyslny odczyt
reuse'uje wpis rowniez po restarcie aplikacji; jawne `refresh=true` omija i
usuwa tylko dopasowany wpis przed ponownym discovery. Automatyczne ladowanie
widokow w Angularze po wyborze galezi korzysta z cache; przy braku wpisu
backend wykonuje discovery. Jawne `Load views` wymusza refresh.
UI Explorer job ponownie szuka wybranego widoku na branchu bez porownywania
SHA katalogu z biezacym stanem, a nastepnie buduje wewnetrzny bounded
screen reachability graph i wystawia publiczny manifest, coverage, diagnostics
oraz limity bez repository scope. Graf zaczyna od effective route chain i
poddrzewa wybranego route node, laczy view targets przez jawne `ROUTED_CHILD`,
rozwija iteracyjny BFS osiagalnych komponentow i deduplikuje faktycznie uzyte
serwisy, state, guardy, walidatory i backend clients. Puste segmenty child
routes zachowuja najblizszego routowanego rodzica. Nie buduje pelnego
snapshotu plikow ani inventory; frontier pozostaje jawna kolejka dalszego
targeted research.
Wewnetrzny krok `AI_PREPARATION` przygotowuje siedem logical artifacts, feature
prompt i guidance dla trzech polskich skilli. Prompt osadza kazdy artifact
dokladnie raz i uklada je w kolejnosci request/sekcje, ekran/branch, effective
route i BFS z zaleznosciami, source slices, coverage/research queue, kontrakt
pisania funkcjonalnego oraz kontrakt raportu. Artifact source slices v9
grupuje komponenty, ich pelne osiagalne template'y i zaleznosci wedlug sciezki
pliku w pierwszym porzadku
reachability, renderuje wspolne importy i identyczne body raz oraz zachowuje
kazdy odmienny wariant, slice ref, symbol, metode, relacje i omission marker.
Coverage dodaje zwiezly `completenessSignals` do wykrywania pominiec w
sekcjach `DEEP`, bez tworzenia osobnej tresci raportu;
publikuje bezpieczne metadane artifacts oraz zapisuje dokladny `preparedPrompt`
przed wywolaniem AI. Feature ma rowniez izolowany provider Copilota:
readiness gate, hidden GitLab i report scope, default-deny allowliste,
goal-driven targeted research bez feature'owego limitu liczby wywolan oraz
cztery platformowe report tools dla initial result. Follow-up udostepnia
dodatkowo `report_patch_section`. Przed sesja powstaje scaffold
`AnalysisReport` ograniczony do aktywnych sekcji. Materialny brak child route, komponentu, template,
formularza, modala, serwisu, state logic albo klienta z zatwierdzonego
repository scope wymaga proby deterministycznego route albo symbol slice, a
generycznego search/read tylko wtedy, gdy nie istnieje jeszcze bezpieczny
screen route target ani naturalny target TypeScript z grafu/importu; wynik
z takim brakiem bez zarejestrowanej proby jest odrzucany. Kolejne konkretne
luki sa pobierane do osiagniecia readiness albo potwierdzenia granicy
runtime/zewnetrznego scope; licznik wywolan nie finalizuje analizy. Skill
piszacy wynik aktualizuje header, aktywne sekcje i meta, a na koncu odczytuje
zapisany raport. Finalna odpowiedz tekstowa Copilota nie jest parsowana.
Backend waliduje raport i jego source references wobec kontekstu oraz captured
tool evidence, zachowuje poprawne sekcje przy lokalnym braku i projektuje go na
publiczny `UiExplorerResultResponse`. Brak calego raportu konczy run bledem.
`POST`
`/api/ui-explorer/jobs` zwraca `202`, a job wykonuje context, jednokrotne
przygotowanie promptu i provider poza watkiem HTTP. Atomowy snapshot publikuje
kroki, context/tool evidence, activity, usage, result i report oraz kontrolowane
`COMPLETED`, `PARTIAL`, `BLOCKED` albo `FAILED`. Kazdy krok wskazuje
`consumesEvidence` i `producesEvidence`, a przygotowany prompt pozostaje
dostepny rowniez po bledzie pozniejszej sesji AI. Poczatkowy snapshot `QUEUED`
jest zapisywany best-effort przed uruchomieniem executora, a terminalny
snapshot aktualizuje ten sam wpis. Snapshoty sa
sanitizowane z ukrytego scope'u i szczegolow tools, zachowuja prompt i sa
zapisywane w lokalnej historii pod feature key `ui-explorer`;
shared `/api/analysis/runs` odczytuje je po restarcie i dla zakonczonej albo
czesciowej analizy moze wznowic te sama sesje Copilota. Prywatny,
feature-owned snapshot zachowuje minimalny scope widoku i wybrany branch
potrzebne do kontynuacji. `tdw.ui-explorer-export/v1` zapewnia sanitizowany
export wyniku i rozmowy; import przyjmuje tylko v1, jest read-only i ponownie
sanitizowany przed zapisem do historii. Workspace Angular pod
`/ui-explorer` udostepnia route, sidebar i landing card oraz feature-owned
konfiguracje z prawdziwych `input-options`, katalogu ekranow i shared katalogu
AI. Workspace uzywa tego samego zwartego wzorca analysis composer co Flow
Explorer: target row grupuje frontend, branch/ref, widok i odswiezenie
katalogu, scope row grupuje rozwijane tryby sekcji, model i reasoning,
a ponizej znajduje sie opis scenariusza oraz obszar wyniku.
Operator nadal moze edytowac wszystkie osiem trybow sekcji bez stalego
zajmowania wysokosci strony. Katalog pokazuje `Data:` z czasem zebrania,
zachowanym przy cache hit i odnowionym przy refresh. `Run UI Explorer` wysyla
feature-owned start request, natychmiast pokazuje snapshot z `202` i korzysta
ze wspolnego pollingu bez nakladania requestow. Podczas aktywnego runu
konfiguracja jest zablokowana. Shared analysis aside pokazuje kroki,
przypisane do nich deterministic/tool evidence, dokladny prompt przygotowany
przed AI, aktywnosc AI, feedback i usage. Stepper jest read-only inspektorem:
terminalny krok pozostaje klikalny takze wtedy, gdy poprzednik ma `PARTIAL`,
dzieki czemu `AI_PREPARATION` zawsze udostepnia zapisany prompt. Blad pollingu
zachowuje ostatni snapshot i pozwala jawnie ponowic odczyt. Terminalne statusy
to `COMPLETED`, `PARTIAL`, `BLOCKED` i `FAILED`. Dla `COMPLETED` i `PARTIAL`
workspace renderuje `report` jako glowny dokument: naglowek, podsumowanie,
aktywne sekcje, confidence, references, visibility limits i open questions.
Obok raportu shared follow-up chat pozwala pytac o wyjasnienia i rozszerzac
analize. Odpowiedz uzywa prostego jezyka analityka i moze wykonac celowany
odczyt kodu przez read-only tools na wybranym branchu oraz historię zmian
przez scoped commit/diff tools. Jawna prosba
operatora o aktualizacje raportu pozwala uzyc report tools; zwalidowane
zmiany aktualizuja razem raport i wynik w historii oraz eksporcie. Odpowiedz,
ktora zmienila raport, zachowuje w swoich referencjach surowa tresc zmienionych
elementow przed i po; wspolny chat otwiera jeden podglad inline wszystkich
zmienionych sekcji z malego chipu. Wiadomosci
maja wlasne evidence, activity, feedback i usage. Live POST zwraca `202` z odpowiedzia
`IN_PROGRESS`; UI kontynuuje polling do zakonczenia turnu.
Feature-owned `result` zasila business-first Markdown o kanonicznej strukturze
dla kazdej aktywnej sekcji; nie posiada osobnego kontraktu ani appendixu
zaleznosci przekrojowych. Techniczne source refs
sa zwijanym evidence; UI nie pokazuje raw JSON ani surowej tresci source w
glownym raporcie, a prepared prompt jest osobnym widokiem diagnostycznym w
aside. Shared result header, renderer Markdown, section content
i report meta utrzymuja znany wzorzec prezentacji, a caly dokument mozna
skopiowac albo pobrac jako Markdown. Katalog i naglowek raportu identyfikuja
widok przede wszystkim przez `routePattern`, a nazwe komponentu pokazuja jako
metadata pomocnicze; branch pozostaje zrodlem kolejnych odczytow, a UI nie
pokazuje SHA. `BLOCKED`, `FAILED` oraz terminalny stan
bez raportu sa jawne i nie tworza wyniku zastepczego. Analysis History rozpoznaje
feature key `ui-explorer` i otwiera zapisany run przez `localRunId`, bez
ladowania pelnego JSON-a na liscie. Workspace waliduje dokladnie wewnetrzna
koperta `tdw.ui-explorer-local-run/v1`, odtwarza konfiguracje, raport i chat
oraz wlacza history continuation tylko przy poprawnym prywatnym snapshotcie i
session id. Niedokonczony turn po restarcie staje sie `FAILED` bez ponownego
wyslania. Importowany run pozostaje read-only i nigdy nie uzyskuje continuation.
Portable JSON jest importowany przez backendowa granice walidacji, a wynik live,
history albo imported jest eksportowany przez kanoniczny endpoint feature'a.
UI jawnie rozroznia wszystkie trzy pochodzenia, zachowuje copy/download Markdown
i odrzuca obca, nieobslugiwana lub uszkodzona koperta bez fallbacku.
Browser Tools maja osobna akcje UI Explorera, ktora bez wybierania elementu
otwiera nowa karte z nieufna wskazowka route path i glownego routowanego
komponentu. Formularz porownuje je z katalogiem wybranej aplikacji i refa,
korzystajac z tego samego matcheru co UX Inspector; zrodlem `screenId` pozostaje
katalog kodu, a job startuje tylko jawnie i ponownie czyta branch.
UX Inspector jest osobnym pionem dla jednego pytania o element wskazany przez
TDW Browser Tools. Statyczne zasoby sa dostepne tylko pod `/browser-tools/**`;
selection runtime tworzy capture v1 w jawnym profilu `ELEMENT_CONTEXT` albo
`FORM_DIAGNOSTICS` i jednym POST zapisuje element, opcjonalne widoczne pola
oraz niezalezne store i historie do 50 wywolan HTTP w pamieci backendu. Backend nadaje ID; formularz na
`/ux-inspector?captureId=...` pobiera snapshot przez GET i pokazuje zwijany
podglad. Profil formularza wyklucza dane wrazliwe. Zaufany
formularz wymaga
systemu, branch/ref, view, pytania oraz poprawnej
pary model/effort. Katalog View pokazuje `Data:` z czasem zebrania i nie
prezentuje SHA; start ponownie czyta wybrany branch.

`features.uxinspector` normalizuje capture ponownie, buduje ranked target
context na wybranym branchu i klasyfikuje wynik jako `RESOLVED`, `AMBIGUOUS` albo
`NOT_FOUND`. Copilot dostaje focused source slice, kompletna adaptacyjna
procedure w prompcie, session-bound target refs, waskie frontend slice tools,
komplet nazw sciezek pierwszych czterech poziomow, pelna tresc obecnego
repository-wide Copilot instructions i katalog naglowkow project skills oraz
neutralne GitLab navigation/search/read tools dla projektów w skonfigurowanej
głównej grupie i podgrupach. Model musi doczytac materialny project skill i sprawdzic
mechanizmy przekrojowe przed wnioskiem. Wzorce URL z Operational Context
pomagają znaleźć backend, a branch z UI jest preferowany dla wszystkich projektów.
Sesja ma
`skillsEnabled=false` bez store'a; store wlacza skill grounding, sama historia
HTTP nie zmienia tego ustawienia. Zdalne skille nie sa instalowane w TDW. Initial
report dopuszcza tylko sekcje `answer`; finalna wiadomosc modelu nie jest
wynikiem ani fallbackiem. Run jest zapisywany jako `QUEUED` przed dispatch,
trafia do Analysis History i uzywa scislego
`tdw.ux-inspector-export/v1`. Workspace reuse'uje layout UI Explorera oraz
wspolny aside; jednosekcyjny renderer pokazuje scalone metadata raz pod
odpowiedzia, ale feature nie importuje modeli ani workflow UI Explorera.
Szczegoly sa w `ux-inspector-runtime-flow.md`.
Kolejne rodziny moga obejmowac functional logic explorer oraz
natural-language data diagnostics. Szczegolowy kierunek produktu jest opisany
w `product-direction.md`.

## Aktualny stan

Na dzisiaj projekt ma:

- zrodlowa aplikacje Angular w katalogu `frontend/`, ktora po buildzie
  produkcyjnym zapisuje bundle do `src/main/resources/static`,
- wspolny shell UI `Team Delivery Workspace` z lewym sidebarem, kontekstowym
  topbarem i grupami nawigacji `Analysis Features`, `Tool Workbench` oraz
  `Platform`,
- ekran `GET /` jako startowy `Platform / Team Delivery Workspace` overview,
  z szybkim wejsciem do aktywnych feature'ow i nietechnicznym opisem tego, jak
  platforma oszczedza czas w codziennej pracy,
- ekran `GET /incident-analysis` serwowany przez Spring Boot z mozliwoscia
  importu i eksportu zapisu zakonczonej analizy jako JSON,
- ekran `GET /change-verification` dla rule-first review Jira/Confluence,
  instrukcji repozytorium i implementacji z MR. Wynik jest jednym ledgerem, w
  ktorym kazda regula autora wystepuje raz z cytatem, zrodlem, interpretacja,
  outcome, release impact, evidence, brakami i dzialaniem. Decyzja
  `READY`/`NEEDS_EVIDENCE`/`NEEDS_ACTION`/`INCONCLUSIVE` jest wyliczana
  deterministycznie tylko z regul zrodlowych; maksymalnie piec dodatkowych
  kontroli AI pozostaje poza nia. Import/eksport uzywa koperty
  `tdw.change-verification-export/v6` z aktualnym
  `change-verification-result-v5` i odrzuca starsze wersje,
- ekran `GET /flow-explorer` do endpoint-first dokumentacji flow; nowe runy,
  kontrakt API i runtime obsluguja obecnie tylko `DEEP_DISCOVERY`, a
  `Test scenarios` oraz `Risk detection` sa widoczne jako disabled z oznaczeniem
  `SOON`. Eksporty i lokalne snapshoty tych dwoch wycofanych goals nie sa
  importowane, odtwarzane ani kontynuowane; aktualne wyniki `DEEP_DISCOVERY`
  pozostaja obslugiwane,
- ekran `GET /config-drift-viewer` do rownoleglego porownania
  konfiguracji wielu `internal-service` pomiedzy branchami z rodzin `dev`,
  `test`, `uat` i `zt`; `BASIC` pokazuje
  wylacznie deterministyczny diff per plik, a zaimplementowany `DEEP` dodaje
  oddzielna interpretacje AI; podczas aktualnego rollout readiness nowy wybor
  `DEEP` w glownym formularzu jest tymczasowo disabled i oznaczony `SOON`,
  natomiast zapisane/importowane wyniki `DEEP` nadal sa renderowane,
- ekran `GET /delivery-complexity-assessment` do uruchamiania oceny
  dostarczonej zlozonosci dla projektu Jira i zakresu dat; widok pokazuje
  postep, czastkowe Delivery Units, DSP, coverage, confidence, visibility
  limits i usage/cost oraz odtwarza aktywny lub terminalny local run,
- ekran `GET /delivery-scope-complexity` do rownoleglego testowania
  niezaleznego algorytmu score x scope; pokazuje wynik `0-200`, pelne skladowe
  per wymiar, evidence, raw AI response, usage/cost i wlasny local run,
- w ekranie `GET /incident-analysis` start analizy ma wybor zrodla logow:
  Elasticsearch po `correlationId` albo upload CSV; gdy konfiguracja
  Elasticsearch/Kibana jest niepelna, sciezka `correlationId` jest zablokowana,
  ale CSV upload pozostaje dostepny. Opcjonalne pole opisu problemu pozwala
  wskazac objaw niewidoczny jako blad w logach,
- w ekranie `GET /incident-analysis` widok promptu przygotowanego dla AI,
  mozliwy do skopiowania nawet wtedy, gdy sesja Copilota zakonczy sie bledem,
- w ekranie `GET /incident-analysis` ostatni krok AI pokazuje tez user-facing GitLab/DB evidence
  dociagniete przez tools w trakcie sesji Copilota i odswieza je wraz z
  pollingiem joba,
- wspolny `analysis-steps-panel` pokazuje aktywnosci Copilota i user-facing
  tool evidence jako jeden tok wedlug zdarzen z pollingu. Kazde rozpoznane
  wywolanie toola pozostaje osobna pozycja z ikona, opisem, statusem i
  rozwijanymi szczegolami. Widok specjalizowany kodu, wyszukiwania, bazy albo
  skilla ma pierwszenstwo; pozostale wywolania pokazuja ogolna karte rezultatu
  z czytelnym JSON-em lub tekstem. Obciecie, oczekiwanie, blad i rzeczywisty
  brak treści sa komunikowane jawnie, a surowy payload pozostaje warstwa
  diagnostyczna. Kontrolowany `tool_error` i odrzucenie `denied_by_*` sa
  prezentowane jako blad nawet wtedy, gdy SDK dostarczylo payload przez event
  zakonczony technicznym `success=true`; model nadal otrzymuje tresc bledu i
  instrukcje dalszego postepowania. Platformowy capture publikuje dla kazdego
  zakonczonego toola `resultContent` i `resultDetailedContent` jako neutralny
  strukturalny kontrakt. JSON pozostaje drzewem z zachowanymi typami i nazwami
  pol, a tekst jest ograniczany po pelnych liniach; metadane podaja rozmiar,
  liczbe pominietych elementow i skroconych wartosci. Wspolny
  `ToolResultActivityDetailsSanitizer` pozwala feature'om publikowac tylko ten
  zweryfikowany kontrakt oraz `success`. UI Explorer i Operational Context
  Assistance uzywaja tej allowlisty, zachowujac wynik dla UI, ale nadal
  usuwajac argumenty, hidden scope i pozostale szczegoly activity. Stary
  tekstowy format nie jest odczytywany ani emitowany. Dla
  `gitlab_read_frontend_typescript_symbol_slice` panel wyciaga z rezultatu
  `content` i metadane pliku, aby pokazac numerowany kod takze bez osobnego
  wpisu tool evidence,
- ekrany analiz pokazuja kredyty GitHub AI, ekwiwalent USD, liczbe wywolan
  oraz podzial tokenow na input, output, cache read, cache write i reasoning
  w jednym wspolnym tabie `Koszt AI` bocznego panelu; glowny wynik i kroki
  przebiegu nie powielaja tych danych,
- ekrany Tool Workbench: `GET /elastic`, `GET /gitlab`, `GET /jira`,
  `GET /confluence`, `GET /file-reader`, `GET /config-drift-viewer-tools`, `GET /database` i
  `GET /operational-context` do recznego
  testowania, debugowania i zbierania inputu z reusable capability bez
  przenoszenia logiki incident analysis do tych widokow,
- ekran `GET /operational-context` w Tool Workbench do utrzymania katalogu
  systemow, repozytoriow, procesow, integracji, bounded contexts, zespolow,
  glossary, handoff rules, validation findings i open questions,
- ekran `GET /workspace-settings` w sekcji `Platform` do podgladu efektywnych
  wartosci z `application.properties` i zapisu lokalnych override'ow do
  szyfrowanego `~/.tdw/settings` dla brandu UI oraz podstawowych
  parametrow Copilota, Jiry, Confluence, GitLaba, Elasticsearch i Dynatrace;
  dla Jiry i Confluence zakres obejmuje tylko `base-url` oraz `token`,
- ekran `GET /ai-skills` i deep link `GET /ai-skills/{skillName}` w sekcji
  `Platform` do przegladania i walidowanej edycji tego samego effective
  katalogu skilli, ktory dostaja sesje Copilota; UI nie pokazuje sciezki
  storage i nie udostepnia run ani assignment per feature,
- glowne job-based API: `POST /api/analysis/jobs` i
  `GET /api/analysis/jobs/{analysisId}`,
  z wyborem zrodla logow oraz opcjonalnym wyborem modelu AI i
  `reasoningEffort` przy starcie joba; legacy aliasy `/analysis/**` pozostaja
  tylko dla kompatybilnosci,
- feature-owned endpoint `GET /api/analysis/jobs/input-options`, ktory mowi UI,
  czy start przez Elasticsearch po `correlationId` jest dostepny,
- follow-up chat dla zakonczonego joba przez
  `POST /api/analysis/jobs/{analysisId}/chat/messages`, ktory kontynuuje zapisana
  sesje Copilota i wysyla do niej tresc wiadomosci operatora,
- shared/operator API `/analysis/runs` dla lokalnej historii runow; snapshot
  runu jest zapisywany od startu joba i aktualizowany w trakcie pracy backendu,
  zeby UI moglo odtworzyc input i ostatni znany stan bez ponownego klikania,
- endpoint shared/operator API `GET /analysis/ai/options`, ktory zwraca
  katalog modeli i dozwolone `reasoningEffort` z GitHub Copilot SDK, zeby
  frontend nie trzymal lokalnej listy modeli,
- endpoint shared/operator API `GET /api/ui/config`, ktory zwraca runtime
  konfiguracje brandu UI z fallbackiem `Team Delivery Workspace` oraz
  wymagany wspolny `defaultBranch` z `platform.source-code.default-branch`,
- shared/operator API `GET /api/workspace/settings` i
  `PUT /api/workspace/settings`, ktore laczy `application.properties` z
  wspólnym dla konta Windows magazynem `~/.tdw/settings`. Wartość z magazynu ma pierwszeństwo.
- shared/operator API `GET /api/ai/skills` i
  `GET /api/ai/skills/{skillName}` dla metadanych oraz tresci efektywnego
  katalogu runtime; lookup uzywa dokladnej zwalidowanej nazwy i nie rozwiazuje
  model-facing ani operator-facing sciezki pliku,
- shared/operator API `GET /api/auth/github/status` zwracajace, czy
  fine-grained PAT Copilota jest skonfigurowany w Workspace Settings,
- shared/operator API `/api/operational-context/*` dla operator-facing odczytu
  curated operational context oraz capability-gated maintenance dziewieciu
  typow YAML w lokalnym workspace,
- feature-owned API `/api/config-drift-viewer/v1/*` dla input
  options, preflightu `DEEP`, asynchronicznych jobow oraz read-only importu,
- feature-owned `POST /api/change-verification/jobs` i
  `GET /api/change-verification/jobs/{jobId}` dla asynchronicznego source
  discovery, AI compliance i snapshotu z reportem, activity, evidence oraz
  usage,
- AI-first flow oparty o `AnalysisEvidenceProvider`, `InitialAnalysisProvider` i
  osobny `AnalysisAiChatProvider` dla kontynuacji zakonczonego joba,
- factory definicji tools dla GitHub Copilot Java SDK oparta o Spring tools,
- MCP tools dla Elastica, GitLaba i warunkowo dla Database,
- pierwszy realny adapter REST do Elasticsearch/Kibana proxy,
- pierwszy realny adapter REST do Dynatrace Managed,
- pierwszy realny adapter REST do GitLaba,
- osobny endpoint do testowego wyszukiwania logow z Elastica po `correlationId`,
- osobny endpoint do testowego mapowania hintow komponentu na repozytoria i
  kandydatow plikow w GitLabie,
- osobny endpoint do rozwiazywania pliku z GitLaba po symbolu klasy/interfejsu.
- neutralna capability `integrations.gitlab` do statycznego,
  ograniczonego rozpoznawania Angular/Nx: workspace signals, standalone i
  module routes, lazy loading, guardy, route parameters, view roots,
  template/style, formularze, NgRx, REST, WebSocket i auth signals. Route
  discovery rozwiazuje rowniez importowane statyczne modele `const`, zagniezdzone
  property chains, proste interpolacje statycznych enumow oraz importy wskazane
  przez `baseUrl` i wildcard `compilerOptions.paths` w `tsconfig*.json`.
  Targeted module resolution zachowuje file-before-index precedence, cache'uje
  wynik i wspiera named oraz default-export lazy view targets.
  Capability nadal nie uruchamia ani nie kompiluje badanego TypeScriptu;
  niejednoznaczne aliasy, cykle, runtime factories, dynamiczne wyrazenia oraz
  osiagniete limity sa jawnymi diagnostics, a nie zgadywanym wynikiem.

## Weryfikacja TLS integracji REST

GitLab (rowniez named connections), Jira, Confluence, Dynatrace, OpenAPI oraz
klienci OAuth2/OIDC (discovery, tokeny i JWKS) korzystaja ze
wspolnego `integrations.support.http.IntegrationRestClientBuilderFactory`.
Ustawienie backendowe
`integrations.http.ignore-ssl-errors=false` domyslnie pozostawia standardowa
walidacje certyfikatu serwera i nazwy hosta przez klienta JVM. `true` pomija
obie walidacje lokalnie dla tych klientow; nie wylacza szyfrowania HTTPS ani nie
zmienia globalnego TLS JVM. Nowe integracje REST korzystaja z tej samej fabryki,
jesli maja podlegac tej polityce. Ustawienie jest ladowane przy starcie i nie
jest wystawione przez Workspace Settings.

Transport JDK HttpClient obsługuje obie wartości flagi i PATCH. Przy true
fabryka używa własnego SSLContext z X509ExtendedTrustManager, obejmującym
również weryfikację na poziomie SSLEngine/Socket. Standardowy tryb pozostaje
na JDK; nie ma dodatkowej zależności Apache, HttpURLConnection ani globalnego
przypięcia fabryki Springa. OpenAPI/Auth zachowują connect/read 3/8 s oraz
Redirect.NEVER. Aplikacja nie ponawia wywołań; transport JDK może ponawiać GET
po niektórych zerwaniach połączenia, także gdy efekt GET jest UNKNOWN.
Pozostałe wykonywane metody POST/PUT/PATCH/DELETE nie są ponawiane. Polityka
TLS przeglądarki i walidacja tokenów OIDC pozostają odrębne.

Starsze `analysis.gitlab.ignore-ssl-errors` i
`integrations.gitlab.named.connections.<id>.ignore-ssl-errors` nie sa juz
odczytywane. Ich konfiguracje trzeba zastapic wspolna flaga. Domyslne `false`
zmienia dotychczasowe zachowanie Dynatrace, ktory wczesniej zawsze pomijal
walidacje. Elasticsearch nadal ma osobny lokalny wyjatek.

## Glowne entrypointy HTTP

- `GET /`
  Angularowy ekran `Platform / Team Delivery Workspace` jako overview
  platformy, szybkie wejscie do aktywnych feature'ow i customer-centric opis
  automatyzacji pracy bez eksponowania mechaniki AI/tools.
- `GET /incident-analysis`
  Angularowy ekran `Analysis Features / Incident Analysis` do uruchamiania
  analizy z logow pobranych po `correlationId` albo z zalaczonego CSV.
- `GET /change-verification`
  Angularowy ekran `Analysis Features / Change Verification`. Operator podaje
  Jira key albo URL i wybiera Story Compliance oraz Instruction Compliance.
  Wynik zaczyna sie od deterministycznej decyzji i filtrowalnego ledgeru regul
  autora pogrupowanych wedlug Story i Instruction. Kazda regula jest jednym
  rozwijanym elementem; doslowny cytat jest widoczny przed interpretacja,
  evidence i brakami. Niecontractowe kontrole AI sa osobna, domyslnie zwinieta
  kolekcja.
- `POST /api/change-verification/jobs`
  Uruchamia asynchroniczna weryfikacje. `GET` z `/{jobId}` zwraca snapshot
  krokow, source/tool evidence, activity, prompt, usage, rule ledger i
  deterministyczna projekcje `AnalysisReport`.
- `GET /config-drift-viewer`
  Angularowy workspace porownania konfiguracji runtime. Formularz wybiera
  repozytorium, wiele `internal-service` oraz branch zrodlowy/docelowy.
  Wszystkie systemy sa domyslnie zaznaczone, backend wykonuje izolowane
  porownania z limitem rownoleglosci, a wynik pokazuje zakladke per komponent.
  `BASIC` jest
  aktualnie jedynym trybem mozliwym do wybrania; widoczny `DEEP` ma disabled
  affordance `SOON`. Backendowy kontrakt i prezentacja zapisanych wynikow
  `DEEP` pozostaja dostepne.
- `GET /api/config-drift-viewer/v1/input-options`
  Zwraca dozwolone repozytoria konfiguracji, systemy, branche i tryby bez
  ujawniania connection credentials.
- `GET /api/config-drift-viewer/v1/deep-preflight`
  Sprawdza, czy system ma jednoznaczny configuration directory, code-search
  scope i osiagalny ref kodu. Zwraca blocker albo ograniczenia widocznosci.
- `POST /api/config-drift-viewer/v1/jobs`
  Uruchamia asynchroniczny batch dla uporzadkowanych `systemIds`. `GET` z
  `/{jobId}` zwraca postep parent joba oraz izolowane component snapshots z
  operatorskim `configurationDiff`; report, activity i usage sa per komponent
  i sa obecne tylko dla `DEEP`.
- `POST /api/config-drift-viewer/v1/imports`
  Waliduje kompletny kontrakt V1 calego batcha i zwraca snapshot read-only.
- `GET /delivery-complexity-assessment`
  Angularowy workspace `Analysis Features / Behavior Change Assessment`
  z projektem Jira, zakresem dat, pollingiem i czastkowymi
  wynikami jednostek.
- `POST /api/delivery-complexity-assessment/jobs`
  Tworzy job dopiero po synchronicznym zapisie snapshotu `QUEUED` w
  `Analysis History`. Discovery kandydatow issue, materialu i MR-ek dziala
  przez ograniczony fan-out, a `GET` z `/{jobId}` zwraca Jira progress,
  effective JQL, steps/activity, Delivery Units, aggregate, usage, visibility
  limits i report.
- `GET /delivery-scope-complexity`
  Angularowy workspace niezaleznego assessmentu score x scope z projektem i datami.
- `POST /api/delivery-scope-complexity/jobs`
  Zapisuje `QUEUED` w Analysis History i uruchamia wlasny lifecycle. Polling
  `GET /api/delivery-scope-complexity/jobs/{jobId}` zwraca czastkowe jednostki,
  score/scope breakdown oraz sume i srednia `0-200`.
- `POST /api/delivery-scope-complexity/imports`
  Waliduje read-only envelope `tdw.delivery-scope-complexity-export` V1 bez
  kompatybilnosci z eksportem drugiego assessmentu.
  Oba assessmenty przyjmuja tylko `jiraProject`, `fromDate` i `toDate`.
  Pary default/long-context model i reasoning effort pochodza z properties
  kazdego feature'a. Neutralny preflight platformy sprawdza pelny prompt i
  dynamiczne limity przed utworzeniem sesji jednostki; moze wybrac
  long-context model, gdy default bez takiego tieru nie pomiesci materialu.
  Decyzja i rzeczywiste `aiModel`/`reasoningEffort` sa zapisywane per-unit,
  bez zmiany algorytmow promptow, skilli, scoringu ani one-shot lifecycle.
- `GET /delivery-complexity-trends`
  Angularowy, client-only workspace laczacy wiele niewersjonowanych biznesowych
  CSV jednego assessmentu. Deduplikuje `issueKey`, odtwarza addytywne Delivery
  Units i prezentuje trend dzien/tydzien ISO/miesiac/kwartal z filtrami
  zespolu, autora MR, typow issue i dat. Filtr typow dziala jako OR na calej
  Delivery Unit i liczy pasujaca jednostke tylko raz. Sekcja `Co napedza
  zmiane` pokazuje laczny lub sredni profil wymiarow zgodnie z semantyka
  rozpoznanego assessmentu. Pliki nie sa wysylane do backendu ani zapisywane
  w Analysis History.
- `GET /elastic`
  Angularowy ekran `Tool Workbench / Elastic Logs` do recznego testowania
  helper endpointow Elastica oraz podgladu request/response JSON.
- `GET /gitlab`
  Angularowy ekran `Tool Workbench / GitLab Source` do recznego testowania
  helper endpointow GitLaba oraz podgladu request/response JSON. Grupa
  `Frontend Discovery` uruchamia read-only route graph Angular/Nx od jednego
  zweryfikowanego `provideRouter(...)` i source context wybranego `screenId`;
  pokazuje source revision, liczbe odwiedzonych route files/targeted reads,
  diagnostics, manifest plikow, technical signals i coverage bez uruchamiania
  AI ani rejestrowania nowego MCP toola. Nie listuje calego repository. Legacy route
  `GET /evidence`
  przekierowuje w Angularze do `/elastic`.
- `GET /jira`
  Angularowy ekran `Tool Workbench / Jira Source` do recznego pobierania
  materialu issue przez `POST /api/jira/issue/material` i podgladu
  request/response JSON.
- `GET /confluence`
  Angularowy ekran `Tool Workbench / Confluence Source` do recznego pobierania
  tekstu strony przez `POST /api/confluence/page/content`, wraz z
  rozpoznanym `pageId`, wersja i jawnymi ograniczeniami adaptera.
- `GET /file-reader`
  Angularowy ekran `Tool Workbench / File Reader`: podgląd obrazów i wszystkich
  stron PDF przygotowanych tak jak załączniki chatu oraz wyłącznie walidacja
  DOCX przez `POST /api/files/preview`, bez AI, sesji i zapisu plików.
  Kontrakt: [File Reader](file-reader-workbench.md).
- `GET /config-drift-viewer-tools`
  Angularowy ekran `Tool Workbench / Config Drift Viewer`. Tworzy
  krotkozyjacy readonly preview pojedynczego scope'u i leniwie pokazuje source
  metadata, operatorski diff, mapping, anonimizacje, AI-safe prompt/artefakty
  oraz warunkowy DEEP scope bez uruchamiania AI albo tworzenia historii.
- `GET /database`
  Angularowy ekran `Tool Workbench / Database Tools` do recznego testowania
  Database tools przez shared/operator endpointy `/api/database/*`.
- `GET /operational-context`
  Angularowy ekran `Tool Workbench / Operational Context` dla curated
  operational context: katalogu systemow, repozytoriow, code-search scopes,
  procesow, integracji, bounded contexts, zespolow, glossary, handoff rules,
  validation findings i open questions. Bundled resources sa tylko seedem;
  widok utrzymuje lokalna kopie w `tdw-data/operational-context` i udostepnia
  Add/Edit/Delete dla dziewieciu typow YAML. `Asysta AI` pozwala zaczac od
  pustego katalogu, dopelnic encje albo rozpatrzyc konkretny finding/pytanie;
  zapisuje jedynie pola jawnie przyjete przez operatora, jako jeden zestaw po
  walidacji calego wynikowego katalogu. Flow asysty nalezy do
  `features.operationalcontextassistance`, a zapis YAML do neutralnego
  `integrations.operationalcontext`. Przebieg, prompt i koszt sa widoczne we
  wspolnym panelu bocznym; runy trafiaja do lokalnej Analysis History i sa
  otwierane z niej w trybie read-only.
- `GET /workspace-settings`
  Angularowy ekran `Platform / Workspace Settings` do lokalnej customizacji
  workspace'u. Ekran pokazuje efektywne wartosci z `application.properties`
  oraz zrodlo kazdego pola; zapis trafia do
  `~/.tdw/settings`. Ręczny import starszego `settings.json` uzupełnia
  obsługiwane pola formularza. Operator zatwierdza zapis osobną akcją.
  Aktualny zakres obejmuje
  `app.ui.title`, fine-grained PAT Copilota, podstawowe connection
  settings Jiry (`analysis.jira.base-url`, `analysis.jira.tn`), Confluence
  (`analysis.confluence.base-url`, `analysis.confluence.tn`), głównego
  GitLaba i named connection `runtime-config`, Elasticsearch i Dynatrace oraz
  wybór ręcznego tokena lub metody domenowej dla każdego połączenia. [Konfiguracja domyślnych metod](http-api-authentication.md#metody-domenowe-w-workspace-settings).
  `analysis.confluence.url-pattern` pozostaje
  deploymentowa allowlista adresow, a
  `analysis.confluence.max-text-characters` technicznym limitem odpowiedzi;
  zadne z tych dwoch pol nie jest eksponowane w Workspace Settings.
- `GET /ai-skills`
  Angularowy ekran `Platform / AI Skills`. Pokazuje status efektywnego
  katalogu runtime, wyszukiwanie i pomocnicze filtry workflow/responsibility.
  `GET /ai-skills/{skillName}` otwiera renderowany albo surowy `SKILL.md` pod
  bezposrednim URL-em, pozwala edytowac effective tresc i przywrocic packaged
  default. Lista i szczegol pokazuja stan `DEFAULT/CUSTOM` bez ujawniania
  lokalnej sciezki katalogu.
- `GET /api/ai/skills`
  Shared/operator lista zwalidowanych skilli z metadata, stanem
  `DEFAULT/CUSTOM` i dostepnoscia restore. `GET /api/ai/skills/{skillName}`
  zwraca body Markdown oraz dokladny `rawMarkdown`; `PUT` atomowo nadpisuje
  wskazany effective `SKILL.md`, a `POST .../restore-default` przywraca
  packaged wersje.
- `GET /api/analysis/jobs/input-options`
  Feature-owned endpoint dla UI startu analizy. Zwraca dostepne zrodla logow i
  powod blokady Elasticsearch, jezeli brakuje wymaganej konfiguracji
  Elasticsearch/Kibana.
- `GET /api/flow-explorer/systems`
  Feature-owned wybor systemow wewnetrznych i `api-gateway` z Operational
  Context. Pomija systemy jawnie oznaczone `systemSubtype=frontend`; `mixed`
  pozostaje dostepny. Lista nie potwierdza istnienia endpointow. Ich katalog
  jest pobierany osobno dla wybranego systemu i branch/ref.
- `GET /api/ui-explorer/input-options`
  Feature-owned katalog kwalifikujacych sie systemow
  `internal-service/frontend`, domyslnych trybow sekcji oraz dostepnosci
  screen catalog, source context i AI analysis.
- `GET /api/ui-explorer/screens?systemId={systemId}&branch={branch}`
  Rozwiazuje primary frontend repository oraz systemowy code-search scope z
  Operational Context, waliduje ref i zwraca business-friendly ekrany, branch,
  `dataCollectedAt`, `READY/PARTIAL/BLOCKED`, diagnostics oraz semantyczne graph
  coverage. Publiczny kontrakt nie ujawnia repository id/path, GitLab group ani
  project name. Katalog powstaje z jednego zweryfikowanego root routera i
  targeted traversal; liczba niepowiazanych plikow repozytorium nie zmienia
  wyniku.
- `GET /api/gitlab/systems/{systemId}/branches?search={filter}`
  Shared/operator API listy galezi primary repozytoriow GitLab powiazanych z
  systemem przez Operational Context i ograniczonych skonfigurowana grupa.
  Zwraca nazwy, znacznik galezi domyslnej, informacje o obcieciu wynikow i
  bezpieczne ostrzezenia o czesciowym braku dostepnosci. Nie przyjmuje sciezki
  repozytorium ani tokenu od przegladarki.
- `POST /api/ui-explorer/jobs`
  Przyjmuje wybrany `systemId`, `branch`, katalogowy `screenId`, tryby sekcji,
  opis scenariusza i opcjonalne preferencje AI. Ponownie szuka widoku na
  branchu bez porownania SHA; brak brancha albo nieaktualny ekran jest jawnym
  bledem. Start
  zwraca `202` ze snapshotem `QUEUED`; source context, preparation i analiza AI
  sa wykonywane asynchronicznie.
- `GET /api/ui-explorer/jobs/{jobId}`
  Zwraca kroki screen discovery/source context/AI preparation/AI, publiczne
  context sections z manifestem, sygnalami, coverage, diagnostics i hard
  boundary, bezpieczne metadane logical artifacts, dokladny `preparedPrompt`,
  tool evidence, activity, usage, source branch, result i report. Surowe
  pliki logical artifacts i wewnetrzny GitLab scope nie sa czescia odpowiedzi.
- `GET /api/ui-explorer/jobs/{jobId}/export`
  Zwraca sanitizowany `tdw.ui-explorer-export/v1` dla `COMPLETED/PARTIAL` z
  resultem i reportem. Potrafi odtworzyc portable payload z lokalnej historii
  po restarcie, ale nie ujawnia wewnetrznej koperty `run.json`.
- `POST /api/ui-explorer/imports`
  Waliduje tylko v1 schema/version/payload/result contract,
  spojny screen i branch, ponownie sanitizuje niezaufany dokument, sklada
  report od nowa, usuwa dostarczony `preparedPrompt` i zapisuje wynik pod nowym
  id w Analysis History. Import jest read-only, bez sesji Copilota,
  continuation i resume.
- `POST /api/analysis/jobs`
  Asynchroniczny start analizy wykorzystywany przez UI Angular. Request jest
  multipart/form-data i niesie `source`, opcjonalny `problemDescription`,
  opcjonalne preferencje wykonania AI (`model`, `reasoningEffort`) oraz:
  `correlationId` dla `source=ELASTICSEARCH` albo `logFile` dla
  `source=CSV_UPLOAD`.
- `GET /api/analysis/jobs/{analysisId}`
  Odczyt statusu, evidence, wyniku asynchronicznej analizy i historii
  follow-up chatu.
- `POST /api/analysis/jobs/{analysisId}/chat/messages`
  Asynchroniczne polecenie lub pytanie do AI po zakonczonej analizie. Backend
  reuse'uje evidence, wynik, historie rozmowy, model/reasoning oraz hidden
  scope tools z oryginalnego joba.
- `GET /analysis/runs`
  Shared/operator API lokalnej historii runow z lekkiego `index.json`. Lista
  niesie status ostatniego snapshotu i nie laduje pelnych `run.json`.
- `GET /analysis/runs/{analysisId}`
  Odczyt pelnego lokalnego `run.json`, uzywany przez ekran historii do
  odtworzenia formularza i ostatniego znanego stanu runu.
- `GET /analysis/ai/options`
  Shared/operator API z katalogiem modeli AI dla UI. Backend pobiera go z
  Copilot SDK i zwraca `reasoningEffort` tylko dla modeli, ktore SDK opisuje
  jako wspierajace te ustawienia. Endpoint nie jest krokiem incident job flow.
- `GET /api/ui/config`
  Shared/operator API konfiguracji UI. Gdy `app.ui.title` nie ma tekstu,
  frontend pokazuje tylko `Team Delivery Workspace`; gdy property jest
  ustawione, wartosc property jest tytulem, a `Team Delivery Workspace`
  podtytulem. Odpowiedz zawiera tez `defaultBranch` z wymaganego
  `platform.source-code.default-branch`; Flow Explorer i UI Explorer uzywaja
  go do inicjalizacji pustego wyboru. Wspolny selektor weryfikuje te wartosc
  wzgledem galezi GitLaba i wybiera galez domyslna repozytorium, gdy
  inicjalna nie istnieje. Wybor galezi automatycznie laduje katalog przez
  `refresh=false`; filtrowanie listy nie zmienia wyboru ani katalogu.
  Odtworzona historia pozostaje read-only. Nie istnieje feature-specific
  config endpoint ani lokalny fallback do `main`.
- `GET /api/workspace/settings`
  Shared/operator API odczytu efektywnych ustawien workspace'u, wartosci bazowej
  z `application.properties`, lokalnego override'u i zrodla pola.
- `PUT /api/workspace/settings`
  Shared/operator API zapisu override’ów do szyfrowanego `~/.tdw/settings`. Pusta
  wartosc albo wartosc identyczna z `application.properties` usuwa override.
  Endpoint nie wystawia flag SSL ani technicznych ustawien Confluence
  `analysis.confluence.url-pattern` i
  `analysis.confluence.max-text-characters`.
- `GET /api/auth/github/status`
  Shared/operator API statusu PAT Copilota. Zwraca `configured` i
  `settingsUrl` wskazujacy Workspace Settings, bez ujawniania tokena.
- `POST /api/gitlab/source/resolve`
  Narzedzie pomocnicze do znalezienia pliku po symbolu.
- `POST /api/gitlab/source/resolve/preview`
  Wersja do recznego testowania, zwracajaca skrocona tresc pliku.
- `POST /api/gitlab/repository/search`
  Narzedzie pomocnicze do recznego testowania mapowania `component -> repo` i
  opcjonalnego wyszukiwania kandydatow plikow.
- `POST /api/gitlab/repository/endpoints`
  Narzedzie pomocnicze do recznego testowania inventory endpointow REST w
  konkretnym repozytorium GitLaba.
- `POST /api/gitlab/frontend/catalog`
  Shared/operator API graph-first katalogu tras i widokow Angular/Nx. Request
  zawiera repository/ref scope i opcjonalne path prefixes; limity rootow,
  wezlow, targeted reads, glebokosci i znakow sa narzucone po stronie backendu
  i nie sa inputem operatora. Wynik zawiera route nodes, edges, effective route
  chains, graph coverage i ref rozstrzygniety do commit id bez file metadata.
- `POST /api/gitlab/frontend/screen-reachability`
  Shared/operator API deterministycznego researchu wybranego `screenId`.
  Zaczyna od effective route chain i minimalnego selected screen seed, a dalej
  buduje iteracyjny BFS komponentow oraz deduplikowany rejestr faktycznie
  uzywanych serwisow, fasad, state i operacji backendowych. Zwraca czytelny
  outline, symbol slices, source references, research gaps i preflight liczby
  znakow; nie buduje pelnego snapshotu plikow ani repository inventory.
- `POST /api/gitlab/frontend/route-branch-slice`
  Zwraca tylko effective route branch wybranego ekranu wraz z wymaganymi
  importami i jawnymi markerami pominietych sibling routes. Repository ref
  moze byc nazwa brancha albo commit SHA. UI Explorer i UX Inspector uzywaja
  wybranego brancha bez `expectedRevision`.
- `POST /api/gitlab/frontend/typescript-symbol-slice`
  Zwraca osiagalne symbole, lokalne helpery, relewantne pola/importy, template
  bindings i downstream references dla wskazanego pliku TypeScript.
- `POST /api/elasticsearch/logs/search`
  Narzedzie pomocnicze do wyszukiwania logow z Kibana proxy po `correlationId`.
  To jest jedyny endpoint testowy Elastica. Nie ma juz wariantu `preview`.
- `POST /api/database/*`
  Narzedzia pomocnicze do recznego testowania capability udostepnianych przez
  `DatabaseToolService`: scope, discovery tabel/kolumn, opis tabel, typed
  count/sample/group, relacje, joiny, porownanie mappingu i opcjonalny
  readonly SQL. Publiczny job flow nadal nie przyjmuje recznego scope DB.
- `GET /api/operational-context/*`
  Shared/operator API dla katalogu operational context: summary, listy encji,
  search, szczegoly encji, validation i open questions. To jest fasada nad
  `integrations.operationalcontext`, a nie incident job flow. Osobny kontrakt
  `/api/operational-context/catalog/*` wystawia capabilities, editable entity,
  create/complete-PUT, delete impact i RESTRICT delete. Mutacje zapisuja jedna
  lokalna kopie i podlegaja walidacji domenowej; nie maja ETagu, security gate
  ani wersjonowania katalogu.
- `POST/GET /api/operational-context/assistance/jobs/*`
  Feature-owned async asysta tworzenia obszaru, dopelniania encji i
  rozwiazywania konkretnego findingu. Zwraca typowany draft i read-only
  preview; osobny POST decyzji zapisuje wybrane pola warunkowo przez neutralne
  maintenance. Sesja AI nie ma mutation tools.

## Glowny podzial pakietow

Szczegolowy diagram runtime/data-flow i compile-time importow jest w
`package-dependencies.md`.

- `pl.mkn.tdw`
  Glowna aplikacja Spring Boot.
- `pl.mkn.tdw.agenttools`
  Reusable tools/capability uzywane przez MCP wrappers i platforme AI, np.
  hidden tool context keys, nazwy tools oraz przenoszone wrappery MCP nad
  integracjami. Adaptery nie powinny importowac `agenttools`.
- `pl.mkn.tdw.common`
  Male helpery wspolne dla calej aplikacji, np. `JsonPayloadReader`.
- `pl.mkn.tdw.features.incidentanalysis.flow`
  Orkiestracja runtime analizy incydentu, response i listenery postepu flow.
- `pl.mkn.tdw.features.incidentanalysis.job`
  Asynchroniczny feature `POST /api/analysis/jobs`,
  `GET /api/analysis/jobs/{analysisId}` i
  `POST /api/analysis/jobs/{analysisId}/chat/messages`.
- `pl.mkn.tdw.features.incidentanalysis.job.api`
  Kontroler job API oraz request/response DTO dla UI.
- `pl.mkn.tdw.features.incidentanalysis.job.state`
  In-memory projekcja joba: statusy, kroki, chat messages, snapshot i listener
  mapujacy zdarzenia orkiestratora na stan joba.
- `pl.mkn.tdw.features.incidentanalysis.job.error`
  Wyjatki job API mapowane przez globalny handler bledow.
- `pl.mkn.tdw.api.aioptions`
  Shared/operator API dla katalogu modeli i endpointu
  `GET /analysis/ai/options`. Implementacja endpointu mapuje platformowy
  katalog modeli Copilota na obecne DTO aplikacji.
- `pl.mkn.tdw.api.aiskills`
  Shared/operator API effective katalogu runtime skilli. Mapuje neutralna
  projekcje z `aiplatform.copilot.runtime` na liste, szczegol, zapis i restore
  pojedynczego pliku bez ujawniania sciezek storage ani selekcji per feature.
- `pl.mkn.tdw.api.uiconfig`
  Shared/operator API runtime konfiguracji brandu UI dla Angulara. Nie jest
  czescia incident job flow.
- `pl.mkn.tdw.api.workspacesettings`
  Shared/operator API lokalnych ustawien workspace'u. Pakiet laczy
  `application.properties` z `localworkspace.settings`, pokazuje zrodlo
  wartosci dla UI, zapisuje fine-grained PAT Copilota w `~/.tdw/settings` i
  aplikuje pozostale efektywne override'y do runtime properties uzywanych
  przez brand UI oraz integracje GitLaba, Elasticsearch i Dynatrace.
- `pl.mkn.tdw.api.githubauth`
  Shared/operator API statusu fine-grained PAT Copilota. Zwraca tylko
  `configured` i `settingsUrl`; nie tworzy sesji operatora ani nie ujawnia
  tokena w odpowiedzi statusowej.
- `pl.mkn.tdw.features.incidentanalysis.evidence`
  Deterministyczne zbieranie evidence przez providery i jawny opis krokow
  pipeline, z rownoleglym fan-outem Dynatrace + GitLab po deployment context.
- `pl.mkn.tdw.features.incidentanalysis.evidence.provider.deployment`
  Wyprowadzanie deployment context z logs jako osobny krok przed Dynatrace i GitLabem.
- `pl.mkn.tdw.features.incidentanalysis.ai.initial`
  Poczatkowa analiza incydentu: provider, request, preparation i JSON-only
  response z rozdzielonym `functionalAnalysis` oraz `technicalAnalysis`.
- `pl.mkn.tdw.features.incidentanalysis.ai.chat`
  Follow-up chat po zakonczonej analizie incydentu.
- `pl.mkn.tdw.shared.ai`
  Neutralne preferencje wykonania AI, non-secret `AnalysisAiAuthRef` oraz
  kontrakty token/cost/usage i visible activity trace dla flow, job UI i
  feature'ow.
- `pl.mkn.tdw.shared.evidence`
  Neutralny model evidence przekazywany miedzy evidence pipeline, flow, job UI
  i AI: `AnalysisEvidenceSection`, `AnalysisEvidenceItem`,
  `AnalysisEvidenceAttribute`; zawiera tez neutralny listener aktualizacji tool
  evidence przekazywany miedzy providerem AI, jobem i feature'em.
- `pl.mkn.tdw.features.incidentanalysis.evidence.provider.operationalcontext`
  Enrichment katalogiem operacyjnym: sygnaly incydentu, matcher i mapper evidence.
- `pl.mkn.tdw.integrations.operationalcontext`
  Query-based adapter curated operational context catalog, niezalezny codec,
  classpath seed source, lokalny store biezacych dokumentow, captured snapshot,
  walidacja i neutralna logika maintenance do reuse'u przez API, evidence i
  kolejne capability.
- `pl.mkn.tdw.features.operationalcontextassistance`
  Feature-owned async job, wybrany ograniczony source GitLab, prompt i polski
  skill, parser typowanego draftu, preview oraz decyzje operatora o zapisie
  propozycji.
- `pl.mkn.tdw.features.incidentanalysis.ai.copilot`
  Incidentowe initial/chat providery oraz budowanie promptu, artifact digestu,
  guidance do uzycia skilli, tool policy, response parser i initial/follow-up
  run assembly. Ten pakiet sklada parametry dla platformowego runtime Copilota.
- `pl.mkn.tdw.aiplatform.copilot.runtime`
  Neutralne elementy runtime SDK: properties, model listing, client options,
  persistent effective katalog skilli, jego seed/save/restore, `SessionConfig`, `MessageOptions`
  i prepared session bez znajomosci incident promptu ani incident policy.
  Przy tworzeniu i wznawianiu sesji platforma domyślnie używa `SystemMessageMode.REPLACE`.
  TDW przekazuje wspólne zasady pracy z danymi i narzędziami, opcjonalne instrukcje
  feature'a oraz wskazówkę użycia `tool_output_read_chunk`. System Assistant wybiera
  `CUSTOMIZE`, aby CLI dołączyło katalog skilli, a feature mógł podać własne zasady
  równoległych wywołań. Preflight wyboru modelu korzysta z tej samej konfiguracji
  wiadomości systemowej co sesja. `CopilotClientOptions`
  moze tez miec opcjonalny exporter OTLP procesu CLI do Agent Scanner;
  konfiguracja jest platformowa i wspolna dla feature'ow. CLI oraz sesje
  create/resume uzywaja dedykowanego katalogu roboczego poza checkoutem TDW,
  aby projektowy `AGENTS.md` nie trafial do system instructions analiz.
  Deweloperski fallback zasobow skilli ma osobny katalog projektu; effective
  skille pozostaja pod `copilot-home`.
- `pl.mkn.tdw.aiplatform.copilot.runtime.context`
  Neutralna polityka context tier i opcjonalny preflight doboru modelu nowych
  sesji. `CopilotInitialContextModelSelector` porownuje pelny initial context
  z dynamicznymi limitami promptu/okna i wybiera jawnie skonfigurowany overflow
  model dla defaultu bez tieru; publikuje decyzje przed prepare/create.
  Wspoldzielony estymator liczy inline artifacts tylko w wykonanym prompcie.
  Dla preference `AUTO` polityka estymuje initial prompt razem z durable
  system instructions, definicjami tools i rezerwa oraz
  ustawia `long_context` przed create/resume od 70% zwyklego okna z
  dynamicznego katalogu modeli. UI Explorer korzysta z `AUTO`; feature, ktory
  wymaga rozszerzonego okna od pierwszej wiadomosci, moze przekazac
  `LONG_CONTEXT_REQUIRED`; wtedy platforma ustawia tier przed create/resume bez
  zaleznosci od kompletnosci katalogu i potwierdza go przez typed
  `session.model.getCurrent` przed pierwszym `sendAndWait`. Brak potwierdzenia
  zatrzymuje run przed wyslaniem promptu. Podczas turnu platforma obserwuje
  `session.usage_info`; od 90% wykorzystania wykonuje najwyzej
  jeden kontrolowany upgrade `abort -> close handle -> resume same sessionId`
  z `contextTier=long_context`, po czym przed odczytem modelu i continuation
  jawnie wykonuje waskie `session.options.update(contextTier=long_context)`.
  Initial prompt nie jest wysylany ponownie, a wznowiona sesja dostaje tylko
  krotka instrukcje kontynuacji zachowanego planu.
  W `AUTO` brak `contextTier` po resume jest stanem niepotwierdzonym, nie
  terminalnym: pierwsze kolejne `session.usage_info` potwierdza upgrade przez
  wzrost `tokenLimit` albo publikuje ostrzezenie i pozwala SDK dokonczyc przez
  compaction, bez kolejnej proby resume.
  User-visible lifecycle
  `platform.context_tier` rozdziela zazadanie tieru, wynik aktywacji przez
  `session.options.update`, stan raportowany przez model RPC i pierwszy
  rzeczywisty `tokenLimit/currentTokens` z
  `session.usage_info` oraz fazy abort/resume; wszystkie zdarzenia zachowuja
  parametry decyzji i sa renderowane jako `AnalysisAiActivityEvent` kategorii
  `CONTEXT`.
  Create i resume dostaja ten sam jawny `InfiniteSessionConfig`: background
  compaction od 95% i blokujacy fallback od 98%. Konfiguracja startowa wymusza
  kolejnosc 90% runtime upgrade, 95% compaction i 98% buffer exhaustion, wiec
  domyslny prog CLI nie moze wyprzedzic platformowego przelaczenia tieru.
- `pl.mkn.tdw.aiplatform.copilot.runtime.auth`
  Platformowe rozstrzyganie aktualnego fine-grained PAT z Workspace Settings
  tuz przed zbudowaniem `CopilotClientOptions`. Runtime zawsze przekazuje
  `githubToken` jawnie i ustawia `useLoggedInUser=false`.
- `pl.mkn.tdw.aiplatform.copilot.runtime.options`
  Platformowy provider cache'owanego katalogu modeli Copilota i neutralne DTO.
  Pobiera pelny typed wynik `models.list`, zachowujac reasoning metadata oraz
  billing/capability potrzebne do dynamicznego rozpoznania context tier.
  `api.aioptions` jest waska fasada mapujaca pola potrzebne UI na kanoniczny
  endpoint `GET /api/analysis/ai/options` (z kompatybilnym aliasem
  `/analysis/ai/options`). Publiczny katalog zawiera tez kategorie modelu,
  mnoznik kosztu zapytania premium oraz informacje o obsludze obrazow.
- `pl.mkn.tdw.aiplatform.copilot.runtime.execution`
  Uruchamianie klienta Copilota, sesji, lifecycle logging oraz
  `CopilotExecutionResult` z trescia odpowiedzi i user-visible
  `AnalysisAiUsage`; session events SDK sa mapowane na neutralny
  `AnalysisAiActivityEvent`, bez wystawiania typow SDK do UI.
- `pl.mkn.tdw.aiplatform.copilot.tools.context`
  Budowanie hidden `ToolContext` i session-bound scope dla Spring tools jako
  neutralna mechanika platformy.
- `pl.mkn.tdw.aiplatform.copilot.tools`
  `CopilotToolInvocationHandler`, czyli neutralna granica wykonania Spring
  `ToolCallback`: policies, hidden context, eventy invocation, kontrolowany
  rejection i parsing wyniku dla SDK.
- `pl.mkn.tdw.aiplatform.copilot.tools.events`
  Wewnetrzne eventy tool invocation: `Started` oraz terminalny `Finished` z
  outcome `COMPLETED`, `REJECTED` albo `FAILED`.
- `pl.mkn.tdw.aiplatform.copilot.tools.policy`
  Neutralne kontrakty policy invocation, kontrolowany rejection oraz session
  validation.
- `pl.mkn.tdw.aiplatform.copilot.tools.policy.budget`
  Platformowa budget policy, state, registry, properties oraz neutralny
  kontrakt decyzji.
- `pl.mkn.tdw.aiplatform.copilot.tools.logging`
  Subskrypcja eventow invocation do operacyjnego logowania request/result.
- `pl.mkn.tdw.aiplatform.copilot.tools.description`
  Neutralny kontrakt customizacji opisow tools, wykonywany przez runtime
  factory bez wiedzy o semantyce konkretnego feature'a.
- `pl.mkn.tdw.aiplatform.copilot.tools.CopilotSdkToolFactory`
  Platformowa rejestracja Spring tools jako definicji Copilota.
- `pl.mkn.tdw.aiplatform.copilot.tools.evidence`
  Session-bound store publikujacy neutralne `AnalysisEvidenceSection` z wynikow
  tool invocation przez sink przekazany przez feature.
- `pl.mkn.tdw.features.incidentanalysis.ai.copilot.tools`
  Incident-specific subskrypcje eventow GitLab/Database tools i mapowanie
  wynikow do user-facing evidence.
- `pl.mkn.tdw.features.incidentanalysis.ai.copilot.tools.description`
  Incident-specific guidance doklejane do opisow GitLab/Database tools dla
  Copilota.
- `pl.mkn.tdw.integrations.elasticsearch`
  Properties, porty, adapter REST, modele logow oraz service search dla
  Elasticsearch/Kibana.
- `pl.mkn.tdw.api.elasticsearch`
  Shared/operator endpoint testowy `POST /api/elasticsearch/logs/search`
  delegujacy do integracji Elasticsearch.
- `pl.mkn.tdw.agenttools.elasticsearch.mcp`
  MCP tools Elastica delegujace do `integrations.elasticsearch`.
- `pl.mkn.tdw.integrations.database`
  Routing polaczen, metadata Oracle, readonly query execution i SQL guard DB
  capability.
- `pl.mkn.tdw.agenttools.database.mcp`
  Session-bound MCP tools diagnostyki danych delegujace do
  `pl.mkn.tdw.integrations.database`. Kontrakty
  request/result/scope i operatory DB mieszkaja przy integracji DB.
- `pl.mkn.tdw.integrations.dynatrace`
  Modele i adapter REST dla runtime signals Dynatrace
  (`entities`, `problems`, `metrics`).
- `pl.mkn.tdw.features.incidentanalysis.evidence.provider.dynatrace`
  Krok pipeline publikujacy runtime signals Dynatrace jako evidence.
- `pl.mkn.tdw.integrations.gitlab`
  Konfiguracja, porty, adapter REST oraz modele/search service GitLaba.
- `pl.mkn.tdw.api.gitlab`
  Shared/operator endpoint repository search GitLaba delegujacy do integracji.
- `pl.mkn.tdw.api.gitlab.source`
  Shared/operator endpointy source resolve GitLaba:
  `POST /api/gitlab/source/resolve` i wariant preview.
- `pl.mkn.tdw.api.database`
  Shared/operator endpointy testowe nad `integrations.database.DatabaseToolService`.
  Controller buduje manualny `DbCapabilityScope` z operatorskiego
  `environment` i deleguje do typed DB capability.
- `pl.mkn.tdw.api.operationalcontext`
  Shared/operator endpointy i view service dla katalogu operational context.
  Pakiet mapuje reusable `integrations.operationalcontext` na DTO dla UI
  `/operational-context`, bez importowania incident flow.
- `pl.mkn.tdw.features.incidentanalysis.evidence.provider.gitlabdeterministic`
  Deterministic mapowanie logs i deployment context na code evidence z GitLaba.
- `pl.mkn.tdw.agenttools.gitlab.mcp`
  MCP tools GitLaba delegujace do `integrations.gitlab`.
- `pl.mkn.tdw.agenttools.gitlab.frontend.mcp`
  Neutralne frontendowe MCP tools dla route branch slice i TypeScript symbol
  slice. Route tool przyjmuje screen `sliceRef`; TypeScript tool przyjmuje
  naturalna sciezke z typem albo dokladne wspolrzedne importu oraz opcjonalne
  `memberNames`. Repository/branch i allowlista targetow sa
  ukrytym scope'em sesji. Pelny Screen Reachability zasila initial artifacts i
  nie jest toolem.
- `pl.mkn.tdw.integrations.gitlab.service.source`
  Osobny use case rozwiazywania pliku po symbolu.
- `pl.mkn.tdw.api`
  Obsluga bledow API, wspolny kontrakt walidacji i shared/operator API dla
  endpointow FE niezaleznych od jednego feature'a, np. fasady nad platforma
  albo integracjami. Endpointy konkretnego use case'u zostaja przy
  `features.<feature>.api`.
- `pl.mkn.tdw.ui`
  Cienki routing Spring MVC dla route'ow Angulara, np. `/elastic`, `/gitlab`
  i `/operational-context`.
- Zamkniety root `pl.mkn.tdw.analysis`
  Produkcyjny i testowy root `analysis.*` jest zamkniety. Publiczne URL-e
  moga nadal zawierac slowo `analysis`, ale nowe klasy Javy trafiaja do
  aktualnych wlascicieli: `features`, `api`, `integrations`, `agenttools`,
  `aiplatform`, `shared`, `common` albo `ui`.
- `frontend/`
  Workspace Angular z komponentami, serwisami i konfiguracja buildu UI.
- `src/main/resources/static`
  Wygenerowany produkcyjny bundle Angulara serwowany przez Spring Boot.

## Aktualny model UI

UI jest product-facing workspace'em `Team Delivery Workspace`, a nie juz
nawigacja wokol nazwy repo albo jednego feature'a. Widoczny tytul workspace'u
pochodzi z `GET /api/ui/config`: jezeli `app.ui.title` nie jest ustawione, UI
pokazuje tylko `Team Delivery Workspace`; jezeli jest ustawione, property jest
glownym tytulem, a `Team Delivery Workspace` podtytulem.
Workspace Settings moze nadpisac `app.ui.title` lokalnie w `~/.tdw/settings`. Po
zapisie `GET /api/ui/config` zwraca juz efektywna wartosc z workspace'u.
Ten sam endpoint przekazuje wymagany platformowy `defaultBranch` dla ekranow
pracujacych ze zrodlem kodu. Jego source of truth pozostaje
`application.properties`, poza zakresem lokalnego Workspace Settings.

Shell Angulara ma:

- lewy sidebar jako glowna nawigacje,
- zwijany rail ikonowy o stalej szerokosci dla pracy na szerszym ekranie,
- kontekstowy topbar z breadcrumbem i tytulem aktualnego widoku,
- ikone info w topbarze dla skompresowanego `capabilityInfo` ekranow
  Workbench,
- jasny motyw oparty o tokeny CSS i przygotowany do przyszlych wariantow.

Znaczenie grup UI:

- `Analysis Features` - pionowe feature'y produktowe. `Incident Analysis` jest
  pierwszym dostepnym feature'em; Flow Explorer i Change Verification sa
  kolejnymi dostepnymi feature'ami, podobnie jak Config Drift Viewer i
  Behavior Change Assessment, Technical Change Assessment
  i client-only Delivery Trends oraz Release summary, a Data Diagnostics pozostaje
  placeholderem dla przyszlego feature'a.
- `Tool Workbench` - zaplecze operatorskie reusable capability. Elastic,
  GitLab, Jira, Confluence, Database i Operational Context sa
  analysis-independent i nie eksponuja incidentowego `analysisRunId`;
  DB/GitLab scope dla AI pozostaje feature-owned hidden `ToolContext`.
- `Platform` - overview, konfiguracja i podglad zasobow samego Team Delivery
  Workspace: workspace settings, editable AI Skills i informacyjny katalog
  AI Models. Ten ostatni czyta aktualne modele i stawki tokenowe z
  `api.aioptions`. Tabela pokazuje osobno kategorie modelu, tier `Default` lub
  `Long context` oraz ceny wejscia, cache i odpowiedzi; jednostka AI credits
  za 1 mln tokenow jest widoczna nad tabela. Tier dlugiego kontekstu pojawia
  sie tylko przy stawkach roznych od domyslnych. Brak danych cenowych jest
  jawny i odsyla do oficjalnego cennika GitHub Copilot.
  Personalizacja i autentykacja pozostaja disabled placeholders.

## Aktualny model runtime

- Elasticsearch dziala przez rzeczywisty adapter REST do Kibana proxy.
- Elastic log evidence provider ma dwa wejscia: REST search po `correlationId`
  albo wczesniej sparsowane wpisy z uploadu CSV. W obu przypadkach publikuje
  te sama sekcje `elasticsearch/logs`, zeby deployment context, Dynatrace,
  GitLab deterministic, operational context i AI prompt nie rozgalezialy sie po
  zrodle logow.
- Dynatrace dziala przez rzeczywisty adapter REST.
- Dynatrace nie jest wystawiany jako MCP tool dla AI.
- Dynatrace sluzy tylko do inicjalnego wzbogacenia promptu
  o runtime signals skorelowane z logami Elastica i deployment context.
- GitLab w runtime dziala przez rzeczywisty adapter REST.
- Deployment context jest osobnym krokiem evidence i jest reuse'owany przez
  Dynatrace, GitLab deterministic provider i warstwe orchestration.
- Dynatrace i GitLab deterministic startuja po deployment context z tego samego
  snapshotu `AnalysisContext`, ale ich wyniki sa nadal dolaczane do evidence w
  stalej kolejnosci pipeline.
- GitLab deterministic provider i GitLab MCP tools sa wydzielone do osobnych
  pakietow; MCP tools mieszkaja w `agenttools.gitlab.mcp` i reuse'uja ten sam
  adapter GitLaba.
- Frontendowe GitLab MCP tools mieszkaja w
  `agenttools.gitlab.frontend.mcp`, deleguja do neutralnego graph-first
  discovery i nie ujawniaja modelowi repository coordinates. Nie zwracaja
  ponownie pelnego Screen Reachability obecnego juz w initial promptcie;
  route branch slice obejmuje poddrzewo wybranego kontenera przez jeden
  session-bound safe ref.
- GitLab MCP tools potrafia nie tylko szukac kandydatow repo i flow contextu,
  ale tez znajdowac referencje/importy dla ugruntowanej klasy, zeby lepiej
  naprowadzac DB diagnostics.
- Database diagnostics sa osobna, opcjonalna capability AI-guided i nie sa
  evidence providerem.
- Operational context jest osobnym enrichment stepem nad juz zebranym evidence.
- Bazowy curated operational context jest ladowany przez osobny adapter, a nie
  bezposrednio przez sam provider enrichmentu.
- Operational context publikuje dla dopasowanego systemu jawny code search
  scope: repozytoria/projekty, role, priorytety, `reason` i `readFor`, zeby
  Copilot traktowal repo glowne oraz powiazane repozytoria pomocnicze jako
  wspolny scope kodu tego systemu. Konkretne klasy, endpointy i sciezki kodu
  sa odkrywane przez GitLab tools, nie utrzymywane w katalogu.
- Job flow reuse'uje orchestration warstwe `AnalysisOrchestrator`.
- Job flow moze przekazac do generycznego requestu AI opcjonalny wybor
  modelu i `reasoningEffort`; nie zmienia to evidence scope'u, branchy,
  srodowiska ani GitLab group.
- Follow-up chat jest kontynuacja zakonczonego joba, a nie nowym publicznym
  requestem analizy. Initial analysis tworzy sesje AI, a follow-up wznawia ja
  po zapisanym `copilotSessionId`, przekazuje jako prompt tylko tresc
  wiadomosci operatora oraz ponownie podpina session-bound tools w zakresie
  rozwiazanym przez pierwotna analize.
- Lista modeli i dostepnych `reasoningEffort` dla UI pochodzi z platformowego
  provider'a opcji Copilota przez backendowy shared/operator endpoint opcji AI.
  Frontend nie jest source of truth dla mozliwosci modeli.
- Runtime AI providerem jest GitHub Copilot SDK.
- Copilot CLI zapisuje duże wyniki narzędzi w katalogu `tool-outputs` pod
  `copilot-home`. Platforma udostępnia stronicowany odczyt i wybór wartości
  JSON przez `tool_output_read_chunk` we wszystkich sesjach Copilota.
  [Konfiguracja i granica dostępu](incident-analysis-runtime-flow.md#8-session-config-i-blokady-lokalne)
- Build przypina Java SDK 1.0.26 i wymaga Copilot CLI 1.0.57 lub nowszego.
  Schemat katalogu modeli obsluguje `adaptive_thinking=adaptive_only`
  wystawiane przez CLI 1.0.103.
  Po starcie klienta `status.get` dostarcza rzeczywista wersje CLI i protokolu;
  neutralne activity `platform.copilot_runtime` zachowuje je dla lifecycle i
  eksportow diagnostycznych, a starszy CLI jest odrzucany przed otwarciem sesji.
- Lifecycle procesu Copilot CLI jest wspolna odpowiedzialnoscia
  `aiplatform.copilot`. Na Windows runtime rozwiazuje CLI do bezwzglednego
  pliku `.exe` z working directory, `PATH` albo lokalnej instalacji WinGet, aby
  SDK kontrolowalo rzeczywisty proces zamiast shell wrappera,
  a kazdy klient konczy ograniczonym czasowo `stop()` z fallbackiem
  `forceStop()`, rowniez po bledzie startu.
- Elasticsearch tools dla Copilota sa wystawiane tylko wtedy, gdy efektywna
  konfiguracja Elasticsearch/Kibana jest kompletna. Brak tej konfiguracji
  blokuje tools `elastic_*` w initial analysis i follow-up chat niezaleznie od
  coverage gaps.
- Zuzycie tokenow jest zbierane z eventow sesji Copilota i wystawiane do UI
  jako generyczne `shared.ai.AnalysisAiUsage`, bez typow SDK w kontrakcie
  frontendu.
  Runtime agreguje per-call `copilotUsage.totalNanoAiu` z eventow
  `assistant.usage` i przelicza je na kredyty (`1e9` nano AIU = 1 kredyt).
  Brak danych chocby jednego wywolania oznacza nieznana kwote kredytow.
  Wspolny aside pokazuje ekwiwalent przy zalozeniu 100 kredytow = 1 USD;
  obie kwoty sa wyswietlane z dwoma miejscami po przecinku. Runtime przenosi
  tez opcjonalne cache read/write oraz reasoning. Brak metryki w dowolnym
  wywolaniu daje jawny brak danych w agregacie. Reasoning jest czescia output;
  suma tokenow to input + output. Aplikacja nie utrzymuje cennika modeli.
- Diagnostyka Copilot CLI domyślnie zapisuje pełną treść udostępnioną przez
  CLI w `tdw-data/telemetry/<sessionId>.jsonl`. Operator może wybrać
  wysyłkę OTLP/HTTP do Agent Scanner. TDW loguje ustawienia przy starcie.
- Aktywnosc sesji Copilota jest productized i widoczna w job state jako
  generyczne `shared.ai.AnalysisAiActivityEvent`: turny, komunikaty,
  wywolania tooli, snapshoty context tokens/messages i usage eventy. Frontend
  merge'uje te eventy z `toolEvidenceSections` w jeden timeline analizy.
  Udane wywolanie wbudowanego toola `skill` zapisuje w activity tresc
  zaladowanego skilla (z limitem rozmiaru), a wspolny timeline renderuje ja
  jako Markdown nad surowym payloadem. Gdy osobna tresc skilla nie jest
  dostepna, renderer korzysta ze strukturalnego `resultDetailedContent`.
- Wszystkie skille Copilota sa pakowane jako immutable seed. Przy starcie
  loader dopisuje tylko brakujace pliki do persistent effective katalogu
  `${analysis.ai.copilot.copilot-home}/skills`, domyslnie
  `tdw-data/copilot/skills`, bez nadpisywania istniejacej tresci. Domyslnie
  nowa i wznawiana sesja dostaje ten sam root; feature bez runtime skilli moze
  jawnie wylaczyc root i built-in `skill`, zachowujac inne allowlistowane tools.
  Feature korzystajacy ze skilli wskazuje workflow w prompcie.
  Loader utrzymuje immutable snapshot metadata i Markdown, oblicza
  `DEFAULT/CUSTOM` oraz atomowo publikuje zapis lub restore jednego skilla.
- Frontend Angular jest buildowany w tym samym repo i serwowany z tego samego
  JAR-a jako statyczne zasoby.

## Najwazniejszy przeplyw

```mermaid
flowchart LR
    A["GET /"] --> HOME["Workspace overview landing"]
    HOME --> IA["GET /incident-analysis"]
    IA --> B["Angular bundle from static resources"]
    B --> U["GET /analysis/ai/options"]
    B --> IO["GET /api/analysis/jobs/input-options"]
    B --> C["POST /api/analysis/jobs\nsource=ELASTICSEARCH|CSV_UPLOAD"]
    C --> D["AnalysisJobFacade"]
    D --> LOGINPUT["Resolve log input\nElastic REST or CSV import"]
    LOGINPUT --> E["Background analysis task"]
    E --> F["AnalysisOrchestrator"]
    F --> G["AnalysisEvidenceCollector"]
    G --> H["Elastic log evidence provider\nREST or uploaded CSV"]
    G --> I["Deployment context evidence provider"]
    G --> J["Dynatrace evidence provider"]
    G --> K["GitLab deterministic evidence provider"]
    G --> OPCTX["Operational context evidence provider"]
    OPCTX --> M["AnalysisContext"]
    F --> N["InitialAnalysisProvider"]
    N --> O["Copilot SDK"]
    O --> P["Elastic tools\noptional and config-gated"]
    O --> R["GitLab tools (optional during session)"]
    O --> Q["Database tools (optional during session)"]
    N --> S["AnalysisResultResponse"]
    B --> T["GET /api/analysis/jobs/{analysisId}"]
    T --> D
    B --> U2["POST /api/analysis/jobs/{analysisId}/chat/messages"]
    U2 --> D
    D --> V["Background follow-up chat task"]
    V --> W["AnalysisAiChatProvider"]
    W --> O
```

## Dodatkowy use case Elasticsearch log search

To jest osobny, pomocniczy flow diagnostyczno-testowy:

1. klient podaje tylko `correlationId`,
2. serwis bierze `analysis.elasticsearch.base-url`,
   `analysis.elasticsearch.kibana-space-id`,
   `analysis.elasticsearch.index-pattern`,
   `analysis.elasticsearch.authorization-header` i limity odpowiedzi z
   `application.properties`,
3. lokalny adapter REST zawsze ignoruje bledy certyfikatu i hosta tylko dla tej
   integracji,
4. serwis wywoluje Kibana console proxy przez `POST .../api/console/proxy`,
5. adapter mapuje `_source.fields`, `kubernetes` i `container` do typowanego
   modelu logu,
6. MCP tool i endpoint przyjmuja tylko `correlationId`, a adapter sam dobiera
   odpowiedni rozmiar i limity z konfiguracji,
7. endpoint zwraca wpisy, metadata i komunikat `OK` albo czytelny blad.

Ten helper nie jest wymagany dla uploadu CSV. Upload CSV jest alternatywnym
wejsciem do incident analysis i po walidacji zasila ten sam model logow, z
ktorego korzysta `elasticsearch/logs`.

## Dodatkowy use case GitLab source resolve

To jest osobny, pomocniczy flow:

1. klient podaje `gitlabBaseUrl`, `groupPath`, `projectPath`, `ref`, `symbol`,
2. serwis pobiera drzewo repozytorium z GitLaba,
3. w granicach jednego requestu cache'uje to drzewo dla tego samego
   `gitlabBaseUrl/project/ref`,
4. ranking wybiera najlepszy plik,
5. serwis pobiera raw content,
6. endpoint zwraca kandydatow i tresc pliku.

Ten endpoint nie jest centralnym krokiem job flow analizy, ale ten sam serwis
jest reuse'owany przez GitLab deterministic provider.

## Dodatkowy use case GitLab repository search

To jest osobny, pomocniczy flow do recznego testowania mapowania repozytorium:

1. klient podaje `projectHints`, opcjonalnie `branch`, `operationNames` i
   `keywords`,
2. serwis bierze `analysis.gitlab.group` z konfiguracji,
3. adapter wyszukuje projekty w tej grupie i podgrupach po znormalizowanych
   hintach, np. `crm-service -> crm_service`,
4. jesli request zawiera `operationNames` albo `keywords`, adapter dodatkowo
   szuka kandydatow plikow,
5. endpoint zwraca rozwiazane repozytoria i opcjonalnie kandydatow plikow.

Ten endpoint nie jest czescia glownego job flow analizy, ale pomaga recznie
zweryfikowac te sama logike mapowania, z ktorej korzysta deterministic
provider i AI-guided exploration przez tools.

## Dodatkowy use case GitLab endpoint discovery

To jest osobny, pomocniczy flow do recznego testowania listowania endpointow
REST udostepnianych przez konkretne repozytorium:

1. klient podaje `group`, `projectName`, `branch` oraz opcjonalne filtry
   `endpointPathPrefix`, `httpMethod` i `maxScannedFiles`,
2. backend deleguje do `integrations.gitlab.service.GitLabRepositoryEndpointService`,
3. serwis wyszukuje sygnaly kontrolerow i mappingow Springa; przy braku
   trafien reuse'uje wspolne repository tree/cache i ranking produkcyjnych
   plikow, uwzgledniajac tez nazwy kontrolerow z sufiksem implementacyjnym,
4. JavaParser rozpoznaje deklaracje klas i metod, pomijajac komentarze,
   wywolania i zagniezdzone typy pomocnicze. Skaner odczytuje lokalne
   interfejsy oraz klasy bazowe kontrolera, laczy mappingi i dokumentacje
   kontraktu z rzeczywistym handlerem oraz zachowuje referencje do obu
   zrodel. Mapping implementacji ma pierwszenstwo, ale nie usuwa
   dokumentacji kontraktu. Sam interfejs nie jest osobnym endpointem.
   Odczyt respektuje `pathPrefixes`, 64 lookupy typow i osiem poziomow
   dziedziczenia. OpenAPI YAML moze uzupelniac kontrakt generowanego API,
   ale nie zastepuje znanego lokalnego interfejsu o tej samej prostej nazwie,
5. endpoint zwraca liste endpointow, klasy/metody handlerow, pliki, linie,
   request/response types, confidence, limitations i suggested next reads.

`scannedFileCount` liczy glowne pliki kandydatow ograniczone przez
`maxScannedFiles`; dodatkowe pliki lokalnej hierarchii maja osobny limit
lookupow. Rozpoznawanie pozostaje best-effort: brak lub niejednoznacznosc
zrodla, nierozstrzygnieta sygnatura, blad parsowania i wyczerpanie limitu sa
jawnymi ograniczeniami widocznosci, nie dowodem braku endpointu. To nie jest
runtime introspection Springa ani odczyt binarnych zaleznosci poza repozytorium.

Ten endpoint nie jest czescia glownego job flow analizy. Sluzy operatorowi do
manualnej weryfikacji tej samej capability, ktora jest wystawiona AI jako
`gitlab_list_repository_endpoints`.

## Dodatkowy use case Database workbench console

To jest osobny, pomocniczy flow diagnostyczno-testowy:

1. klient podaje operatorski `environment` jako neutralny scope integracji,
2. endpoint `/api/database/*` buduje techniczny scope workbench bez
   przyjmowania `correlationId`, `analysisRunId` ani incident/session scope'u,
3. request operacji jest przekazywany bezposrednio do `DatabaseToolService`,
4. integracja DB nadal egzekwuje configured environment, allowliste schematow,
   typed filters, masking/limiting i blokade raw SQL,
5. frontend `/database` pokazuje payload requestu, status HTTP i odpowiedz JSON.

Ten endpoint jest analysis-independent i nie zmienia glownego job flow analizy.
Incidentowy scope DB dla AI pozostaje feature-owned i jest przekazywany przez
hidden `ToolContext`, nie przez Workbench API.

Layout Workbench jest celowo dwustrefowy: lewy panel zawiera wspolny scope i
liste elementow do testu, a glowna przestrzen pokazuje formularz wybranego
elementu oraz wynik pod formularzem dopiero po wykonaniu requestu. Nie uzywamy
stalego trzykolumnowego ukladu dla response, bo wyniki JSON potrafia byc
szerokie i zlozone. `Request preview` jest zwijalny i po otrzymaniu odpowiedzi
domyslnie mniej dominujacy niz `JSON response`.

## Dodatkowy use case Operational Context workbench

To jest operator-facing flow utrzymaniowy w `Tool Workbench` dla reusable
katalogu systemow:

1. frontend route `/operational-context` pobiera dane z
   `/api/operational-context/*`,
2. backendowa fasada w `api.operationalcontext` deleguje do
   `integrations.operationalcontext`,
3. UI pobiera metadane gotowosci maintenance lokalnej kopii,
4. UI pokazuje summary, signal resolver, listy encji, validation findings,
   open questions, szczegoly encji i `Asysta AI` oraz utrzymuje dziewiec typow
   YAML przez editor drawer i delete impact,
5. ten sam captured snapshot katalogu jest reuse'owany przez incident evidence provider,
   `opctx_*` tools, GitLab repository discovery i przyszle feature'y.

To nie jest osobny krok incident job flow. To shared/operator powierzchnia do
utrzymania jakosci katalogu, ktory ma byc reusable poza analiza incydentow.

UI `/operational-context` pokazuje kompaktowy status katalogu, zakladki
katalogowe, Signal Resolver, listy encji, inbox `Validation`, inbox
`Open Questions` oraz prawy detail drawer. Drawer ma stale akcje `Copy`,
`Open raw` i `Close`; dla wspieranych typow dodaje `Edit` i `Delete`, a Add jest
dostepne tylko na ich zakladkach. Szczegoly encji i raw preview nie
powinny byc modalem blokujacym prace. Dialog delete jest blokujacy, pokazuje
inbound references i nie oferuje cascade.

Asysta ma wejscie przy pustym katalogu, z detail writable encji oraz z
jednoznacznego findingu Validation lub Open Question. Operator opisuje zadanie,
opcjonalnie wybiera jeden projekt GitLab/ref, przeglada zrodla, ograniczenia i
diff pol, po czym przyjmuje albo pomija propozycje w kolejnosci. Reczna
korekta jest dostepna w edytorze encji z domyslnie uproszczonym formularzem.
Po przyjeciu propozycji katalog i inboxy sa odswiezane. Warunkowy zapis
odmawia nieaktualnej wartosci wybranego pola i nie zapisuje czesciowego YAML.

`src/main/resources/operational-context` jest bundled, immutable seedem.
Pierwszy start kopiuje go do `tdw-data/operational-context`; wszystkie kolejne
odczyty i mutacje korzystaja tylko z tej lokalnej kopii. Store nie ma trybow,
rewizji, manifestow, historii ani rollbacku. Zapis podmienia atomowo jeden
zmieniany dokument po walidacji domenowej.


## Mapa nawigacyjna Operational Context

Jednostronnie utrzymywane fakty sa projektowane przez
`OperationalContextNavigationPort` na incoming/outgoing i ograniczone sciezki
posrednie. `opctx_get_entity.navigation` oraz operator detail prowadza do
konkretnych encji z uzasadnieniem i source refs. `include=[navigation]`
pozwala AI doczytac cala lokalna mape. Search, incident matching, Config Drift
DEEP i code-search read model reuse'uja projekcje; maintenance zachowuje
osobny kanoniczny payload bez reverse/derived edges. Nawigacja nie nadaje
ownershipu i nie rozszerza uprawnien do repozytoriow.

AI detail ma profile domyslne zalezne od dziewieciu typow encji i wspolny
resolver `OperationalContextCodeSearchPort`. Wybrany code scope domyslnie
zachowuje pelne granice repozytoriow (`searchMode/pathPrefixes`), inne typy
pokazuja indeks scope'ow. Jawny `include` zwraca tylko wybrane sekcje,
w calosci. `navigation` grupuje cele i role, a `navigationDetails` pozwala
odczytac wszystkie oryginalne sciezki i provenance. Puste sekcje i powtorzone
neighbor reads nie sa serializowane.
