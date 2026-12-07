# Product Direction

## Cel produktu

Repo rozwija platforme do AI-augmented system analysis. Oznacza to, ze aplikacja
ma pomagac analitykom, operatorom i developerom rozumiec systemy przez
polaczenie:

- deterministic context gathering z systemow zewnetrznych,
- curated operational context,
- agent tools nad kodem, logami, runtime i danymi,
- sesji AI uruchamianych przez wspolna platforme,
- feature-specific kontraktow wyniku i workflow operatora.

Product-facing nazwa workspace'u w UI to `Team Delivery Workspace`. Ta nazwa
ma podkreslac, ze narzedzie wspiera codzienna prace calego zespolu
wytworczego, a nie tylko role analityczne. UI i nawigacja maja isc w kierunku
skills/capabilities-based organization: feature'y sa miejscem pracy nad
konkretnym rezultatem, reusable tools sa zapleczem diagnostycznym, a ustawienia
platformy dotycza samego workspace'u.

Pierwszym produkcyjnym feature'em jest analiza incydentu po `correlationId`.
Nazwa repo i czesc publicznych URL-i nadal odzwierciedlaja ten start, ale nie
definiuja juz granicy architektury. Kierunek produktu jest szerszy: jedna
platforma analityczna ma obslugiwac wiele sposobow zadawania pytan o system.

## Framing UI

Glowny shell UI jest zorganizowany wokol trzech grup:

- `Analysis Features` - dedykowane feature'y pracy operatora/zespolu:
  `Incident Analysis`, `Flow Explorer`, `Change Verification`,
  `Config Drift Viewer`, `Behavior Change Assessment`,
  `Technical Change Assessment`, `Delivery Trends`, `UI Explorer`,
  `UX Inspector`, `Release summary` oraz przyszle miejsce na Data Diagnostics.
- `Tool Workbench` - operator-facing laboratorium reusable capability:
  Elastic Logs, GitLab Source, Jira Source, Confluence Source, Database Tools
  i Operational Context. Te widoki sluza do testow, debugowania i recznego
  zebrania inputu; nie sa osobnymi feature'ami produktowymi ani nie powinny
  niesc logiki incydentu.
- `Platform` - startowy overview Team Delivery Workspace, customizacja oraz
  podglad platformowych zasobow: parametryzacja workspace'u, efektywny katalog
  `AI Skills` z edycja pojedynczego skilla, personalizacja, autentykacja,
  konfiguracja modeli i inne ustawienia platformy.

Topbar jest kontekstowy: pokazuje aktualny widok, breadcrumb i ewentualny
skompresowany `capabilityInfo` pod ikona info. Nie jest glowna nawigacja.

Route `GET /` jest spokojnym workspace overview pisanym jezykiem uzytkownika.
Ma pokazac, ze platforma automatyzuje zbieranie danych z wielu firmowych
zrodel, uklada je w zrozumialy kontekst i oddaje gotowe rezultaty do codziennej
pracy. Landing nie powinien tlumaczyc AI, tools, promptow, integracji ani
mechaniki platformy. Incident Analysis pozostaje osobnym workspace'em pod
`/incident-analysis`.

V1 UI ma byc jasny, prosty, korporacyjny i roboczy. Nie projektujemy
marketingowych hero, dekoracyjnych gradientow ani duzych kart opisowych jako
dominujacej kompozycji. Funkcjonalnosc i czytelnosc zlozonych analiz sa
wazniejsze niz efekt "cool".

Powierzchnie strony i pomocniczych paneli korzystaja ze wspolnych neutralnych
tokenow szarosci; niebieski pozostaje akcentem marki i interakcji. Sidebar i
etykiety uzywaja lzejszej wagi tekstu, a aktywna pozycja nawigacji zachowuje
wyrazne zaznaczenie. Etykiety formularzy zachowuja wielkosc liter z tresci.
Katalog AI Skills prezentuje wiersze oddzielone subtelnymi separatorami,
bez osobnych obrysow kazdego wiersza i ikony; focus klawiatury jest jawny.

