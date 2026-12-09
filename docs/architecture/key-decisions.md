# Key Decisions

## System Assistant: konfigurowalny chat operacyjny

System Assistant jest konfigurowalnym feature'em chat-first, bez
initial analizy i `AnalysisReport`. Pierwsza tura tworzy sesję SDK. Następne wznawiają ją z tym samym ID, aktualnymi narzędziami i instrukcją profilu w system message i natywnym providerem skilli przypisanych do profilu. Historię modelu utrzymuje SDK. Nie zmienia to report-first ani continuation innych analiz.
Skille robocze i YAML-e mają jeden aktualny stan, bez archiwum i rewizji.
Docelowy host HTTP(S) pochodzi z kontraktu operatora, bez ograniczenia do
loopback i fikcyjnych systemów. Source auth używa neutralnej capability integrations.httpauth: Basic, Bearer,
OAuth2, OIDC i SCRIPT. Profile Auth są w lokalnym szyfrowanym pliku `store` i
mają przypisania per API w profilu asystenta; No Auth jest domyślne. Workflow zatwierdzania
pozostaje odrębnym zakresem. Wykonawca API nie podąża za redirectami ani nie
ponawia POST/PUT/PATCH/DELETE. Przed przyjęciem tury sprawdzamy/odnawiamy wymagane OIDC;
409 AUTH_LOGIN_REQUIRED uruchamia w FE login i przekierowanie przeglądarki.
Powrót do konkretnego chatu/profilu i returnPath jest związany z jednorazowym
state i browser binding. Dozwolone są wyłącznie /system-assistant i
/system-assistant/chat. Cookie ma SameSite=None; Secure; brak cookie nadal
odrzuca callback. Oba widoki zachowują odrzuconą wiadomość w jednorazowym
sessionStorage (5 min), związanym z conversationId/profileId/returnPath,
z pierwotnym modelem i reasoning. Udany callback wznawia wysłanie jeden raz
po gotowości tej samej idle rozmowy i profilu, bez komunikatu o odtworzeniu
tekstu. Nieudany callback pozostawia wiadomość w polu. Ponowne wymaganie
loginu w tej próbie nie uruchamia pętli; nieustalony POST nie jest ponawiany. Embedded
odtwarza też zweryfikowany ingress, niezależnie od historycznego pageContext.
Szkic konfiguracji i tokeny nie są zachowywane w przeglądarce na czas loginu.
Schema argumentów SDK/MCP jest projekcją requestu: pomija readOnly, mapuje
nullable na null i zachowuje format jako adnotację. Wykonanie waliduje
schema OpenAPI po adaptacji do JSON Schema, z kompozycją i bez zdalnego resolvera.
Requesty mają ograniczoną projekcję inline; schematy odpowiedzi pozostają
dokumentacją grafu i nie rozszerzają argumentów narzędzi. Jawne
`x-tdw-operation-effect` rozróżnia READ_ONLY/MUTATION/UNKNOWN, domyślnie UNKNOWN
także dla GET. Nieustalony potencjalny zapis blokuje kolejne potencjalne
zapisy w turze SDK lub sesji MCP. YAML zachowuje adnotacje także w podglądzie
i eksporcie. Ekspozycja MCP pozostaje odrębna od istniejącego katalogu.
Nazwy narzędzi OpenAPI mają do 64 znaków; dłuższa postać jest skracana
deterministycznie z hashem SHA-256. Pełny operationId pozostaje w kontrakcie
i opisie, a kolizja wygenerowanych nazw blokuje publikację katalogu.
Tablice query są typowanymi argumentami SDK/MCP; wspólny wykonawca HTTP
obsługuje form/explode, kodując osobno elementy i zachowując walidację schema.
OpenAPI oraz serwerowe połączenia OAuth2/OIDC współdzielą istniejącą flagę
`integrations.http.ignore-ssl-errors`. Pomijanie cert/hostname jest lokalne
dla klientów, bez zmiany TLS JVM lub walidacji tokenów. Domyślnie false.
Oba tryby korzystają z JDK HttpClient, z lokalnym X509ExtendedTrustManager
przy true; nie ma zależności Apache ani globalnego przypięcia transportu.
OpenAPI/Auth zachowują PATCH, limity i brak redirectów. JDK może ponawiać GET
po niektórych zerwaniach połączenia, także GET UNKNOWN; pozostałe wykonywane
metody POST/PUT/PATCH/DELETE nie są ponawiane.

Transkrypt V1 jest trwałym wpisem wspólnej Analysis History. Powrót do chatu
z pełnego TDW lub panelu Browser Tools odtwarza pierwotny kontekst strony
i wiadomości, a następna tura pobiera aktualny zestaw skilli i narzędzi.
Identyfikator sesji SDK jest przechowywany w lokalnym continuation poza eksportem. `Nowa rozmowa` zachowuje
poprzedni wpis, a restart nie ponawia przerwanych operacji API.
Panel osadzony nie pokazuje toku AI i kosztów; pełny ekran używa wspólnego aside.
Profile są referencjami do wspólnych katalogów. Pierwsza przyjęta wiadomość
trwale przypisuje `profileId` do rozmowy. To samo ID jest
rozwiązywane do bieżących istniejących zasobów przy przyjęciu tury, bez
fallbacku do całego katalogu i bez kopiowania konfiguracji do historii.
Brakujące przypisania są pomijane i sygnalizowane w edytorze. Wybór w jednym
chacie nie zmienia globalnego MCP. Wzorzec URL filtruje wyłącznie select
w ramce, na podstawie ingress; pełny ekran pokazuje wszystkie profile.
Kontrakty i szczegóły: [runtime System Assistant](system-assistant-runtime-flow.md).

Pliki zwracane przez OpenAPI są efemerycznymi wynikami narzędzi. Neutralny
callback oddziela tekst i binaria; adaptery SDK/MCP przekazują obrazy do modelu
w tej samej turze. PDF używa wspólnego renderera stron, DOCX tekstu i osadzonych
obrazów. Bez zapisu pliku do przyszłych tur i bez automatycznego pobierania URL
z JSON. Ponowne wywołanie operacji wykonuje nowe HTTP. Ręczne załączniki rozmowy
zachowują swój trwały lifecycle. Binaria nie trafiają do logów/activity TDW.

