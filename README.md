# Seuil

Une pause consciente avant d'ouvrir WhatsApp, sur Android 13 et plus. Projet personnel.

## État

- [x] Détection de l'ouverture de WhatsApp
- [x] Détection des appels WhatsApp : rien ne s'affiche pendant un appel
- [x] Compteur d'ouvertures et temps passé aujourd'hui
- [x] Écran de pause : une question, un exercice, puis « Renoncer » ou « Entrer »
- [x] Réglages : délais, difficulté, exercices, questions, import et export du contenu

Les questions, les 100 mots d'anagramme et les 100 vrai/faux sont dans `app/src/main/assets/contenu.json`. Dans l'app, *Réglages* permet de modifier les questions, et d'exporter puis réimporter ce fichier pour changer le reste.

## Vie privée

- Aucune permission Internet : toutes les données restent sur le téléphone.
- Le service d'accessibilité est limité à `com.whatsapp` et ne lit pas le contenu de l'écran.
- La réponse à la question n'est jamais enregistrée.
- L'autorisation « Téléphone », facultative, sert uniquement à savoir si un appel sonne, pour ne pas le cacher derrière la pause.
- L'accès aux données d'utilisation sert à calculer le temps passé dans WhatsApp.

## Installer

Dans [Obtainium](https://github.com/ImranR98/Obtainium), ajouter l'URL de ce dépôt. Ouvrir ensuite Seuil et suivre les boutons pour activer le service d'accessibilité, l'accès aux données d'utilisation et la détection des appels.

Si Android refuse l'activation (« paramètre restreint ») : *Paramètres > Applications > Seuil > ⋮ > Autoriser les paramètres restreints*.

## Compiler

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

## Publier une version

```bash
git tag v0.1.0 && git push origin v0.1.0
```

GitHub Actions lance les tests, construit et signe `seuil-X.Y.Z.apk`, puis l'attache à la Release. La clé de signature ne doit jamais changer : Android refuserait les mises à jour.
