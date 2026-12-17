# VR projekt – APK pro Meta Quest 3 a pro telefon

Android aplikace, která v sobě nese A-Frame scénu z
[lukashasek123/12345](https://github.com/lukashasek123/12345). Z jednoho projektu
se staví **dvě varianty**, obě offline a bez hostingu:

| APK | Pro co | Co umí |
|---|---|---|
| `VR-projekt-Quest3.apk` | Meta Quest 2 / 3 / Pro | **plné VR** včetně ovládání rukama |
| `VR-projekt-telefon.apk` | telefon a tablet s Androidem 10+ | scéna **naplocho**, rozhlížení prstem nebo gyroskopem, ťukání na objekty |

Obě varianty sdílí stejnou scénu i stejný lokální server. Liší se jen tím, **kde
se scéna vykreslí**.

## Jak to funguje

Klasické „zabalení webu do WebView“ by na Questu nestačilo: **Android WebView
neumí WebXR**, takže by se scéna otevřela jen naplocho. Proto appka dělá tohle:

1. Po spuštění nastartuje malý HTTP server, který poslouchá **jen na `127.0.0.1`**
   a servíruje soubory ze složky `app/src/main/assets/web/`.
2. Varianta **quest** otevře `http://127.0.0.1:8787/index.html` v **prohlížeči
   Questu** (`com.oculus.browser`) – ten WebXR umí.
   Varianta **phone** tu samou adresu načte do vlastního **WebView**.
3. Protože `127.0.0.1` je pro prohlížeč „bezpečný kontext“ (stejně jako HTTPS),
   funguje v Questu tlačítko **Enter VR** i hand tracking.
4. Server drží naživu popředí služba, takže nespadne ve chvíli, kdy jsi ve VR
   a panel appky je na pozadí.

Proč i na telefonu jede server a ne prosté `file://`: z `file://` by prohlížeč
kvůli CORS zablokoval načítání `.glb` modelů a stránka by nebyla bezpečný kontext.

Ven ze zařízení nic nekomunikuje – oprávnění `INTERNET` je potřeba jen k tomu,
aby šlo vůbec otevřít socket na localhostu.

## Instalace do Questu

1. V telefonu v aplikaci Meta Horizon zapni u headsetu **vývojářský režim**.
2. Připoj Quest kabelem k počítači a v headsetu povol ladění přes USB.
3. Nahraj APK:

```bash
adb install -r VR-projekt-Quest3.apk
```

Bez kabelu jde použít i **SideQuest** – stačí APK přetáhnout.

4. V headsetu otevři **Knihovna → Neznámé zdroje → VR projekt**.
5. Appka sama otevře scénu v prohlížeči. Vpravo dole klepni na **Enter VR**.

> Panel aplikace nech otevřený. Drží běžící server – když ho zavřeš, scéna se
> odpojí.

## Instalace do telefonu

```bash
adb install -r VR-projekt-telefon.apk
```

Nebo APK jen přenes do telefonu a otevři ho ve správci souborů; Android se zeptá,
jestli povolit instalaci z neznámého zdroje.

Appka se jmenuje **VR projekt (telefon)** a má jiné ID než verze pro Quest, takže
můžou být nainstalované obě vedle sebe.

Ovládání: **tažení prstem** = rozhlížení, **ťuknutí na objekt** = totéž co
štípnutí prsty v Questu (A-Frame posílá `click`). Chytání objektů (`grabbable`)
funguje jen v headsetu.

## Úprava scény

Zdroj scény je v `app/src/main/assets/web/` a sdílí ho obě varianty:

| Soubor | K čemu je |
|---|---|
| `index.html` | scéna – měň jen část **SCÉNA** |
| `js/main.js` | tvoje komponenty |
| `js/interakce.js` | ovládání rukama – neupravovat |
| `vendor/aframe-v1.8.0.min.js` | A-Frame uložený lokálně (kvůli offline běhu) |
| `modely/` | vlastní `.glb` modely |

Po úpravě postav APK znovu (viz níže). Pravidla pro psaní scény (`clickable`,
`grabbable`, `dotyk`, `tlacitko`, rozmístění objektů) jsou v původním repozitáři
v `.github/copilot-instructions.md`.

## Sestavení APK

Potřebuješ JDK 17+ a Android SDK (platform 34, build-tools 34.0.0).

```bash
export ANDROID_HOME=/cesta/k/android-sdk
./gradlew assembleRelease
```

Jen jedna varianta:

```bash
./gradlew assembleQuestRelease
./gradlew assemblePhoneRelease
```

Výsledky:

```
app/build/outputs/apk/quest/release/VR-projekt-Quest3.apk
app/build/outputs/apk/phone/release/VR-projekt-telefon.apk
```

Podepisovací klíč se bere z `keystore/vrprojekt.jks`. Ten v repozitáři **není**
(je v `.gitignore`) – vyrob si vlastní:

```bash
keytool -genkeypair -keystore keystore/vrprojekt.jks -storetype JKS -keyalg RSA -keysize 2048 -validity 10000 -alias vrprojekt -storepass vrprojekt -keypass vrprojekt -dname "CN=VR projekt"
```

Jiné heslo nebo klíč jde předat přes proměnné `VR_KEYSTORE`,
`VR_KEYSTORE_PASSWORD`, `VR_KEY_ALIAS`, `VR_KEY_PASSWORD`.

## Struktura projektu

```
app/src/
  main/                           společné pro obě varianty
    java/cz/vrprojekt/
      ServerService.java          popředí služba, drží server naživu
      AssetHttpServer.java        HTTP server nad složkou assets/web
    assets/web/                   samotná scéna
    AndroidManifest.xml           oprávnění, služba, spouštěcí aktivita
  quest/                          varianta pro Quest
    java/cz/vrprojekt/MainActivity.java    2D panel → otevře prohlížeč Questu
  phone/                          varianta pro telefon
    java/cz/vrprojekt/MainActivity.java    WebView se scénou
```

## Co appka neumí

Ani jedna varianta není nativní OpenXR aplikace – scéna pořád běží v prohlížeči
(v Questu v tom systémovém, na telefonu ve WebView), appka ji tam jen doručí
a nastartuje. Na telefonu proto **není žádné stereo VR ani Cardboard režim**:
A-Frame 1.x už vestavěný cardboard polyfill nemá. Pro „opravdovou“ nativní VR
appku by bylo potřeba scénu přepsat do Unity, Godotu nebo Meta Spatial SDK.
