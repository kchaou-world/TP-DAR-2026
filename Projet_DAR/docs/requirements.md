# Correspondance avec l’énoncé DAR

| Critère de l’énoncé | Réponse de StudyPulse | Preuve dans le projet |
|---|---|---|
| Sujet original | Indicateur participatif d’espaces de travail, avec fraîcheur et niveau de confiance, relié à des cercles de révision | `README.md`, `StudyPulseServiceImpl`, interface Espaces |
| Au moins deux technologies distribuées | Java RMI et sockets UDP ; SSE relaie les notifications aux navigateurs | `StudyPulseRemote`, `CoordinatorMain`, `WebGatewayMain` |
| Interface graphique | Interface web responsive pour explorer, filtrer, signaler, créer et rejoindre | `web/index.html`, `web/app.css`, `web/app.js` |
| Qualité technique | Validation côté coordinateur, API HTTP, diffusion SSE, données concurrentes, expiration et relecture périodique | `StudyPulseServiceImpl`, `WebGatewayMain`, `web/app.js` |
| README de prise en main | Installation, démarrage, ports, architecture et limites | `README.md` |
| Git/GitHub | À créer avec l’identité et l’historique réels de l’étudiant | Ne pas inventer de commits ni d’URL de dépôt |
| Capsule de 2–3 min | Plan de démonstration préparé ; enregistrement à faire par l’étudiant | `docs/demo.md` |
| Travail en binôme | L’étudiant a demandé une préparation individuelle | L’énoncé mentionne un binôme ; l’acceptation individuelle reste à confirmer auprès de l’enseignante |
| Technologies supplémentaires / distinction | Pas de CORBA, JMS, JNDI, TLS ou Docker dans cette première version | Extension possible après validation du noyau RMI + UDP |

Le document officiel du cours reste l’autorité pour le barème. Une fonctionnalité décrite ici ne constitue une preuve de validation que si elle a effectivement été exécutée pendant la démonstration.
