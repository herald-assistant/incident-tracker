# Codex Continuation Guide

## Cel

Ten dokument jest krotka mapa wznowienia pracy w nowej sesji Codexa. Nie
powtarza pelnego runtime, decyzji ani backlogu. Wskazuje, gdzie znajduje sie
kanoniczny opis i kod.

## Kolejnosc startowa

1. Przeczytaj root `AGENTS.md`.
2. Przeczytaj `docs/AGENTS.md`.
3. Przeczytaj `product-direction.md`, `system-overview.md`,
   `key-decisions.md` i `package-dependencies.md`.
4. Dla Incident Analysis przeczytaj `incident-analysis-runtime-flow.md`.
5. Dla Change Verification przeczytaj
   `change-verification-runtime-flow.md`.
6. Dla Operational Context przeczytaj
   `operational-context-model-tools-and-usage.md`.
7. Dla nowego feature'a albo zmiany L1-L3 przeczytaj
   `analysis-feature-delivery-playbook.md`.
8. Odszukaj odpowiadajacy dokument w `../needs/` i zatwierdzony plan w
   `../plans/`, jesli zmiana ma aktywny albo wymagany zakres wykonawczy.
9. Przeczytaj lokalne `AGENTS.md` dla wszystkich dotykanych katalogow.
10. Dla frontendu przeczytaj [standard UI](frontend-ui-standards.md), zanim
    dodasz lub zmienisz kontrolki, style albo prezentacje preferencji AI.

Brak planu nie jest zgoda na wyprowadzenie rozwiazania bezposrednio z business
need. Zasady tworzenia i zatwierdzania planow sa w `../AGENTS.md`.

## Kanoniczne dokumenty

- `product-direction.md`
  oferta produktu, rodziny feature'ow i model rozszerzalnosci.
- [frontend-ui-standards.md](frontend-ui-standards.md)
  obowiazujacy standard wizualny, wspolne kontrolki, para model/reasoning,
  wymiary, focus, dostepnosc i podzial odpowiedzialnosci z ekranem.
- `system-overview.md`
  high-level stan aplikacji, publiczne wejscia oraz mapa ownership.
- `key-decisions.md`
  trwale decyzje i konsekwencje.
- `incident-analysis-runtime-flow.md`
  szczegolowy runtime pierwszego feature'a referencyjnego.
- `change-verification-runtime-flow.md`
  source discovery, rule-ledger contract, prompt/runtime, report, import/export
  i UI Change Verification.
- `release-summary-runtime-flow.md`
  porównanie Liquibase między przypiętymi refami, pełne encje katalogu,
  historia od startu, osobny podgląd zmian per plik i promptu przed AI,
  report-first AI oraz trzykolumnowy raport per tabela z meta i appendixem.
  Opisuje też pojedynczy nagłówek wyniku, nawigację, interpretację pokrycia,
  kontynuację i eksport V1. Kod jest w
  `features.releasesummary` oraz `frontend/src/app/features/release-summary`.
- [system-assistant-runtime-flow.md](system-assistant-runtime-flow.md)
  konfigurowalny chat operacyjny, dynamiczny katalog OpenAPI/MCP, bieżące skille,
  jedna sesja SDK na rozmowę, trwała historia i jej kontynuacja w Browser Tools.
  Konfigurację i pracę z chatem
  opisuje [instrukcja obsługi](../system-assistant.md).
- `package-dependencies.md`
  dozwolony graf zaleznosci backendu i frontendu.
- `operational-context-model-tools-and-usage.md`
  model katalogu, API, tools, maintenance i zasady uzycia.
- `analysis-feature-delivery-playbook.md`
  procedure bezpiecznego dostarczania i rozwoju feature'ow.
- `../needs/`
  aktywne albo potrzebne dla kolejnego inkrementu opisy problemu, wartosci,
  success criteria i ograniczen.
- `../plans/`
  zatwierdzane propozycje wykonania oraz checklisty aktywnego backlogu; nie
  jest to archiwum zakonczonych prac.

