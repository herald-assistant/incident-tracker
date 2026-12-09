# Konfiguracja System Assistant w tym katalogu

Otwórz `tdw-data/system-assistant/` w VS Code. Wszystkie ścieżki poniżej są
względne wobec tego katalogu. Do pracy agentowi wystarczą ten plik, wymagania
operatora i dokumentacja docelowego systemu.

> Przeczytaj README.md i sprawdź istniejącą konfigurację. Na podstawie
> załączonej specyfikacji API i procedury operatora utwórz profil
> „Podgląd zgłoszeń”. Zapisz kontrakt, skill i przypisania bezpośrednio
> w tym katalogu. Zachowaj pozostałe profile.

Ustal, o co operator będzie pytał i jakie zmiany może zlecać. Z opisu API
lub kodu **docelowego systemu** potwierdź adres, metodę, ścieżkę, parametry,
uwierzytelnianie, skutki oraz pola odpowiedzi każdej potrzebnej operacji.
Jeśli znasz tylko procedurę biznesową, możesz dostarczyć profil ze skillem
i pustym `apiBindings`. Wskaż operatorowi, jakich informacji brakuje do
podłączenia API.

Edytuj pliki przy zatrzymanym TDW. Jeśli po przerwanym zapisie istnieje
`.work/undo.json`, uruchom TDW z włączonym System Assistant, aby aplikacja
dokończyła odzyskiwanie, po czym ponownie ją zatrzymaj.

## Od czego zacząć

Przeczytaj `catalog.json` i `profiles.json`, jeśli istnieją. Pierwszy plik
wymienia dostępne kontrakty API i skille, drugi przypisuje je do profili.
W nowym katalogu utwórz oba pliki. W istniejącym dopisz lub popraw tylko
potrzebne wpisy, zachowując ich ID oraz kolejność.

- **Kontrakt API** zapisz jako wielowierszowy YAML w `contracts/<id>.yaml`.
  W `catalog.json` dodaj do `apis` jego `id` i wyświetlaną nazwę `name`.
- **Procedurę (skill)** zapisz w `skills/<id>/SKILL.md`. Dwa pola nagłówka
  YAML to `name` z dokładnym ID i `description` określające, kiedy model ma
  sięgnąć po procedurę. Treść pod nagłówkiem to Markdown. W `catalog.json`
  dodaj do `skills` jej `id` i wyświetlaną nazwę `name`.
- **Profil** umieść w `profiles.json`. W `skillIds` podaj ID potrzebnych
  procedur. W `apiBindings` przypisz kontrakty i uwierzytelnianie. Profil
  pracujący tylko z procedurami może mieć pustą listę `apiBindings`.

Przy korekcie istniejącego kontraktu lub procedury edytuj ich plik. Przed
zmianą sprawdź w `profiles.json`, które profile z niego korzystają. Jeśli
zmiana dotyczy tylko jednego z kilku profili, utwórz osobny zasób i zmień
przypisanie tego profilu. Wszystkie operacje przypisanego kontraktu stają się
dostępne w profilu. Jeśli jedna rola ma wyłącznie czytać, a druga również
zmieniać dane, umieść odczyty i zmiany w osobnych plikach kontraktów.

## Przykład jednego profilu

Każdy z czterech bloków w tej sekcji jest treścią pliku o wskazanej nazwie. Zapisuj
pliki w UTF-8 bez BOM. Przykład pokazuje odczyt zgłoszenia. Przy tworzeniu własnego
profilu dobierz adres serwera, ścieżki i pola odpowiedzi z dokumentacji lub kodu
Twojego API. Adres `api.example.invalid` służy wyłącznie do ilustracji formatu.

### `catalog.json`

```json
{
  "version": 1,
  "apis": [
    { "id": "tickets_read", "name": "Zgłoszenia — odczyt" }
  ],
  "skills": [
    { "id": "tickets_basics", "name": "Odczyt zgłoszenia" }
  ]
}
```

### `contracts/tickets_read.yaml`

```yaml
openapi: 3.0.3
info:
  title: Zgłoszenia
  version: '1.0'
servers:
  - url: https://api.example.invalid/api
paths:
  /tickets/{id}:
    get:
      operationId: getTicket
      x-tdw-operation-effect: READ_ONLY
      x-tdw-activity-label: Pobieranie zgłoszenia
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: string
      responses:
        '200':
          description: Bieżący stan zgłoszenia
          content:
            application/json:
              schema:
                type: object
                properties:
                  status:
                    type: string
```

