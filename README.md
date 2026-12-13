# ScanAR

![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Kotlin-2.4-7F52FF?logo=kotlin&logoColor=white)
![UI](https://img.shields.io/badge/UI-Jetpack%20Compose%20%7C%20Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![AR](https://img.shields.io/badge/AR-Google%20ARCore%206DoF-2EE6D6)
![AI](https://img.shields.io/badge/Vision%20IA-Firebase%20AI%20Logic-FFCA28?logo=firebase&logoColor=black)

**ScanAR** est une application Android de réalité augmentée conçue pour identifier en temps réel les objets de votre environnement et **ancrer leur nom en 3D directement au-dessus d'eux** grâce à **ARCore** et **Firebase AI Logic (Gemini Vision)**.

---

## Fonctionnalités principales

- **Suivi spatial ARCore 6DoF en temps réel** : détection des surfaces horizontales et verticales, profondeur automatique (*Depth API* si disponible) et placement instantané (*Instant Placement*) pour ancrer solidement les étiquettes dans l'espace 3D.
- **Bascule automatique Caméra 3DoF** : sur les appareils ou émulateurs ne disposant pas d'ARCore, l'application bascule automatiquement sur **CameraX** + capteur d'orientation (*Rotation Vector*) pour conserver une expérience fluide et fonctionnelle.
- **Reconnaissance visuelle multimodale (IA)** : identification ouverte en français (nom naturel, catégorie, courte description visuelle et boîte englobante précise) via **Firebase AI Logic (`gemini-3.8-flash`)** avec sortie JSON structurée.
- **Modes de scan flexibles** :
  - **Objet** : vise et identifie l'objet central dans le réticule optique (ou directement à l'endroit touché sur l'écran).
  - **Scène** : détecte et ancre jusqu'à 5 objets distincts simultanément dans le champ de vision.
  - **Auto** : scan continu automatique toutes les quelques secondes dès que le suivi 3D est verrouillé.
  - **Épinglage manuel** : permet de fixer un nom personnalisé sur n'importe quel point 3D.
- **HUD optique fluide à 60 FPS** :
  - Étiquettes flottantes animées sur GPU (`graphicsLayer`) reliées par une tige lumineuse à leur point d'ancrage 3D, avec mise à l'échelle selon la profondeur et affichage en direct de la distance (`cm` / `m`).
  - **Inspecteur d'ancre** : touchez une étiquette pour la renommer, ajuster en temps réel sa hauteur d'élévation au-dessus de l'objet (`+4 cm` à `+45 cm`) ou la supprimer.
  - **Liste des objets ancrés** : vue récapitulative des objets suivis dans la pièce, avec état de visibilité et suppression rapide.

---

## Architecture & Pile technique

L'application suit le patron **MVVM** (*Model–View–ViewModel*) avec un flux de données unidirectionnel (`StateFlow`) et une séparation nette entre le moteur spatial OpenGL/ARCore, la reconnaissance IA et l'interface Compose.

| Couche | Technologies |
| :--- | :--- |
| **Interface utilisateur** | Jetpack Compose, Material Design 3, Edge-to-Edge, polices locales (`Space Grotesk`, `Plus Jakarta Sans`, `JetBrains Mono`) |
| **Réalité augmentée (6DoF)** | Google ARCore SDK (`com.google.ar:core`), OpenGL ES 2.0 (`GLSurfaceView`, `OES_EGL_image_external`) |
| **Fallback caméra (3DoF)** | AndroidX CameraX (`PreviewView`), `SensorManager` (`TYPE_ROTATION_VECTOR`) |
| **Intelligence artificielle** | Firebase AI Logic (`Firebase.ai`, modèle `gemini-3.8-flash`, `Schema.obj`), Firebase App Check |
| **Asynchronisme & État** | Kotlin Coroutines, `StateFlow`, `ViewModel` |

### Structure du projet

```text
app/src/main/java/com/example/
├── MainActivity.kt                     # Initialisation App Check, Edge-to-Edge, point d'entrée
├── ai/
│   ├── AppCheckHelper.kt               # Configuration Firebase App Check (Debug / reCAPTCHA Release)
│   └── ObjectRecognitionService.kt     # Analyse visuelle Gemini 3.8 Flash avec schéma JSON structuré
├── ar/
│   ├── ArModels.kt                     # Modèles métier, télémétrie, état UI et contrat SpatialEngineBridge
│   ├── ArCoreSessionController.kt      # Session ARCore, hit-testing 3D, projection 3D→2D à 60 FPS
│   ├── BackgroundRenderer.kt           # Rendu OpenGL ES 2.0 du flux caméra ARCore
│   ├── FallbackSpatialTracker.kt       # Suivi d'orientation 3DoF (capteur gyroscopique)
│   ├── ScanArViewModel.kt              # Orchestration scan manuel/auto et gestion des ancres
│   └── YuvBitmapConverter.kt           # Conversion YUV_420_888 → Bitmap orienté et redimensionné
└── ui/
    ├── ScanArScreen.kt                 # Écran racine, permissions caméra et détection ARCore
    ├── ArCameraViewport.kt             # Viewports ARCore GLSurfaceView et CameraX fallback
    ├── ArSpatialLabelsOverlay.kt       # Rendu 60 FPS des tiges d'ancrage et étiquettes flottantes
    ├── ArHudOverlay.kt                 # Réticule optique, télémétrie et barre de contrôle
    ├── ArSheetsAndDialogs.kt           # Inspecteur d'ancre, liste des objets et épinglage manuel
    ├── PermissionAndArSetupScreen.kt   # Écrans d'onboarding caméra et d'installation ARCore
    └── theme/                          # Palette sombre spatiale, typographie et thème M3
```

---

## Prérequis

- **Smartphone Android** sous Android 7.0 (API 24) ou supérieur.
- **Services Google Play pour la RA (ARCore)** installés pour bénéficier du suivi spatial 6DoF complet (optionnel grâce au mode Caméra 3DoF).
- **Projet Firebase** configuré avec **Firebase AI Logic** et **Firebase App Check**.
- Pour compiler localement : **JDK 21** et **Android Studio** récent (AGP 9.1 / Gradle 9.3).

---

## Installation & Compilation

### Option 1 — Compilation automatique dans le cloud (GitHub Actions)

Le dépôt inclut le workflow [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml) permettant de générer l'APK sans installer Android Studio :

1. Dans votre dépôt GitHub, ouvrez **Settings → Secrets and variables → Actions → New repository secret**.
2. Créez le secret **`GOOGLE_SERVICES_JSON`** et collez-y le contenu complet de votre fichier `app/google-services.json` (téléchargeable depuis la Console Firebase).
3. Ouvrez l'onglet **Actions → Build ScanAR APK** puis cliquez sur **Run workflow** (ou poussez un commit sur `main`).
4. Une fois le build terminé, téléchargez l'artefact **`ScanAR-release-apk`** en bas de la page, décompressez-le et installez `app-release.apk` sur votre smartphone (désinstallez d'abord toute ancienne version debug).

### Option 2 — Compilation locale (Android Studio / Gradle)

1. Placez votre fichier Firebase **`google-services.json`** dans le dossier `app/` :
   ```text
   app/google-services.json
   ```
2. Si vous ne disposez pas du fichier `debug.keystore` à la racine du projet :
   - Décodez `debug.keystore.base64` (`base64 -d debug.keystore.base64 > debug.keystore`), **ou**
   - Dans votre copie locale de `app/build.gradle.kts`, commentez `signingConfig = signingConfigs.getByName("debugConfig")` dans le bloc `debug` pour utiliser la clé de débogage par défaut d'Android Studio.
3. Générez l'APK depuis Android Studio (**Build → Generate App Bundles or APKs → Generate APKs**) ou en ligne de commande :
   ```bash
   ./gradlew :app:assembleDebug
   ```
   L'APK généré se trouve dans `app/build/outputs/apk/debug/app-debug.apk`.

---

## Configuration Firebase & Sécurité

- **Aucune clé API en dur** : l'application utilise exclusivement **Firebase AI Logic** sécurisé par **Firebase App Check**.
- **Mode Debug** : `AppCheckHelper` configure `DebugAppCheckProviderFactory`. Sur un smartphone physique installé manuellement en mode debug, pensez à enregistrer le jeton affiché par `DebugAppCheckProvider` dans Logcat au sein de *Firebase Console → App Check → Gérer les jetons de débogage*.
- **Mode Release** : utilise automatiquement `RecaptchaAppCheckProviderFactory` via la ressource `recaptcha_site_key` (`app/src/main/res/values/firebase_applet_config.xml`).

---

## Permissions Android

| Permission / Fonctionnalité | Usage |
| :--- | :--- |
| `android.permission.CAMERA` | Flux caméra en temps réel pour ARCore, CameraX et la capture d'image lors d'un scan |
| `android.permission.INTERNET` | Communication sécurisée avec Firebase AI Logic pour l'identification visuelle des objets |
| `com.google.ar.core` (`optional`) | Active ARCore 6DoF sur les appareils compatibles tout en permettant l'installation sur tout appareil Android |

---

## Guide d'utilisation rapide

1. Lancez **ScanAR** et autorisez l'accès à la caméra.
2. Déplacez lentement votre téléphone pour laisser **ARCore** cartographier les surfaces environnantes (le voyant passe au vert et la distance s'affiche sous le réticule).
3. Visez un objet et appuyez sur le bouton central **Scanner** (ou touchez directement l'objet à l'écran) : son nom apparaît ancré en 3D au-dessus de lui et reste fixe lorsque vous vous déplacez.
4. Touchez une étiquette flottante pour la **renommer**, ajuster sa **hauteur** ou la **supprimer**.
