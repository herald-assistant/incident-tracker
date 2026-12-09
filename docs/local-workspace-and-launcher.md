# Local Workspace I Launcher

TDW jest uruchamiane lokalnie jako JAR z prostym skryptem startowym. Skrypt ma
lezyc w tym samym katalogu co JAR i przekazywac backendowi katalog danych przez
property `tdw.workspace.directory`.

Domyślny adres backendu i gotowego frontendu w paczce to
`http://localhost:4200/`; launcher pokazuje i otwiera ten adres.
W trybie deweloperskim osobny Angular dev server działa na `4300` i używa
proxy do tego samego backendu na `4200`.

## Uruchomienie

Klikany launcher dla Windows:

```powershell
.\run-tdw.cmd
```

`run-tdw.cmd` jest cienkim wrapperem dla `run-tdw.ps1`; przekazuje do niego
wszystkie argumenty i uruchamia PowerShell z `ExecutionPolicy Bypass` tylko dla
tego procesu. Przy bledzie zostawia okno otwarte, zeby komunikat byl czytelny.

W interaktywnym terminalu launcher pokazuje pod bannerem TDW panel procesu
serwera zamiast stalego strumienia logow. Panel zawiera status startu, PID,
czas dzialania, adres aplikacji i sciezke logu. Dostepne skroty:

- `S` - zatrzymaj serwer i pozostaw panel otwarty,
- `R` - zatrzymaj biezacy proces i uruchom serwer ponownie,
- `O` - otworz adres dzialajacego serwera w domyslnej przegladarce,
- `L` - pokaz albo ukryj koncowke logow,
- `Q` - zabij proces serwera i zamknij launcher.

Zatrzymanie i restart koncza proces JVM w sposob wymuszony. Nie nalezy ich
wykonywac w trakcie zapisu waznego wyniku analizy. Logi z biezacego
uruchomienia trafiaja do `tdw-data/logs/tdw-server.log` oraz
`tdw-data/logs/tdw-server-error.log`.

Wlasciwy skrypt PowerShell mozna tez uruchomic bezposrednio:

```powershell
.\run-tdw.ps1
```

Dotychczasowy tryb z logami wypisywanymi bezposrednio w terminalu pozostaje
dostepny przez:

```powershell
.\run-tdw.ps1 -NoMenu
```

Skrypt automatycznie uzywa tego trybu takze wtedy, gdy wejscie albo wyjscie nie
jest interaktywnym terminalem, na przyklad przy przekierowaniu logow w CI.

Skrypt szuka JAR-a w swoim katalogu. Dla wygody developerskiej, gdy jest
uruchamiany z katalogu repozytorium, sprawdza tez `target/`. Jezeli znajdzie
wiecej niz jeden pasujacy JAR, mozna wskazac plik jawnie:

```powershell
.\run-tdw.ps1 -JarPath .\team-delivery-workspace-0.0.1-SNAPSHOT.jar
```

Te same argumenty mozna przekazac przez klikany wrapper:

```powershell
.\run-tdw.cmd -JarPath .\team-delivery-workspace-0.0.1-SNAPSHOT.jar
```

Domyslny katalog danych to `tdw-data` obok skryptu i JAR-a. Mozna go nadpisac:

```powershell
.\run-tdw.ps1 -WorkspaceDirectory .\my-tdw-data
```

Do sprawdzenia, jaki JAR i katalog danych zostana uzyte bez startowania
aplikacji, sluzy:

```powershell
.\run-tdw.ps1 -DryRun
```

albo:

```powershell
.\run-tdw.cmd -DryRun
```

Przy bezposrednim uruchomieniu JAR-a trzeba przekazac te sama property:

```powershell
java -jar .\team-delivery-workspace-0.0.1-SNAPSHOT.jar --tdw.workspace.directory=.\tdw-data
```

Spring Boot obsluzy tez zmienna srodowiskowa `TDW_WORKSPACE_DIRECTORY`, ale
rekomendowanym sposobem dla lokalnej paczki jest skrypt.

## Lokalna konfiguracja aplikacji

Opcjonalny plik `${tdw.workspace.directory}/application.properties` nadpisuje
wartosci z konfiguracji pakowanej w JAR-ze. Domyslnie jest to
`tdw-data/application.properties`. Import wykonuje Spring Boot podczas startu,
dlatego dziala przy uruchomieniu z launchera, bezposrednio z JAR-a oraz z IDE.