Glowne panele korzystaja z krotkich, subtelnych cieni. Hover nieaktywnej
nawigacji ma neutralne tlo, biezacy ekran zachowuje niebieskie zaznaczenie,
a focus klawiatury ma osobny, kontrastowy obrys. Pozycje disabled nie
otrzymuja hoveru dostepnej akcji. Karty Overview zmieniaja powierzchnie
przy najechaniu bez przesuwania; logo i ikony maja delikatne cienie.

Formularze i filtry wszystkich ekranow analitycznych, Platform, Tool
Workbench oraz Operational Context korzystaja z neutralnych komponentow
`choice-select`, `text-field` i oprawy `form-field`. Standard obejmuje tez
wyszukiwarki, chat i tekstowe podglady kodu. Preferencje AI prezentuje
`ai-execution-controls`, ze wspolnym wygladem i komunikatami. Feature nadal
posiada dane, defaulty, walidacje biznesowa i request; komponent posiada
prezentacje i interakcje kontrolki. Oba assessmenty Delivery zachowuja
konfiguracje AI po stronie backendu.

Kanoniczny [standard UI i kontrolek](frontend-ui-standards.md) okresla
ownership, dobor komponentow, parametry, wysokosci 44/58 px, pojedynczy
wewnetrzny focus, stany pary model/reasoning i weryfikacje konsumentow.
Zmiana wygladu zachowuje istniejaca siatke i funkcjonalnosc ekranu.

## Spojnosc Feature UX

Dodawanie kolejnych feature'ow nie powinno oznaczac, ze uzytkownik uczy sie
od nowa tych samych czynnosci. Przekrojowe elementy workflow maja miec wspolne
modele, komponenty i mechanizmy prezentacji:

- przebieg runu i status krokow,
- tok pracy AI, tool calls, tool evidence i feedback tooli,
- follow-up chat po wyniku,
- usage/token/cost i limity widocznosci,
- import/export oraz stany empty/loading/error,
- powtarzalne drobne elementy rezultatu, np. sekcje evidence, source refs,
  visibility limits, confidence, warnings i next actions.

Udostepnianie merytorycznego wyniku na ekranach analiz ma jeden frontendowy
komponent `AnalysisShareMenuComponent`: ikona `share` otwiera menu Material z
kopiowaniem lub pobraniem Markdown oraz Markdown + Meta. Wspolny renderer
`AnalysisReport` zachowuje kolejnosc sekcji i oddziela tresc od referencji,
limitow widocznosci, otwartych pytan, luk i ostrzezen. Feature'y bez
`AnalysisReport` przygotowuja ten sam kontrakt dokumentu przez adapter.
Menu ma cztery akcje w stalej kolejnosci: kopiuj Markdown, kopiuj Markdown +
Meta, pobierz Markdown, pobierz Markdown + Meta. Warianty kopii i pobrania maja
identyczna tresc; bez wyniku akcje sa niedostepne. Udostepniany dokument nie
zawiera promptu, tokenow, kosztu ani technicznych danych runu.
Menu i jego overlay uzywaja globalnych tokenow wizualnych platformy.
Archiwalny JSON jest dostepny w Analysis History; dedykowany CSV ocen Delivery
pozostaje formatem danych dla trendow.

Glowny rezultat analizy moze i czesto powinien byc feature-specific, bo Flow
Explorer, Incident Analysis i Data Diagnostics odpowiadaja na inne pytania.
Jednak jego mniejsze klocki UI/UX powinny wpisywac sie w poznane juz wzorce,
zeby nowy feature byl rozszerzeniem workspace'u, a nie osobnym narzedziem z
wlasnym jezykiem interakcji. Jezeli drugi feature potrzebuje podobnego panelu
albo modelu zasilania, kierunek domyslny to wydzielenie shared modelu i
komponentu, a nie lokalna kopia.

## Rodziny feature'ow

### System Assistant — konfigurowalny asystent pracy