### `skills/tickets_basics/SKILL.md`

```markdown
---
name: tickets_basics
description: "Gdy operator pyta o status konkretnego zgłoszenia."
---
Jeżeli brakuje identyfikatora zgłoszenia, poproś o niego operatora.
Odczytaj zgłoszenie przez getTicket i podaj wartość pola status.
```

### `profiles.json`

```json
{
  "version": 1,
  "profiles": [
    {
      "id": "0a1245cf-b3b3-48bd-a093-95a46336f114",
      "name": "Podgląd zgłoszeń",
      "urlPattern": "*",
      "instructions": "Odpowiadaj po polsku.",
      "apiBindings": [
        { "apiId": "tickets_read", "authProfileId": null }
      ],
      "skillIds": ["tickets_basics"]
    }
  ]
}
```

## Reguły katalogu, skilli i profili

Oba pliki JSON mają liczbową `version` równą `1`. Zapisuj wszystkie pola
pokazane w przykładzie, również puste listy. ID są unikalne w obrębie listy
API, listy skilli lub listy profili. Wielkość liter ma znaczenie.

| Zasób | Wymagania |
| --- | --- |
| `catalog.json` → `apis` | Do 12 wpisów z `id` i `name`. ID pasuje do `[a-z][a-z0-9_]{0,23}`. Każdy wpis wymaga odpowiadającego mu pliku w `contracts/`. |
| `catalog.json` → `skills` | Do 20 wpisów z `id` i `name`. ID pasuje do `[a-z][a-z0-9_]{0,39}`. Każdy wpis wymaga odpowiadającego mu pliku w `skills/`. |
| `SKILL.md` | Zacznij pierwszą linię od samego `---`. Między separatorami `---` wpisz dokładnie dwa pola tekstowe, każde raz. `name` musi być identyczne z ID w katalogu. `description` ma od 1 do 1024 znaków po usunięciu skrajnych odstępów. Po drugim separatorze zacznij Markdown od nowej linii. Treść musi zawierać tekst i mieć do 20 000 znaków. |
| `profiles.json` → `profiles` | Do 20 profili. `id` pasuje do `[a-zA-Z0-9_-]{1,100}`. Nazwa wyświetlana `name` profilu, API i skilla musi zawierać tekst i mieć do 100 znaków. |
| `urlPattern` | Wymagany tekst do 2300 znaków. W panelu Browser Tools porównywany jest cały adres strony nadrzędnej (origin + ścieżka), z uwzględnieniem wielkości liter, bez query i fragmentu. Tylko `*` ma specjalne znaczenie i pasuje do dowolnego ciągu. Przykładowy wzorzec to `https://crm.example.invalid/tickets/*`. Pełny ekran pokazuje wszystkie profile. |
| `instructions` | Wymagany tekst, dopuszczalne `""`. Tutaj wpisz zasady obowiązujące w każdej turze profilu. W skillu umieść procedurę, którą model może załadować, gdy pasuje jej `description`. |
| `skillIds` i `apiBindings` | Obie tablice są wymagane. Do 20 różnych ID skilli i do 12 przypisań z różnymi `apiId`. Każde przypisanie zawiera oba pola, `apiId` i `authProfileId`. Puste tablice są poprawne. |

Dla ID `con`, `prn`, `aux`, `nul`, `com1`–`com9` i `lpt1`–`lpt9` dodaj prefiks
`~` tylko do nazwy na dysku, np. `contracts/~con.yaml` albo `skills/~con/SKILL.md`.
W JSON i w nagłówku skilla zachowaj `con`. Przy ID składającym się ze słowa
interpretowanego przez YAML, np. `on`, użyj cudzysłowów w `name: "on"`.

Zachowuj ID profilu przy korekcie. Pierwsza przyjęta wiadomość wiąże z nim
rozmowę. Po restarcie kolejna tura korzysta z aktualnych zasobów tego profilu.
Nowemu profilowi nadaj własne ID, np. UUID.

## Dobór uwierzytelniania