Launcher przekazuje absolutna sciezke workspace'u. Plik jest wiec wybierany
z katalogu wskazanego przez `-WorkspaceDirectory`, a domyslnie z `tdw-data`
obok skryptu, rowniez przy wywolaniu skryptu z innego katalogu. Przy starcie
bez launchera wzgledna sciezka workspace'u jest liczona od katalogu roboczego
procesu. Workspace wybiera sie argumentem startowym albo zmienna
`TDW_WORKSPACE_DIRECTORY`, przed odczytem pliku; nie nalezy zmieniac jego
wlasnej lokalizacji w tym pliku.

Przyklad lokalnej konfiguracji fikcyjnego CRM:

```properties
integrations.gitlab.named.connections.runtime-config.base-url=https://gitlab.example.com
features.config-drift-viewer.branches=dev,test,uat,zt
features.config-drift-viewer.repositories.crm-config.display-name=CRM configuration
features.config-drift-viewer.repositories.crm-config.connection-id=runtime-config
features.config-drift-viewer.repositories.crm-config.project-path=CRM/runtime-configuration
```

Token dla polaczenia `runtime-config` ustaw w sekcji Config Drift Viewer na
ekranie Workspace Settings. Lista komponentow pochodzi z lokalnego
Operational Context i wymaga `runtime.configurationDirectory` systemu.

Brak pliku jest dozwolony i pozostawia wartosci bazowe. Obecny plik nadpisuje
tylko podane ustawienia; bledna skladnia zatrzymuje start. Zmiany wymagaja
ponownego uruchomienia aplikacji. Argumenty CLI i zmienne srodowiskowe
zachowuja pierwszenstwo wynikajace z zasad Spring Boot. Wartosci z
`~/.tdw/settings` maja pierwszenstwo w polach obslugiwanych przez Workspace
Settings.

Plik nie jest generowany ani nadpisywany przy aktualizacji JAR-a. Mozna go
dolaczyc do prywatnej paczki w katalogu `tdw-data`; nie jest potrzebny osobny
plik w `config/`. Nie dolaczaj sekretow do udostepnianych paczek.

Import nie wylacza standardowego wyszukiwania konfiguracji Spring Boot,
w tym `config/application.properties`. Przy przenoszeniu lokalnych nadpisan
do `tdw-data/application.properties` usun ich stara kopie z `config/`, aby
nie utrzymywac dwoch zrodel tych samych ustawien.

## Co Powstaje Lokalnie

Po uruchomieniu przez `run-tdw.ps1` powstaje katalog:

```text
tdw-data/
```

Katalog Operational Context oraz bazowy katalog skilli Copilota sa
inicjalizowane przy starcie. Pozostale pliki i katalogi powstaja wtedy, gdy sa
potrzebne:

```text
tdw-data/
  application.properties    # opcjonalne nadpisania konfiguracji startowej
  index.json
  logs/
    tdw-server.log
    tdw-server-error.log
  copilot/
  operational-context/
    systems.yml
    processes.yml
    ...
  runs/
    <analysisId>/
      run.json
```

`index.json` jest lekkim indeksem UI dla ekranu `Analysis History`. Lista
historii czyta ten plik bez ladowania wszystkich pelnych runow.

`runs/<analysisId>/run.json` jest pelnym lokalnym rekordem runu. Jest ladowany
dopiero po otwarciu konkretnej analizy, eksporcie albo kontynuacji follow-up
chat.

`logs/` przechowuje standardowe wyjscie i bledy ostatniego uruchomienia przez
interaktywny launcher. Kolejny start albo restart zastepuje te pliki nowymi
logami.

`copilot/` przechowuje lokalny stan GitHub Copilot SDK/CLI, w tym material
potrzebny do kontynuacji tej samej sesji.

`operational-context/` jest tworzony przy pierwszym starcie przez skopiowanie
bundled seeda. Od tej chwili UI, tools i feature'y korzystaja wylacznie z tej
lokalnej, niewersjonowanej kopii. Aktualizacja JAR-a jej nie nadpisuje.
Aplikacja nie tworzy historii ani rollbacku Operational Context; backup polega
na skopiowaniu tego katalogu albo calego `tdw-data`.

## Zaszyfrowane ustawienia TDW

Pierwszy zapis z ekranu `Platform / Workspace Settings` tworzy
`C:\Users\<username>\.tdw\settings` w katalogu domowym konta, na którym
działa Java. Wszystkie workspace’y tego konta korzystają z jednego pliku.
Windows DPAPI szyfruje ustawienia, w tym fine-grained PAT Copilota i tokeny
integracji. Odczyt wymaga tego samego konta Windows i zwykle tego samego
komputera. Zapis ustawień na tym ekranie jest dostępny na Windowsie.

1. Wybierz **Import settings.json** na ekranie **Workspace Settings**.
2. Wskaż stary plik `tdw-data/settings.json`. Przeglądarka uzupełni tylko
   obsługiwane pola z niepustymi wartościami. Pozostałe wartości formularza
   zostają zachowane.