Gdy kod i dokumentacja sa rozbiezne, nie wybieraj automatycznie nowszego
timestampu. Ustal ownership kontraktu, sprawdz testy oraz runtime i zastosuj
priorytet zrodel opisany w playbooku. Niezdecydowany target pozostaje planem;
zatwierdzony invariant trafia do architektury.

## Mapa backendu

### Feature'y

- `src/main/java/pl/mkn/tdw/features/incidentanalysis`
  Incident Analysis: job, evidence, flow, AI contracts i Copilot preparation.
- `src/main/java/pl/mkn/tdw/features/flowexplorer`
  Flow Explorer: discovery, run, wynik i feature-owned AI behavior.
- `src/main/java/pl/mkn/tdw/features/changeverification`
  Change Verification: source discovery, rule-first wynik, deterministyczna
  decyzja, feature-owned Copilot runtime i import/export v6/v5. Szczegoly sa w
  `docs/architecture/change-verification-runtime-flow.md`.
- `src/main/java/pl/mkn/tdw/features/configdriftviewer`
  Config Drift Viewer: deterministic diff i oddzielona interpretacja DEEP.
- `src/main/java/pl/mkn/tdw/features/deliverycomplexityassessment`
  Behavior Change Assessment: Jira discovery, Delivery Units, bounded
  evidence, Copilot scoring, partial runs i aggregate.
- `src/main/java/pl/mkn/tdw/features/deliveryscopecomplexity`
  Technical Change Assessment: niezalezny assessment score x scope `0-200`,
  wlasny lifecycle runu i kontrakt bez zaleznosci do sibling assessmentu.
- `src/main/java/pl/mkn/tdw/features/uiexplorer`
  UI Explorer: katalog ekranow bez ujawniania repository scope, selected-screen
  reachability z effective route chain, iteracyjnym BFS komponentow i
  deduplikowanymi zaleznosciami, AI preparation/runtime z obowiazkowym,
  goal-driven targeted researchem bez feature'owego limitu liczby wywolan dla
  brakujacych zrodel in-scope, report-first wynikiem zapisywanym przez
  platformowe report tools bez parsowania finalnej odpowiedzi, job,
  business-first report bez osobnego appendixu zaleznosci, follow-up
  chat na wybranym branchu, wznowienie z historii po restarcie oraz
  import/export v1.
- `src/main/java/pl/mkn/tdw/features/uxinspector`
  UX Inspector: strict capture v1 zapisany jednym POST w pamieci przed startem,
  odczyt GET po ID, deterministic target resolution i source binding, focused
  Copilot prompt, opcjonalny skill store-grounding, session-bound `uxi_*` target tools,
  prywatny snapshot HTTP i neutralne `run_http_history_*` tools z JSON Pointer/chunkami,
  czteropoziomowa mape nazw sciezek i neutralne GitLab
  navigation/search/read tools dla projektów w głównej grupie i podgrupach,
  jednosekcyjny report, job/history oraz import/export v1. Runtime opisuje
  `docs/architecture/ux-inspector-runtime-flow.md`.

Feature'y sa rodzenstwem. Nie importuja siebie wzajemnie.

### Reusable platform i capability

- `src/main/java/pl/mkn/tdw/aiplatform`
  neutralny runtime AI, sesje, tools invocation, policies, budgets i usage.
  `copilot/runtime/context` posiada wspolna polityke `long_context`; feature nie
  moze kopiowac progow ani metadanych modeli do swojego kodu.
- `src/main/java/pl/mkn/tdw/agenttools`
  neutralne capability tools oraz MCP exposure nad integracjami, w tym
  frontendowy route slice oparty o bezpieczny screen `sliceRef` oraz TypeScript
  symbol slice adresowany naturalnym plikiem/typem albo importem. Hidden scope
  ogranicza repository, revision i targety. Screen Reachability pozostaje
  initial preparation, nie duzym MCP result.
- `src/main/java/pl/mkn/tdw/integrations`
  adaptery do zewnetrznych systemow.
