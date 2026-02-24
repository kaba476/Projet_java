# Messagerie Association — Projet G2

Application de **messagerie instantanée** pour associations et événements : client-serveur en Java avec JavaFX, Sockets et Hibernate/MySQL.

---

## 1. Contexte du projet

Une association souhaite une application de messagerie **interne** permettant à ses membres de communiquer en **temps réel** via un système **client-serveur**. L’application doit assurer :

- l’**authentification** des utilisateurs ;
- l’**échange de messages** en temps réel ;
- la **sauvegarde** des données en base ;
- l’**affichage** des conversations via **JavaFX**.

---

## 2. Technologies utilisées

| Technologie        | Usage                                      |
|--------------------|--------------------------------------------|
| **Java 17+**       | Langage, POO                               |
| **JavaFX**         | Interface graphique (écrans, boutons, chat)|
| **Sockets Java**   | `ServerSocket`, `Socket` — communication TCP |
| **Hibernate / JPA**| Persistance (entités, requêtes)            |
| **MySQL**          | Base de données (tables `users`, `messages`)|
| **Maven**          | Dépendances et compilation                 |

---

## 3. Architecture

- **Serveur** : écoute sur le port **9000**, accepte les connexions, lance **un thread par client** (RG11), gère les commandes (login, envoi, historique, etc.) et l’accès à la base.
- **Client** : application JavaFX qui se connecte au serveur, affiche l’écran de connexion/inscription, puis la fenêtre de messagerie (liste des membres, zone de chat, envoi de messages).

Les échanges client-serveur sont en **texte** (une commande par ligne), avec un séparateur `|`.

---

## 4. Fonctionnalités réalisées

### 4.1 Gestion des comptes

- **Inscription** avec choix du rôle : `ORGANISATEUR`, `MEMBRE`, `BENEVOLE`.
- **Connexion** et **déconnexion**.
- **Statut** : à la connexion → `ONLINE` ; à la déconnexion ou perte de connexion → `OFFLINE` (en base et notifié aux autres clients).

### 4.2 Messagerie

- **Envoi** d’un message à un membre (sélection dans la liste).
- **Réception en temps réel** : les messages arrivent sans recharger.
- **Historique** : en cliquant sur un membre, la conversation avec lui s’affiche par ordre chronologique.
- **Liste des membres connectés** : affichée à gauche ; mise à jour lors des notifications de statut (connexion/déconnexion d’autres utilisateurs).
- **Organisateur** : bouton « Voir tous » pour afficher **tous les membres inscrits** (pas seulement les connectés).

### 4.3 Règles métier (RG) — implémentation

| Règle | Description | Implémentation |
|-------|-------------|----------------|
| **RG1** | Username unique | Vérifié à l’inscription ; refus si déjà pris. |
| **RG2** | Authentification pour envoyer/consulter | Toutes les commandes (SEND, HISTORY, LIST_*) exigent un utilisateur connecté. |
| **RG3** | Une seule connexion par utilisateur | Refus du login si l’utilisateur est déjà connecté ailleurs. |
| **RG4** | Statut ONLINE à la connexion, OFFLINE à la déconnexion | Mis à jour en base et diffusé aux autres clients (STATUS). |
| **RG5** | Envoi si expéditeur connecté et destinataire existant | Vérifié côté serveur avant enregistrement du message. |
| **RG6** | Message hors ligne enregistré et livré à la reconnexion | Messages persistés ; à la connexion, le serveur envoie les messages en attente. |
| **RG7** | Contenu non vide, max 1000 caractères | Contrôlé côté serveur (et rappel côté client). |
| **RG8** | Historique par ordre chronologique | Requête HQL avec `order by m.dateEnvoi`. |
| **RG9** | Mots de passe hachés | SHA-256 ; seul le hash est stocké en base. |
| **RG10** | Perte de connexion → erreur et passage hors ligne | Client détecte la déconnexion, affiche une alerte et propose de fermer. |
| **RG11** | Un thread par client côté serveur | Chaque `Socket` accepté est traité dans un `ClientHandler` (nouveau thread). |
| **RG12** | Journalisation connexions / déconnexions / envois | Fichier `server.log` (connexion, déconnexion, envoi de messages). |
| **RG13** | ORGANISATEUR peut consulter la liste complète des membres | Commande `LIST_ALL` réservée au rôle ORGANISATEUR. |