3. Sprawdź formularz i wybierz **Save settings**. Po potwierdzeniu zapisu
   możesz usunąć jawny plik użyty do importu.

## Dostep do GitHub Copilot

W `Platform / Workspace Settings` wpisz wlasny fine-grained PAT zaczynajacy sie
od `github_pat_` i zapisz ustawienia. Token konta uzytkownika wymaga uprawnienia
`Copilot Requests` zgodnie z [instrukcja GitHub](https://docs.github.com/en/copilot/how-tos/copilot-cli/set-up-copilot-cli/install-copilot-cli).
To jedyne zrodlo tokena dla nowych analiz i kontynuacji lokalnych runow.
Status `GET /api/auth/github/status` potwierdza, ze zapisano token o poprawnym
prefiksie; waznosc i uprawnienia sprawdza GitHub podczas wywolania SDK.
Zmiana PAT w Workspace Settings dotyczy kolejnych wywolan bez ponownego
laczenia konta.

## Local Workspace A Export

Local workspace jest prywatnym, lokalnym stanem aplikacji. Pozwala pokazac
historie analiz, otworzyc zakonczony run i kontynuowac follow-up chat, dopoki
aplikacja ma dostep do tego samego katalogu danych.

Export JSON jest read-only pakietem do podgladu albo dzielenia sie wynikiem.
Export nie zawiera `~/.tdw/settings`, starszego `tokens.json`, lokalnego
`copilotSessionId`, hidden context, stanu Copilota ani sciezek lokalnych.
Import exportu laduje wynik do UI bez zapisywania go jako kontynuowalnego runu.

Pelny backup robi sie przez skopiowanie calego katalogu `tdw-data`, najlepiej
przy zatrzymanej aplikacji. Zwykly export JSON nie jest backupem kontynuowalnej
sesji.

## Decyzje MVP

`Analysis History` korzysta z `/api/analysis/runs` i lokalnego `index.json`.
Polling live joba pozostaje przy `GET /api/analysis/jobs/{analysisId}`.

W V1 export ma jeden tryb: sanitizowany read-only JSON do podgladu albo
dzielenia sie wynikiem. Osobny diagnostic export wymaga osobnego kontraktu.

W V1 nie ma automatycznej retencji. Uzytkownik usuwa pojedynczy run w UI albo
caly katalog `tdw-data`.

## Usuwanie Danych

Usuniecie pojedynczego runu w `Analysis History` usuwa jego wpis z
`index.json`, katalog `runs/<analysisId>/` oraz, jezeli lokalny rekord ma
`copilotSessionId`, probuje od razu usunac odpowiadajaca mu sesje przez
GitHub Copilot SDK. Dodatkowo backend sprzata lokalny katalog
`copilot/session-state/<copilotSessionId>`, jezeli taki katalog istnieje pod
skonfigurowanym `analysis.ai.copilot.copilot-home`. Brak albo awaria cleanupu
Copilota nie blokuje usuniecia wpisu historii.

Usuniecie `tdw-data` usuwa:

- liste historii analiz,
- pelne lokalne `run.json`,
- mozliwosc kontynuacji follow-up chat dla tych runow,
- ewentualne stare pliki `settings.json` i `tokens.json`,
- lokalny stan sesji Copilota.

Po usunieciu katalogu aplikacja moze wystartowac od nowa, ale poprzednie lokalne
runy nie beda widoczne ani kontynuowalne.

Aby usunąć ustawienia wspólne dla konta Windows, usuń `~/.tdw/settings` przy
zatrzymanej aplikacji.

## Bezpieczenstwo

`tdw-data` moze zawierac wrazliwe informacje operacyjne, fragmenty promptow,
wyniki analiz, evidence i sekrety z ręcznie utrzymywanych plików konfiguracji.
Tego katalogu nie nalezy
commitowac, wysylac jako exportu ani kopiowac poza zaufane miejsce.

## Przygotowanie domenowego uwierzytelniania integracji

W pliku `tdw-data/application.properties` ustaw adresy API i pozostałe parametry wdrożenia. Umieść własne metody w `tdw-data/system-assistant/domain-scripts`. Przykładowo plik `jira.ps1` zostanie przypisany do Jiry przy starcie TDW. Inną nazwę wskaż w `analysis.jira.domain-script-file-name`. Na świeżej stacji z kompletem metod użytkownik wpisuje w Settings tylko PAT GitHub Copilot. Po dodaniu pliku podczas pracy wybierz **Odśwież metody**. [Nazwy domyślne wszystkich połączeń, kontrakt poświadczeń i zasady nadpisywania](architecture/http-api-authentication.md#metody-domenowe-w-workspace-settings).