- `src/main/java/pl/mkn/tdw/integrations/gitlab/service/frontend`
  neutralne graph-first rozpoznanie Angular/Nx od `provideRouter(...)`,
  resolver selected route/view subtree, jawne `ROUTED_CHILD`, pelne template'y,
  iteracyjny BFS komponentow oraz
  route/symbol slices z deduplikowanymi funkcjonalnymi zaleznosciami; bez
  repository inventory, pelnego snapshotu plikow i zaleznosci od UI Explorer.
- `src/main/java/pl/mkn/tdw/frontendcatalog`
  neutralny katalog zarejestrowanych frontendow oraz widokow z cache per
  repository scope/ref i jawnym refresh, konsumowany przez UX Inspector i
  mapowany przez adaptery UI Explorera.
- `src/main/java/pl/mkn/tdw/api`
  shared/operator API niezalezne od jednego feature'a.
- `src/main/java/pl/mkn/tdw/shared`
  male neutralne kontrakty evidence, AI i run UI.
- `src/main/java/pl/mkn/tdw/common`
  male helpery techniczne.
- `src/main/java/pl/mkn/tdw/localworkspace`
  neutralny lokalny zapis ustawien, token references i kopert runow.

Zawsze potwierdz kierunek importu w `package-dependencies.md` i
`PackageDependencyGuardTest`.

## Mapa frontendu

- `frontend/src/app/core`
  neutralne modele, API services, auth i shared state.
- `frontend/src/app/components`
  reusable komponenty workflow operatora.
- `frontend/src/app/components/{form-field,choice-select,text-field,ai-execution-controls}`
  wspolne formularze i preferencje AI; feature przekazuje dane i handler wyboru.
- `frontend/src/styles.scss` oraz `frontend/src/styles/_form-controls.scss`
  tokeny wizualne i wspolne mixiny kontrolek; zmieniaj je zamiast kopiowac CSS.
- `frontend/src/app/features`
  strony i prezentacja specyficzna dla feature'ow.
- `frontend/public/browser-tools`
  loader, protocol v1 i efemeryczny runtime UX Inspectora, UI Explorera
  oraz opcjonalnego System Assistant na badanej stronie. Bookmarklet jest
  dostępny w UX Inspectorze i System Assistant. UX Inspector ma
  wybor zakresu danych i wysyla jeden POST capture przez fetch do TDW.
  UI Explorer otwiera widok bez selekcji elementu, zachowujac handshake
  page-context przez postMessage. System Assistant osadza listę historii
  i chat w iframe TDW. Wiadomości z ramki używają pełnego adresu bieżącej strony
  nadrzędnej i aktualnej konfiguracji. Transfery między stroną a TDW nie korzystają ze storage.
- shell i routing aplikacji
  composition root nawigacji oraz rejestracji feature'ow.

Nowy ekran reuse'uje `core` i `components`, ale nie importuje modelu albo
komponentu innego feature'a tylko dlatego, ze wyglada podobnie.

## Runtime resources

- `src/main/resources/copilot/skills`
  immutable seed skilli pakowanych do runtime. Przy starcie platforma dopisuje
  tylko brakujace pliki pod `${analysis.ai.copilot.copilot-home}/skills`,
  domyslnie `tdw-data/copilot/skills`, bez nadpisywania effective tresci.
  Procedury pozostaja po polsku. `api.aiskills` udostepnia katalog, walidowany
  zapis i restore pojedynczego `SKILL.md`; UI nie przekazuje sciezek storage
  ani nie mutuje packaged seeda. Nie dodawaj selekcji skilli per feature/run.
- `src/main/resources/operational-context`
  katalog systemow, procesow, bounded contexts, repozytoriow i handoffow.
- `src/main/resources/static`
  wygenerowany bundle frontendu; nie edytuj go recznie.

## Procedura kontynuacji zmiany

