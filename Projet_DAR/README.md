# StudyPulse

StudyPulse est une application web pour les étudiants de la Faculté des Sciences de Sfax. Elle aide à choisir un lieu où travailler à partir de signalements récents, puis à créer ou rejoindre un petit groupe de révision.

## L’idée

Un emploi du temps indique où se trouvent les salles, mais pas toujours si elles sont calmes au moment où l’on veut travailler. StudyPulse rassemble les observations des étudiants : affluence estimée, bruit et prises disponibles. Un signal reste visible pendant 15 minutes ; l’interface montre aussi combien de retours récents le soutiennent.

Les cercles focus ajoutent une coordination légère : un étudiant propose une matière, un espace, un horaire et un nombre de places. Le coordinateur refuse les chevauchements dans une même salle et empêche un participant de rejoindre deux séances qui se recouvrent.

## Technologies distribuées

- **Java RMI** : recherche des espaces, calcul des indicateurs, signalements, création et inscription aux cercles. Le coordinateur est l’autorité pour les places et les conflits de réservation.
- **Sockets UDP unicast** : notifications rapides envoyées par le coordinateur à la passerelle web après un signalement ou une modification de cercle.
- **Interface web** : la page est faite en HTML, CSS et JavaScript. Une passerelle HTTP Java sert les fichiers et relaie les actions vers le service RMI.
- **SSE** : la passerelle retransmet les changements UDP aux navigateurs avec Server-Sent Events. Un rafraîchissement périodique récupère aussi les événements éventuellement manqués.

## Lancer sous Windows

Prérequis : JDK 17 ou plus récent. Le projet cible le bytecode Java 17. Le wrapper Maven télécharge les dépendances lors de la première compilation.

Si PowerShell affiche `JAVA_HOME not found`, définis le chemin du JDK dans le terminal avant de compiler ou lancer les JAR :

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-27"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
```

Ouvre PowerShell dans le dossier `Projet_DAR` :

```powershell
.\mvnw.cmd -DskipTests clean package
```

Dans un premier terminal, démarre le coordinateur et laisse cette fenêtre ouverte :

```powershell
java -jar .\studypulse-coordinator\target\studypulse-coordinator-1.0.0.jar
```

Dans un deuxième terminal, lance l’interface :

```powershell
java -jar .\studypulse-web\target\studypulse-web-1.0.0.jar
```

Ouvre ensuite [http://127.0.0.1:8080](http://127.0.0.1:8080). Partage un signalement, puis crée ou rejoins un cercle focus. Pour illustrer la synchronisation, ouvre la même adresse dans une fenêtre privée ou un autre navigateur : chaque onglet possède sa propre identité de session.

Par défaut, RMI utilise TCP `1099` (registre) et `1100` (service). UDP utilise un port éphémère propre à chaque client. Pour un réseau local, démarre le coordinateur avec son adresse LAN :

```powershell
$env:STUDYPULSE_ADVERTISED_HOST = "192.168.1.20"
java -jar .\studypulse-coordinator\target\studypulse-coordinator-1.0.0.jar
```

Pour publier le site sur le réseau local, démarre aussi la passerelle avec son adresse d’écoute et son adresse UDP joignable :

```powershell
$env:STUDYPULSE_WEB_HOST = "0.0.0.0"
$env:STUDYPULSE_WEB_ADVERTISED_HOST = "192.168.1.21"
java -jar .\studypulse-web\target\studypulse-web-1.0.0.jar
```

Les étudiants ouvrent alors `http://192.168.1.21:8080`. Si le coordinateur tourne sur une autre machine, indique son adresse avec `STUDYPULSE_COORDINATOR_HOST`. Ouvre TCP `1099–1100` sur le pare-feu du coordinateur, TCP `8080` sur celui de la passerelle, et autorise les datagrammes UDP du coordinateur vers la passerelle.

## Architecture

```mermaid
flowchart LR
  B1[Navigateur · étudiant A] -->|HTTP · pages et API| G[Passerelle web Java]
  B2[Navigateur · étudiant B] -->|HTTP · pages et API| G
  G -->|RMI · actions et état| R[Coordinateur RMI]
  R -->|UDP · ROOM / CIRCLES| G
  G -->|SSE · rafraîchissement en direct| B1
  G -->|SSE · rafraîchissement en direct| B2
  R --> D[(Données de démonstration en mémoire)]
```

Les détails sont dans [docs/architecture.md](docs/architecture.md), [docs/requirements.md](docs/requirements.md) et [docs/demo.md](docs/demo.md).

## Direction visuelle

L’interface reprend les tons du portfolio de référence sans en reprendre les textes ou les éléments personnels : ivoire `#F4F2EE`, encre `#0D0D0D`, indigo `#5C6BC0`, surfaces blanches et séparateurs `#E9E6E0`. Les titres utilisent une sérif éditoriale, les contrôles une sans-sérif, et les repères techniques une monospace.

## Limites et données

- Les espaces et cercles d’exemple sont fournis en mémoire par le coordinateur. Ils sont réinitialisés à son redémarrage.
- L’affluence et le bruit sont des signalements étudiants, pas des capteurs certifiés. Les signaux vieux de plus de 15 minutes sont supprimés.
- Le prototype ne gère pas d’identité réelle, de mot de passe, ni de données de localisation personnelle.
- RMI et UDP ne sont pas chiffrés : utiliser uniquement un réseau de démonstration de confiance.
- La passerelle diffuse les notifications UDP avec SSE ; le navigateur se rafraîchit aussi toutes les 20 secondes si une notification est perdue.
