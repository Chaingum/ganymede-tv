# Ganymede TV

[English](README.md) · **Français**

Application Android TV non officielle pour regarder les archives d'un serveur [Ganymede](https://github.com/Zibbp/ganymede) avec le chat synchronisé.

- Liste des vidéos archivées (filtre par chaîne), rangée « Reprendre »
- Lecture directe du MP4 (pas de transcodage sur le NAS)
- Chat synchronisé avec emotes Twitch, 7TV, BTTV, FFZ et badges (fournis par Ganymede)
- Progression partagée avec le lecteur web de Ganymede (même compte)

> [!WARNING]
> **Projet personnel, partagé tel quel.** J'ai fait cette app pour mon propre usage et je la partage au cas où elle
> serve à d'autres. Elle est fournie sans garantie ni engagement de support : utilise-la à tes propres risques.
>
> **Ne la connecte qu'à un serveur Ganymede de confiance, sur ton réseau local.** Avec une adresse en `http://`,
> l'app parle au serveur sans chiffrement : ton mot de passe Ganymede circule en clair sur le réseau. Elle garde
> aussi ce mot de passe sur la TV (chiffré par le coffre de clés d'Android) pour se reconnecter toute seule.
> Ne l'utilise pas avec un serveur exposé sur Internet sans HTTPS.

## Captures d'écran

<p>
  <img src="docs/screenshots/home.jpg" width="49%" alt="Accueil : Reprendre et la liste des vidéos">
  <img src="docs/screenshots/chat-beside.jpg" width="49%" alt="Lecture avec le chat à côté de la vidéo">
  <img src="docs/screenshots/chat-over.jpg" width="49%" alt="Lecture avec le chat par-dessus la vidéo, en bas à droite">
  <img src="docs/screenshots/chat-settings.jpg" width="49%" alt="Menu des réglages du chat par-dessus la vidéo">
</p>

Accueil · chat à côté de la vidéo · chat par-dessus la vidéo · réglages du chat (touche Bas). Titres et chat floutés ; captures de la version anglaise.

## Télécommande pendant la lecture

| Touche | Action |
|---|---|
| OK / Lecture-Pause | Pause / reprise |
| Gauche / Droite | −10 s / +10 s (maintenir pour aller plus vite) |
| Haut | Barre de progression et commandes |
| Bas ou Menu | Réglages du chat (à côté, par-dessus, masqué, fond, taille du texte) |
| CH+ | Chat par-dessus : position (8 emplacements) · Chat à côté : gauche / droite |
| CH− | Chat par-dessus : hauteur (20 → 100 %) · Chat à côté : largeur |
| Retour | Quitter (la position est enregistrée) |

## Installer

Télécharge l'APK de la dernière [release](../../releases), puis sur la TV (mode développeur activé) :

```
adb connect IP-DE-LA-TV
adb install -r GanymedeTV-x.y.z.apk
adb disconnect IP-DE-LA-TV
```

Au premier lancement : adresse du serveur Ganymede (par ex. `http://192.168.1.20:4800`) et compte Ganymede.

### Mettre à jour

Télécharge le nouvel APK dans les [releases](../../releases) et installe-le par-dessus l'ancien :

```
adb connect IP-DE-LA-TV
adb install -r GanymedeTV-x.y.z.apk
adb disconnect IP-DE-LA-TV
```

`-r` remplace l'app en gardant ton serveur, ton compte et tes réglages du chat.
Si `adb` répond `INSTALL_FAILED_UPDATE_INCOMPATIBLE`, la version installée a été signée avec une autre clé
(par ex. compilée par toi-même) : supprime-la avec `adb uninstall app.ganymedetv`, puis réinstalle (il faudra te reconnecter).

L'app suit la langue de la TV (anglais, français ; anglais pour toute autre langue). Pour en choisir une autre : roue crantée sur l'accueil → Langue.

Pour ajouter une langue : copie `app/src/main/res/values/strings.xml` dans `values-xx/`, traduis-le, et ajoute `xx` à `AppLanguage.AVAILABLE` et à `resourceConfigurations` dans `app/build.gradle.kts`. Un test vérifie qu'il ne manque rien.

## Compiler

```
./gradlew assembleDebug
```

→ `app/build/outputs/apk/debug/app-debug.apk`, signé avec la clé de débogage d'Android et installable avec `adb install`.
(`assembleRelease` donne un APK non signé, sauf si une clé est configurée dans `keystore/signing.properties`.)
Une version compilée soi-même ne s'installe pas par-dessus les releases, signées avec une autre clé : désinstalle d'abord.

Chaque push sur `main` est testé et compilé par GitHub Actions. Quand `versionName` (dans `app/build.gradle.kts`)
change, la release `vX.Y.Z` est créée automatiquement avec l'APK signé, et ses notes viennent de
[CHANGELOG.md](CHANGELOG.md) (une nouvelle version doit y avoir sa section).

## Remerciements

- [Ganymede](https://github.com/Zibbp/ganymede), dont cette app utilise l'API.
- [SmartTwitchTV](https://github.com/fgl27/SmartTwitchTV), pour l'idée du chat réglable avec CH+ / CH−.

Projet sans lien avec Twitch ni avec les auteurs de Ganymede.

## Licence

[GPL-3.0](LICENSE)
