# System Assistant — obsługa

System Assistant korzysta z kontraktów OpenAPI i instrukcji utrzymywanych
przez operatora. Umożliwia zadawanie pytań, odczyt stanu, obliczenia
i zlecanie operacji udostępnionych w kontrakcie. API może wskazywać dowolny
poprawny host HTTP(S), w obsługiwanym podzbiorze OpenAPI 3.0.x/3.1.x.
Feature jest domyślnie wyłączony; uruchom TDW z
`--system-assistant.enabled=true`. Wybór adresu nasłuchiwania TDW jest
niezależny od tej flagi. AI wymaga skonfigurowanego PAT Copilota w Workspace Settings.

## Załączniki rozmowy

W zakładce Rozmowa i panelu Browser Tools przycisk spinacza dodaje wiele plików
PNG/JPEG/WebP/GIF/BMP, PDF lub DOCX. Są zapisywane przed następną wiadomością;
przed wysłaniem nazwy pojawiają się przy polu wiadomości. Przy przyjęciu
wiadomości nowe pliki są do niej przypisywane; ich nazwy widać nad tą
wiadomością, także po ponownym otwarciu rozmowy. Nie powtarzamy etykiet
przy kolejnych wiadomościach. Podczas zapisu i pracy AI dodawanie jest
zablokowane. Pliki pozostają dostępne w kolejnych turach i po ponownym otwarciu
rozmowy. Asystent przekazuje nowe pliki razem z ich wiadomością.
Usunięcie rozmowy usuwa także pliki; eksport ich nie zawiera.
PDF jest przekazywany jako obrazy wszystkich stron, jednakowo dla każdego
modelu. Asystent otrzymuje BMP jako bezstratny PNG. Oryginały PDF i BMP
pozostają przy rozmowie pod nazwami nadanymi przez operatora.
TDW nie ogranicza liczby ani rozmiaru plików i nie weryfikuje zgodności modelu;
faktyczny odczyt zależy od modelu oraz limitów CLI. Nie ma osobnego odtwarzania
niewysłanych plików po logowaniu.

## Konfiguracja

Po pierwszym uruchomieniu TDW otwórz w VS Code katalog `tdw-data/system-assistant`
(lub `system-assistant` we wskazanym workspace). Przy zatrzymanej aplikacji
agent może w nim utworzyć lub poprawić kontrakt YAML, skill i przypisania
profilu. Pliki wczytają się przy następnym starcie. Przykład każdego pliku
znajdziesz w [README instalowanym w tym katalogu](../src/main/resources/system-assistant/README.md).

Otwórz `/system-assistant`. Ekran zaczyna od `Skilli` i ma sześć zakładek:
`Skille`, `Kontrakty`, `Auth`, `Profile`, `Rozmowa` oraz `Uruchamianie w systemie`.
W profilu pole „Instrukcja profilu” określa stałe zasady rozmowy. W zakładce `Skille` podaj „Kiedy używać” i dodaj instrukcje pracy
asystenta. W zakładce `Kontrakty` wybierz `Dodaj OpenAPI` i wskaż plik JSON lub YAML
swojego API. W modalu wybierz operacje, nadaj nazwę kontraktu i użyj
`Użyj wybranych operacji`. Do szkicu trafiają tylko wybrane operacje
i potrzebne im schematy. Kliknij `Zapisz konfigurację`, aby aktywować cały zestaw.
Następna przyjęta tura korzysta z aktualnie zapisanego zestawu.
Zmiana szkicu nie wpływa na chat przed zapisem. Tura już rozpoczęta kończy
pracę na swoim zestawie. Przycisk dodawania znajduje się nad każdą listą
obok liczby wpisów, bez powtórzonej nazwy zakładki. Ikona usuwania jest po
prawej stronie każdego wiersza. Wspólny pasek na dole pokazuje niezapisane
zmiany, komunikaty i błędy oraz grupuje import, eksport i `Zapisz konfigurację`
dla Skilli, Kontraktów, Auth oraz Profili. Zakładki wypełniają dostępną
szerokość równymi kolumnami; na wąskim ekranie można je przewijać strzałkami.
W każdej z tych czterech zakładek najedź na wiersz, aby zobaczyć uchwyt po lewej
stronie nazwy. Możesz za niego przeciągnąć wpis. Uchwyt pojawia się także po przejściu
do niego klawiszem Tab i otwiera menu z poleceniami „Przesuń w górę” i „Przesuń w dół”.
Przełączanie zakładek zachowuje szkic. Po wybraniu `Zapisz konfigurację` kolejność
wierszy jest odtwarzana także po restarcie i eksporcie.

