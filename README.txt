AutoSell (Fabric 1.21.4)
Budowanie: potrzebujesz JDK 21 i Gradle 8.10+.
  1) gradle wrapper --gradle-version 8.11   (jednorazowo, generuje gradlew)
  2) ./gradlew build   (Windows: gradlew.bat build)
Gotowy plik: build/libs/autosell-1.0.0.jar -> do folderu mods razem z Fabric API.
Klawisz otwierający panel: Prawy Shift (zmienisz w Sterowanie).
Konfiguracja: config/autosell.json (tam też earningsRegex - dopasuj do wiadomości o sprzedaży z serwera).

Cykl (co ustawiony czas): sprzedaż.

SPRAWDŹ w config/autosell.json (wartości domyślne są zgadywane):
  sellCommand, sellButton, earningsRegex, captchaRegex

Captcha: mod jej nie rozwiązuje. Zatrzymuje bota i daje sygnał (wykrywa w czacie i tytule okna).
Tryby (zakładka Kopanie): Rudy albo Brodawki. Brodawki: bot zbiera dojrzałe brodawki piekielne i sadzi je z powrotem (Baritone, piasek dusz).
  Stań przy polu i kliknij Start - zasięg liczy się od tego miejsca. Dojrzałe = ostatni etap wzrostu, młodych bot nie rusza.
Kopanie obsługuje Baritone (LGPL-3.0): do folderu mods wrzuć też libs/baritone-api-fabric-1.13.1.jar.
Kopania przy nieaktywnym oknie gry nie testowałem.
Zarobki 24h ze wszystkich kont: plik .autosell-zarobki.log w katalogu domowym.
