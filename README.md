# VR projekt – APK pro Meta Quest 3

Android aplikace, která v sobě nese A-Frame scénu z
[lukashasek123/12345](https://github.com/lukashasek123/12345) a umí ji spustit
v Questu jako **plné VR včetně ovládání rukama** – bez internetu a bez hostingu.

## Jak to funguje

Klasické „zabalení webu do WebView“ by na Questu nefungovalo: **Android WebView
neumí WebXR**, takže by se scéna otevřela jen naplocho. Proto appka dělá tohle:

1. Po spuštění nastartuje malý HTTP server, který poslouchá **jen na `127.0.0.1`**
   a servíruje soubory ze složky `app/src/main/assets/web/`.
2. Otevře adresu `http://127.0.0.1:8787/index.html` v **prohlížeči Questu**
   (`com.oculus.browser`) – ten WebXR umí.
3. Protože `127.0.0.1` je pro prohlížeč „bezpečný kontext“ (stejně jako HTTPS),
   funguje tlačítko **Enter VR** i hand tracking.
4. Server drží naživu popředí služba, takže nespadne ve chvíli, kdy jsi ve VR
   a panel appky je na pozadí.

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

4. V headsetu otevři **Knihovna → Nezname zdroje → VR projekt**.
5. Appka sama otevře scénu v prohlížeči. Vpravo dole klepni na **Enter VR**.

> Panel aplikace nech otevřený. Drží běžící server – když ho zavřeš, scéna se
> odpojí.

## Úprava scény

Zdroj scény je v `app/src/main/assets/web/`:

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
gradle assembleRelease
```

Výsledek: `app/build/outputs/apk/release/app-release.apk`

Podepisovací klíč se bere z `keystore/vrprojekt.jks`. Ten v repozitáři **není**
(je v `.gitignore`) – vyrob si vlastní:

```bash
keytool -genkeypair -keystore keystore/vrprojekt.jks -storetype JKS -keyalg RSA -keysize 2048 -validity 10000 -alias vrprojekt -storepass vrprojekt -keypass vrprojekt -dname "CN=VR projekt"
```

Jiné heslo nebo klíč jde předat přes proměnné `VR_KEYSTORE`,
`VR_KEYSTORE_PASSWORD`, `VR_KEY_ALIAS`, `VR_KEY_PASSWORD`.

## Struktura projektu

```
app/src/main/
  java/cz/vrprojekt/quest/
    MainActivity.java       2D panel: nastartuje server a otevře prohlížeč
    ServerService.java      popředí služba, drží server naživu
    AssetHttpServer.java    HTTP server nad složkou assets/web
  assets/web/               samotná scéna
  AndroidManifest.xml
```

## Co appka neumí

Není to nativní OpenXR aplikace – scéna pořád běží v prohlížeči Questu, appka ji
tam jen doručí a nastartuje. Pro „opravdovou“ nativní VR appku by bylo potřeba
scénu přepsat do Unity, Godotu nebo Meta Spatial SDK.