Swagger UI pozwala przejrzeć parametry, odpowiedzi i schematy. Wyszukiwanie,
filtry metody/tagu i `Tylko wybrane` ułatwiają wybór. `Zaznacz wszystko`
obejmuje wszystkie dostępne operacje kontraktu, niezależnie od filtrów
i strony; `Odznacz wszystko` usuwa cały wybór. Niedostępne operacje mają
opis powodu. Anulowanie importu zachowuje poprzedni szkic.

Wiersz kontraktu ma akcje `Edytuj nazwę API`, `Podgląd`, `Eksportuj YAML` i `Usuń`.
Ołówek rozwija pole nazwy; zmianę utrwala wspólny zapis konfiguracji. Podgląd nie
wykonuje żądań do API. Aby zmienić zestaw operacji, usuń kontrakt ze szkicu
i zaimportuj nowy plik; oba kroki możesz aktywować jednym zapisem.
Licznik na belce pokazuje aktywne operacje zapisanego kontraktu, a tooltip
ich metody i ścieżki. Nowo dodany kontrakt ma zero aktywnych operacji do zapisu.

Ikony w dolnym pasku obok zapisu oferują `Importuj konfigurację` i `Eksportuj konfigurację`.
Eksport obejmuje cały bieżący szkic kontraktów, skilli, profili i Auth,
również niezapisany.
Import zastępuje szkic; wymaga `Zapisz`, aby aktywować zestaw. Niepoprawny
plik nie zmienia szkicu. Rozmowy, preferencje AI, logowanie do Copilota
i pamięciowe połączenia OIDC pozostają poza tym eksportem.
Przygotowanie przenośnego JSON-a przez agenta opisuje
[instrukcja tworzenia pliku do importu](system-assistant-configuration-authoring.md).

## Długie identyfikatory operacji

Długi `operationId` nie blokuje importu. Nazwa narzędzia ma do 64 znaków;
gdy trzeba, TDW skraca ją automatycznie i dodaje stabilny hash. Pełny
`operationId` pozostaje w dokumentacji, eksporcie i opisie narzędzia,
więc możesz używać go w instrukcjach. Zmiana kolejności albo wybór mniejszego
zestawu operacji nie zmienia wygenerowanej nazwy.

## Listy w parametrach query

Parametr query może być jednowymiarową tablicą tekstów, liczb lub boolean.
AI przekazuje np. `{"query":{"productIds":[101,102]}}`. Dla domyślnego
`style: form` i `explode: true` TDW wysyła `productIds=101&productIds=102`;
przy `explode: false` wysyła `productIds=101,102`. Elementy są kodowane osobno
i walidowane zgodnie ze schema, także enum, uniqueItems i limity liczby.
Opcjonalny parametr można pominąć. Pusta tablica jest odrzucana przed HTTP;
tablice zagnieżdżone i null nie należą do tego zakresu.

## Generyczne wywołania na hoście kontraktu

[Przykładowy YAML Jira](examples/system-assistant/jira-generic-http.yaml)
udostępnia GET, POST, PUT, PATCH i DELETE dla ścieżki wybranej przez AI.
Podmień przykładowy host w servers i przypnij API oraz Auth do profilu.
Kontrakt importuje się i wybiera jego metody w zwykłym modalu Kontrakty.

`x-tdw-catch-all: true` na wymaganym parametrze path string pozwala wstawić
wiele segmentów na końcu wzorca. Zwykłe OpenAPI opisuje metody, query object,
body i responses; tylko catch-all jest rozszerzeniem TDW. Przykładowe argumenty:

```json
{
  "path": {"resourcePath": "rest/api/3/issue/DEMO-1"},
  "query": {"params": {"fields": "summary,status", "expand": "changelog"}}
}
```