Konfigurowalny chat pracy w systemie: operator sam utrzymuje zestaw OpenAPI
YAML i skilli, a następna tura korzysta z bieżących treści bez restartu.
Browser Tools pozwala rozpocząć rozmowę w kontekście strony lub wybrać
wcześniejszą rozmowę z historii w tym samym panelu. Operator może podłączyć
API HTTP(S) dowolnego systemu, bez ograniczenia do lokalnego demo lub loopback.
Feature jest domyślnie wyłączony flagą
`system-assistant.enabled`. Profile przechowują przypisania do wspólnych
katalogów skilli/API. Pierwsza wiadomość przypisuje profil do rozmowy, a kolejne
tury korzystają z jego bieżących zasobów we wznowionej sesji SDK.
Browser Tools filtruje profile wzorcem URL z wildcardem `*`; pełny ekran
pokazuje wszystkie. Brak usuniętego zasobu daje ostrzeżenie w konfiguracji
profilu i nie blokuje rozmowy. Konfiguracja ma jeden aktualny zapis. Rozmowa obsługuje załączniki PNG/JPEG/WebP/GIF/BMP, PDF i DOCX, zachowywane przy runie i dołączane do wiadomości jeden raz. Auth obejmuje Basic, Bearer,
OAuth2, OIDC i SCRIPT, z formularzami inline i przypisaniem API–Auth w profilu, domyślnie No Auth. Rozmowy są trwale zapisywane w historii;
kontynuacja odtwarza kontekst, ale używa bieżących instrukcji i narzędzi. Jest to rozszerzenie platformy
o pracę operacyjną; pozostałe analizy zachowują swoje kontrakty.
Szczegóły: [runtime System Assistant](system-assistant-runtime-flow.md).

### Incident analysis

Operator wybiera Elasticsearch i podaje `correlationId` albo zalacza plik CSV
z logami. Moze opcjonalnie opisac obserwowany problem, na ktorym AI ma sie
skupic, rowniez gdy w logach nie ma jawnego bledu. System zbiera
deployment/runtime signals, code evidence i operational context, a AI zwraca
diagnoze, uzasadnienie oraz rekomendowany kolejny krok. Follow-up chat pozwala
dopytac o wynik i wykonac dodatkowe,
session-bound sprawdzenia przez tools.

Obecny publiczny kontrakt:

- `POST /api/analysis/jobs`
- `GET /api/analysis/jobs/{analysisId}`
- `POST /api/analysis/jobs/{analysisId}/chat/messages`

To jest pierwszy feature, a nie generyczny core dla pozostalych analiz.

### Flow explorer

Analityk pyta, jak przez system przechodzi konkretny request, proces albo use
case. Feature powinien umiec odkryc i opisac:

- entrypointy HTTP, eventy, kolejki, joby i workflow,
- komponenty wdrozeniowe i logiczne systemy,
- mikroserwisy, moduly, biblioteki i generated clients,
- bazy danych, tabele, encje i relacje,
- mechanizmy komunikacji oraz kolejnosc wywolan,
- luki widocznosci, ktore wymagaja doprecyzowania.

Naturalne capability reusable dla tego feature'a to GitLab tools, operational
context tools, Database tools, a w przyszlosci takze runtime/log tools, ale
prompt, result DTO, policy i UI powinny byc lokalne dla `features.flow...`.

Stale `OVERVIEW` wyniku dokumentuje aktualne zachowanie endpointu w dwoch
oddzielnych polach `Summary` i `Description`, gotowych jako szkic do recznego
przeniesienia do Swagger/OpenAPI. `Summary` ma okolo 20 slow, a `Description`
zwykle okolo 100 slow; zlozony endpoint moze wymagac dluzszego opisu.
Szczegolowe evidence, source refs i ograniczenia widocznosci pozostaja w meta
raportu oraz aktywnych sekcjach.

### Release summary

Dostępny tryb Liquibase porównuje dwa stany brancha aplikacji wybrane datami
Od/Do i dokumentuje każdą rozpoznaną zmianę tabel, kolumn, indeksów, ograniczeń i danych razem z jej
znaczeniem funkcjonalnym. Aplikacja oznacza system Operational Context oraz
jego jedno primary repozytorium priority 1 z jawnymi zakresami ścieżek.
Materiał jest zbierany deterministycznie; AI doczytuje kod i katalog oraz zapisuje tabelaryczny raport.
Odbiorca zna SQL, ale nie musi znać kodu ani Liquibase. Raport ma podsumowanie,
listę tabel i niezależne sekcje tabel z kolumnami Obiekt, Zmiana (ze szczegółami
SQL) i krótki Opis funkcjonalny. Źródła są w zwijanych metadanych, a informacje
wdrożeniowe w końcowym appendixie. Jeden nagłówek wskazuje branch i zakres dat,
a pod nim widoczne są rzeczywiste daty z godziną, opisy i SHA dobranych commitów.
Treść jest dostępna bez zakładek.