`authProfileId: null` oznacza wywołanie bez uwierzytelniania. Dla chronionego
API wpisz ID profilu Auth wskazane przez operatora dla tego API i tej roli.
Ten sam kontrakt można przypisać z innym Auth w innym profilu. TDW obsługuje
Basic, Bearer, OAuth2 Client Credentials, OIDC i domenowy SCRIPT. Deklaracje
`security` z OpenAPI dokumentują wymagania dostawcy. To przypisanie w
`profiles.json` wybiera tożsamość faktycznie używaną przy wywołaniu.

Poświadczeniami zarządza TDW w pliku `store` szyfrowanym przez Windows DPAPI
dla konta uruchamiającego aplikację. Nowy profil Auth zakłada operator w sekcji
Auth System Assistant. Do tego czasu możesz zapisać kontrakt i odłożyć jego
przypisanie. Wymyślone `authProfileId` blokuje wczytanie całego zestawu.
Tokeny, hasła i sekrety pozostaw poza plikami tekstowymi.

Przy istniejącym uwierzytelnianiu SCRIPT wybrany plik `.ps1` znajduje się
w `domain-scripts/`. Działa pod kontem TDW w Windows PowerShell 5.1. Sukces
wymaga kodu wyjścia 0 i pojedynczego obiektu JSON na stdout. Wariant tokenowy
zawiera `token` oraz opcjonalne `expiresAt`. W polu `headers` skrypt może
zwrócić niepustą mapę nagłówków dobranych przez autora dla docelowego API,
np. samo `X-API-Key` albo `Cookie` z nagłówkiem CSRF. Obok `headers` podaj
`expiresAt` jako przyszłą chwilę ISO 8601 ze strefą.
Samo dodanie skryptu do katalogu nie tworzy profilu Auth.

## Jak przygotować kontrakt OpenAPI

W pliku `contracts/<id>.yaml` umieść jeden dokument z wybranymi operacjami
i potrzebnymi im definicjami. Zacznij od przykładu odczytu powyżej. Przy
adaptacji specyfikacji zachowaj rzeczywiste wymagania serwera. Jeśli TDW nie
obsługuje wymaganego elementu, pomiń daną operację i podaj operatorowi przyczynę.

| Część dokumentu | Co przyjmuje TDW |
| --- | --- |
| Dokument | OpenAPI `3.0.x` lub `3.1.x`. Na głównym poziomie używaj `openapi`, `info` (tytuł i wersja), `servers`, `paths` oraz opcjonalnie `components`, `tags`, `externalDocs`, `security`. Używaj prostego YAML bez powtarzanych kluczy, aliasów kolekcji i własnych tagów. |
| Serwer | Dokładnie jeden główny `servers[].url`, bezwzględny HTTP(S) z hostem i opcjonalną ścieżką bazową. Pomiń dane logowania, query, fragment i zmienne w URL. Serwer obowiązuje wszystkie operacje w pliku. |
| Ścieżka | Zaczyna się od `/`, bez query, `#`, `..` i `%`. Każdy `{parametr}` musi mieć odpowiadający mu wymagany parametr `in: path`. Przy ścieżce można umieścić `parameters`, `summary`, `description` i poszczególne metody. |
| Operacja | Metoda `get`, `post`, `put`, `patch` albo `delete`. Wymagane `operationId` pasuje do `[a-zA-Z][a-zA-Z0-9_]*` i jest unikalne w kontrakcie. Dozwolone też `summary`, `description`, `parameters`, `requestBody`, `responses`, `tags`, `deprecated`, `externalDocs`, `security` i opisane niżej rozszerzenia TDW. |
| Parametry | Podaj `name`, `in`, `schema` oraz opcjonalne `description`, `required`, `style`, `explode`, `deprecated`, `example`. Nazwa path/query pasuje do `[a-zA-Z][a-zA-Z0-9_]{0,63}`. Parametr operacji zastępuje parametr ścieżki o tym samym `in` i `name`. |
| Path i query | `path` wymaga `required: true`, stylu `simple` i typu `string`, `integer`, `number` lub `boolean`. `query` używa stylu `form` i przyjmuje też niepustą tablicę takich skalarów (`explode: true` domyślnie powtarza klucz, `false` rozdziela wartości przecinkiem). Płaski obiekt query wymaga `explode: true` lub pominięcia tej opcji. Jego pola stają się osobnymi kluczami URL, bez kolizji nazw, wartości null, tablic ani zagnieżdżeń. |
| Nagłówki i cookies | Opcjonalne parametry `in: header` służą wyłącznie dokumentacji. Wymagany parametr nagłówkowy i `in: cookie` wykluczają operację. Nie zmieniaj `required` ani miejsca parametru, żeby uzyskać pozytywną walidację. |
| Komponenty | `components.schemas` i `components.securitySchemes`. Obsługiwane deklaracje zabezpieczeń to HTTP Basic/Bearer, OAuth2 i OpenID Connect. Nazwy w `security` muszą istnieć w `securitySchemes`. Brak obsługi `apiKey`, zewnętrznych referencji, katalogów parametrów, requestów i odpowiedzi, callbacks oraz webhooks. |