Query object z form/explode true rozwija mapę do parametrów URL. Wartości
to tekst, liczba lub boolean; listę można przekazać jako tekst CSV, a jawne
parametry query array nadal obsługują powtarzane klucze. Pusta mapa pomija
query. Kolizje nazw, null i zagnieżdżenia są odrzucane przed wysłaniem.

POST/PUT/PATCH oraz DELETE w OpenAPI 3.1 mogą mieć dowolną strukturę JSON
przez `schema: {}` i argument `body`. GET nie przyjmuje body. Odpowiedź
`*/*` zwraca status i JSON, tekst, wspierany plik jako zawartość wyniku narzędzia
albo obiekt z encoding=base64, contentType i data dla pozostałych danych binarnych.
Host, base path i Auth pozostają z konfiguracji.
Ścieżka nie przyjmuje URL, początkowego `/`, `%`, query/hash, backslash,
znaków sterujących i segmentów `.`/`..`. W query używaj osobnej mapy.
Metodę i skutki wybiera definicja operacji, nie argument AI; nadal obowiązuje
brak automatycznego ponawiania zapisów i blokada po nieustalonym wyniku.

## Pliki zwracane przez API

Pliki można sprawdzić bez uruchamiania AI w `Tool Workbench / File Reader`:
podgląd pokazuje wszystkie strony PDF i obrazy, a dla DOCX wyłącznie wynik
walidacji odczytu. [Szczegóły](architecture/file-reader-workbench.md).

Operacja może zwrócić PNG/JPEG/WebP/GIF/BMP, PDF lub DOCX. W YAML deklarujesz
odpowiedni MIME, np.:

```yaml
responses:
  '200':
    description: Dokument
    content:
      application/pdf:
        schema: {type: string, format: binary}
```

API powinno zwracać właściwy Content-Type. PDF trafia do AI jako obrazy wszystkich
stron, DOCX jako odczytany tekst i osadzone obsługiwane obrazy, a BMP jako
bezstratny PNG. Dla operacji zwracającej BMP zadeklaruj `image/bmp`.
Model dostaje zawartość w tej samej turze po wywołaniu narzędzia. Plik nie jest
zapisywany w załącznikach rozmowy; ponowne użycie wymaga kolejnego wywołania API,
które pobiera aktualny wynik. Adres URL w JSON sam nie uruchamia pobrania.

Jeżeli API zwraca `application/octet-stream` albo pomija Content-Type,
zamiast `application/pdf` zadeklaruj `application/octet-stream` z tym samym
`schema: {type: string, format: binary}`. Asystent rozpozna obsługiwany
format z bajtów. DOCX wymaga struktury ZIP z dokumentem Worda; zwykły ZIP
nie wystarczy. Nieobsługiwany format lub niezgodny konkretny Content-Type
zwraca `fileDelivery: FAILED`, zachowując status wykonanego HTTP.
Nie należy wtedy automatycznie powtarzać operacji zapisu.
Samo `*/*` ani nazwa z rozszerzeniem nie włącza takiego rozpoznawania.

## Certyfikaty API i dostawcy logowania

Backend respektuje wspólne ustawienie `integrations.http.ignore-ssl-errors`.
Przy false sprawdza certyfikat i nazwę hosta; przy true pomija te kontrole
dla API oraz OAuth2/OIDC, w tym tokenów, discovery i JWKS. Zmiana wymaga
restartu. Przeglądarka na stronie logowania ma własną politykę certyfikatów;
walidacja podpisu i tożsamości tokenów nadal obowiązuje.

## Wzorce tekstowe

Ograniczenie `pattern` jest zachowywane w schema i egzekwowane przed
wywołaniem API. Nieprawidłowy typ lub składnia regexu blokuje import.
Wzorzec bez `^` i `$` może pasować do fragmentu tekstu; TDW nie dopisuje
kotwic. Obsługiwana składnia wynika z silnika JDK w walidatorze networknt.

## Odpowiedzi tekstowe