Pokrycie źródeł, udokumentowanie elementów i pewność funkcjonalna są osobnymi
informacjami. Historia zapisuje analizę od startu i pozwala wrócić do jej
postępu. Osobne kroki pokazują zmiany per plik i pełny prompt przed wywołaniem
modelu. Historia, chat, edycja oraz import/export używają wspólnego UX.
Flaga `release-summary.enabled` steruje nowymi analizami; odczyt zapisanych
wyników pozostaje dostępny. Tryb zmian kontraktów API nie jest zaimplementowany.
Kontrakt opisuje [runtime Release summary](release-summary-runtime-flow.md).

### Change Verification

Uzytkownik wskazuje zmiane i wybiera zakres weryfikacji. Feature laczy
material zadania, instrukcje repozytorium oraz evidence implementacyjne w jeden
kanoniczny rule ledger. Kazda regula autora wystepuje w wyniku dokladnie raz:
doslowny cytat i zrodlo sa nadrzedne, a normalizacja AI, outcome, evidence,
brakujacy dowod i rekomendowane dzialanie sa jej atrybutami. Reguly maja tylko
`SATISFIED`, `NOT_SATISFIED` albo `NOT_VERIFIED`; niezalezny `releaseImpact`
rozroznia brak wplywu, review i blocker.

Decyzja release jest wyliczana deterministycznie wyłącznie z regul zrodlowych:
`NEEDS_ACTION` ma pierwszenstwo przed `NEEDS_EVIDENCE`, komplet regul
spelnionych daje `READY`, a brak regul daje `INCONCLUSIVE`. Maksymalnie piec
dodatkowych kontroli AI mieszka w osobnej, domyslnie zwinietej kolekcji i nie
zmienia tej decyzji. Report jest deterministyczna projekcja tego samego ledgeru,
a nie drugim modelem wyniku tworzonym przez AI.

Change Verification utrzymuje jeden aktualny kontrakt eksportu/importu. W
fazie V1 zmiana tego kontraktu nie utrzymuje migratorow ani odczytu starszych
wersji feature'a; aktualna koperta `tdw.change-verification-export/v6` zawiera
`change-verification-result-v5`, a nieaktualny eksport jest jawnie odrzucany.

Dalsze inkrementy powinny wynikac z aktualnej, osobno opisanej potrzeby oraz
zatwierdzonego planu, a nie z kopiowania Incident Analysis albo Flow Explorera.

### Config Drift Viewer

Administrator porownuje runtime configuration jednego lub wielu
`internal-service` pomiedzy allowlistowanymi branchami srodowisk testowych.
Porownania komponentow sa izolowane i wykonywane rownolegle, a wynik ma
niemutowalny fundament
deterministyczny, a `DEEP` dodaje jawnie oddzielona druga opinie:

- niemutowalny, deterministyczny diff i findings z pokryciem zrodel,
- interpretacje AI jako druga pare oczu, z agreement/disagreement i jawnymi
  ograniczeniami widocznosci.

Tryb `BASIC` nie uruchamia AI: zwraca operatorski diff per plik z dokladnymi
wartosciami dostepnymi przez token operatora. Tryb `DEEP` korzysta dodatkowo z
sanitizowanego obrazu konfiguracji, systemu, code-search scope, kodu oraz
resolved ownership, aby wyjasnic znaczenie rozjazdu i wskazac handoff.
Repozytorium konfiguracji moze lezec na innej nazwanej instancji GitLab niz
kod; dokladne wartosci pozostaja po stronie operatorskiej i nie przekraczaja
granicy AI.