1. Sprawdz worktree i zachowaj cudze zmiany.
2. Nazwij potrzebe oraz ownership zmiany.
3. Sklasyfikuj zmiane L0-L3 wedlug playbooka.
4. Dla L1-L3 wykonaj baseline, conformance delta i liste konsumentow.
5. Sprawdz istniejacy dokument potrzeby i plan, jezeli dotycza zmiany.
6. Jezeli plan jest wymagany, ale go brakuje albo zakres sie zmienil,
   zaktualizuj `../plans/` zgodnie z `../AGENTS.md` i uzyskaj zatwierdzenie.
7. Implementuj tylko zatwierdzone kroki, reuse-first.
8. Po kazdym kroku wykonaj przypisana weryfikacje i oznacz `[x]` dopiero po
   spelnieniu kryterium akceptacji.
9. Po zakonczeniu zaktualizuj wynikowy stan w dokumentach architektonicznych.
10. Usun zakonczony plan, gdy nie ma juz roli operacyjnej; historie zachowuje
    Git.

Do pierwszego wdrozenia domyslnie nie zachowuj kompatybilnosci wstecznej.
Przy zmianie granicy usun jej stare implementacje i lokalne dane poprzednich
formatow, utrzymujac jeden biezacy kontrakt V1. Wyjatek wymaga jawnego zadania
uzytkownika. Szczegoly i bramki sa w root `AGENTS.md` oraz playbooku.

## Szczegolna ostroznosc przy Copilot SDK

Gdy Java SDK, bytecode albo lokalny artefakt nie wyjasnia semantyki opcji,
sprawdz upstream `github/copilot-sdk`, zwlaszcza `nodejs/README.md` oraz
schemat/protokol `@github/copilot`. Nie zgaduj defaultow, limitow,
`infiniteSessions`, workspace sesji ani zachowania skill directories.

`analysis.ai.copilot.working-directory` domyslnie wskazuje
`${user.home}/.tdw/copilot-workspace` poza checkoutem aplikacji, aby Copilot
CLI nie ladowal root `AGENTS.md` TDW przy starcie sesji. Wspolne CWD trafia do
klienta oraz create/resume. `skill-resource-project-directory=${user.dir}`
sluzy tylko deweloperskiemu fallbackowi odczytu `src/main/resources/copilot/skills`;
nie jest katalogiem roboczym CLI. Nadpisanie CWD sciezka w repo przywraca
automatyczne ladowanie instrukcji projektu. Po zmianie CWD uruchom aplikacje
ponownie i sprawdz instrukcje w telemetrii nowej sesji.

Diagnostykę wszystkich feature’ów konfiguruje `analysis.ai.copilot.telemetry`.
Domyślny eksporter CLI zapisuje plik JSONL z treścią dla każdej sesji SDK.
Można przełączyć go na OTLP/HTTP do Agent Scanner. Ustawienia, odczyt i rollback
opisuje [diagnostyka Copilot SDK](../copilot-sdk-otlp-agent-scanner.md).

`SessionConfig.skillDirectories` i `ResumeSessionConfig.skillDirectories`
domyslnie otrzymuja dokladnie jeden wspolny root `${copilot-home}/skills`
zawierajacy wszystkie podkatalogi skilli z `SKILL.md`. Feature nie przekazuje
katalogow ani podzbioru nazw skilli. Moze jawnie ustawic
`skillsEnabled=false`, gdy kompletna procedura znajduje sie w prompcie; inne
allowlistowane tools pozostaja wtedy dostepne. Runtime przekazuje do
`MessageOptions` tylko wykonany prompt. Zmiana delivery mode, session
semantics, allowlisty albo hidden scope jest zmiana architektoniczna i wymaga
planu, testow oraz rollbacku.

Oba assessmenty wywoluja `CopilotInitialContextModelSelector` po zbudowaniu
pelnego promptu, przed prepare/create session. Pary default/long-context
model i effort sa w properties feature'a; API/UI przyjmuje tylko projekt i
daty. Decyzja jest zapisywana per-unit w activity, historii i eksporcie V1.
Nie przenos limitow modeli do feature'a ani nie zmieniaj promptow/skilli
przy zmianie doboru modelu. Pozostali konsumenci nie korzystaja z tego
opcjonalnego preflightu.