---

## 5. Modèle de données

### 5.1 Entité `User`

| Champ         | Type           | Description                          |
|---------------|----------------|--------------------------------------|
| `id`          | Long           | Identifiant unique (auto-incrémenté) |
| `username`    | String         | Nom d’utilisateur (unique)            |
| `password`    | String         | Mot de passe haché (SHA-256)         |
| `role`        | Enum           | ORGANISATEUR, MEMBRE, BENEVOLE        |
| `status`      | Enum           | ONLINE, OFFLINE                      |
| `dateCreation`| LocalDateTime  | Date d’inscription                   |

### 5.2 Entité `Message`

| Champ      | Type          | Description                          |
|------------|---------------|--------------------------------------|
| `id`       | Long          | Identifiant unique (auto-incrémenté) |
| `sender`   | User          | Expéditeur                           |
| `receiver` | User          | Destinataire                         |
| `contenu`  | String (1000) | Texte du message                     |
| `dateEnvoi`| LocalDateTime | Date et heure d’envoi                |
| `statut`   | Enum          | ENVOYE, RECU, LU                     |

Les tables sont créées automatiquement au premier lancement du serveur (`hibernate.hbm2ddl.auto=update`).

---

## 6. Structure du projet (paquets et rôles)

```
src/main/java/messagerie/
├── model/                    # Modèle de données
│   ├── User.java             # Entité utilisateur (JPA)
│   ├── Message.java          # Entité message (JPA)
│   ├── Role.java             # Enum ORGANISATEUR, MEMBRE, BENEVOLE
│   ├── UserStatus.java       # Enum ONLINE, OFFLINE
│   └── MessageStatus.java    # Enum ENVOYE, RECU, LU
│
├── persistence/              # Accès base de données
│   ├── HibernateUtil.java   # Configuration Hibernate + SessionFactory
│   ├── UserRepository.java  # CRUD utilisateurs, recherche par username, statut
│   └── MessageRepository.java # Sauvegarde messages, historique, messages non lus
│
├── protocol/                 # Protocole client-serveur
│   └── Protocol.java        # Constantes (LOGIN, REGISTER, SEND, MSG, etc.)
│
├── server/                   # Serveur TCP
│   ├── Server.java          # Point d’entrée serveur, écoute port 9000, journalisation
│   └── ClientHandler.java   # Un thread par client : lecture commandes, login, envoi, etc.
│
└── client/                   # Client JavaFX
    ├── ClientMain.java      # Point d’entrée (lance ClientApp)
    ├── ClientApp.java       # Application JavaFX : écrans connexion + messagerie
    ├── ClientState.java     # État courant (userId, username, rôle)
    └── NetworkClient.java   # Connexion socket, envoi/réception, callback sur les lignes reçues
```

---

## 7. Protocole client-serveur (résumé)

Format : une ligne par commande ou réponse, champs séparés par `|`.

| Commande (client → serveur) | Description |
|-----------------------------|-------------|
| `LOGIN\|user\|pass` | Connexion |
| `REGISTER\|user\|pass\|role` | Inscription (role = ORGANISATEUR / MEMBRE / BENEVOLE) |
| `LOGOUT` | Déconnexion |
| `LIST_USERS` | Liste des membres connectés |
| `LIST_ALL` | Liste de tous les membres (ORGANISATEUR uniquement) |
| `SEND\|receiverId\|contenu` | Envoi d’un message |
| `HISTORY\|otherUserId` | Historique de la conversation avec cet utilisateur |

| Réponse (serveur → client) | Description |
|----------------------------|-------------|
| `OK\|...` | Succès (détails optionnels) |
| `ERROR\|message` | Erreur |
| `USER_LIST\|id1\|name1\|id2\|name2\|...` | Liste d’utilisateurs |
| `MSG\|id\|senderId\|senderName\|contenu\|date` | Message reçu ou ligne d’historique |
| `STATUS\|userId\|username\|ONLINE\|OFFLINE` | Notification de changement de statut |

