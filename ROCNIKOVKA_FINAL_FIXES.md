# PLÁN OPRAV ROČNÍKOVÉ PRÁCE (Dle feedbacku vedoucího - Leden 2026)

Tento dokument slouží jako závazný seznam úprav pro AI agenta. Cílem je transformovat práci z "technické dokumentace" na "odbornou, ale srozumitelnou akademickou práci" a zapracovat konkrétní připomínky.

---

## 1. STRUKTURÁLNÍ A FORMÁLNÍ ZMĚNY (PRIORITA)

- **Rozdělení na části (`\part`):**
  - Současný stav: Použití `\chapter` pro "Teoretická část" a "Praktická část" v `documentclass`, kde to nefunguje správně nebo nevypadá dobře.
  - **ÚKOL:** Změnit hlavní dělení (Teoretická část, Praktická část, Uživatelská dokumentace) na příkaz `\part{...}`. Kapitoly uvnitř (např. Platforma Android) zůstanou jako `\chapter{...}`.
  - **Důležité:** Zajistit, aby každá `\chapter` začínala na nové stránce (`\cleardoublepage` nebo `\newpage`).

- **Úvod a Kontext projektu:**
  - **Doplnit:** Do úvodu explicitně napsat:
    - Že jde o projekt, který je zároveň tvým **placeným zaměstnáním/komerčním projektem**.
    - Kdo na tom pracuje: Celá firma? Tým? Nebo ty sám?
    - **Tvoje role:** Co přesně jsi dělal ty? (Backend? Android? UI design?). Pokud jsi nedělal grafický návrh, uveď to.
  - **Restrukturalizace:** Sekce 1.3 (Stručný popis) a 1.4 (Existující řešení) přesuň z Úvodu do **Teoretické části** nebo vytvoř novou kapitolu "Analýza a kontext projektu". Úvod má být stručnější.

- **Typografie a formátování:**
  - Opravit dělení slov a přetečení řádků (Overfull hboxes):
    - `macOS` (nesprávně rozděleno).
    - `OpenAI` (nesprávně rozděleno).
    - `OpenID` (nesprávně rozděleno).
    - Dlouhé názvy tříd v kódu (např. `NotificationListenerService`) přetékají – zalamovat je nebo použít kratší alias v textu.
  - **Osamělé řádky:** Zkontrolovat "vdovy a sirotky" (např. nadpis na konci stránky, viz komentář u Listing 5).

---

## 2. OBSAHOVÉ ÚPRAVY - ZVÝŠENÍ SROZUMITELNOSTI

**Hlavní pravidlo:** Méně kódu, více vysvětlování. Čtenář není Kotlin vývojář.

### A. Teoretická část
- **Vysvětlit pojmy (Poznámky pod čarou):**
  - Kdekoliv se objeví technický pojem, přidej `\footnote{Vysvětlení...}`.
  - Konkrétní pojmy k vysvětlení: *MFCC, spektrogram, polish (přeložit jako "vyladěnost" nebo vysvětlit), OIDC, OAuth, PKCE, Hilt, Dependency Injection, TTS engine, callback hell*.
- **Citace:**
  - Doplnit zdroj u věty "Proces rozpoznávání zahrnuje několik kroků" (str. 9).

### B. Praktická část (Kritické!)
- **Kapitola "Analýza zadání a návrh":**
  - Přejmenovat na srozumitelnější, např. *Analýza bezpečnosti a datových toků*.
  - **Oprávnění (Permissions):** SMAZAT XML výpis kódu (Listing 1). Místo toho udělat přehledný seznam (itemize), kde bude název oprávnění a lidsky vysvětleno, PROČ ho aplikace potřebuje.
- **Dependency Injection / Hilt:**
  - SMAZAT kód (Listing 2). Vysvětlit princip DI slovně: "Slouží k tomu, aby jednotlivé části aplikace nebyly na sobě tvrdě závislé..."
- **Kapitola "Implementace systému notifikací":**
  - **Listing 3 (Callback):** Zvážit smazání nebo silné zkrácení. Raději popsat slovně proces: "Když přijde notifikace, systém ji zachytí, extrahuje titulek a text..."
  - **Backend-first:** Vysvětlit rozpor. Pokud je aplikace "offline", proč se posílá něco na backend?
    - *Vysvětlení:* Notifikace se filtrují na backendu pro synchronizaci mezi zařízeními? Nebo je to volitelné? Musí to být jasné. Pokud není internet, co se stane?
- **Šifrování:**
  - SMAZAT kód (Listing 6, 7).
  - Vysvětlit princip: "Každý pracovní prostor (workspace) má svůj unikátní klíč. Data se šifrují standardem AES-256-GCM, což zajišťuje..."
  - Vysvětlit **PROČ** se šifruje (ochrana soukromí uživatele před únikem dat).
- **Algoritmy (Deduplikace, Wake-up delay):**
  - SMAZAT kód. Popsat logiku:
    - *Deduplikace:* "Aby asistent nečetl stejnou zprávu dvakrát za sebou (např. při rychlé opravě překlepu odesílatelem), ukládáme si otisk (hash) poslední zprávy..."
    - *Wake-up delay:* "Bluetooth sluchátka mají zpoždění při probouzení. Proto posíláme ticho před samotnou řečí..."

### C. Uživatelská dokumentace a Závěr
- **Režim Nerušit:** Vysvětlit, co se stane po jeho skončení. Přečtou se zmeškané notifikace hromadně, nebo se zahodí?
- **Baterie a Data:**
  - "Mírně zvýšit spotřebu" – být konkrétnější (byl proveden test? nebo je to odhad?).
  - "Připojení k internetu" – vyjasnit. Kdy je potřeba (STT/TTS je offline, ale LLM pro "chytrou" odpověď je online?). To v textu mátlo.
- **Odkazy:**
  - Přidat odkaz na **GitHub** (pokud je public) nebo na web, kde se dá stáhnout APK.
  - Přidat odkaz na **ukázkové video** (YouTube/Google Drive).
- **Budoucí rozvoj:**
  - iOS verze? V motivaci byla multiplatformita, ale text řeší jen Android. Vysvětlit stav iOS verze (plánuje se? technická omezení?).

---

## 3. GRAFICKÉ PRVKY
- **Vložit screenshoty:**
  - Práce musí obsahovat obrázky aplikace.
  - **ÚKOL:** Přidat `\begin{figure}` s screenshoty (např. Hlavní obrazovka, Nastavení notifikací, Ukázka konverzace).

---

## 4. BIBLIOGRAFIE A ZDROJE
- **Oprava formátu:** Zkontrolovat styl citací. Zdroje jako "Google. Android keystore system | android developers, 2024" nejsou správně dle ISO 690/APA.
  - Musí obsahovat: Autor/Organizace, Název stránky, [online], Rok, [cit. datum], URL.
  - Příklad: *GOOGLE DEVELOPERS. Android Keystore System [online]. 2024 [cit. 2026-01-16]. Dostupné z: https://developer.android.com/...*

---

## SHRNUTÍ HLAVNÍCH PRINCIPŮ PRO PŘEPIS
1.  **Odstranit "balast" kód:** Nechat jen naprosto klíčové 1-2 řádkové snippety, zbytek popsat textem.
2.  **Vysvětlit "PROČ":** Nejen "jak" je to napsané, ale proč bylo zvoleno toto řešení.
3.  **Myslet na laika:** Text musí být čitelný plynule bez nutnosti luštit názvy tříd a metod.
