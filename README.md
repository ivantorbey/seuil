# Seuil

Une pause consciente avant d'ouvrir WhatsApp, sur Android 13 et plus. Projet personnel, en cours de développement.

## État

- [x] Détection de l'ouverture de WhatsApp
- [x] Détection des appels WhatsApp : rien ne s'affiche pendant un appel
- [x] Compteur d'ouvertures et temps passé aujourd'hui
- [ ] Écran de pause : question et exercice
- [ ] Réglages

Pour l'instant, un simple bandeau s'affiche à la place de l'écran de pause.

Limite connue : si WhatsApp sonne écran déverrouillé et qu'on l'ouvre soi-même sans décrocher, l'appel n'est pas détecté.

## Vie privée

- Aucune permission Internet : toutes les données restent sur le téléphone.
- Le service d'accessibilité est limité à `com.whatsapp` et ne lit pas le contenu de l'écran.
- L'accès aux données d'utilisation sert à calculer le temps passé dans WhatsApp.

## Installer

Dans [Obtainium](https://github.com/ImranR98/Obtainium), ajouter l'URL de ce dépôt. Ouvrir ensuite Seuil et suivre les deux boutons pour activer le service d'accessibilité et l'accès aux données d'utilisation.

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
