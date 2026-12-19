# Ganymede TV

Application Android TV pour regarder les archives d'un serveur [Ganymede](https://github.com/Zibbp/ganymede) avec le chat synchronisé.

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

## Compiler

`./gradlew assembleRelease` → `app/build/outputs/apk/release/app-release.apk`

La clé de signature est dans `keystore/` : garde-la, elle permet d'installer les mises à jour par-dessus l'ancienne version.