Readonly `Runtime Configuration` w Tool Workbench pokazuje source metadata,
operatorski diff, mapping, anonimizacje oraz dokladny AI-safe input tego samego
pipeline'u dla pojedynczego scope'u. Nie uruchamia modelu i nie jest batchowym
jobem ani historia analizy.

### Behavior Change Assessment

Operator wybiera projekt Jira i zakres lokalnych dat. Feature
wyszukuje issue aktualnie w kategorii `Done`, potwierdza ich ostatnie
przejscie do tej kategorii, pobiera jawnie powiazane zmergowane MR-y i buduje
unikalne Delivery Units. Wspolny MR laczy issue w jedna jednostke i nie jest
liczony wielokrotnie.

AI ocenia tylko ograniczony, przygotowany pakiet Jira/GitLab/Confluence, bez
narzedzi eksploracyjnych i bez danych personalnych. Backend deterministycznie
mapuje siedem wymiarow na skale Complexity Points `0/1/2/3/5/8/13`.
Suma jest zawsze prezentowana razem z coverage, confidence, visibility limits
i usage/cost; metryka nie mierzy czasu pracy ani wydajnosci ludzi.

Run jest zapisywany w `Analysis History` juz jako `QUEUED` i aktualizowany
wynikami czastkowymi. Feature korzysta z neutralnych Jira/GitLab ports,
platformy Copilota i shared run UI, ale posiada wlasny request, evidence,
policy, scoring, report i job state.

### Technical Change Assessment

To niezalezny assessment uruchamiany rownolegle z Behavior Change Assessment dla tych samych zakresow Jira. AI oddzielnie ocenia intensywnosc
`0-100` i semantyczny zakres `0-1` szesciu wymiarow. Backend liczy jawny
mnoznik zakresu `0.5-2.0`, wazone skladowe i finalny wynik `0-200`.

Feature ma wlasny endpoint, historie, skill, prompt, kontrakt, import/export i
ekran. Swiadomie nie reuse'uje feature-owned orchestration drugiego
assessmentu. Pozwala to porownac stabilnosc, evidence i koszt obu metod, a
nastepnie usunac jedna z nich bez migracji pozostawionej.

W obu assessmentach konfiguracja administracyjna okresla default oraz pare
model/effort dla long context. Przed analiza kazdej Delivery Unit platforma
konserwatywnie sprawdza pelny material; przy przekroczeniu zwyklego okna
modelu bez long context wybiera skonfigurowany model rozszerzonego kontekstu.
Operator widzi rzeczywisty model przy jednostce. Procedury oceny i scoring
pozostaja wlasnoscia poszczegolnych feature'ow.

### Delivery Trends

Uzytkownik laczy na zadanie biznesowe CSV z kolejnych runow jednego
assessmentu i oglada zmiane dostarczonej zlozonosci dziennie, tygodniowo,
miesiecznie albo kwartalnie. Widok deduplikuje issue, zachowuje addytywnosc
Delivery Units i pozwala filtrowac po zespole, autorze MR, typach issue oraz
datach. Wielokrotny wybor typow zachowuje pelna jednostke i semantyke OR, wiec
wynikow osobnych typow nie nalezy sumowac. Slupki, tabela, delty,
statusy i jakosc importu ulatwiaja odczyt trendu bez przygotowywania stalego
dashboardu albo zapisywania danych na serwerze.
Sekcja ocen czastkowych wyjasnia kompozycje zmiany: Scope zachowuje addytywny
rozklad punktow, a Assessment pokazuje profil `0-4` lub wazony wklad do
`score100`, nigdy pozorny rozklad progowych CP.

To frontendowy konsument obu niezaleznych assessmentow, a nie wspolna domena
ich scoringu. Jeden zestaw nie miesza algorytmow. Filtr autora oznacza udzial
w co najmniej jednym MR jednostki i pokazuje jej pelna zlozonosc; nie
przypisuje punktow osobie ani nie mierzy produktywnosci.

### UX Inspector