### Żądania i odpowiedzi

- **JSON w żądaniu.** W `requestBody.content.application/json.schema` podaj
  rzeczywisty typ i pola. `requestBody.required: true` wymaga całego ciała,
  a `schema.required` wymienia wymagane pola obiektu. Właściwości
  `readOnly: true` są wyłączone z wejścia. Body może mieć POST, PUT, PATCH
  i DELETE w OpenAPI 3.1. GET jest bez body. PATCH zachowuje własny schemat.
  Typy `application/json-patch+json` i `application/merge-patch+json` są poza
  obsługiwanym zakresem.
- **Plik w żądaniu.** Wybierz JSON, `multipart/form-data` albo surowe dane
  binarne zgodnie z rzeczywistym typem żądania. Dla multipart podaj obiekt z
  nazwanymi polami i co najmniej jednym plikiem typu `{type: string, format: binary}`
  lub tablicą takich plików. Dodatkowe pola skalarne są tekstem, obiekty są JSON.
  Opcjonalne `encoding.<pole>.contentType` musi pasować do rodzaju części.
  Dla surowych danych użyj MIME obsługiwanego pliku z listy poniżej albo
  `application/octet-stream` i tego samego schematu binarnego. W 3.1 można
  pominąć schemat surowego pliku. TDW samo wiąże załącznik rozmowy z plikiem.
- **Odpowiedź.** `responses` musi mieć przynajmniej jeden kod od `'100'` do
  `'599'` lub `default`. Dla każdego podaj `description`. Przy odpowiedzi
  z treścią dodaj `content` i typ. Dla JSON użyj `application/json` ze
  schematem, dla `text/plain` schematu `{type: string}`. Dla pustej odpowiedzi
  (np. 204) wystarcza sam opis. Pola `headers`, `links` i referencje do całych
  odpowiedzi są poza podzbiorem TDW.
- **Pola widoczne w czacie.** Dla JSON z kodem poniżej 400 wymień pola w
  `properties` na każdym poziomie, także wewnątrz `items` dla tablic.
  W przykładzie model odczyta `status`. Schemat `{}` zwróci dla obiektu `{}`,
  a sama `description` pominie treść JSON. Jawne `additionalProperties: true`
  przekazuje również niezadeklarowane pola danego obiektu. Właściwości opisane
  jako `writeOnly` są pomijane przy projekcji. Od kodu 400 TDW przekazuje cały
  odczytany JSON błędu.
- **Plik w odpowiedzi.** Obsługiwane MIME to `image/png`, `image/jpeg`,
  `image/webp`, `image/gif`, `image/bmp`, `application/pdf` i
  `application/vnd.openxmlformats-officedocument.wordprocessingml.document`.
  Dla tych typów i `application/octet-stream` wymagany jest schemat
  `{type: string, format: binary}`. Dopuszczalne jest też `'*/*'`. Przy
  wildcard rzeczywisty MIME decyduje o sposobie odczytu, a do projekcji
  JSON potrzebny jest schemat.

### Schematy i limity

Używaj lokalnych `$ref` do `#/components/schemas/...`. W OpenAPI 3.0 referencja
schematu musi być samodzielna. W 3.1 może mieć dodatkowe pola. Schemat żądania
musi dać się rozwinąć bez cyklu. W odpowiedzi dopuszczalny jest np. węzeł
drzewa z listą dzieci tego samego typu. Budżet przetwarzania schematu wynosi
64 poziomy i 30 000 węzłów.

- Obsługiwane są typy obiektowe, tablicowe i skalarne, `properties`, `items`,
  `required`, `additionalProperties`, `enum`, `allOf`, `oneOf`, `anyOf`
  i `discriminator`. `oneOf` wymaga dokładnie jednego dopasowania, również
  przy użyciu dyskryminatora. Wartości w `mapping` wskazują istniejące
  lokalne schematy.