Odpowiedź `text/plain` ze schema `type: string` jest obsługiwana przez SDK
i MCP. Treść trafia jako string do istniejącego pola `body` wyniku narzędzia.
TDW wysyła `Accept` z deklaracji OpenAPI, a odpowiedź odczytuje według
`Content-Type` i charsetu (domyślnie UTF-8). Tekst nie jest zamieniany na JSON
nawet wtedy, gdy wygląda jak JSON. Błędny application/json nadal jest błędem.
Odpowiedź jest odczytywana w całości, bez aplikacyjnego limitu rozmiaru body.
Nadal obowiązuje blokada po nieustalonym zapisie.

## Wysłanie załącznika do API

Wybierz profil z operacją przyjmującą plik, dodaj dokument w rozmowie i napisz, co ma z nim zrobić asystent. Możesz wskazać wcześniejszą wiadomość, np. „Wyślij ofertę z pierwszej wiadomości do folderu CRM-1”. Działa to również w panelu osadzonym i po otwarciu rozmowy z historii. Przy kilku pasujących dokumentach asystent zapyta o wybór.

API otrzymuje oryginał, również gdy model ogląda PDF jako obrazy stron. Kontrakt określa nazwy pól, metadane i typ żądania. Operacja może przyjmować jeden plik jako całe body albo formularz multipart z jednym lub kilkoma plikami. Podaj wymagane wartości biznesowe w rozmowie lub instrukcji profilu. Po utracie odpowiedzi przy zapisie sprawdź stan w systemie odbiorcy przed ponownym zleceniem.

## Operacje PATCH

Możesz importować i wybierać PATCH z JSON-em, body plikowym lub bez body.
Dla żądania JSON wysyłane są pola podane przez model zgodnie ze schematem requestu.
Required nadal obowiązuje. Auth i blokada po nieustalonym wyniku działają
jak dla pozostałych potencjalnych zapisów.

Wymagane nagłówki, cookies oraz JSON Patch i Merge Patch z odrębnymi media
types pozostają nieobsługiwane.

## Opcjonalne nagłówki

Deklaracja opcjonalnego header, np. correlationId, nie blokuje importu.
Brak required oznacza false. Nagłówek pozostaje widoczny w dokumentacji,
ale AI nie otrzymuje argumentu do jego podania, a TDW go nie generuje ani
nie wysyła. Panel uwag informuje, które nagłówki są pomijane. Wymagany
header nadal blokuje import. Autoryzacja z profilu Auth działa niezależnie.

## Kompozycja modeli i skutki operacji

Importer zachowuje `allOf`, `oneOf`, `anyOf`, discriminatory i mapy
z typowanymi wartościami. Rozwiń `Uwagi do wybranych operacji` w modalu,
aby zobaczyć ograniczenia kontraktu. Nakładające się warianty `oneOf` są
odrzucane przed wysłaniem żądania; brak mapping nie jest naprawiany przez
zgadywanie nazw typów. Formularz requestu i DTO odpowiedzi pozostają odrębne.

Przykład: `addProduct` może używać formularzy opartych na
`DefaultProductDataForm`, a `getOrCreatePricingOrders` zwracać złożone DTO.
Import obu operacji nie potwierdza, że formularze w źródle jednoznacznie
rozróżniają wartości `type`. Kontrakt powinien zawierać ograniczenia wariantów
zgodne z rzeczywistym API.

Opisuj potwierdzone skutki w źródle przez `x-tdw-operation-effect`:
`READ_ONLY`, `MUTATION` albo `UNKNOWN`. Domyślne UNKNOWN jest traktowane jak
potencjalny zapis, również dla GET. Po nieustalonym wyniku można wykonywać
tylko potwierdzone odczyty. Aplikacja nie ponawia operacji, ale transport JDK
może ponowić GET po niektórych zerwaniach połączenia, także GET UNKNOWN.
POST/PUT/PATCH/DELETE nie są ponawiane.