Uzytkownik wskazuje element na uruchomionej stronie przez efemeryczne TDW
Browser Tools, a nastepnie zadaje jedno konkretne pytanie, np. o walidacje,
pochodzenie danych, stan `disabled` albo skutek klikniecia. Na zaufanym ekranie
TDW potwierdza frontend, branch, view, model i reasoning effort. Feature
czyta wybrany branch bez przypinania SHA, deterministycznie rozpoznaje target,
wyprowadza jego source binding i rozszerza source research tylko w kierunku
wymaganym przez pytanie. Operator przed wskazaniem wybiera kontekst elementu
albo diagnostyke formularza; drugi profil zamraza wartosci bezpiecznych,
widocznych pol z calego dokumentu i ich stan walidacji, bez limitu liczby pol,
zawsze bez hasel, hidden/file fields i sekretow.
W obu profilach opcjonalne gettery aplikacji dostarczaja niezaleznie stan
store'a i historie ostatnich maksymalnie 50 wywolan HTTP. Jeden upload zapisuje
zamrozona obserwacje; operator moze przejrzec ja przed startem. AI otrzymuje
indeks historii z pelnymi URL-ami po redakcji i doczytuje wybrane dane po
sciezce JSON lub we fragmentach. Duze body oraz dane i metadane plikow z
historii HTTP pozostaja dostepne na zadanie, takze w kontynuacji po restarcie.
Brak lub blad pojedynczego bloku opcjonalnego nie zatrzymuje analizy.

UX Inspector jest rodzenstwem UI Explorera, nie jego profilem. UI Explorer
tworzy wielosekcyjna dokumentacje calego widoku, natomiast UX Inspector ma
wlasny job, kanoniczny prompt, tool policy, historie i report z dokladnie jedna
sekcja `answer`. Oba feature'y reuse'uja neutralny katalog frontendu,
GitLab frontend capability, platformowy report runtime i wspolny uklad run UI.
UX Inspector reuse'uje tez ogolne GitLab file-read tools; nie tworzy ich
feature-specific odpowiednikow. Poczatkowy prompt dostaje nazwy sciezek z
pierwszych czterech poziomow, pelna tresc repository-wide Copilot instructions
i katalog naglowkow project skills. Dostaje rowniez nieblokujacy focused pack
komponentow wybranej sciezki target -> komponent widoku, relacje tylko
pomiedzy nimi oraz ich pelne dostepne pliki TS/HTML. Target-first preflight nie
buduje pozostalego grafu ani rekurencyjnych dependencies przed AI; dalszy kod
jest doczytywany celowo przez neutralne repository tools.
Materialne skille sa doczytywane przez
neutralne file-read tools, ktore wraz z navigation/search maja read-only
dostęp do repozytoriów w głównej grupie GitLab i jej podgrupach.
Wzorce URL systemów pomagają powiązać żądanie HTTP z kodem backendu.
UX Inspector nie przygotowuje ani nie
klasyfikuje report references; niepotwierdzone twierdzenia pozostaja jawnymi
gaps albo visibility limits.
Browser Tools nie zawiera sekretow, nie ma uprawnien w tle i nie przekazuje
capture przez URL, storage lub kanal reczny.
Drugie dzialanie Browser Tools otwiera UI Explorer dla biezacego widoku bez
wyboru elementu. Przekazuje tylko zredagowany route path i tagi glownego
routowanego komponentu jako sugestie View; katalog dla wybranego brancha
pozostaje zrodlem potwierdzonego screenId.

### Functional logic explorer

Uzytkownik pyta o logike funkcjonalna konkretnego use case'u, procesu,
reguly biznesowej albo fragmentu domeny. Feature powinien laczyc kod,
operational context, glossary, bounded contexts i dokumentacje techniczna, ale
jego odpowiedz nie powinna byc incident diagnosis. Typowy wynik to opis
warunkow, wariantow, walidacji, regul, miejsc implementacji i otwartych pytan.

### Natural-language data diagnostics

Uzytkownik pyta o dane systemu jezykiem naturalnym. Feature powinien budowac
bezpieczny, readonly workflow nad Database capability:

- rozpoznac system, environment i zakres danych,
- odkryc tabele/kolumny/relacje przez typed tools,
- preferowac typed queries nad raw SQL,
- maskowac i limitowac wyniki,
- jawnie pokazywac ograniczenia widocznosci i ryzyko interpretacji danych.

