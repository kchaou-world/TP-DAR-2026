# Capsule de démonstration · 2 à 3 minutes

Enregistrer la démonstration sur l’application exécutée localement. Ne présenter comme vérifiée que la partie effectivement montrée.

1. **0:00–0:20 · Le besoin.** Expliquer qu’un emploi du temps ne dit pas si un lieu est calme ou occupé maintenant.
2. **0:20–0:40 · L’architecture.** Montrer le coordinateur RMI et l’interface web dans deux fenêtres de navigateur. RMI porte l’état partagé ; UDP rejoint la passerelle, qui diffuse les mises à jour aux navigateurs avec SSE.
3. **0:40–1:15 · L’affluence participative.** Dans le premier navigateur, signaler un niveau sonore, une estimation d’occupation et des prises libres. Montrer la fraîcheur et le nombre de retours récents.
4. **1:15–1:50 · Le cercle focus.** Créer une séance de révision avec matière, salle, horaire et places. Dans le second navigateur, rejoindre le cercle et montrer la mise à jour en direct.
5. **1:50–2:20 · La cohérence.** Tenter de créer un deuxième cercle qui chevauche la même salle ou de rejoindre deux séances simultanées. Expliquer que le coordinateur rejette le conflit.
6. **2:20–2:45 · Les choix et les limites.** Expliquer l’expiration de 15 minutes, la reprise d’état via RMI quand UDP est perdu, et l’absence de persistance/chiffrement dans cette version.

Fermer sur l’usage potentiel pour les étudiants de la FSS. L’énoncé demande une capsule vidéo de 2 à 3 minutes ; l’étudiant doit enregistrer et joindre lui-même la vidéo au dossier de remise.