- Ograniczenia wartości obejmują `minimum`, `maximum`, `exclusiveMinimum`,
  `exclusiveMaximum`, `minLength`, `maxLength`, `pattern` (regex Javy),
  `minItems`, `maxItems` i `uniqueItems`. Możesz zachować `title`,
  `description`, `format`, `example`, `examples`, `default`, `deprecated`,
  `readOnly` i `writeOnly`. Sam `default` nie uzupełnia argumentu.
- W 3.0 dopuszczalny null opisuje `nullable: true`. W 3.1 użyj np.
  `type: [string, "null"]`. Wersja 3.1 obsługuje też `const` oraz schematy
  logiczne `true` i `false`. `exclusiveMinimum` i `exclusiveMaximum` w 3.0 są
  flagami przy odpowiedniej granicy, w 3.1 liczbami. Słowa kluczowe spoza
  obsługiwanego zbioru, np. `not`, `patternProperties`, `multipleOf`, powodują błąd.
- Jeden dokument ma do 1 000 000 znaków i 60 operacji. Wszystkie kontrakty
  łącznie mogą udostępnić 100 operacji. Wygenerowany schemat argumentów ma
  do 250 000 znaków na narzędzie i 1 000 000 znaków w całym katalogu. Przy
  przekroczeniu limitu wybierz mniej operacji lub zawęź kontrakt zgodnie ze
  źródłem. Nazwę narzędzia TDW tworzy jako `oa_<apiId>_<operationId>`, a przy
  przekroczeniu 64 znaków skraca ją automatycznie. W skillu możesz wskazać
  oryginalne `operationId`. Kolizja nazw narzędzi blokuje wczytanie zestawu.

## Rozszerzenia `x-tdw-*` w kontrakcie OpenAPI

TDW interpretuje te cztery opcjonalne pola w `contracts/<id>.yaml`, bez
wysyłania ich jako nagłówków HTTP.

| Pole | Gdzie je wpisać | Wartość i działanie |
| --- | --- | --- |
| `x-tdw-operation-effect` | Na operacji, obok `operationId` | `READ_ONLY` oznacza potwierdzony odczyt, `MUTATION` zmianę stanu systemu, a `UNKNOWN` nieustalony skutek. Domyślnie obowiązuje `UNKNOWN`, także dla GET. Po wyniku `OUTCOME_UNKNOWN` operacji `MUTATION` lub `UNKNOWN` TDW dopuszcza do końca tury czatu tylko operacje OpenAPI oznaczone `READ_ONLY`. |
| `x-tdw-activity-label` | Na operacji, obok `operationId` | Jednowierszowy tekst widoczny dla operatora podczas wywołania, np. `Pobieranie zgłoszenia`. Pominięcie pola lub pusty tekst oznacza brak własnej etykiety. |
| `x-tdw-catch-all` | Na parametrze `in: path`, obok `schema` | Domyślnie `false` oznacza jeden segment. `true` dopuszcza wiele segmentów względnej ścieżki, np. `umowy/2026/oferta.pdf`. Wymaga parametru `required: true` typu `string`, występującego dokładnie raz jako ostatni pełny segment wzorca, np. `/files/{resourcePath}`. |
| `x-tdw-literal-percent` | Na parametrze `in: path`, obok `schema` | Domyślnie `false` odrzuca znak `%` w wartości parametru. Przy `true` podaj nazwę w oryginalnej postaci. TDW zakoduje literalny `%` jako `%25`, więc wartość `CRM%2FPortal` trafi do URI jako `CRM%252FPortal`. Działa zarówno dla pojedynczego segmentu, jak i z `x-tdw-catch-all`. |

W poniższej definicji parametru dla `/files/{resourcePath}` wartością może być
np. `umowy/CRM%2FPortal/oferta.pdf`.

```yaml
parameters:
  - name: resourcePath
    in: path
    required: true
    x-tdw-catch-all: true
    x-tdw-literal-percent: true
    schema:
      type: string
```

Wartość takiej ścieżki zaczynaj od nazwy pierwszego segmentu. Host i ścieżka
bazowa pochodzą z `servers`. TDW odrzuca pełne URL-e, początkowy `/`,
znaki `\`, `?` i `#`, znaki sterujące oraz segmenty `.` i `..`.