`aiplatform.copilot.runtime.context` jest jedynym wlascicielem automatycznego wyboru
`long_context`. Rozmiary okien i wsparcie tieru pochodza z cache'owanego typed
RPC `models.list`; `analysis.ai.copilot.context-tier` zawiera tylko progi,
estymator, rezerwe i przelacznik. Preflight `AUTO` obejmuje prompt, opcjonalne
durable system instructions, definicje tools i rezerwe; prog wynosi 70%
zwyklego okna modelu. UI Explorer uzywa `AUTO`. Feature, ktory wymaga
rozszerzonego okna od pierwszej wiadomosci, moze zadeklarowac
`LONG_CONTEXT_REQUIRED`; platforma ustawia wtedy tier w configach create/resume
i potwierdza efektywny stan przez `session.model.getCurrent` przed pierwszym
`sendAndWait`. `session.usage_info` steruje jednym bezpiecznym runtime upgradem
przed kompaktowaniem: `abort`, zamkniecie uchwytu, resume tego samego
`sessionId` z `long_context` i waskie
`session.options.update(contextTier=long_context)` przed `model.getCurrent`.
Initial prompt nie moze byc wyslany ponownie; resume dostaje tylko neutralna
instrukcje kontynuacji, a rejestracje report,
tool evidence i tool budget pozostaja aktywne przez oba uchwyty. Nie przywracaj
wariantu opartego o `CopilotSession.setModel`: dotyczy on nastepnej wiadomosci,
a trzeci `String` jest `reasoningSummary`, nie context tier. Durable
instructions należą do feature'a. Platforma łączy je ze wspólnymi zasadami i wskazówką
czytnika wyników. Domyślnym trybem jest `SystemMessageMode.REPLACE`. System Assistant
wybiera `CUSTOMIZE` z natywną sekcją narzędzi i własną regułą równoległych wywołań.
Create, resume i preflight używają tej samej konfiguracji wiadomości systemowej.
Duże artefakty źródłowe umieszczaj w zwykłym prompcie. Nie dodawaj
list identyfikatorow modeli ani logiki po nazwie modelu. W razie regresji wylacz
wybor tieru przez `analysis.ai.copilot.context-tier.enabled=false`; aby razem z
nim przywrocic progi SDK, ustaw infinite sessions na background 80% i buffer
95%.

`CopilotSessionConfigFactory` musi przekazywac identyczny
`InfiniteSessionConfig` do create i resume: background compaction 95% oraz
`bufferExhaustionThreshold` 98%. Platformowy runtime upgrade pozostaje na 90%.
Walidacja konfiguracji wymusza scisla kolejnosc tych trzech progow; nie
pozostawiaj `infiniteSessions` jako `null`, bo wtedy CLI moze zastosowac
domyslne background compaction przed platformowym upgradem.

Packaged resources sa immutable seedem tego katalogu. Startup dopisuje tylko
brakujace pliki effective, a zapis i restore z `Platform / AI Skills` atomowo
podmieniaja pojedynczy `SKILL.md`. Stan `DEFAULT/CUSTOM` opisuje zgodnosc z
aktualnym packaged seedem; aktywny turn moze nadal miec poprzednio zaladowana
tresc i nie podlega hot reloadowi.

Ekran `frontend/src/app/features/ai-skills` korzysta z
`GET /api/ai/skills`, `GET/PUT /api/ai/skills/{skillName}` oraz endpointu
`POST .../restore-default`. Pomocnicze etykiety
workflow/responsibility sa frontendowa projekcja UX z fallbackiem `Other` /
`Guidance`; nie moga stac sie kontraktem wyboru skilli dla feature'a.

## Weryfikacja

Dobierz zakres do zmiany, zaczynajac od testow celowanych. Pelne komendy:

- `mvn -q clean test`
- `npm --prefix frontend test -- --watch=false`
- `npm --prefix frontend run build`
- `mvn -q -DskipTests package`

Po zmianie dokumentacji sprawdz wszystkie referencje, brak starych nazw i
`git diff --check`.