O wysłaniu pliku do operacji OpenAPI decyduje zlecenie użytkownika w rozmowie. Model wskazuje ID z wiadomości, do której dodano plik, a integracja dostaje wybrane oryginały poza argumentami JSON. MCP profilu nie posiada dostępu do tych plików. [Wysłanie oryginału przez narzędzie](system-assistant-runtime-flow.md#wysłanie-oryginału-przez-narzędzie)

## Odczyt dużych wyników narzędzi Copilota

Platforma udostępnia `tool_output_read_chunk` w create i resume. CLI
obsługuje zapis dużych wyników i zwraca ścieżkę. Odczyt jest ograniczony do
wspólnego katalogu `tool-outputs` pod `copilot-home`. Platforma kontroluje
rzeczywistą ścieżkę i limit całej odpowiedzi 8192 B UTF-8. Kursor pozwala
doczytać dalszy tekst, a `jsonPointer` wybrać wartość. Po usunięciu pliku
model może ponowić dozwolony odczyt u źródła. [Przebieg i konfiguracja](incident-analysis-runtime-flow.md#8-session-config-i-blokady-lokalne)

## Jedna allowlista per feature i opisy narzędzi historii kodu

Incident Analysis, Flow Explorer, UI Explorer, UX Inspector i Release summary
mają po jednej jawnej allowliście dla initial i follow-up, z commit history/diff
oraz report patch/chunk jako zwykłymi wpisami. Neutralne integracje/tools
obsługują odczyty; feature posiada hidden scope i guidance per tool. Prompt
nie dubluje instrukcji historii. Scope, konfiguracja, coverage evidence oraz
prawo do mutacji raportu są walidowane niezależnie od członkostwa na liście.
Historia nie ma osobnego scope ani grantów SHA. AI może bezpośrednio badać
wskazany commit oraz inne rewizje przez zwykły dostęp GitLaba. Kursory służą
wyłącznie paginacji i nie są przypisane do tury. Committer pozostaje opcjonalną metadaną odrębną od autora.
Szczegóły i ograniczenia: [historia kodu GitLab](gitlab-code-history-tools.md).

Ten dokument zbiera decyzje architektoniczne, ktore sa wazne przy utrzymaniu
platformy AI-augmented system analysis oraz pierwszego feature'a, czyli
analizy incydentu.

## 0. Produkt jest platforma, incident analysis jest pierwszym feature'em

Repo wystartowalo jako incident tracker, ale docelowy produkt jest szerszy:
ma byc platforma do AI-augmented system analysis. Incydent po `correlationId`
jest pierwszym pionowym feature'em, ktory dowodzi integracji, tools, Copilot
runtime i operator workflow.

Konsekwencje:

- `features.incidentanalysis` nie jest generycznym core dla kolejnych analiz,
- `aiplatform`, `agenttools`, `integrations`, `shared`, `common` i
  shared/operator `api.*` musza pozostac reusable poza incydentami,
- kolejne feature'y, np. flow explorer, change verification albo
  natural-language data diagnostics, maja dostarczac wlasny request/result,
  prompt, skille, tool policy, hidden context i UI/API,
- publiczne URL-e moga historycznie zawierac `analysis`, ale pakiety Javy
  maja odzwierciedlac ownership warstw,
- gdy nowa potrzeba wyglada "wspolnie", najpierw trzeba ustalic, czy to
  naprawde platform mechanics, reusable capability, shared/operator API czy
  tylko logika konkretnego feature'a.

## 0a. UI jest Team Delivery Workspace

Product-facing UI nazywa workspace `Team Delivery Workspace`. Technicznie repo
nadal rozwija platforme do AI-augmented system analysis, ale UI nie powinien
brzmiec jak narzedzie tylko dla analitykow ani jak pojedynczy incident tracker.
Ma wspierac caly zespol wytworczy i sposob pracy oparty o skills/capabilities,
a nie role-based organization.

Decyzje:

- `app.ui.title` parametryzuje glowny tytul UI.
- `platform.source-code.default-branch` jest wymaganym, pojedynczym defaultem
  branch/ref dla feature'ow pracujacych ze zrodlem kodu. Backend i Angular
  czytaja go przez wspolna konfiguracje; feature'y nie utrzymuja lokalnego
  property, endpointu ani stalej fallbackowej.
- `app.ui.title` moze byc lokalnie nadpisane w Workspace Settings; override z
  `~/.tdw/settings` ma pierwszenstwo przed
  `application.properties`.
- Gdy `app.ui.title` nie ma tekstu, frontend pokazuje tylko
  `Team Delivery Workspace`.
- Gdy `app.ui.title` jest ustawione, jego wartosc jest tytulem, a
  `Team Delivery Workspace` podtytulem.
- Glowna nawigacja jest w lewym sidebarze, a topbar pozostaje kontekstowy.
- Sidebar ma grupy `Analysis Features`, `Tool Workbench` i `Platform`.
- `GET /` jest `Platform / Team Delivery Workspace`: startowym overview
  workspace'u z szybkim wejsciem do aktywnych feature'ow. Tresc jest
  customer-centric i tlumaczy oszczednosc czasu, nie mechanike AI/tools.
- `Analysis Features` zawiera dedykowane feature'y produktowe; na teraz
  aktywne sa `Incident Analysis` pod `/incident-analysis` oraz
  `Flow Explorer` pod `/flow-explorer`.
- `Tool Workbench` zawiera reusable capability do testow i debugowania:
  `Elastic Logs`, `GitLab Source`, `Jira Source`, `Confluence Source`,
  `Database Tools` i `Operational Context`.
- `GitLab Source` zawiera operatorska grupe `Frontend Discovery` dla bounded
  route graph Angular/Nx, wybranego route branch, symbol slices i screen
  reachability. Discovery zaczyna od jednego
  zweryfikowanego `bootstrapApplication(...) -> provideRouter(...)`, wykonuje
  tylko targeted reads po osiagalnym grafie i nie listuje calego repository.
  Route topology ma pierwszenstwo przed view targets; extensionless importy
  zachowuja TypeScript file-before-index precedence, a direct dynamic import
  moze wskazywac default-export lazy component. Local lazy factory obsluguje
  named/default import, a statyczne `reduce/flatMap` literalnych pol `routes`
  jest rozwijane bez wykonywania badanego kodu. Bounded katalog ma domyslnie
  200 000 znakow na plik i 2 000 000 lacznie; wyczerpanie limitu lacznego nie
  moze generowac kaskady wtornych bledow importu.
  Katalog zachowuje wybrany branch i czas zebrania; metadata commita nie
  przypina odczytow. Screen reachability zaczyna od wewnetrznego
  seed wybranego route/view i jego routowanego poddrzewa, a nastepnie
  iteracyjnie rozwija BFS komponentow oraz kanoniczny rejestr faktycznie
  uzytych zaleznosci. Pelne template'y osiagalnych komponentow sa source
  evidence, nie jedynie sygnalem do wyboru handlerow. Publiczny
  `Screen Source Context`, jego pelny traversal plikow i endpoint
  `/screen-context` nie istnieja. Jest to shared/operator preview neutralnej
  integracji, bez AI, historii i joba UI Explorer. Waskie route/symbol slices
  sa osobno wystawione jako neutralne MCP tools. Route slice uzywa screen
  `sliceRef`; TypeScript slice uzywa naturalnej sciezki/typu albo dokladnego
  importu z kodu i opcjonalnej listy metod. Repository scope i allowlista
  targetow pozostaja w hidden session context. Pelny Screen Reachability nie
  jest MCP toolem, poniewaz zasila initial artifacts.
- `Operational Context` pozostaje w `Tool Workbench` jako context/catalog
  capability, a nie jako element sekcji `Platform`.
- `Platform` dotyczy overview, customizacji i podgladu zasobow Team Delivery
  Workspace: workspace settings, effective katalogu `AI Skills`,
  personalizacji, autentykacji, konfiguracji modeli i podobnych ustawien.
- Zakres Workspace Settings obejmuje `app.ui.title`, podstawowe connection
  settings Jiry (`analysis.jira.base-url`, `analysis.jira.tn`) i Confluence
  (`analysis.confluence.base-url`, `analysis.confluence.tn`) oraz GitLaba
  (`analysis.gitlab.base-url`, `analysis.gitlab.group`,
  `analysis.gitlab.tn`), a takze GitLaba konfiguracji runtime
  (`integrations.gitlab.named.connections.runtime-config.base-url`,
  `integrations.gitlab.named.connections.runtime-config.tn`), Elasticsearch (`analysis.elasticsearch.base-url`,
  `analysis.elasticsearch.kibana-space-id`,
  `analysis.elasticsearch.index-pattern`,
  `analysis.elasticsearch.authorization-header`) oraz Dynatrace
  (`analysis.dynatrace.base-url`, `analysis.dynatrace.api-tn`) oraz
  fine-grained PAT Copilota zapisany w workspace. Ekran nie wystawia flag SSL ani technicznych
  limitow odpowiedzi integracji. W szczegolnosci Workspace Settings nie
  wystawia `analysis.confluence.url-pattern` ani
  `analysis.confluence.max-text-characters`.

Workspace Settings przypisuje źródło poświadczeń osobno dla każdego z sześciu połączeń integracyjnych. Instalacja wskazuje nazwy lokalnych metod przez domain-script-file-name, a operator może nadpisać wybór. [Kontrakt metod domenowych](http-api-authentication.md#metody-domenowe-w-workspace-settings).

Konsekwencje UI:

- Nie dodajemy marketingowych hero do narzedzi codziennej pracy.
- Workspace overview moze opisywac platforme, ale ma byc action-oriented,
  spokojny, przyjazny dla osob nietechnicznych i zgodny z roboczym charakterem
  UI. Nie opisuje tools, promptow, runtime ani integracji pod spodem.
- Jeden ekran ma miec jeden dominujacy primary action.
- Workbench nie dostaje stalego trzykolumnowego layoutu dla response; wynik
  toola jest renderowany szeroko pod formularzem.
- Workbench endpointy i payloady pozostaja analysis-independent. Nie eksponuja
  `analysisRunId` ani incidentowego session scope'u.
- Statyczny opis capability w Workbench mieszka w topbarze pod ikona info, a
  nie w lokalnych `workbench-header` cards.
- Jasny motyw jest defaultem V1; tokeny CSS maja pozwalac na przyszle style.

## 0b. Przed pierwszym wdrozeniem obowiazuje jeden aktualny kontrakt V1

Do pierwszego wdrozenia nie zachowujemy domyslnie kompatybilnosci wstecznej.
Wyjatek wymaga jawnego zadania uzytkownika dotyczacego konkretnej granicy i
starszej wersji. Zmiana kontraktu obejmuje jednoczesna aktualizacje wszystkich
konsumentow oraz usuniecie starych aliasow, migratorow, fallbackow, sciezek
wykonania, testow i dokumentacji. Lokalne dane oraz artefakty poprzedniego
formatu usuwamy zamiast podtrzymywac ich odczyt. Nowy lub zmieniany format
zapisu, importu i eksportu ma wersje `1`, rowniez gdy zmienia sie jego ksztalt.

To jest zasada dla kolejnych zmian, a nie twierdzenie, ze caly obecny kod juz
jej odpowiada. Zastane wyzsze numery wersji i mechanizmy kompatybilnosci sa
usuwane wraz ze zmiana danej granicy. Po pierwszym wdrozeniu polityka wymaga
ponownej decyzji i aktualizacji dokumentacji.

## 1. Publiczny request analizy pozostaje minimalny

`POST /api/analysis/jobs` jest kanonicznym publicznym startem analizy.
Przyjmuje wybor zrodla logow, opcjonalny opis obserwowanego problemu
`problemDescription` oraz opcjonalne preferencje wykonania AI: `model` i
`reasoningEffort`. Opis jest hipoteza operatora do weryfikacji wobec evidence;
nie zmienia scope'u zrodla logow ani tools.

Obslugiwane zrodla logow:

- `source=ELASTICSEARCH` z `correlationId`,
- `source=CSV_UPLOAD` z plikiem `logFile` wyeksportowanym z Kibana/Elastic
  Discover.

`GET /api/analysis/jobs/input-options` jest feature-owned endpointem dla UI i
zwraca, czy start przez Elasticsearch jest dostepny. Jezeli efektywna
konfiguracja Elasticsearch/Kibana jest niekompletna, sciezka
`source=ELASTICSEARCH` jest blokowana, ale `source=CSV_UPLOAD` pozostaje
dostepne.

Lista dostepnych modeli dla UI pochodzi z shared/operator endpointu
`GET /api/analysis/ai/options` (`/analysis/ai/options` pozostaje aliasem).
Endpoint mapuje metadane Copilot SDK na generyczny kontrakt aplikacji i zwraca
`reasoningEffort` tylko tam, gdzie SDK wystawia support albo liste wartosci.
Katalog informacyjny `Platform / AI Models` korzysta z tego samego endpointu:
widoczne sa stawki tokenowe z `models.list`, przeliczone z AI credits na paczke
SDK na AI credits za milion tokenow. Widok pokazuje koszt wejscia, odczytu i
zapisu cache oraz odpowiedzi. Osobny tier dlugiego kontekstu pojawia sie tylko
wtedy, gdy SDK zwraca stawki rozne od domyslnych. Nie utrzymuje cennika ani
opisow per model w kodzie.
Brak stawek jest jawny i prowadzi do oficjalnego cennika GitHub Copilot.
Limity capability pozostaja wewnetrznym zrodlem dla polityki context tier.

Runtime nie przywraca `branch`, `environment`, `gitLabGroup` ani innych pol
sterujacych evidence scope'em do publicznego requestu.

Konsekwencje:

- `environment` jest wyprowadzany z evidence, przede wszystkim z logow
  `elasticsearch/logs` i deployment context.
- `gitLabBranch` jest wyprowadzany z evidence deployment/runtime.
- `gitLabGroup` pochodzi z konfiguracji aplikacji.
- `correlationId` jest publicznym inputem tylko dla sciezki Elasticsearch; dla
  uploadu CSV jest wyprowadzany deterministycznie z kolumn logow.
- uzytkownik nie moze recznie przesterowac zakresu GitLaba albo DB przez
  publiczne API analizy.
- wybor modelu i `reasoningEffort` dotyczy tylko konfiguracji sesji AI, nie
  zmienia deterministycznie zbieranego evidence ani ukrytych scope'ow tools.
- globalny `analysis.ai.copilot.reasoning-effort` jest fallbackiem tylko wtedy,
  gdy request nie wybiera konkretnego modelu. Jawny model bez
  `reasoningEffort` nie dziedziczy globalnej wartosci, aby model bez wsparcia
  reasoning nie otrzymal niezgodnej opcji SDK.
- frontend nie hardcoduje mozliwosci modeli; backend pozostaje source of truth
  i moze uzyc fallbacku do skonfigurowanych domyslow, gdy SDK chwilowo nie
  zwroci katalogu.

## 1a. Wykonanie context tier jest polityka platformy, a potrzeba nalezy do feature'a

Kazdy feature przekazuje prompt i konfiguracje sesji przez wspolny
`CopilotSdkExecutionGateway`. Feature nie zna rozmiaru okna modelu ani SDK RPC
i nie ustawia samodzielnie `SessionConfig.contextTier`, ale moze zadeklarowac
neutralna preference `AUTO` albo `LONG_CONTEXT_REQUIRED`.

Neutralna polityka `aiplatform.copilot.runtime.context` rozstrzyga tier przed
create/resume:

- przed create/resume konserwatywnie estymuje prompt, opcjonalne durable
  system instructions, definicje tools i rezerwe; od 70% zwyklego okna
  ustawia `long_context` dla `AUTO`,
- dla `LONG_CONTEXT_REQUIRED` ustawia `long_context` niezaleznie od
  kompletnosci metadanych katalogu, a po otwarciu sesji potwierdza efektywny
  tier przez typed `session.model.getCurrent` przed pierwszym `sendAndWait`.

W trybie `AUTO` tier jest wybierany tylko wtedy, gdy billing/capability modelu
podaje domyslne okno i wieksze okno maksymalne; niepelne metadata pozostawiaja
default SDK. W trybie wymaganym SDK jest autorytatywnym zrodlem: brak
efektywnego `long_context` przerywa run przed wyslaniem promptu. Polityka nie
uzywa `setModel` do zmiany tieru i nie wywoluje eksperymentalnego `preCompact`.
Obserwuje natomiast rzeczywiste zapelnienie okna z `session.usage_info` i od
90% wykorzystania wykonuje najwyzej jeden kontrolowany
upgrade: abort aktywnego turnu, zamkniecie uchwytu, resume tego samego
`sessionId` z `long_context` oraz waskie
`session.options.update(contextTier=long_context)` przed `model.getCurrent` i
continuation. Resume nie powtarza initial promptu, zachowuje session history
oraz wspolne report/tool evidence/tool budget stores i wysyla tylko neutralna
instrukcje kontynuacji. Prompt, tools, hidden scope i kontrakt wyniku nie
zmieniaja sie. W properties nie ma listy nazw ani limitow modeli.
Rollbackiem wyboru tieru jest
`analysis.ai.copilot.context-tier.enabled=false`; pelny powrot do progow SDK
wymaga dodatkowo ustawienia background compaction 80% i buffer exhaustion 95%.

Platforma jawnie konfiguruje tez `InfiniteSessionConfig` dla create i resume.
Background compaction zaczyna sie od 95%, a blokujacy
`bufferExhaustionThreshold` od 98%. Walidacja wymusza kolejnosc
`runtime-usage-threshold < background-compaction-threshold <
buffer-exhaustion-threshold`, dzieki czemu platformowy upgrade przy 90% ma
pierwszenstwo, a compaction pozostaje fallbackiem SDK. Nie pozostawiaj tych
wartosci jako niejawnych domyslow CLI i nie konfiguruj inaczej create oraz
resume.

Dla runtime resume w `AUTO` brak `contextTier` w
`session.model.getCurrent` nie jest dowodem braku aktywacji. Wynik
`session.options.update` potwierdza jedynie przyjecie zmiany; platforma wysyla
jedna instrukcje kontynuacji i interpretuje pierwszy kolejny
`session.usage_info`: wzrost `tokenLimit` potwierdza upgrade, a brak wzrostu
publikuje ostrzezenie i pozwala SDK dokonczyc turn przez compaction. Druga proba
resume nie jest wykonywana. Zasada fail-before-send pozostaje ograniczona do
jawnego `LONG_CONTEXT_REQUIRED`; UI Explorer i Change Verification korzystaja
z `AUTO`.

Build przypina Java SDK 1.0.26 i minimalny Copilot CLI 1.0.57, czyli pierwsza
wersje schematu CLI wystawiajaca `contextTier` dla `model.getCurrent`. Po
`client.start()` runtime odczytuje `status.get`, odrzuca starszy CLI i
publikuje neutralne activity `platform.copilot_runtime` z wersjami SDK, CLI i
protokolu. Change Verification zapisuje te pola w diagnostyce eksportu v6.

Typowane `models.list` korzysta ze schematu SDK obslugujacego wartosc
`adaptive_thinking=adaptive_only` zwracana przez CLI 1.0.103. Nie ignorujemy
tej capability podczas deserializacji katalogu. `session.options.update`
przekazuje tylko `contextTier`; pozostale opcje rozszerzonego schematu SDK
pozostaja nieustawione.

`session.model.getCurrent` potwierdza stan tieru zapisany przez sesje, ale nie
jest samodzielnym dowodem rozmiaru aktywnego okna. Platforma publikuje dlatego
user-visible lifecycle `platform.context_tier`: `TIER_REQUESTED` z przyczyna i
parametrami decyzji, `MODEL_STATE_VERIFICATION` z wynikiem typed RPC oraz
`EFFECTIVE_WINDOW_OBSERVED` z pierwszym rzeczywistym `tokenLimit`,
`currentTokens` i wykorzystaniem odczytanym z `session.usage_info`. Eventy sa
czescia wspolnego activity trace i UI, a nie ukryta telemetryka. Przy runtime
upgrade lifecycle pokazuje dodatkowo decyzje progowa, wynik abortu, zadanie
resume tego samego `sessionId`, ponowna weryfikacje tieru oraz rzeczywisty limit
po resume. Gdy rozszerzone okno nadal nie jest wieksze, platforma nie tworzy
petli kolejnych resume; rozbieznosc pozostaje jawna dla operatora.

## 1b. Copilot korzysta z fine-grained PAT w Workspace Settings

Operator zapisuje własny token `github_pat_` z uprawnieniem `Copilot Requests`
w Workspace Settings. To jedyne źródło tokena dla nowych analiz i kontynuacji
lokalnych runów. Publiczne requesty analizy i chatu nie przenoszą tokena.
Flow przechowuje tylko niesekretną referencję auth, a runtime odczytuje
aktualny PAT tuż przed utworzeniem klienta SDK.

W trybie copilot `CopilotClientOptions` dostaje jawny `githubToken` i
`useLoggedInUser=false`, więc backend nie używa zapisanych poświadczeń CLI.

Konsekwencje:

- frontend pobiera gotowość aktywnego dostawcy przez `GET /api/analysis/ai/provider` zanim pobierze
  `GET /analysis/ai/options`,
- `GET /analysis/ai/options`, `POST /api/analysis/jobs` i follow-up chat sa
  auth-aware, ale ich publiczne payloady pozostaja minimalne,
- brak lub nieprawidłowy prefiks PAT daje kontrolowany błąd API i odsyła do
  Workspace Settings; ważność tokena i uprawnienia sprawdza GitHub przy użyciu SDK.

## 2. Flow pozostaje AI-first

Evidence pipeline zbiera deterministyczny material, ale diagnoza i
rekomendacja sa wynikiem providera AI. Nie przenosimy diagnozowania do
centralnego rule engine.

Heurystyki sa dozwolone tylko jako:

- deterministyczne wzbogacanie `AnalysisContext`,
- ocena coverage i luk evidence,
- polityka dostepu do tools,
- walidacja shape odpowiedzi AI,
- logowanie i audyt evidence widoczny dla operatora.

Heurystyki nie powinny zastapic modelu w budowaniu diagnozy biznesowej.

## 3. Evidence pipeline jest deterministyczny na `AnalysisContext`

Kolejne kroki evidence providerow czytaja i aktualizuja `AnalysisContext`.
Po resolved deployment context kroki Dynatrace i GitLab deterministic moga
dzialac rownolegle z tego samego snapshotu contextu.

Provider evidence zwraca `shared.evidence.AnalysisEvidenceSection`. AI layer
nie powinien czytac DTO adapterow bezposrednio.

## 4. GitLab ma trzy osobne capability

GitLab w systemie nie jest jedna abstrakcja:

- adapter i source resolve do ogolnego dostepu do GitLaba, w tym neutralne
  bounded rozpoznawanie Angular/Nx route/view, route/symbol slices i screen
  reachability,
- deterministic evidence provider do deployment context/code references,
- AI-guided tools do dociagania kodu w sesji Copilota.

Te role nie powinny byc mieszane. Deterministic evidence ma przygotowac
najlepszy snapshot przed AI, a tools sa tylko do uzupelniania luk.

## 5. Skills Copilota sa runtime resource

Skille Copilota sa pakowane z aplikacja z `src/main/resources/copilot/skills`.
Nie traktujemy ich jako plikow `.github` repozytorium hosta.

`src/main/resources/copilot/skills` jest immutable packaged seedem. Przy starcie
`CopilotSkillRuntimeLoader` waliduje seed i dopisuje tylko brakujace pliki pod
`${analysis.ai.copilot.copilot-home}/skills`, domyslnie
`tdw-data/copilot/skills`; istniejace effective pliki nie sa nadpisywane ani
usuwane. Ten sam pojedynczy root trafia do kazdego
`SessionConfig` i `ResumeSessionConfig`, a built-in tool `skill` jest domyslnie
w effective allowliscie. Feature moze jawnie wylaczyc skills wraz z katalogami,
gdy kompletna procedura jest osadzona w prompcie. Pozostale neutralne tools
moga zachowac jawna allowliste, hidden scope, policy i budzet. Nie tworzymy
selected roots ani katalogow per feature lub per analiza.

Skill przechowuje stale zasady pracy modelu. Dane konkretnego incydentu
niesie prompt i artefakty przygotowane w runtime. Feature posiada tresc i
workflow swoich skilli oraz wskazuje starter w prompcie; nie przekazuje
platformie katalogow ani listy wybranych nazw.

Platforma wystawia operatorowi projekcje tego samego zwalidowanego effective
katalogu przez `GET /api/ai/skills` i `GET /api/ai/skills/{skillName}` oraz
ekran `Platform / AI Skills`. `PUT /api/ai/skills/{skillName}` atomowo
nadpisuje jeden effective `SKILL.md`, a `POST .../restore-default` przywraca
packaged wersje. API nie uruchamia skilla, nie przypisuje go per feature i nie
ujawnia sciezki filesystemu. Stan `DEFAULT/CUSTOM` jest porownaniem effective
z aktualnym packaged seedem. Workflow i responsibility widoczne w UI sa
pomocnicza projekcja nawigacyjna, a nie runtime selection.

## 6. Granica AI pozostaje generyczna

Kontrakt wejscia do AI to `InitialAnalysisRequest` i lista neutralnych
`shared.evidence.AnalysisEvidenceSection`. Prompt builder i provider AI nie
przyjmuja klas adapter-specific.

Jesli AI layer potrzebuje typowego widoku evidence, powinien uzyc helperow
widoku nad generycznymi `AnalysisEvidenceSection`, np. widokow dla logow,
runtime signals albo resolved code evidence.

## 7. Prepared analysis jest budowane raz

Orchestrator nie buduje juz promptu debugowego osobno od requestu
wykonywanego przez AI.

Aktualny flow:

1. orchestrator buduje `InitialAnalysisRequest`,
2. wywoluje `InitialAnalysisProvider.prepare(request)`,
3. zapisuje `prepared.prompt()` w stanie joba,
4. wykonuje `InitialAnalysisProvider.analyze(prepared, listener)`,
5. zamyka `InitialAnalysisPreparation` w `finally`/try-with-resources.

Ownership prepared analysis jest jawny:

- wlasciciel obiektu zwroconego z `prepare(request)` zamyka go po uzyciu,
- `analyze(prepared, listener)` nie zamyka prepared analysis przekazanego
  przez caller,
- gateway wykonujacy SDK nie przejmuje ownership i nie zamyka przygotowanej
  sesji.

W Copilocie sa trzy jawne poziomy:

- `CopilotInitialAnalysisPreparation` implementuje initial-facing
  `InitialAnalysisPreparation` i niesie `InitialAnalysisRequest`,
- `CopilotRunRequest` jest platformowym inputem wykonania. Niesie neutralny
  `runReference`, prompt, parametry sesji, logiczne artefakty i evidence sink,
  czyli to, co feature przekazuje do runtime,
- `CopilotPreparedSession` jest neutralnym technicznym obiektem wykonania SDK,
  uzywanym przez execution gateway oraz follow-up chat. Powstaje z
  `CopilotRunRequest`; incident analysis moze mapowac `correlationId` na
  `runReference`, ale runtime nie traktuje `correlationId` jako wlasnego pola.

Follow-up chat nie implementuje ani nie reuse'uje `InitialAnalysisPreparation`.

Feature moze opcjonalnie przekazac przez parametry sesji krotkie durable system
instructions, gdy krytyczny kontrakt musi pozostac dostepny po kompaktowaniu
conversation history. Feature pozostaje właścicielem swoich instrukcji.
`CopilotSessionConfigFactory` domyślnie ustawia `SystemMessageMode.REPLACE`
przy tworzeniu i wznawianiu sesji. Wiadomość zawiera wspólne zasady platformy,
opcjonalne instrukcje feature'a i wskazówkę użycia `tool_output_read_chunk`.
System Assistant wybiera `CUSTOMIZE` przez `withNativeToolInstructions(...)`,
aby CLI mogło przekazać modelowi opisy aktualnych skilli profilu. TDW dostarcza
wtedy tę samą treść w `RUNTIME_INSTRUCTIONS` i regułę wykonania feature'a
w `TOOL_EFFICIENCY`. Platforma egzekwuje uprawnienia narzędzi
przez allowlistę, hooki i obsługę żądań uprawnień. Duże artefakty i kod
pozostają w zwykłym prompcie.

Katalog roboczy Copilot CLI i sesji create/resume jest domyslnie
`${user.home}/.tdw/copilot-workspace`, poza checkoutem aplikacji. Runtime
tworzy go przy starcie. Dzieki temu CLI nie dolacza projektowego `AGENTS.md`
TDW do instrukcji systemowych analizowanego systemu. Konfigurowalny katalog
projektu dla deweloperskiego fallbacku skilli nie zmienia CWD sesji; skille
effective nadal sa wskazywane przez `skillDirectories`. Jawne nadpisanie CWD
na sciezke wewnatrz checkoutu moze ponownie wlaczyc `AGENTS.md`.

`InitialAnalysisProvider` nie ma produkcyjnych shortcutow dodanych tylko dla
testow, takich jak `analyze(request)`, oddzielne `preparePrompt(...)` albo
domyslne prepared adaptery. Testy tworza wlasne prepared fixtures.

## 8. Artefakty Copilota sa inline w promptcie

Incident flow nie uzywa SDK attachments jako zrodla evidence. System Assistant ma feature-owned adapter plików rozmowy do SDK BlobAttachment, z trwałym zapisem w katalogu runu i metadanymi poza exportEnvelope. Artefakty
incydentu sa renderowane jako logiczne pliki i osadzane inline w promptcie.
`MessageOptions` dostaje finalny prompt przez `setPrompt(prompt)`.

Nie zakladamy lokalnych sciezek plikowych dla artefaktow. Zmiana delivery
mode na SDK attachments bylaby jawna zmiana runtime wymagajaca testow,
dokumentacji i planu rollbacku.

## 9. Manifest i digest sa pierwszymi artefaktami

Kolejnosc artefaktow Copilota zaczyna sie od:

1. `00-incident-manifest.json`
2. `01-incident-digest.md`
3. artefakty raw evidence

Manifest zawiera indeks artefaktow, polityke tools, coverage report i
deklaruje `deliveryMode=embedded-prompt`. Digest kompresuje najwazniejsze
fakty sesji, logi, deployment/runtime, code highlights i znane luki evidence.

`AnalysisEvidenceItem` nie dostal publicznego pola `itemId`. Stabilne
`itemId` sa generowane tylko podczas renderowania artefaktow Copilota i
pojawiaja sie w manifest, JSON artifacts i markdown artifacts.

## 10. Initial result jest report-first

Kanonicznym wynikiem initial analysis jest generyczny `AnalysisReport` z
`shared.ai.report`, a nie finalna tresc odpowiedzi tekstowej Copilota.
Backend tworzy `reportId` przy skladaniu runu, przekazuje scaffold raportu do
`CopilotRunRequest.initialReport`, a runtime rejestruje go w
`CopilotReportSessionStore` na czas pojedynczego `sendAndWait`.

Model pracuje na wyniku przez platformowe report tools:

- `report_update_header`,
- `report_upsert_section`,
- `report_update_meta`,
- `report_get_current`,
- `report_read_section_chunk`.

Report tools sa session-bound. Model-facing schema nie przyjmuje `reportId`;
scope pochodzi z hidden `ToolContext`, razem z feature name i lista
dozwolonych sekcji. Tool odrzuca sekcje spoza `allowedReportSectionIds`.
`report_get_current(sectionId)` moze odczytac body jednej malej dozwolonej
sekcji. Wieksza sekcje model czyta przez
`report_read_section_chunk(sectionId, chunkIndex)` po kolejnych fragmentach
UTF-8 z kontrola digestu, bez odnosnika do niedostepnego pliku.
Follow-up czterech feature'ow z czatem udostepnia dodatkowo
`report_patch_section` do celowanej korekty po jawnej prosbie operatora.
Tool wymaga aktualnego digestu i jednoznacznego fragmentu.
Nieaktualny digest, brak lub wielokrotne wystapienie fragmentu nie zmienia
raportu.

Rezultaty mutacji i `report_get_current` nie serializuja ponownie pelnego
`AnalysisReport`. Zwracaja zwarty manifest z naglowkami, section ids, order,
rozmiarami i podgladami, licznikami metadata, sumami SHA-256 oraz neutralna
kontrola kompletności. Zapobiega to mechanizmowi large-output SDK, ktory przy
duzym wyniku przekazuje modelowi tylko fragment i sciezke do pliku. Pelny
raport pozostaje w session store i jest zwracany przez execution gateway;
kontrola merytoryczna tresci nalezy do feature'a i odbywa sie przed zapisem.

Po zakonczeniu `sendAndWait` execution gateway zwraca ostatni snapshot raportu
w `CopilotExecutionResult.report()`. Feature mapuje ten raport na swoj
publiczny kontrakt:

- Incident Analysis mapuje `header` na `detectedProblem`, sekcje
  `FUNCTIONAL_ANALYSIS` i `TECHNICAL_HANDOFF` na obecne pola
  `functionalAnalysis` i `technicalAnalysis`, a meta references na affected
  process/bounded context/team oraz visibility limits.
- Flow Explorer mapuje `OVERVIEW` i aktywne sekcje raportu na
  `FlowExplorerAiResponse`, zachowujac feature-specific widok dla UI.
- UI Explorer mapuje aktywne sekcje raportu na
  `UiExplorerResultResponse`, waliduje source references wobec deterministic
  context i captured tool evidence oraz zachowuje poprawne sekcje, gdy
  pojedyncza sekcja jest niekompletna.
- UX Inspector zapisuje odpowiedź w jednej sekcji Markdown `answer`. AI
  uzasadnia wnioski obserwacją z przeglądarki i odczytanym kodem frontendu
  lub backendu. Mapper pozostawia `sourceReferences` puste, a do ograniczeń
  wyniku dołącza luki z raportu i ograniczenia rozpoznania elementu.

UI Explorer i UX Inspector nie posiadaja JSON fallbacku ani parsera finalnej
odpowiedzi. Brak zapisanego raportu jest bledem runu, a finalna proza z
`sendAndWait` jest tylko statusem wykonania. Inne feature'y moga utrzymywac wlasny fallback
diagnostyczny, ale nie jest on mechanizmem platformowego report runtime.

`AnalysisReport` jest neutralny i nie zna semantyki incydentu, Flow Explorera
ani UI Explorera. Feature decyduje o dozwolonych sekcjach, required sections,
promptach, skillach i mapowaniu raportu na publiczny response. Nie przechowujemy
pelnej historii wersji raportu; job state, local workspace i export trzymaja
ostatni snapshot obok feature-specific `result`. Reczna korekta operatora
zapisuje w nim `manualEdit` z numerem rewizji, czasem i zmienionymi czesciami.
Zapis wymaga aktualnego `revisionSha256`, ponownego mapowania na wynik feature'a
i braku aktywnego follow-up; kolejny turn AI dostaje informacje o korekcie i
mozliwosc odczytu zmienionych sekcji.

`functionalAnalysis` nadal jest pisane dla analityka biznesowo-systemowego i
musi uzywac operational context do osadzenia incydentu w systemie, procesie,
bounded context, logice funkcjonalnej i regule handoffu. `technicalAnalysis`
nadal jest Technical Handoff v1 dla osoby lub zespolu, ktory ma problem
naprawic, zweryfikowac albo przekazac do innego Tribe/administracji/infra.

## 11. Ukryty quality gate jest usuniety

Nie utrzymujemy obecnie niewidocznego dla uzytkownika quality gate po
parsingu odpowiedzi. Jakosc odpowiedzi jest egzekwowana przez prompt, JSON
schema, parser/fallback i testy kontraktu. Jesli walidacja jakosci ma wrocic,
powinna byc jawna dla operatora albo realnie zmieniac runtime, np. przez
repair/retry z testami i dokumentacja.

## 12. Tool policy jest coverage-aware

Nie uzywamy juz zasady "sekcja GitLab/Elasticsearch istnieje, wiec wylacz
tools". `CopilotIncidentEvidenceCoverageEvaluator` ocenia coverage generycznych
evidence i tworzy `CopilotIncidentEvidenceCoverageReport`.

`CopilotIncidentToolAccessPolicyFactory` jest jedynym produkcyjnym miejscem, ktore
laczy request, evaluator coverage i zarejestrowane tool definitions. Sama
`CopilotIncidentToolAccessPolicy` jest budowana z gotowego coverage reportu i nie
tworzy recznie nowego evaluatora.

Polityka:

- Elasticsearch tools sa wlaczane tylko przy kompletnej konfiguracji
  Elasticsearch/Kibana i coverage gapach takich jak brak logow, truncation albo
  brak stacktrace. Przy brakujacej konfiguracji tools `elastic_*` nie sa
  wystawiane Copilotowi w initial analysis ani follow-up chat.
- GitLab tools sa wlaczane przy braku code evidence albo gdy jest tylko
  symbol, stack frame, failing method lub brakuje flow context.
- Przy resolved GitLab scope coverage dodaje luke
  `TECHNICAL_ANALYSIS_GITLAB_RECOMMENDED`; wtedy model ma wykonac focused
  przeszukanie GitLaba przez tools, zeby `technicalAnalysis` bylo konkretne
  na poziomie wejscia, przeplywu, miejsca przerwania i rekomendowanej poprawki.
- Operational Context tools sa wlaczane dla luki
  `FUNCTIONAL_CONTEXT_GROUNDING_RECOMMENDED`, zeby `functionalAnalysis` nie bylo
  oderwane od katalogu systemow, procesow, bounded contextow, integracji,
  glossary i reguly handoffu.
- Gdy GitLab zna projekt/plik, zostaje ograniczony focused toolset.
- Przy DB-related symptomach coverage moze dodac luke
  `DB_CODE_GROUNDING_NEEDED`. Wtedy focused GitLab tools pozostaja dostepne do
  proby ugruntowania encji, repozytorium, tabel i relacji przed DB discovery,
  nawet jesli ogolny flow context z GitLaba wyglada na wystarczajacy.
- `gitlab_list_available_repositories` jest lekkim discovery tool nad
  operational context. Pozostaje dostepny razem z focused GitLab tools, zeby
  model mogl odnalezc `projectName`/`gitLabPath` repozytorium po aliasie,
  systemie, bounded context, procesie, integracji albo code-search scope,
  zanim uzyje search/read tools.
- `gitlab_list_available_repositories` zwraca tez `codeSearchScopes` z
  `code-search-scopes.yml`: semantic target, role, priorytety i `projectName`
  repozytoriow oraz `searchMode/pathPrefixes`, ktore nalezy respektowac przy
  GitLab search/flow/class-reference dla dopasowanego zakresu.
- DB tools sa wlaczane tylko przy resolved environment i
  `IncidentDataDiagnosticNeed=LIKELY/REQUIRED`.
- Dla `POSSIBLE` dostepne sa tylko discovery tools.
- `db_execute_readonly_sql` pozostaje domyslnie zablokowany przez tool policy.

Coverage i luki evidence sa widoczne w manifest/prompt.

## 13. Tool budget jest egzekwowany w backendzie

Budzet tools jest session-bound i dziala jako generyczna
`CopilotToolInvocationPolicy` uruchamiana przez `CopilotToolInvocationHandler`
przed i po wywolaniu callbacka. Handler nie zna szczegolow budzetu ani
payloadu odmowy.

Domyslnie `analysis.ai.copilot.tool-budget.mode=soft`, czyli przekroczenia sa
logowane w backendzie, ale tool call nie jest blokowany. Tryb
`hard` zwraca kontrolowany wynik `denied_by_tool_budget`, zamiast zabijac cala
sesje wyjatkiem. Technicznie `CopilotToolBudgetPolicy` rzuca kontrolowany
`CopilotToolInvocationRejectedException`, a handler zamienia go na wynik dla
SDK i event terminalny `REJECTED`.

Budget policy mieszka w `aiplatform.copilot.tools.policy.budget` i utrzymuje
session-bound state tylko na czas sesji Copilota. Walidacja session id jest
takim samym mechanizmem policy w
`aiplatform.copilot.tools.policy.session`, dzieki czemu handler nie ma
osobnych warunkow dla konkretnych regul runtime.

Budzet rozroznia m.in. total calls, grupy Elastic/GitLab/DB, GitLab search,
read file/chunk, returned characters oraz raw SQL attempts.

## 14. Tools sa session-bound i ukrywaja scope

Docelowo wszystkie integracyjne tools powinny dostawac scope przez ukryty
`ToolContext`. Model nie powinien podawac `correlationId`, `gitLabGroup`,
`gitLabBranch` ani `environment` jako jawnych argumentow dla tych scope'ow.

Stan kodu na dzisiaj: GitLab i DB spelniaja ten invariant; Elastic MCP tool
nadal ma jawny parametr `correlationId`. To jest znany drift implementacyjny,
nie nowy kontrakt do rozszerzania.

SessionConfig ma jawna allowliste tools, a `SessionHooks.onPreToolUse`
blokuje lokalny workspace/filesystem/shell/terminal w glownym flow analizy.
Incident preparation sklada `CopilotSessionConfigRequest`: wybiera allowed
tools, model options i incidentowy komunikat odmowy toola. Wspolny katalog
skilli oraz built-in `skill` doklada platforma.
Incident preparation sklada tez `CopilotToolSessionContext`: tworzy
`analysis-*`/`analysis-chat-*` session id i hidden tool context ze scope'u
incydentu.
Initial i follow-up tool policy powstaja przez `CopilotIncidentToolAccessPolicyFactory`,
zeby decyzje o dostepnych capability byly lokalne dla incident preparation.
Follow-up nie buduje juz requestu artefaktow ani pelnego promptu
kontynuacyjnego; `CopilotIncidentFollowUpRunAssembler` wymaga
`copilotSessionId`, wybiera `sessionTarget=EXISTING` i wysyla sama wiadomosc
operatora.
`CopilotIncidentRunRequestFactory` sklada finalny `CopilotRunRequest`, zeby
mapowanie artifact contents na platformowy input runtime bylo w jednym miejscu.
`CopilotSessionConfigFactory` jest juz tylko runtime factory, ktora zamienia
ten request na konfiguracje klienta SDK, `SessionConfig`,
`ResumeSessionConfig`, hooks, permission handler i disabled skills.

## 15. Tool descriptions moga byc dekorowane dla Copilota

Platformowy kontrakt `CopilotToolDescriptionCustomizer` pozwala feature'owi
uzupelnic opisy tools bez zmiany implementacji Spring tools. Incident feature
dostarcza `CopilotIncidentToolDescriptionCustomizer`, ktory dokleja krotkie
guidance do opisow drogich lub ryzykownych tools. Przyklady:

- full file read jest expensive i preferuje chunks/outline,
- GitLab search/flow context powinien uzywac konkretnych, ugruntowanych
  keywordow,
- GitLab flow/search guidance przypomina, ze
  `TECHNICAL_ANALYSIS_GITLAB_RECOMMENDED` jest powodem do malego, focused
  GitLab lookupu pod Technical Handoff v1,
- GitLab available-repositories/search/class/flow guidance przypomina, ze
  operational context moze wskazywac kilka repozytoriow jednego systemu;
  repozytoria pomocnicze z `codeSearchScopes` oraz kompatybilnych
  `codeSearchProjects` sa czescia scope'u szukania kodu, a
  `searchMode/pathPrefixes` zawieraja jawna granice searchu per repozytorium,
- GitLab i DB tools powinny przekazywac krotki powod po polsku w `reason`,
- DB tools przypominaja modelowi, ze dla JPA/repository/data-access symptomow
  najpierw trzeba sprobowac ugruntowac encje, repozytorium, tabele i relacje z
  deterministic GitLab evidence albo focused GitLab tools; DB discovery jest
  fallbackiem, nie zgadywaniem tabel,
- DB sample rows nie sluzy do przegladania danych biznesowych,
- raw SQL jest last resort i moze byc zablokowany.

## 16. Tool evidence jest czescia audytu

`aiplatform.copilot.tools.evidence.CopilotToolEvidenceSessionStore` publikuje
tool evidence przez neutralny session-bound sink
`Consumer<AnalysisEvidenceSection>`. Provider AI adaptuje
`shared.evidence.AnalysisAiToolEvidenceListener` do tego sinka przed
wywolaniem execution gatewaya.

Capture obejmuje:

- GitLab file/chunk/chunks jako `gitlab/tool-fetched-code`,
- GitLab available repositories, search, outline, flow context i class references jako
  `gitlab/tool-discovery`,
- DB tools jako `database/tool-results`.

Widok uzytkownika dla GitLaba nadal trzyma prosty kontrakt operatorski:
`reason` podany przez model jest naglowkiem wpisu, a szczegoly sa pokazane w
tresci. Dla pobranego kodu UI pokazuje nazwe/sciezke pliku, tresc kodu i
metadata linii. Dla discovery tools UI pokazuje uporzadkowane szczegoly lookupu:
kandydatow plikow, grupy flow/class references, outline pliku i rekomendowane
dalsze odczyty.

DB capture publikuje tylko prosty wynik i `reason` podany przez model. Nie
utrzymujemy juz osobnych pytan diagnostycznych, technicznych parametrow ani
dodatkowych streszczen wyniku w user-facing evidence.

Session store zarzadza sesja i routingiem capture, a szczegoly mapowania wynikow
GitLab/DB sa oddzielone od lifecycle sesji.

`aiplatform.copilot.tools.CopilotSdkToolFactory` pozostaje warstwa rejestracji
tools: zbiera Spring `ToolCallback`, sortuje je, customizuje opisy, parsuje
input schema i tworzy `ToolDefinition`. Nie wykonuje tooli i nie interpretuje
wynikow.

`aiplatform.copilot.tools.CopilotToolInvocationHandler` pozostaje runtime
boundary: serializuje argumenty, uruchamia generyczne invocation policies,
buduje hidden `ToolContext`, wywoluje callback, publikuje wewnetrzne eventy
tool invocation i parsuje wynik dla SDK. Handler nie zna logiki GitLaba, DB,
metryk ani budget payloadu poza generycznym kontrolowanym rejection.

Event lifecycle:

1. policy before-invocation, w tym session validation i budget,
2. `Started` tylko po zaakceptowaniu invocation przez policies,
3. callback Spring tool,
4. policy after-invocation tylko po udanym callbacku,
5. terminalny `Finished(COMPLETED|REJECTED|FAILED)`.

Side-effecty sa subskrybowane przez dedykowane listenery: logging,
GitLab evidence capture i Database evidence capture. Publikator eventow izoluje
bledy listenerow, zeby awaria audytu albo logowania nie zmieniala wyniku toola.
`aiplatform.copilot.tools.evidence.CopilotToolEvidenceSessionStore` zarzadza
lifecycle sesji i publikacja zaktualizowanych sekcji, ale szczegoly mapowania
GitLab/DB pozostaja w odpowiednich pakietach tool capability.

## 17. Widoczne usage i jawna diagnostyka OTLP

Nie utrzymujemy osobnej, niewidocznej dla operatora telemetryki w bazie TDW.
Runtime agreguje usage z eventow SDK
`assistant.usage` i `session.usage_info` do neutralnego
`shared.ai.AnalysisAiUsage`, bo ten kontrakt jest pokazany w job state/UI.

Tool evidence pobrane przez model nadal jest czescia audytu uzytkownika:
GitLab/DB capture publikuje `toolEvidenceSections`, a UI pokazuje je przy
analizie. Budzet tools pozostaje backendowym guardrailem i loguje
przekroczenia, ale jego liczniki nie sa osobnym feature'em telemetrycznym.

Konfiguracja `analysis.ai.copilot.telemetry` wybiera natywny eksporter CLI.
Eksport jest domyślnie wyłączony. Po włączeniu zapisuje JSONL z treścią do katalogu telemetrii według ID sesji SDK.
Wznowienia dopisują sygnały do pliku tej sesji. Osobne sesje równoległych jednostek joba mają własne pliki. Operator może wybrać `otlp-http` dla Agent Scanner, wyłączyć
przechwytywanie treści lub cały eksport. Ustawienia i odczyt danych opisuje
[diagnostyka Copilot SDK](../copilot-sdk-otlp-agent-scanner.md).

## 17a. Tool feedback jest jawny i user-visible

Platforma Copilot udostepnia zawsze dostepny tool `record_tool_feedback`.
Model moze go uzyc, zeby zapisac widoczna dla operatora ocene wyniku
wczesniejszego toola: szczegolnie uzytecznego, czesciowego, pustego,
blednego, mylacego, zbyt szumnego albo zle scoped.

Decyzje:

- tool mieszka w `aiplatform.copilot.tools.feedback`, nie w incident feature,
- feedback nie przyjmuje `analysisId`, `correlationId`, `environment`,
  `gitLabGroup` ani `gitLabBranch`; scope pochodzi z biezacej sesji,
- sam callback toola pozostaje zwyklym wywolaniem Spring tool; zapis feedbacku
  do analizy robi listener zakonczonego invocation, publikujac neutralna
  sekcje przez ten sam `AnalysisAiToolEvidenceListener`, ktory obsluguje inne
  wyniki tools,
- feedback nie zuzywa exploration budgetu i nie jest targetem dla wlasnego
  feedbacku,
- wynik trafia do `shared.ai.AnalysisAiToolFeedback`, job state, UI oraz
  eksportu JSON konkretnej analizy,
- prompt renderer dodaje jedna centralna instrukcje uzycia feedbacku, gdy tool
  jest dostepny; nie dopisujemy tej samej wzmianki do kazdego skillu,
- feedback nie jest deterministic evidence i nie sluzy jako input do root
  cause diagnosis,
- feedback nie jest ukryta telemetryka, ukrytym quality gate'em ani
  automatyczna decyzja runtime.

W V1 feedback jest przechowywany tylko w stanie konkretnej analizy i
follow-up odpowiedzi chatu. Nie ma jeszcze trwalej historii ani agregacji
miedzy analizami.

## 18. Raw SQL jest oddzielnym ryzykiem

`db_execute_readonly_sql` jest traktowany osobno od typed DB tools.
Domyslnie tool policy go nie wlacza, a budzet ma osobny limit
`max-db-raw-sql-calls=0`.

Zmiana tej decyzji musi byc jawna i powinna obejmowac properties, testy oraz
audyt wyniku widoczny dla operatora.

## 19. Frontend/job API nie powinny wymagac wiedzy o SDK

Job state moze przechowywac prepared prompt i `toolEvidenceSections`, ale UI
nie powinien zalezec od typow Copilot SDK. Publiczne API pozostaje w modelu
analizy aplikacji.

Zuzycie tokenow jest wystawiane jako generyczne
`shared.ai.AnalysisAiUsage`, a nie jako event albo typ Copilot SDK. Runtime
sumuje `copilotUsage.totalNanoAiu` z kazdego `assistant.usage`; miliard nano
AIU oznacza jeden kredyt. Jesli ktorekolwiek wywolanie nie przekaze tej
wartosci, suma kredytow pozostaje nieznana. Wspolny tab `Koszt AI` w aside
pokazuje kredyty i ekwiwalent przy zalozeniu 100 kredytow = 1 USD.
Obie kwoty sa zaokraglane w prezentacji do dwoch miejsc po przecinku.
Panel pokazuje tez input, output oraz opcjonalne cache read, cache write
i reasoning z opisami. Brak ktorejkolwiek metryki w wywolaniu oznacza brak
pelnej sumy tej metryki; reasoning jest podzbiorem output, a suma tokenow
to input + output. Frontend nie utrzymuje tabeli stawek modeli.

Refaktory w `features.incidentanalysis`, `aiplatform.copilot` i obecnych
fasadach `features.incidentanalysis.job` / `api.aioptions` nie powinny
wymagac wiedzy o typach SDK w UI:
`POST /api/analysis/jobs` przyjmuje feature-owned wybor zrodla logow
(`ELASTICSEARCH` albo `CSV_UPLOAD`), opcjonalny `problemDescription` oraz
generyczne preferencje AI (`model`, `reasoningEffort`). Response pozostaje
mapowany do pol aplikacji, a artefakty
Copilota nadal sa embedded inline w promptcie.

Katalog modeli jest osobnym backendowym endpointem opcji AI. UI moze pokazac
model i `reasoningEffort`, ale same listy pochodza z Copilot SDK przez
`api.aioptions.AnalysisAiModelOptionsProvider`, nie z kodu Angulara.

## 20. Follow-up chat jest kontynuacja joba

Po `COMPLETED` operator moze wyslac pytanie albo polecenie przez
`POST /api/analysis/jobs/{analysisId}/chat/messages`. To nie dodaje recznego
scope'u do publicznego requestu startu analizy.

Decyzje:

- wiadomosc chatu jest asynchroniczna i pollowana przez ten sam
  `GET /api/analysis/jobs/{analysisId}`,
- initial analysis uruchamia `sessionTarget=NEW`, a follow-up kontynuuje
  zapisana sesje SDK przez `sessionTarget=EXISTING(copilotSessionId)`,
- follow-up we wszystkich feature'ach przekazuje tylko nowa wiadomosc operatora
  i ewentualna krotka wskazowke zaladowania skilla; nie serializuje ponownie
  raportu, initial result, evidence ani scope'u do promptu. Poprzedni material
  pochodzi z historii wznowionej sesji, a scope tools z hidden contextu,
- odpowiedz follow-up domyslnie jest zrozumiala bez znajomosci implementacji;
  gdy operator pyta o konkretny kontrakt API, schemat bazy albo nazwe systemu,
  podaje potwierdzone identyfikatory i ich znaczenie. Pelny techniczny handoff
  incydentu wymaga wyraznej prosby o material do przekazania lub dzialania,
- Incident Analysis follow-up wysyla do SDK tylko tresc wiadomosci operatora;
  kontekst rozmowy, evidence i poprzednie tool evidence pochodza z historii
  sesji Copilota, a nie z ponownie renderowanego promptu,
- Flow Explorer follow-up wskazuje skill `flow-explorer-follow-up-chat`, ktory
  definiuje format Markdown, zasady poglebiania i jezyk domenowy odpowiedzi.
  Biezacy raport jest przypiety do efemerycznego report store na czas turnu;
  jawna prosba operatora pozwala na celowana aktualizacje i projekcje wyniku,
- UI Explorer follow-up ma osobny prompt, durable instructions i skill
  `ui-explorer-follow-up-chat`. Korzysta z raportu zapisanego w historii sesji,
  odpowiada jezykiem funkcjonalnym dla nietechnicznego analityka i zachowuje
  piec initial research tools na wybranym branchu. Report tools dzialaja
  w hidden scope biezacego raportu i moga go zmienic po jawnej prosbie,
- UX Inspector follow-up wysyla tylko nowa wiadomosc; krotki durable follow-up
  contract utrzymuje zasady odpowiedzi bez ponownego osadzania raportu.
  Report tools aktualizuja jedyna sekcje `answer` tylko po jawnej prosbie,
- przy resume backend ponownie przekazuje aktualne tools, hidden context,
  hooks, permission handler, model i `reasoningEffort`; platforma podpina ten
  sam wspolny katalog skilli co dla nowej sesji,
- GitLab i Database tools nadal sa session-bound przez hidden `ToolContext`;
  Elasticsearch korzysta z zakonczonej analizy jako scope'u sesji, ale ma
  jeszcze zastany jawny `correlationId` w schema toola i jest nadal blokowany,
  gdy konfiguracja Elasticsearch/Kibana jest niekompletna,
- scope tools pochodzi z zakonczonej analizy: `correlationId`, `environment`,
  `gitLabBranch` i `gitLabGroup`,
- raw SQL pozostaje wylaczony domyslnie; chat preferuje typed DB tools,
- tool evidence pobrane w follow-up jest przypisane do odpowiedzi chatu, a nie
  do deterministycznego pipeline evidence.
- pojedynczy guard runu obejmuje live execution, history read-update-save i
  delete, aby dwa wejscia nie uruchomily rownoleglych turnow,
- UI Explorer zapisuje poza publiczna koperta minimalny prywatny continuation
  snapshot; po restarcie history handler odtwarza scope i te sama sesje SDK,
  a przerwany assistant `IN_PROGRESS` oznacza jako `FAILED` bez retry.

Konsekwencje:

- importowany zapis analizy jest read-only dla UI chatu, bo backend nie ma
  lokalnego uchwytu sesji SDK,
- lokalny zapis runu moze byc kontynuowany tylko wtedy, gdy ma
  `copilotSessionId`; brak tego id jest bledem kontynuacji, bez fallbacku do
  nowej sesji,
- chat moze prosic AI o weryfikacje w repo, DB albo wygenerowanie raportu, ale
  model nie powinien wymyslac scope'u ani obchodzic blokady lokalnego workspace.
- zwykly import UI Explorera zachowuje tekst rozmowy, ale nigdy session handle,
  auth ani prywatny scope; dlatego pozostaje read-only także dla formatu v1.

## 21. Optymalizacje Copilota prowadzimy inkrementalnie

Kolejnosc prac:

1. user-visible usage i baseline jakosci wyniku,
2. JSON response contract,
3. testy kontraktu odpowiedzi,
4. coverage-aware tool policy,
5. incident digest, item IDs i evidence references,
6. tool budget,
7. tool description decorators i audit capture,
8. single prepared analysis flow,
9. dokumentacja, pro context i decision records.

Dopiero po tych warstwach warto dodawac wieksze zmiany, np. soft repair,
multi-stage flow, routing modeli albo alternatywne delivery mode artefaktow.

Przy projektowaniu uzycia Copilot SDK nie wolno opierac decyzji tylko na
publicznych metodach Javy, jesli Java SDK albo bytecode nie wyjasnia semantyki
opcji. Wtedy obowiazkowo sprawdzamy upstream `github/copilot-sdk`, szczegolnie
`nodejs/README.md` oraz schemat/protokol pakietu npm `@github/copilot`, z
ktorego generowane sa kontrakty runtime. To tam trzeba potwierdzac domyslne
wartosci, progi, workspace sesji, eventy i bezpieczny sposob uzycia mechanizmow
SDK, tak jak przy weryfikacji `infiniteSessions`.

## 22. Docelowo Copilot jest parametryzowana platforma runtime

Docelowy `aiplatform.copilot` nie jest wlascicielem analizy incydentu. To
warstwa, ktora zna Copilot SDK, lifecycle sesji, `SessionConfig`, allowliste
tools, hidden context jako mechanizm, invocation handler, policies i
techniczne eventy.

Feature ma przekazac platformie gotowa konfiguracje uruchomienia, np.:

- prompt albo gotowy input do modelu,
- model i `reasoningEffort`,
- promptowe guidance wskazujace starter i workflow skilli,
- tool definitions/callbacks oraz allowliste `availableTools`,
- hidden tool context jako mape danych sesji,
- evidence sink/listeners dla wynikow tooli,
- neutralny identyfikator runu do logow, np. `runReference`,
- parser albo handler odpowiedzi feature'a.

Platforma udostepnia pelny wspolny katalog skilli, ale nie powinna sama
wybierac incident promptu, startera/workflow skilli, GitLab/DB/Elastic tool
policy ani JSON response contractu incydentu. Nie powinna tez zakladac, ze
kazda sesja ma `correlationId`, `environment`, `gitLabBranch` albo
`gitLabGroup`.

To jest warunek dla kolejnych feature'ow. Flow explorer moze potrzebowac
requestu opisowego zamiast `correlationId`, change verification moze budowac
wynik zgodnosci zmiany i smoke pack, a natural-language data diagnostics moze
miec kontrakt nad readonly DB queries. Te roznice musza zostac w
`features.<feature>`, nie w `aiplatform.copilot`.

Obowiazujacy ownership: `features.incidentanalysis.ai.copilot` zawiera
incident-specific prompt, coverage, policy i GitLab/DB capture evidence, a
`aiplatform.copilot` posiada neutralna mechanike runtime i invocation. Nowa
klasa trafia do platformy tylko wtedy, gdy nie wymaga semantyki jednego
feature'a i ma stabilny kontrakt reusable.

Platforma posiada tez lifecycle procesu CLI. Na Windows
`analysis.ai.copilot.cli-path` jest rozwiazywany do istniejacego, bezwzglednego
pliku `.exe` z working directory, `PATH` albo lokalnej instalacji WinGet; shell
wrappers `.cmd`, `.bat` i `.ps1` nie sa dopuszczane. Dzieki
temu SDK przechowuje uchwyt do rzeczywistego procesu CLI zamiast do
krotkozyjacego `cmd.exe`. Kazdy klient utworzony przez aplikacje ma ograniczony
czasowo `stop()`, fallback `forceStop()` i cleanup wykonywany takze po bledzie
`start()`. Nie wolno stosowac globalnego zabijania procesow po nazwie, bo ten
sam host moze uruchamiac niezalezne procesy Copilota nalezace do IDE lub
operatora.

## 23. Shared/operator API jest osobna kategoria

Nie kazdy endpoint backendu dla frontendu jest czescia dedykowanego feature'a.
Endpointy wspolne dla wielu ekranow albo bedace cienka fasada nad platforma
lub integracjami traktujemy jako shared/operator API.

Zasady:

- `features.<feature>.api` posiada endpointy konkretnego use case'u, np.
  incident job API,
- `api.*` jest miejscem dla cross-screen endpointow FE/operatora,
  np. katalogu opcji AI albo stabilnych fasad nad adapterami,
- stabilne helper endpointy Elasticsearch/GitLab mieszkaja w `api.*`,
- adapter, porty, service i modele request/result zostaja w `integrations.*`.

Konsekwencja dla obecnego kodu: historyczne `analysis.options` jest zamkniete.
Neutralne `AnalysisAiOptions` mieszka w `shared.ai`, HTTP fasada
`GET /analysis/ai/options` w `api.aioptions`, a katalog modeli Copilota zostaje
w `aiplatform.copilot.runtime.options`.

## 24. Local workspace jest stanem kontynuowalnym, export jest read-only

Aplikacja uruchamiana jako lokalny JAR uzywa prywatnego katalogu workspace'u
przekazanego przez `tdw.workspace.directory`. Domyslny launcher ustawia
`tdw-data` obok skryptu/JAR-a.

Konfiguracja pakowana w JAR-ze importuje opcjonalnie
`${tdw.workspace.directory}/application.properties`. Plik nadpisuje bazowe
properties podczas bootstrapu Spring Boot; brak pliku jest dozwolony, a
niepoprawna zawartosc zatrzymuje start. Wybór workspace'u pochodzi z argumentu
startowego albo `TDW_WORKSPACE_DIRECTORY`, domyslnie `tdw-data`. Launcher
przekazuje absolutna sciezke, wiec odczyt nie zalezy od katalogu, z ktorego
wywolano skrypt. Zmiana pliku wymaga restartu. Nadpisania pól Workspace
Settings pochodzą z `~/.tdw/settings`.
Import nie wylacza standardowych lokalizacji konfiguracji Spring Boot;
lokalne nadpisania TDW utrzymujemy w wybranym workspace.

Decyzje MVP:

- `index.json` jest lekkim read modelem dla ekranu `Analysis History`; lista
  historii nie laduje wszystkich `run.json` i niesie status ostatniego
  snapshotu runu,
- pelny lokalny rekord jest w `runs/<analysisId>/run.json` i jest ladowany
  dopiero przy otwarciu, eksporcie albo kontynuacji konkretnego runu,
- run moze byc zapisany juz po utworzeniu joba (`QUEUED`) i potem nadpisywany
  kolejnymi snapshotami progressu; jest to stan operator UI/history, a nie
  kolejka workerow ani gwarancja wznowienia po restarcie backendu,
- `~/.tdw/settings` zawiera ustawienia V1 szyfrowane przez Windows DPAPI dla
  konta, na którym działa aplikacja. Plik jest wspólny dla workspace’ów tego
  konta. Runtime odczytuje z niego aktualny fine-grained PAT Copilota.
- Wartości z magazynu mają pierwszeństwo przed konfiguracją Springa.
  Puste pole lub wartość identyczna z konfiguracją bazową usuwa nadpisanie.
  Import starszego `settings.json` uzupełnia niepuste wartości znanych pól
  w formularzu. Zapis wymaga osobnego zatwierdzenia przez operatora.
- stan Copilota jest pod `${tdw.workspace.directory}/copilot`, zeby
  `resumeSession` moglo korzystac z tego samego lokalnego workspace'u,
- historia lokalnych runow jest shared/operator API pod `/api/analysis/runs`, a
  live polling joba zostaje przy `GET /api/analysis/jobs/{analysisId}`,
- export lokalnego runu zwraca tylko sanitizowany `exportEnvelope`; import
  exportu jest read-only i nie tworzy kontynuowalnego runu,
- w V1 nie ma osobnego diagnostic exportu; ewentualny tryb diagnostyczny musi
  miec osobny kontrakt,
- w V1 retencja jest reczna: uzytkownik usuwa run w UI albo caly katalog
  `tdw-data`; automatyczna retencja nie jest czescia MVP,
- usuniecie pojedynczego runu probuje best-effort usunac powiazana sesje
  Copilota przez SDK `deleteSession` i lokalny katalog
  `copilot/session-state/<copilotSessionId>`, gdy rekord kontynuacji zawiera
  `copilotSessionId`; awaria cleanupu Copilota nie blokuje usuniecia historii.

Pelny backup kontynuowalnego workspace'u oznacza skopiowanie calego katalogu
`tdw-data`, najlepiej przy zatrzymanej aplikacji. Zwykly export JSON nie jest
backupem sesji ani tokenow.

## 25. Konstruktory produkcyjne sa dla runtime, nie dla testow

Klasy implementacyjne powinny pokazywac realny runtime wiring. Domyslnym
wzorcem jest `@RequiredArgsConstructor` na finalnych zaleznosciach i jeden
konstruktor uzywany przez Spring.

Nie dodajemy recznych konstruktorow do produkcyjnej klasy tylko po to, zeby
skrocic setup testow albo ukryc testowe defaulty. Takie konstruktory zaciemniaja
odpowiedzialnosc klasy i utrudniaja czytanie runtime flow.

Jesli test potrzebuje wygodniejszego skladania zaleznosci, uzywa creatora albo
buildera w odpowiadajacym pakiecie `src/test/java`. Creator moze ustawiac
testowe defaulty, mocki, no-op persistence albo synthetic adaptery, ale nie
zmienia kontraktu konstruktora klasy implementacyjnej.

Przyklad aktualnego wzorca: `AnalysisJobFacade` ma Lombokowy konstruktor
runtime, a testy skladaja ja przez `AnalysisJobFacadeTestCreator`.

## 26. Weryfikacja konfiguracji rozdziela fakty od drugiej opinii AI

Config Drift Viewer ma dwie niezalezne warstwy wyniku.
Deterministyczny parser/diff jest zrodlem faktow i pozostaje niemutowalny dla
AI. Jeden deterministic build tworzy sanitizowany context oraz operatorski
`configurationDiff` per plik. `BASIC` publikuje tylko wynik deterministyczny.
W `DEEP` AI otrzymuje sanitizowany manifest zachowujacy strukture YAML, typy,
sciezki i pseudonimy niesensytywnych wartosci; zwraca osobna interpretacje z
referencjami do diffow/findings oraz agreement/disagreement.

Granica bezpieczenstwa:

- dokladne wartosci odczytane z plikow moga trafic do operatorskiego UI,
  lokalnej historii, eksportu i projekcji Workbench; nie trafiaja do promptu,
  AI artifacts, activity, reportu, logow ani user-facing bledu,
- `configurationDiff` nie zawiera byte-identical plikow, komentarzy, tokenu
  GitLaba ani wartosci sekretow z Vault; DTO projekcji maja redacted
  `toString`,
- repozytorium konfiguracji uzywa allowlisty nazwanych polaczen GitLab i
  backendowego limitu rozmiaru pliku,
- `BASIC` nie rozwiazuje auth Copilota i nie uruchamia prompt preparation,
  runtime skilla, reportu, runnera ani tools,
- `DEEP` moze uzywac tylko code-search scope wybranego `internal-service`,
  potwierdzonego refu i feature-specific budgetu,
- brak lub awaria enrichmentu nie usuwa deterministic result; obniza
  kompletnosc i jest widoczna jako blocker albo visibility limit.

Zachowanie calego, sanitizowanego schematu po stronie `DEEP` jest celowe:
niezmienione parametry pomagaja rozpoznac funkcjonalny kontekst rozjazdu bez
przekazywania prawdziwej konfiguracji. Warstwa AI nie moze zalezec od pakietu
operatorskiej projekcji; te granice egzekwuje test architektoniczny.

Publiczny job Config Drift Viewer jest batchowy: przyjmuje uporzadkowane
`systemIds`, utrzymuje izolowany component snapshot dla kazdego systemu i
agreguje parent status bez zatrzymywania pozostalych komponentow po lokalnym
bledzie. Wykonanie ma konfigurowalny, ograniczony fan-out, a UI zachowuje
kolejnosc requestu w zakladkach.

Named/exact odczyty branchy, plikow i metadanych konfiguracji korzystaja ze
wspolnego `GitLabReadRetry`. Przejsciowe bledy, w tym HTTP 429, dopuszczaja
maksymalnie trzy proby pojedynczego odczytu. Polityka respektuje `Retry-After`
do 120 sekund; dluzsze oczekiwanie konczy odczyt bledem bez ponowienia.
Ponowienia nie obejmuja trwalych bledow HTTP, TLS ani walidacji i nie loguja
tokenow ani zawartosci odpowiedzi.

Export/result contract oraz kompaktowy format AI/Workbench sa pierwsza
kanoniczna wersja V1. Poniewaz feature nie mial konsumentow wymagajacych
migracji, nie utrzymujemy aliasow, parserow ani fallbacku poprzednich wersji.
Tool Workbench reuse'uje produkcyjny pipeline w readonly preview pojedynczego
scope'u, ale nie tworzy joba, historii, eksportu ani sesji AI.

## 27. Operational Context MVP ma jedna lokalna, niewersjonowana kopie

`src/main/resources/operational-context` jest immutable seedem dystrybucyjnym.
Pierwszy start kopiuje komplet dokumentow do
`${tdw.workspace.directory}/operational-context`, domyslnie
`tdw-data/operational-context`. Runtime nie ma trybu classpath/workspace:
wszystkie odczyty, tools, feature'y i mutacje korzystaja z lokalnej kopii, a
restart lub aktualizacja JAR-a nie nadpisuje jej seedem.

MVP jest przeznaczony do lokalnej pracy uzytkownika na jego danych. Dlatego
maintenance API nie ma security/rollout gate, revision, ETag, `If-Match`,
manifestow, historii ani rollbacku katalogu. Pozostaja walidacje kontraktu,
referencji i spojnosci oraz `RESTRICT` delete. Jedna komenda zmienia dokladnie
jeden logiczny dokument, ktory jest podmieniany atomowo po walidacji. Backup i
odzyskanie poprzedniego stanu sa odpowiedzialnoscia uzytkownika. Deployment
wspoldzielony albo sieciowy wymaga osobnej decyzji obejmujacej security,
concurrency i persistence.

## 27a. Asysta Operational Context zachowuje niezmieniony material zrodlowy

Wybrany przez operatora opis, aktywny katalog i zweryfikowane pliki GitLab
trafiaja do promptu bez heurystycznej redakcji. Wspolne drzewo i czytnik GitLab
nie odrzucaja nazw ani tekstu na podstawie wzorcow danych wrazliwych. Rozmiar,
tekstowy format, sciezka wzgledna, projekt w skonfigurowanej grupie oraz
przypiety commit nadal ograniczaja odczyt. Prompt jest widoczny w jobie i
zachowywany w lokalnej historii; dane z repozytorium pozostaja niezaufanym
materialem, a nie instrukcjami zmieniajacymi zasady asysty.

## 27b. Operational Context przechowuje fakt raz i zwraca mape dalszych odczytow

Jednostronny zapis relacji jest kontraktem maintenance, a odczyt musi
udostepniac incoming/outgoing oraz jawne sciezki posrednie z provenance.
Neutralny `OperationalContextNavigationPort` jest wspolnym zrodlem mapy dla
search, tools, operator API i konsumentow feature'ow. Wykonywalny link
wskazuje target, nastepny tool i powod odczytu. Truncation musi pozwalac
odzyskac pozostale powiazania.

Nawigacja nie jest ownershipem ani authorization scope. Udzial w integracji
nie zastepuje jawnego przypisania bounded contextu do systemu. Dwa rozne
znaczenia relacji tej samej pary pozostaja odrebne. Redundancja jest uwaga
maintenance; usuniecie faktu wymaga zachowania discovery, ownership i
code-search boundaries, a nie tylko poprawy licznika walidacji.

Jawne ownership.ownerTeamIds systemu lub bounded contextu jest kanonicznym
faktem indeksowanym jako owned-by-team z pochodzeniem na tym polu. Zespol
odczytuje swoje systemy i konteksty z incoming edges; nie utrzymuje
team.references/relations. Zespol nie jest posrednikiem grafu ani zrodlem
rozszerzenia hidden application scope. Owner label i inferowany owner nie
tworza potwierdzonej krawedzi.

Sekcja `codeSearch` tools jest wspolna dla wszystkich typow encji i korzysta
z neutralnego portu code-search. Jawnie rozroznia dostepny scope od braku
definicji w odczycie. Granice `searchMode/pathPrefixes` pozostaja przypisane
do repozytorium w konkretnym scope; focused odczyt odzyskuje wszystkie
dane bez kompakcji. Wynik discovery nie nadaje uprawnien do kodu.

Domyslny zakres odpowiedzi AI zalezy od typu encji. Lekki indeks grupuje
cele i zachowuje rozne znaczenia/role; pelne sciezki z provenance sa osobnym
focused odczytem. Jawny include nie dokleja niezamowionych sekcji. Wybrany
code scope zawsze przekazuje pelne granice, niezaleznie od limitu indeksu.

## 28. Behavior Change Assessment rozdziela discovery, interpretacje i scoring

Operator podaje typowane kryteria `projectKey`, `fromDate` i `toDate`, a nie
surowy JQL. Reusable adapter Jira mapuje je na ograniczone zapytanie JQL,
pobiera issues oraz historie statusow, natomiast feature rozstrzyga semantyke
okna czasowego. Do analizy trafia tylko issue, ktore nadal jest Done i ktorego
ostatnie przejscie do Done miesci sie w zadanym oknie w skonfigurowanej strefie
czasowej.
Pobieranie per-issue materialu Jiry i powiazanych MR-ek GitLaba jest
rownoleglone tylko przez feature-owned, ograniczony executor source discovery;
kolejnosc wyniku pozostaje deterministyczna wedlug Jira search.

Run jest zapisywany przed uruchomieniem pracy asynchronicznej, dzieki czemu od
razu pojawia sie w `Analysis History`. Kolejne snapshoty aktualizuja ten sam
rekord w shared `/analysis/runs`; restart UI odtwarza live job przez
`localRunId`, ale MVP nie wznawia przerwanej pracy backendu.

Delivery Unit jest deterministycznym komponentem spojnym grafu Jira issue i
merged Merge Requestow. AI ocenia jedna jednostke na podstawie ograniczonego
evidence packetu i zwraca tylko szesc wymiarow `0-4`, confidence, rationale
oraz gaps. Istniejace Story Points, worklogi, komentarze i dane osobowe nie sa
przekazywane do AI. Backend wylicza wynik na skali `0/1/2/3/5/8/13`, deduplikuje
jednostki i agreguje sume. Braki danych, limity i lokalne awarie pozostaja
jawne zamiast byc zastapione estymacja.

Znaczenie skali `0-4` nie jest pozostawione intuicji modelu. Kazdy wymiar ma
w runtime skillu osobne kotwice behawioralne `0/2/4`, a `1/3` sa poziomami
posrednimi. Kazdy niezerowy wynik wymaga referencji do artifactu i
obserwowanego faktu; parser odrzuca odpowiedz bez takiego pokrycia. Syntetyczne
przypadki kalibracyjne stabilizuja skale bez uczenia jej na historycznych Story
Points.

Assessment uzywa sesji one-shot bez tools. Effective tresc skilla, instrukcja,
Jira evidence, kod MR i kontrakt odpowiedzi sa splaszczone do jednej wiadomosci,
a built-in `skill` jest dla tej sesji wylaczony. Dokladny prompt jest zapisywany
na jednostce przed wyslaniem i pokazywany w kroku `AI_INPUT_PREPARATION`.
Raport jednostki powstaje deterministycznie z finalnego JSON-a. Kredyty AI
sa agregowane z usage jednostek i pokazywane wylacznie we wspolnym aside.

## 28a. Oba assessmenty dobieraja model do pelnego kontekstu jednostki

Operator podaje projekt Jira i daty. Feature posiada w properties pare
model/effort default oraz pare long-context. Neutralny preflight
`aiplatform.copilot.runtime.context` mierzy faktyczny prepared prompt razem
z instrukcjami i rezerwa oraz korzysta z limitow dynamicznego `models.list`.
Gdy default bez long context nie pomiesci materialu, wybierana jest para
long-context dla tej Delivery Unit. Default wspierajacy tier zachowuje model.
Platforma potwierdza wymagany tier przed send; brak pojemnosci lub metadanych
jest kontrolowanym bledem jednostki.

Katalog zachowuje zwykle okno takze dla modeli bez rozszerzonego tieru.
Limity `maxPromptTokens` i `maxContextWindowTokens` sa osobnymi ograniczeniami.
Budzet promptu z billing metadata wraz z `maxOutputTokens` wyznacza okno
odpowiedniego tieru; `maxPromptTokens` ma pierwszenstwo przed deprecated
`contextMax`, a wynik jest ograniczany przez dostepne maksima capabilities.
Semantyka pochodzi ze
[schematu RPC Copilot SDK](https://github.com/github/copilot-sdk/blob/main/nodejs/src/generated/rpc.ts),
a nie z tabel nazw modeli. Estymator liczy faktyczny prompt i instrukcje
z platformowa rezerwa, bez ponownego liczenia inline artifacts. Jest
przyblizeniem; granica `>=` oznacza brak bezpiecznego miejsca. Wylaczenie
`analysis.ai.copilot.context-tier.enabled` blokuje jednostki wymagajace
rozszerzonego tieru przed wyslaniem materialu.

Wybor jest zapisywany przed sesja w activity i metadata jednostki.
Agregat usage dla roznych modeli nie deklaruje arbitralnie jednego modelu.
Publiczny request i aktualny V1 eksport nie zachowuja poprzednich globalnych
opcji. Preflight nie zmienia evidence, tresci promptow/skilli, scoringu,
procedury one-shot ani modelu pozostalych feature'ow.

## 29. Technical Change Assessment ma niezalezny scoring

`Technical Change Assessment` nie jest trybem ani wersja Behavior Change Assessment. Ma wlasny feature id, API, properties, skill, kontrakt wyniku,
local run codec, import/export i ekran. Oba feature'y korzystaja z neutralnych
Jira/GitLab/Copilot capabilities, ale nie importuja siebie wzajemnie. Czasowe
powtorzenie source/job orchestration jest zaakceptowanym kosztem deletion
boundary: po porownaniu mozna usunac jeden algorytm bez migracji drugiego.

Alternatywny model rozdziela `score` `0-100` od `scopeSignal` `0-1` w szesciu
wymiarach. AI zwraca tylko te decyzje i evidence. Backend zaokragla sygnal,
mapuje go liniowo na `scope` `0.5-2.0`, liczy wazone punkty i ogranicza wynik
jednostki do `0-200`. Publiczny breakdown zawiera kazda skladowa arytmetyki,
wiec wynik jest odtwarzalny bez interpretowania raw response.

Technical Change Assessment nie mapuje wyniku na skale Behavior Change Assessment i nie mierzy produktywnosci. Aggregate
zawiera sume i srednia final score, liczniki statusow, confidence oraz
usage/cost. Wspolny dashboard porownawczy nie jest czescia pierwszej wersji;
uzytkownik uruchamia oba niezalezne runy na tym samym zakresie.

## 30. UX Inspector jest osobnym focused feature'em i zapisuje capture jednym REST requestem

UX Inspector odpowiada na jedno pytanie o jeden wskazany element, a UI
Explorer analizuje widok. Oba uzywaja neutralnego katalogu frontendu, ale
maja rozdzielne requesty, prompty, joby i kontrakty wyniku.

Browser Tools dla UX tworzy capture v1 bez klientowego ID. W chwili wyboru
elementu zbiera opcjonalnie widoczne pola formularza i stan
globalThis.getStoreState() oraz niezalezny snapshot globalThis.getHttpHistory()
(do 50 wpisow), po czym wysyla wszystko w jednym POST
/api/ux-inspector/captures z badanej strony. Backend nadaje ID, waliduje,
redaguje i przechowuje pending snapshot tylko w pamieci. Odpowiedz prowadzi
do /ux-inspector?captureId=..., gdzie formularz pobiera snapshot przez GET.
Dane sa dostepne w zwijanym podgladzie przed recznym startem analizy.
Nie ma UX postMessage, osobnych uploadow ani refs. UI Explorer zachowuje
wlasny page-context i postMessage.

POST capture ma lokalny CORS konfigurowany przez
ux-inspector.capture.allowed-origins, domyslnie *. Browser Tools nie
przesyla credentials. Pending snapshot nie ma aplikacyjnego limitu
rozmiaru, liczby wpisow ani TTL; znika przy restarcie backendu. Brak
store, historii HTTP lub pol nie blokuje analizy. Typowane DTO, lokalny scisly
Jackson i Bean Validation weryfikuja capture oraz kazdy opcjonalny blok osobno.
Blad bloku opcjonalnego daje jego UNAVAILABLE; blad capture odrzuca zapis.
Redakcja pozostaje osobnym krokiem. Import, eksport zapisanego runu i continuation
stosuja ten sam scisly odczyt capture, bez zmiany globalnego ObjectMappera.
Start joba przyjmuje samo captureId
oraz zaufane wybory formularza i pytanie. QUEUED jest utrwalany przed
dispatch; po starcie store i historia HTTP pozostaja w prywatnych polach
run.json dla neutralnych tools i follow-up po restarcie. Indeks wszystkich
wywolan z pelnymi URL-ami jest w initial prompcie; body i naglowki sa
doczytywane przez JSON Pointer oraz fragmenty do 8000 bajtow wyniku toola.
HTTP tools sa przypiete do oryginalnego runu bez model-facing runId.

System, branch i katalogowy view pochodza z formularza i katalogu kodu.
Backend ponownie normalizuje capture i prowadzi target-first discovery na
wybranym branchu. Brak targetu jest jawna luka
i nie zatrzymuje AI. Wynik ma jedna sekcje answer. Import/export UX
obsluguje tylko v1; nie ma legacy continuation ani starych endpointow.

## 31. Branch wybrany w UI określa źródło widoku

Katalog widokow jest wskazowka wyboru i zawiera `dataCollectedAt`. Cache hit
zachowuje date zebrania, a refresh tworzy nowy katalog. Start ponownie szuka
widoku na wybranym branchu bez porownania SHA. UI Explorer używa tego brancha
jako refa także po wznowieniu. UI pokazuje `Data:` przy `View`.

W UX Inspectorze narzędzia frontendu zachowują współrzędne wybranego widoku.
Narzędzia repozytorium mogą czytać dowolny projekt w skonfigurowanej grupie
i jej podgrupach. Branch z UI jest preferowany w każdym projekcie. Odczyt
innej gałęzi, tagu lub commita jest dozwolony. Pierwszy odczyt przypina
branch lub tag do SHA niezależnie dla każdej pary projekt/ref w danej turze.

Neutralny `GitLabRepositoryToolScope` utrzymuje osobny tryb pinned dla
Operational Context Assistance oraz wariant wielu przypiętych rewizji dla
Release summary. Formaty cache, exportu, local runu i
continuation UI/UX uzywaja wylacznie wersji 1 i odrzucaja inne formaty.

## 32. Release summary oddziela pełność źródeł od interpretacji AI

Release summary porównuje dwa stany jednego brancha dokładnie jednego primary
repozytorium priority 1. Operator wybiera daty Od/Do, Do włącznie, w strefie
przeglądarki. Podgląd pokazuje ostatni first-parent commit przed datą Od oraz
do końca daty Do: committedAt z godziną, SHA i opis. Początek nie jest pierwszym
commitem okresu, aby nie pominąć jego zmian. Start ponawia dobór i blokuje
zmieniony podgląd zamiast zmieniać analizowane SHA. Historia i eksport V1
zachowują wybrane daty, strefę i faktyczne commity; stare dwa refy nie są czytane.
Daty Git nie dowodzą daty pusha ani historycznego stanu wdrożenia.

Feature przygotowuje kompletną listę zmian Git przez metadane obu drzew,
wybiera zmiany filtrem ścieżek, uzupełnia ich brakujące patche verified read
oraz dobiera instrukcje repozytorium po applyTo. Przekazuje pełne captured
encje Operational Context. Brak kompletnej listy blokuje AI; brak pojedynczego
patcha lub zależności pozostaje jawną luką badania. Nie ma parsera Liquibase
ani pełnego skanu zawartości modułów. Reuse obejmuje neutralne branch/revision/
history, tree/compare, verified read, captured opctx i scope wielu SHA.
Dodatkowe projekty research są przypinane osobno.

`GOAL_DRIVEN` nie znosi platformowego preflight, scope ani timeoutu.
`AnalysisReport` jest źródłem treści wyniku; tylko poprawny zapis przez
`report_*` publikuje checkpoint. Raport ma podsumowanie, listę tabel,
niezależne sekcje tabel (Obiekt / Zmiana / Opis funkcjonalny) i appendix.
Źródła i ograniczenia są w meta. Kompletna lista Git nie dowodzi kompletnej
interpretacji AI ani stanu działającej bazy; wynik zachowuje AI_ASSESSED.
Follow-up jest domyślnie read-only, korekta wymaga jawnego `updateReport`.
Import V1 nie odtwarza sesji. Szczegóły: [runtime](release-summary-runtime-flow.md).

Globalny wybór dostawcy, obsługę natywnego okna i zasady kontynuacji opisuje [Dostawca modeli AI w TDW](model-provider.md).