## Przykład rozszerzenia o zmianę statusu

Jeśli API obsługuje niżej opisaną zmianę, zapisz osobny kontrakt. Do `apis`
w `catalog.json` dopisz `{"id": "tickets_write", "name": "Zmiana statusu"}`.
Nowemu profilowi obsługi przypisz `tickets_read` oraz `tickets_write` z
odpowiednim Auth dla każdego API. Profil „Podgląd zgłoszeń” nadal ma jedno
przypisanie do `tickets_read`.

### `contracts/tickets_write.yaml`

```yaml
openapi: 3.0.3
info: {title: Zmiana statusu zgłoszenia, version: '1.0'}
servers:
  - url: https://api.example.invalid/api
paths:
  /tickets/{id}/status:
    put:
      operationId: setTicketStatus
      x-tdw-operation-effect: MUTATION
      parameters:
        - {name: id, in: path, required: true, schema: {type: string}}
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              required: [status]
              properties:
                status: {type: string, enum: [OPEN, CLOSED]}
      responses:
        '204': {description: Zmieniono status}
        '404': {description: Nie znaleziono zgłoszenia}
```

W procedurze profilu obsługi określ, kiedy operator zleca zmianę, skąd
wziąć ID i docelowy status oraz jak sprawdzić wynik przez `getTicket`.
Po nieustalonym wyniku zapisu procedura powinna prowadzić do odczytu stanu,
zamiast automatycznego powtórzenia zmiany.

## Jak sprawdzić gotową konfigurację z paczką TDW

1. Przy zatrzymanym TDW porównaj `apiBindings[].apiId` i `skillIds` każdego
   profilu z ID w `catalog.json`. TDW pomija brakujące przypisania API i skilli,
   więc sam widoczny profil nie potwierdza dostępu do jego zasobów. Sprawdź też,
   czy wszystkie pliki wymienione w katalogu istnieją i czy operacje wskazane
   w procedurach należą do przypisanych kontraktów.
2. Uruchom paczkę z `--system-assistant.enabled=true`. Dla innego workspace’u
   dodaj `--tdw.workspace.directory=<ścieżka>` wskazujące **katalog nadrzędny**
   względem `system-assistant/`. TDW odczytuje pliki przy starcie.
3. W PowerShell wykonaj poniższe odczyty z uruchomionego TDW. Podstaw adres
   swojej instancji. Przykład czterech plików powinien pokazać profil
   „Podgląd zgłoszeń” i narzędzie `oa_tickets_read_getTicket` z metodą `GET`
   oraz ścieżką `/tickets/{id}`. Druga lista pokazuje operacje całego katalogu.
   Zakres konkretnego profilu wynika z jego `apiBindings`.

```powershell
$tdw = 'http://localhost:4200'
$configUrl = "$tdw/api/system-assistant/configuration"
(Invoke-RestMethod "$configUrl/profiles") | Select-Object id, name, urlPattern
(Invoke-RestMethod "$configUrl/tools") | Select-Object apiId, name, method, path
```

Jeśli TDW zwróci `503 CONFIGURATION_UNAVAILABLE`, sprawdź parę plików JSON,
ich wersję, frontmatter skilli, ID i przypisania Auth. Aby uzyskać szczegółowy
błąd pojedynczego kontraktu, z katalogu tego README uruchom poniższe polecenia
z własnym ID i ścieżką pliku. TDW sprawdzi dokument w pamięci, bez zapisu
konfiguracji i bez wywołania docelowego API.

```powershell
$request = @{
    id = 'tickets_read'
    yaml = Get-Content -Raw -Encoding utf8 -LiteralPath 'contracts/tickets_read.yaml'
} | ConvertTo-Json
Invoke-RestMethod "$configUrl/openapi/document" -Method Post `
    -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($request)) | Out-Null
```

Powodzenie tej ostatniej komendy oznacza, że TDW przyjmuje dany kontrakt.
Błąd `400 OPENAPI_INVALID` zawiera przyczynę, często ze ścieżką do pola.
Przy `404` sprawdź adres instancji i ustawienie `system-assistant.enabled`.
Po poprawce zatrzymaj TDW przed zapisaniem plików i uruchom ponownie.
Dostęp do rzeczywistego systemu sprawdź osobno, np. zlecając w odpowiednim
profilu uzgodniony odczyt dla znanego ID i porównując zwrócone pola.