Limit liczby operacji pozostaje 60 na kontrakt i 100 łącznie. Kontrakt może
mieć do 1000000 znaków, ale projekcja argumentów pojedynczego narzędzia do
250000, a wszystkich do 1000000. Schematy odpowiedzi nie powiększają
argumentów narzędzia. Rekurencyjne requesty nie są obsługiwane; rekursja
w dokumentacji odpowiedzi jest zachowywana. Pełne ograniczenia opisuje
[runtime](architecture/system-assistant-runtime-flow.md#importowany-podzbiór-openapi).

## Profile

W zakładce `Profile` dodaj profil, nadaj nazwę i przypisz istniejące API oraz
skille checkboxami. Domyślny `Wzorzec URL` to `*`. Możesz wpisać np.
`https://crm.example.com/customers/*`, aby profil pojawiał się tylko na
pasujących stronach w Browser Tools. Gwiazdka oznacza dowolny ciąg; pozostałe
znaki są literalne. Dopasowanie obejmuje origin i ścieżkę, bez query/hash.
Pełny ekran TDW zawsze pokazuje wszystkie profile.

Kliknij `Zapisz`, a w nowym chacie wybierz profil obok modelu i reasoningu.
Pierwsza przyjęta wiadomość przypisuje ten profil do rozmowy. Po otwarciu
z historii zobaczysz go w zablokowanym selekcie. Aby użyć innego profilu,
wybierz `Nowa rozmowa`. Edycja zasobów przypisanego profilu obowiązuje
od następnej tury. Gdy profil został usunięty lub zapis wcześniejszej rozmowy
nie zawiera jego ID, możesz przeczytać transkrypt i rozpocząć nową rozmowę.

Usunięte API lub skill nie blokuje profilu. W edytorze zobaczysz ikonę
ostrzeżenia z tooltipem zawierającym brakujące ID. Możesz usunąć takie
przypisanie; pozostałe zasoby nadal działają. Profil bez dostępnych zasobów
pozwala rozmawiać bez narzędzi. Import/eksport konfiguracji obejmuje również
profile; bieżący format V1 wymaga list profiles i authProfiles oraz apiBindings z apiId/authProfileId w każdym profilu i nie importuje starego kształtu.

## Uwierzytelnianie API

W zakładce Auth wybierz Dodaj uwierzytelnianie, nazwij konfigurację i wybierz
Basic, Bearer, OAuth2, OIDC albo Domenowe. Formularze są na stronie. Dane dostępowe
są zapisywane w pliku `store`, szyfrowanym Windows DPAPI dla konta uruchamiającego TDW.
Hasło, token i client secret są domyślnie maskowane. Ikona oka obok pola
pozwala pokazać i ponownie ukryć wartość bez edycji szkicu.
Import/eksport całego zestawu obejmuje również jawne wartości tych pól.

W zakładce Auth wybierz Domenowe i wskaż metodę z listy. Zapisz profil, kliknij „Uruchom lokalnie” i przypisz profil do docelowego API. [Kontrakt skryptu i przykład](system-assistant-configuration-authoring.md).

Basic wymaga loginu i hasła; Bearer samego tokenu, bez prefiksu Bearer.
OAuth2 oznacza konto techniczne Client Credentials: podaj token URL,
client ID, client secret, opcjonalne scopes i sposób przekazania sekretu.
Backend sam uzyskuje i ponownie pobiera token po wygaśnięciu.

OIDC oznacza logowanie użytkownika. Podaj issuer URL, client ID, scopes
zawierające openid i adres powrotu TDW widoczny w formularzu. Dla klienta
publicznego pozostaw sekret pusty i metodę none; klient poufny wymaga sekretu.
Zarejestruj identyczny redirect URI u dostawcy, zapisz konfigurację i kliknij
Zaloguj. Hasło wpisujesz na stronie dostawcy, np. Keycloak. Po powrocie
zakładka Auth pokazuje stan połączenia. Rozłącz usuwa lokalne połączenie,
nie wylogowuje globalnie z SSO. Po restarcie TDW zaloguj się ponownie.

W Profilach zaznacz API i wybierz dla niego konfigurację w selekcie
Uwierzytelnianie. Nowe przypisanie zawsze ma No Auth. Ten sam kontrakt
może mieć różne Auth w różnych profilach. Zapisz cały zestaw. Usunięcie
używanego Auth wymaga wcześniejszej zmiany zależnych par w profilach.
Zewnętrzny klient MCP wybiera zestaw API i tożsamości przez adres
`/api/openapi-tools/{profileId}/mcp`. Adres wynika z ID profilu i nie jest
prezentowany w formularzu. Nieskopowany adres nie jest obsługiwany.
Niezapisany szkic konfiguracji nie zmienia wykonywanych requestów i blokuje
ręczny login w edytorze Auth. Login z rozmowy używa aktywnego zapisu.
Błąd auth nie ponawia automatycznie operacji biznesowej.
Jeśli OIDC wymaga ponownego logowania, wysłanie wiadomości najpierw próbuje
odnowić token. Gdy to niemożliwe, TDW przekierowuje do dostawcy bez uruchamiania
AI. Po udanym logowaniu wrócisz do tej samej rozmowy i profilu, a TDW samo
wyśle wcześniej odrzuconą wiadomość, z wybranym modelem i poziomem rozumowania.
Robi to jeden raz, gdy rozmowa jest gotowa. Gdy logowanie się nie powiedzie
lub wznowienie jest zablokowane, tekst pozostanie w polu do ręcznej obsługi.
Nieustalony wynik wysłania nie powoduje automatycznej kolejnej próby. Flow działa
też w ramce: returnPath odtwarza kompaktowy widok tej samej rozmowy i profil,
bez przejścia na pełny TDW. Na czas logowania oba widoki przechowują wiadomość
tymczasowo w danej karcie (sessionStorage, 5 min). Ramka zachowuje również
adres strony odrzuconej wiadomości i dane połączenia z rodzicem. Po powrocie sprawdza ponownie pełny URL oraz profil. Jeśli zmienił się ekran, tekst pozostaje do ręcznego wysłania. Wpis jest jednorazowy i
przypisany do rozmowy, profilu oraz widoku. Gdy przeglądarka blokuje ten zapis,
TDW pozostawia tekst w polu i pokazuje błąd przed przekierowaniem. Błąd
rozpoczęcia loginu również zachowuje tekst. Tokeny pozostają na backendzie.
Cookie logowania ma SameSite=None; Secure. Potrzebne są HTTPS (z wyjątkami
przeglądarki dla localhost) i zgoda na third-party cookies; provider musi
pozwalać na iframe. Zabezpieczenia ramki pozostają bez zmian.
Szczegóły: [runtime Auth](architecture/http-api-authentication.md).

## Rozmowa i Browser Tools

Zakładka `Rozmowa` pozwala wybrać model AI i rozpocząć chat. Instrukcje mogą
określać sposób odczytu danych, wykonywania obliczeń i potwierdzania zmian.
Rozmowy są trwale zapisywane w historii. Kontynuacja zachowuje wcześniejszy
kontekst, ale korzysta z bieżących skilli i narzędzi.
Z `Platform / Analysis History` otwórz zapis, aby wrócić do zakładki Rozmowa.
Możesz też użyć ikony `Historia rozmów` w pasku akcji chatu na pełnej stronie
`/system-assistant`. Otwiera tę samą listę co panel Browser Tools: wyszukaj
rozmowę i wybierz ją, aby kontynuować. Strzałka powrotu zachowuje bieżącą
rozmowę i wpisany tekst. Przełączanie rozmów zachowuje robocze szkice osobno
dla każdej rozmowy; podczas pracy AI przycisk historii jest zablokowany.
`Nowa rozmowa` pozostawia poprzednią w historii. Usuwanie jest osobną akcją
i pozostaje zablokowane podczas aktywnej tury.

W zakładce `Uruchamianie w systemie` przeciągnij link `TDW Browser Tools`
na pasek zakładek Chrome. Na stronie
źródłowej wybierz kafelek `System Assistant`. Panel umożliwia wyszukanie
i kontynuowanie wcześniejszej rozmowy lub rozpoczęcie nowej bez otwierania
pełnego TDW. Ikona historii pozwala wrócić do listy rozmów.
Zamknięcie i ponowne otwarcie panelu zachowuje rozmowę i szkic wiadomości.
Lewą krawędź można przeciągać; ikona obok zamknięcia maksymalizuje panel.
W panelu nie pokazujemy toku działania AI ani kosztów. Na pełnym ekranie
TDW są dostępne we wspólnym panelu szczegółów. Enter wysyła wiadomość,
a Shift+Enter dodaje nową linię.

Panel śledzi adres i tytuł bieżącej strony. Przy wysyłaniu wiadomości do AI
trafia pełny URL, włącznie z wartościami parametrów query i fragmentem po `#`.
Dotyczy to także rozmowy wybranej z historii. Lista profili odświeża się
według domeny i ścieżki. Jeżeli wybrany profil przestaje pasować, szkic
wiadomości pozostaje w polu do czasu wybrania innego profilu.
Po przeładowaniu dokumentu nadrzędnego ponownie otwórz Browser Tools i wybierz
rozmowę z historii.

## Zapis i ograniczenia

TDW zapisuje transkrypt i wyniki narzędzi bez aplikacyjnego limitu długości rozmowy.
Przy kolejnej wiadomości SDK wznawia historię sesji i zarządza kontekstem
w granicach okna wybranego modelu. Adapter OpenAPI odczytuje
pełne odpowiedzi HTTP bez limitu rozmiaru body, z dotychczasowymi timeoutami
połączenia 3 s i odczytu 8 s. Większe treści wymagają więcej pamięci, miejsca
na dysku i tokenów.

Wymagany jest włączony lokalny workspace TDW. Aktualna konfiguracja jest
zapisana w katalogu `${tdw.workspace.directory}/system-assistant/` (kontrakty YAML, skille w `skills/<id>/SKILL.md`, katalog nazw, profile i opcjonalny szyfrowany plik `store`),
a transkrypty w `${tdw.workspace.directory}/runs/{id}/run.json` ze wspólnym
indeksem historii. Skille i kontrakty nie mają rewizji ani archiwum;
historia rozmowy nie przywraca dawnej konfiguracji.

Pierwsza wiadomość otwiera sesję Copilota, a kolejne ją wznawiają, także po restarcie TDW.
Starsze rozmowy bez zachowanej sesji SDK można przeczytać w historii.
Aby wysłać kolejną wiadomość w takim przypadku, rozpocznij nową rozmowę.
Tura przerwana przez restart jest
oznaczana błędem i nie jest automatycznie ponawiana. Przy nieustalonym
wyniku operacji sprawdź stan systemu przed ponownym zleceniem zapisu.
Błąd odświeżania chatu pozwala ponowić odczyt, bez ponawiania polecenia.

Feature obsługuje Basic, Bearer, OAuth2 Client Credentials, OIDC i SCRIPT. Nie przejmuje
logowania ze strony. Obsługuje załączniki rozmowy PNG/JPEG/WebP/GIF/BMP, PDF i DOCX. Skille są
instrukcjami pracy, nie mechanizmem nadawania uprawnień. Importer obsługuje
wybrane konstrukcje OpenAPI, w tym readOnly, format i nullable;
pełna macierz i limity są w [runtime flow](architecture/system-assistant-runtime-flow.md#importowany-podzbiór-openapi).

## Testy i wyłączenie

Kontrakty CRM do testów automatycznych znajdują się w
`src/test/resources/openapi`. Przykłady wysyłki to
[formularz z metadanymi](../src/test/resources/openapi/crm-folder-upload.yaml),
[galeria z tablicą plików](../src/test/resources/openapi/crm-gallery-upload.yaml)
i [surowe body](../src/test/resources/openapi/crm-file-upload.yaml). Testy uruchamiają
własne izolowane serwery HTTP i nie wymagają osobnej aplikacji demo.
Test z rzeczywistym Copilotem jest uruchamiany tylko jawnie:

```powershell
$env:SYSTEM_ASSISTANT_LIVE_TEST='true'
mvn -q '-Dtest=SystemAssistantCopilotLiveTest' test
Remove-Item Env:SYSTEM_ASSISTANT_LIVE_TEST
```

Ten test wymaga istniejącego PAT, korzysta z fikcyjnych danych i izolowanego
katalogu CLI; nie zastępuje konfiguracji asystenta operatora.

Wyłączenie wymaga ponownego uruchomienia TDW z
`--system-assistant.enabled=false`. API i MCP asystenta zwracają 404,
a nawigacja i nowo załadowany Browser Tools ukrywają akcję. Bieżąca
konfiguracja pozostaje na dysku. Wyłączenie nie wycofuje zewnętrznych zapisów.
Kontrakty API, MCP, obsługiwaną składnię i limity opisuje
[runtime flow](architecture/system-assistant-runtime-flow.md).