---

## 8. Base de données (MySQL)

### 8.1 Création de la base

1. Installer **MySQL** (ou MariaDB) et démarrer le service.
2. Créer la base :
   ```sql
   CREATE DATABASE messagerie_association CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```
3. Les tables `users` et `messages` sont créées automatiquement au premier lancement du serveur.

### 8.2 Configuration

Fichier : `messagerie.persistence.HibernateUtil` (dans le code).

- **URL** : `jdbc:mysql://localhost:3306/messagerie_association?useSSL=false&serverTimezone=UTC`
- **Utilisateur** : `root` (par défaut)
- **Mot de passe** : vide par défaut

Adapter l’URL (port, nom de base), le nom d’utilisateur et le mot de passe selon ton installation MySQL.

---

## 9. Lancer le projet

### 9.1 Prérequis

- **JDK 17** (ou supérieur).
- **Maven** (ou prise en charge Maven dans IntelliJ).
- **MySQL** installé, base `messagerie_association` créée, paramètres éventuellement ajustés dans `HibernateUtil`.

### 9.2 Lancer le serveur

- **IntelliJ** : exécuter la classe **`messagerie.server.Server`** (Run).
- Ou utiliser la configuration de run **Server** si elle est définie.

Le serveur écoute sur le **port 9000**. Les logs sont écrits dans **`server.log`** à la racine du projet.

### 9.3 Lancer le client

- **IntelliJ** : exécuter la classe **`messagerie.client.ClientMain`** (Run).
- Ou utiliser la configuration de run **ClientMain**.

Le client se connecte à **localhost:9000**. Tu peux lancer **plusieurs instances** de ClientMain pour simuler plusieurs utilisateurs.

### 9.4 Utilisation rapide

1. Lancer d’abord le **serveur**, attendre « Serveur démarré sur le port 9000 ».
2. Lancer un ou plusieurs **clients**.
3. Sur le client : **Inscription** (choisir un rôle) puis **Connexion** avec le même login/mot de passe.
4. Sélectionner un membre dans la liste à gauche pour afficher l’historique et envoyer des messages.
5. Si tu es **ORGANISATEUR**, utiliser « Voir tous » pour afficher tous les membres inscrits.

---

## 10. Ce qui est accompli / non accompli

### 10.1 Accompli

- Contexte, technologies, architecture client-serveur.
- Gestion des comptes : inscription avec rôle, connexion, déconnexion, statut en ligne/hors ligne.
- Messagerie : envoi, réception en temps réel, historique chronologique, liste des membres connectés.
- Modèle de données User et Message conforme au sujet.
- **Toutes les règles de gestion RG1 à RG13** implémentées comme indiqué dans le tableau ci-dessus.
- Journalisation serveur (RG12), mots de passe hachés (RG9), un thread par client (RG11), livraison des messages en attente à la reconnexion (RG6).

### 10.2 Non accompli ou partiel

- **Statut RECU** des messages : le sujet prévoit ENVOYE, RECU, LU ; le code utilise surtout ENVOYE et LU (marquage « lu » à la livraison). Le passage explicite à RECU à la délivraison n’est pas fait.
- **PostgreSQL** : seule MySQL est configurée ; pas de configuration ni de documentation pour PostgreSQL.
- **Rafraîchissement périodique** de la liste des connectés : la liste est mise à jour via les notifications STATUS ; pas de timer côté client pour rafraîchir automatiquement à intervalle fixe (comportement déjà correct pour le sujet).

### 10.3 Hors périmètre du sujet

- Tests unitaires.
- Reconnexion automatique ou gestion avancée des erreurs réseau.
- Écrans supplémentaires (profil, changement de mot de passe).
- Interface avancée (FXML, thèmes).

---

## 11. Fichiers utiles

- **`pom.xml`** : dépendances Maven (Hibernate, MySQL, JavaFX).
- **`server.log`** : journal du serveur (créé après le premier lancement).
- **Configurations de run IntelliJ** : `.idea/runConfigurations/Server.xml` et `ClientMain.xml` (si présentes).

---

*Projet G2 — Messagerie pour Associations & Événements.*
