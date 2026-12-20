M3U PLAYER FR — VERSION 2.0 — NVIDIA SHIELD TV

Projet Android Studio en français, pensé pour une télévision 16:9 et la télécommande de la Shield. Ce ZIP contient le CODE SOURCE, pas un APK compilé.

FONCTIONS AJOUTÉES
- Interface sombre/bleue avec rubriques Accueil, Chaînes TV, Films, Séries et Favoris.
- Deux modes : Cinéma et Télévision.
- Chargement d'une playlist M3U/M3U8 par URL HTTP/HTTPS. Le dernier lien est mémorisé sur l'appareil.
- Import d'un fichier M3U/M3U8 depuis un stockage accessible (clé USB si elle est visible par Android).
- Lecture des flux compatibles avec AndroidX Media3, y compris HLS/M3U8.
- Recherche par nom ou catégorie, filtrage par groupes, favoris persistants.
- Bouton Proton VPN et option pour ouvrir Proton VPN au démarrage.

À SAVOIR
- L'application ne fournit aucune chaîne, film ou série. Tu dois ajouter une playlist et des liens que tu es autorisé à utiliser.
- La détection Films/Séries est basée sur les noms et catégories présents dans la playlist. Les affiches, synopsis, saisons et métadonnées ne sont pas récupérés automatiquement.
- Le guide EPG n'est pas encore implémenté.
- Proton VPN est une application séparée : M3U Player FR peut l'ouvrir, mais ne peut pas activer silencieusement le VPN ni confirmer son état. Tu dois autoriser/activer la connexion dans Proton VPN.
- La lecture 4K dépend de la source, du codec, du débit et des capacités du périphérique.
- Compatibilité de l'import USB selon le format de la clé et les autorisations Android.
- Le projet n'a pas pu être compilé ni testé sur une Shield physique dans cet environnement.

COMPILER L'APK
1. Sur un ordinateur, installer Android Studio.
2. Décompresser le ZIP puis ouvrir le dossier M3U_Player_FR dans Android Studio.
3. Laisser Gradle télécharger les dépendances (Internet nécessaire).
4. Choisir Build > Build Bundle(s) / APK(s) > Build APK(s).
5. Le fichier app-debug.apk sera dans app/build/outputs/apk/debug/.
6. Copier l'APK sur la NVIDIA Shield et l'installer.

Proton VPN : https://play.google.com/store/apps/details?id=ch.protonvpn.android
