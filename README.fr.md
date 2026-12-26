# Immich Swipe

![GitHub release (latest by date)](https://img.shields.io/github/v/release/markvoronin354/immich-swipe-android)
![GitHub License](https://img.shields.io/github/license/markvoronin354/immich-swipe-android)
![Kotlin](https://img.shields.io/badge/langage-Kotlin-purple)
![Android](https://img.shields.io/badge/plateforme-Android-green)

[English version available here](README.md) | [Politique de confidentialité](PRIVACY_POLICY.md)

Immich Swipe est une application Android open-source conçue pour faciliter le tri de vos photos et vidéos hébergées sur votre serveur [Immich](https://immich.app/).

Ce projet est un fork basé sur le projet original [Minos2020/immich-swipe-android](https://github.com/Minos2020/immich-swipe-android).

> **Avertissement** : Ce projet est indépendant et n'est affilié d'aucune façon avec le projet officiel Immich.

## 📸 Aperçu

|                                         Écran d'accueil                                         |                                     La pile de tri                                      |                                        Mode Revue                                        |
|:-----------------------------------------------------------------------------------------------:|:---------------------------------------------------------------------------------------:|:----------------------------------------------------------------------------------------:|
| <img src="metadata/en-US/images/phoneScreenshots/05_Light_home_screen.png" width="200"> | <img src="metadata/en-US/images/phoneScreenshots/02_Light_swipe_screen.png" width="200"> | <img src="metadata/en-US/images/phoneScreenshots/04_Light_review_screen.png" width="200"> |
|                                     *Parcourez vos albums*                                      |                                  *Swipez pour décider*                                  |                              *Vérifiez avant de supprimer*                               |

## ✨ Fonctionnalités

- **🚀 Pile de tri Rapide** : Swipez à droite pour garder et à gauche pour supprimer par défaut, et choisissez l'action de chacune des quatre directions (Garder, Supprimer, Archiver, Favori, Verrouiller). Archiver, Favori, Verrouiller et Ajouter à un album sont aussi dans la barre d'outils. Les médias triés disparaissent de la timeline en temps réel.
- **👯 Recherche et Gestion des Doublons** : Détectez et gérez vos doublons photo avec comparaison côte à côte, prévisualisation zoomée, lecture vidéo et analyse des détails de format.
- **📁 Collections (Albums Virtuels)** : Accédez à des groupes spéciaux comme **TOUS**, **Orphelins** (photos hors album), et **Doublons**.
- **📊 Statistiques d'Utilisation** : Visualisez votre progression et le détail de vos actions de tri.
- **🛡️ Mode Revue Avancé** : Vérifiez vos décisions (Supprimer, Garder, Archiver, Favori, Verrouiller) et estimez l'espace libéré avant la synchronisation avec votre serveur Immich.
- **⚙️ Actions et Gestes Personnalisables** : Personnalisez vos boutons d'action, les seuils de balayage, les retours vibratoires, l'avancement automatique et la lecture auto des vidéos.
- **🔄 Support Multi-Comptes** : Changez d'utilisateur facilement ; vos décisions locales et votre progression sont sauvegardées séparément pour chaque compte.
- **🗃️ Gestion de la Base de Données et Cache** : Exportez, importez ou videz votre base locale (format JSON) et gérez le cache d'images et de vidéos.
- **🚦 Diagnostic de Connexion** : Indicateur de statut en temps réel, support HTTP et IP directes, serveurs derrière une autorité de certification privée (installez son certificat dans les réglages d'Android) ou un proxy qui exige des en-têtes de requête personnalisés, et accès aux journaux (logs) intégrés.
- **🎨 Interface Moderne** : Développée avec Jetpack Compose et Material Design 3, disponible en Français, Anglais et Espagnol. Trois styles au choix : Standard, Neumorphique et Verre (avec cinq arrière-plans ou votre propre photo), en clair et en sombre.

## ⚙️ Configuration & Permissions de la Clé API

1. Entrez l'URL ou l'adresse IP avec le port de votre serveur Immich (ex: `https://immich.votre-domaine.fr` ou `http://10.0.0.10:2283`).
2. Entrez votre clé API Immich ([créez-en une sur Immich dans Paramètres utilisateur > Clés API](https://my.immich.app/user-settings?isOpen=api-keys)).
3. Sélectionnez un album ou une collection virtuelle et commencez à trier !

### 🔐 Permissions de la Clé API

Afin d'assurer le bon fonctionnement tout en respectant le **Principe de Moindre Privilège**, configurez votre clé API avec les permissions suivantes sur votre serveur Immich :

- `asset.read`
- `asset.statistics`
- `asset.download`
- `asset.update`
- `asset.edit.create`
- `asset.delete`
- `asset.view`
- `album.read`
- `album.update`
- `albumAsset.create`
- `duplicate.read`
- `user.read`
- `userProfileImage.read`
- `album.create`

Permissions facultatives, nécessaires uniquement pour la fonctionnalité indiquée :

- `album.delete` : supprimer des albums depuis l'écran d'accueil.
- `albumAsset.delete` : retirer une photo d'un album depuis le sélecteur d'albums.
- Gestion des personnes (panneau d'informations > Personnes) : `face.read`, `face.create`, `face.update`, `face.delete`, `person.read`, `person.create` et `person.update`. Consulter simplement les visages ne demande que `face.read` et `person.read`.

3. Sélectionnez un album ou une collection virtuelle et commencez à trier !

## 📦 Installation

|                                                                                                                       **Orion Store**                                                                                                                        |   **Téléchargement Direct**   |      **Play Store**      |
|:----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------:|:-------------------------:|:------------------------:|
| [<img src="https://github.com/RookieEnough/Orion-Store/blob/main/assets/orion-badge.png?raw=true"  alt="Get it on Orion Store" height="50">](https://rookieenough.github.io/Orion-Data/redirect.html?id=immich-swipe-android) | [<img src="https://img.shields.io/badge/T%C3%A9l%C3%A9chargement%20direct-APK-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Télécharger le dernier APK" height="50">](https://github.com/markvoronin354/immich-swipe-android/releases) | [<img src="https://play.google.com/intl/fr/badges/static/images/badges/fr_badge_web_generic.png" alt="Disponible sur Google Play" height="75">](https://play.google.com/store/apps/details?id=com.markvoronin.immichswipe) |

## 🛠️ Build

Si vous souhaitez compiler l'application vous-même :

- **JDK 17** ou supérieur requis.
- **Android Studio** (Version Ladybug ou plus récente recommandée).
- Clonez le dépôt et importez le projet dans Android Studio.
- Synchronisez Gradle.
- Utilisez `./gradlew assembleDebug` pour générer un APK de test.
- Ajoutez `-PabiSplits=true` à un build release pour obtenir un petit APK par architecture CPU (plus un APK universel). Les APK séparés utilisent des codes de version multipliés (base x 10 plus un décalage par ABI) : ne les mélangez pas avec les builds F-Droid ou Play.

## 📄 Licence

Ce projet est sous licence GNU GPL v3. Voir le fichier [LICENSE](LICENSE) pour plus de détails.

## ⚖️ Responsabilité

Bien que ce projet soit développé avec le plus grand soin et testé régulièrement, je ne peux garantir la sécurité absolue de vos données. En utilisant Immich Swipe, vous acceptez que l'auteur ne puisse être tenu responsable en cas de perte de données ou de suppression involontaire de médias.

Il est important de notation que :
- **Sécurité de la corbeille** : Immich Swipe ne vide jamais définitivement la corbeille de votre serveur Immich. Vos éléments supprimés sont envoyés vers la corbeille Immich et restent récupérables via l'interface officielle Immich pendant la durée de conservation configurée de la corbeille.
- **Principe de moindre privilège** : Afin de minimiser les risques, il est vivement conseillé de ne configurer votre clé API qu'avec les permissions strictement nécessaires listées dans la section [Configuration & Permissions de la Clé API](#%EF%B8%8F-configuration--permissions-de-la-clé-api).
