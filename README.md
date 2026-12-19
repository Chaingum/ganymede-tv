# Ganymede TV

Application Android TV non officielle pour regarder les archives d'un serveur [Ganymede](https://github.com/Zibbp/ganymede) avec le chat synchronisé.

- Liste des vidéos archivées (filtre par chaîne), rangée « Reprendre »
- Lecture directe du MP4 (pas de transcodage sur le NAS)
- Chat synchronisé avec emotes Twitch, 7TV, BTTV, FFZ et badges (fournis par Ganymede)
- Progression partagée avec le lecteur web de Ganymede (même compte)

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
```

Au premier lancement : adresse du serveur Ganymede (par ex. `http://192.168.1.20:4800`) et compte Ganymede.

## Compiler

`./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`

Chaque push sur `main` est testé et compilé par GitHub Actions. Quand `versionName` (dans `app/build.gradle.kts`)
change, la release `vX.Y.Z` est créée automatiquement avec l'APK signé.
Une ancienne version peut être publiée avec l'action « Publier une ancienne version » (commit + tag).
La clé de signature n'est pas dans le dépôt : elle vient des secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD` et `KEY_ALIAS`.

## Remerciements

- [Ganymede](https://github.com/Zibbp/ganymede), dont cette app utilise l'API.
- [SmartTwitchTV](https://github.com/fgl27/SmartTwitchTV), pour l'idée du chat réglable avec CH+ / CH−.

Projet sans lien avec Twitch ni avec les auteurs de Ganymede.

## Licence

[GPL-3.0](LICENSE)