Nie powinien reuse'owac incidentowego DB policy jako core. Incident analysis
moze uzywac DB tools do weryfikacji hipotez incydentu, a osobny data feature
moze miec wlasny kontrakt produktu, uprawnienia, audyt i UI.

## Model warstw

Docelowy podzial odpowiedzialnosci jest celowo powtarzany w dokumentacji i w
lokalnych `AGENTS.md`, bo to najwazniejsza decyzja utrzymaniowa repo:

```text
features.<feature>
  -> aiplatform
  -> agenttools
  -> integrations
  -> external systems

api shared/operator
  -> aiplatform / integrations / shared

shared/common
  -> male stabilne kontrakty i helpery
```

### `integrations`

Czyste capability do systemow zewnetrznych: porty, adaptery, properties,
modele request/result i services. Adapter ma byc reusable przez evidence
pipeline, tools, shared/operator API albo kolejny feature. Nie importuje
feature'ow, tools, platformy AI ani HTTP API.

### `agenttools`

Reusable tools/MCP nad integracjami. Definicje tools maja byc neutralne
funkcjonalnie, np. GitLab search, DB metadata albo `opctx_*` catalog browse.
Semantyka uzycia nalezy do promptu, skilla, policy i guidance konkretnego
feature'a.

### `aiplatform`

Platforma uruchamiania AI. Obecnie glownym runtime jest GitHub Copilot SDK.
Platforma zna lifecycle sesji, options, allowliste tools, hidden context,
invocation handler, policies, budget, usage i eventy techniczne. Nie zna
incident promptu, flow-explorer result DTO ani `correlationId` jako wymogu
platformowego.

### `api`

Shared/operator API dla frontendu i operatora, gdy endpoint jest wspolny dla
wielu ekranow albo jest fasada nad platforma/integracja. Przyklady:
`GET /analysis/ai/options`, `/api/database/*`,
`/api/operational-context/*`, GitLab/Elasticsearch helper endpoints.

Endpointy konkretnego use case'u zostaja przy `features.<feature>.api`.

### `features`

Dedykowane pionowe analizy. Feature dostarcza:

- publiczny request/response albo job/run API,
- source/evidence pipeline albo inny source gathering,
- prompt, skille i response contract,
- hidden tool context i tool policy,
- mapping artifacts/evidence/result na UI,
- follow-up chat, jesli jest czescia workflow.

Feature moze zalezec od platformy, tools i integracji. Platforma, tools,
integracje, shared i common nie moga zalezec od feature'a. Feature'y nie
powinny zalezec od siebie nawzajem.

Wspolne elementy job/run UI, activity trace, evidence, follow-up chat,
usage/cost i podobne kontrakty zasilajace frontend powinny trafiac do
`shared`/frontend `core` oraz wspolnych komponentow. Feature-specific zostaja
te pola i widoki, ktore niosa unikalna semantyke danego problemu.

## Zasada utrzymaniowa

Kazda nowa potrzeba powinna zaczynac sie od pytania:

```text
Czy to jest reusable capability, platform mechanics, shared/operator API,
czy feature-specific workflow?
```

Odpowiedz decyduje o pakiecie. Nie przenosimy klas do `shared` tylko po to,
zeby ukryc zla zaleznosc, i nie rozszerzamy incident analysis tak, jakby bylo
generycznym silnikiem analitycznym.

## Najwazniejszy dowod architektury

Flow Explorer, Change Verification, Behavior Change Assessment i
Technical Change Assessment sa
kolejnymi feature'ami obok Incident Analysis i stanowia praktyczny test, czy platforma nie jest tylko
przemianowanym incident trackerem. Kazdy obecny i kolejny feature:

1. ma wlasny request/result contract,
2. uzywa `aiplatform.copilot` przez neutralny run request,
3. wybiera reusable tools z `agenttools`,
4. korzysta z adapterow `integrations`,
5. nie importuje `features.incidentanalysis`,
6. publikuje przebieg przez wspolne modele run/activity/evidence,
7. reuse'uje wspolne modele i komponenty UI dla znanych elementow workflow,
   takich jak przebieg, AI activity, follow-up chat, evidence i usage.
