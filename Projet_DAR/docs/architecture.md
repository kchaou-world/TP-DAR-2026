# Architecture de StudyPulse

## Vue d’ensemble

StudyPulse sépare le contrôle de l’état et la notification de changement. Le coordinateur RMI conserve le catalogue de salles, les signaux récents et les cercles focus. Les navigateurs appellent l’API HTTP de la passerelle Java, qui relaie les lectures et écritures au service RMI. Après une modification, le coordinateur envoie un datagramme UDP à la passerelle ; celle-ci diffuse un événement SSE aux navigateurs connectés.

```mermaid
sequenceDiagram
  participant A as Navigateur étudiant A
  participant G as Passerelle HTTP / SSE
  participant R as Coordinateur RMI
  participant B as Navigateur étudiant B
  A->>G: POST /api/pulses
  G->>R: reportPulse(salle, affluence, bruit, prises)
  R->>R: remplacer le signal A et recalculer le résumé
  R-->>G: PulseSummary
  R-->>G: UDP UPDATE|ROOM|id
  G-->>A: SSE UPDATE|ROOM|id
  G-->>B: SSE UPDATE|ROOM|id
  B->>G: GET /api/bootstrap
  G->>R: listSpaces(), pulseSummaries(), listCircles()
  R-->>G: état actualisé
  G-->>B: réponse HTTP JSON
```

## Modules Maven

- `studypulse-common` : contrat RMI et DTO sérialisables partagés.
- `studypulse-coordinator` : registre et objet RMI, règles de validation, agrégation des signaux et notifications UDP.
- `studypulse-web` : serveur HTTP, API JSON, écoute UDP, diffusion SSE et application navigateur HTML/CSS/JavaScript.

## Modèle d’affluence

Chaque peer reçoit un identifiant aléatoire pour sa session. Pour une salle, le serveur conserve au plus un signal par peer. Un nouveau signal du même peer remplace le précédent. Les résumés agrègent les signaux actifs : moyenne d’affluence et de prises libres, niveau sonore majoritaire, nombre de retours et heure du dernier signal.

Le serveur retire les entrées plus anciennes que 15 minutes. L’interface affiche les comptes rendus comme niveau de confiance : un signal, à confirmer, ou confiance élevée à partir de quatre retours récents. Le chiffre affiché reste une estimation participative.

## Règles de réservation

Le coordinateur valide l’horaire, la durée et la capacité avant de créer un cercle. L’accès concurrent est sérialisé pendant la vérification : une salle ne peut accueillir deux cercles qui se chevauchent, et un peer ne peut participer à deux cercles simultanés. Les places sont attribuées par RMI, pas par une décision locale de l’interface.

## Concurrence et reprise

- Les états partagés utilisent des collections concurrentes.
- Les créations et inscriptions aux cercles sont protégées par un verrou court autour de la validation et de la mise à jour.
- Les requêtes HTTP sont traitées par un pool de threads ; le navigateur garde une connexion SSE pour les notifications.
- Les datagrammes UDP sont des notifications, jamais la source de vérité. Le navigateur relit l’état via HTTP après une notification et interroge le serveur toutes les 20 secondes.
- Les données en mémoire sont volontairement éphémères dans cette version de démonstration.
