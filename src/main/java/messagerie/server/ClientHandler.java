package messagerie.server;

import messagerie.model.*;
import messagerie.persistence.MessageRepository;
import messagerie.persistence.UserRepository;
import messagerie.protocol.Protocol;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

// Un thread par client connecté (règle RG11)
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final ConcurrentHashMap<Long, ClientHandler> clientsConnectes;
    private final UserRepository userRepo = new UserRepository();
    private final MessageRepository messageRepo = new MessageRepository();
    private User currentUser;
    private BufferedReader in;
    private PrintWriter out;
    private volatile boolean running = true;

    public ClientHandler(Socket socket, ConcurrentHashMap<Long, ClientHandler> clientsConnectes) {
        this.socket = socket;
        this.clientsConnectes = clientsConnectes;
    }

    @Override
    public void run() {
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
            String line;
            while (running && (line = in.readLine()) != null) {
                traiterCommande(line);
            }
        } catch (IOException e) {
            if (running) Server.log("Erreur lecture client: " + e.getMessage());
        } finally {
            deconnecter();
        }
    }

    // Décode et exécute la commande reçue
    private void traiterCommande(String line) {
        if (line.isBlank()) return;
        String[] parts = line.split("\\" + Protocol.SEP, -1);
        String cmd = parts[0];
        try {
            switch (cmd) {
                case Protocol.LOGIN -> faireLogin(parts);
                case Protocol.REGISTER -> faireRegister(parts);
                case Protocol.LOGOUT -> faireLogout();
                case Protocol.LIST_USERS -> envoyerListeConnectes();
                case Protocol.LIST_ALL -> envoyerListeTous();
                case Protocol.SEND -> envoyerMessage(parts);
                case Protocol.HISTORY -> envoyerHistorique(parts);
                default -> envoyer(Protocol.ERROR + Protocol.SEP + "Commande inconnue");
            }
        } catch (Exception e) {
            envoyer(Protocol.ERROR + Protocol.SEP + e.getMessage());
        }
    }

    private void faireLogin(String[] parts) {
        if (parts.length < 3) throw new IllegalArgumentException("LOGIN|user|pass requis");
        String username = parts[1].trim();
        String password = parts[2];
        User u = userRepo.findByUsername(username).orElseThrow(() -> new IllegalArgumentException("Utilisateur inconnu"));
        String hash = hashPassword(password);
        if (!hash.equals(u.getPassword())) throw new IllegalArgumentException("Mot de passe incorrect");
        if (clientsConnectes.values().stream().anyMatch(h -> h.currentUser != null && h.currentUser.getId().equals(u.getId())))
            throw new IllegalArgumentException("Déjà connecté ailleurs (RG3)");
        currentUser = u;
        u.setStatus(UserStatus.ONLINE);
        userRepo.updateStatus(u.getId(), UserStatus.ONLINE);
        clientsConnectes.put(u.getId(), this);
        Server.log("Connexion: " + username);
        envoyer(Protocol.OK + Protocol.SEP + u.getId() + Protocol.SEP + u.getUsername() + Protocol.SEP + u.getRole().name());
        diffuserStatus(u.getId(), u.getUsername(), "ONLINE");
        livrerMessagesEnAttente();
    }

    private void faireRegister(String[] parts) {
        if (parts.length < 4) throw new IllegalArgumentException("REGISTER|user|pass|role requis");
        String username = parts[1].trim();
        String password = parts[2];
        Role role = Role.valueOf(parts[3].trim().toUpperCase());
        if (username.isEmpty()) throw new IllegalArgumentException("Username vide");
        if (userRepo.findByUsername(username).isPresent()) throw new IllegalArgumentException("Username déjà pris (RG1)");
        if (password.isEmpty()) throw new IllegalArgumentException("Mot de passe vide");
        User u = new User(username, hashPassword(password), role);
        userRepo.save(u);
        Server.log("Inscription: " + username);
        envoyer(Protocol.OK + Protocol.SEP + "Inscription OK");
    }

    private void faireLogout() {
        deconnecter();
    }

    /** Envoie la liste des membres connectés */
    private void envoyerListeConnectes() {
        exigerAuth();
        List<User> online = userRepo.findOnline();
        StringBuilder sb = new StringBuilder(Protocol.USER_LIST);
        for (User u : online) {
            if (!u.getId().equals(currentUser.getId()))
                sb.append(Protocol.SEP).append(u.getId()).append(Protocol.SEP).append(u.getUsername());
        }
        envoyer(sb.toString());
    }

    /** Liste complète des membres (ORGANISATEUR uniquement, RG13) */
    private void envoyerListeTous() {
        exigerAuth();
        if (currentUser.getRole() != Role.ORGANISATEUR) throw new IllegalArgumentException("Réservé organisateur");
        List<User> all = userRepo.findAll();
        StringBuilder sb = new StringBuilder(Protocol.USER_LIST);
        for (User u : all)
            sb.append(Protocol.SEP).append(u.getId()).append(Protocol.SEP).append(u.getUsername()).append(Protocol.SEP).append(u.getStatus().name());
        envoyer(sb.toString());
    }

    private void envoyerMessage(String[] parts) {
        exigerAuth();
        if (parts.length < 3) throw new IllegalArgumentException("SEND|receiverId|contenu");
        Long receiverId = Long.parseLong(parts[1]);
        String contenu = parts[2];
        if (contenu.isEmpty()) throw new IllegalArgumentException("Message vide (RG7)");
        if (contenu.length() > 1000) throw new IllegalArgumentException("Message trop long (RG7)");
        User receiver = userRepo.findById(receiverId).orElseThrow(() -> new IllegalArgumentException("Destinataire inconnu"));
        Message msg = new Message(currentUser, receiver, contenu);
        messageRepo.save(msg);
        Server.log("Message " + currentUser.getUsername() + " -> " + receiver.getUsername());
        ClientHandler dest = clientsConnectes.get(receiverId);
        if (dest != null) {
            dest.envoyer(Protocol.MSG + Protocol.SEP + msg.getId() + Protocol.SEP + currentUser.getId() + Protocol.SEP + currentUser.getUsername() + Protocol.SEP + contenu + Protocol.SEP + msg.getDateEnvoi().toString());
        }
        envoyer(Protocol.OK + Protocol.SEP + "Message envoyé");
    }

    private void envoyerHistorique(String[] parts) {
        exigerAuth();
        if (parts.length < 2) throw new IllegalArgumentException("HISTORY|otherUserId");
        Long otherId = Long.parseLong(parts[1]);
        List<Message> msgs = messageRepo.getConversation(currentUser.getId(), otherId);
        for (Message m : msgs) {
            String from = m.getSender().getId().equals(currentUser.getId()) ? currentUser.getUsername() : m.getSender().getUsername();
            envoyer(Protocol.MSG + Protocol.SEP + m.getId() + Protocol.SEP + m.getSender().getId() + Protocol.SEP + from + Protocol.SEP + m.getContenu() + Protocol.SEP + m.getDateEnvoi().toString());
        }
        envoyer(Protocol.OK + Protocol.SEP + "FIN_HISTORY");
    }

    // Livre les messages en attente (RG6)
    private void livrerMessagesEnAttente() {
        List<Message> nonLus = messageRepo.findNonLusPourDestinataire(currentUser.getId());
        for (Message m : nonLus) {
            envoyer(Protocol.MSG + Protocol.SEP + m.getId() + Protocol.SEP + m.getSender().getId() + Protocol.SEP + m.getSender().getUsername() + Protocol.SEP + m.getContenu() + Protocol.SEP + m.getDateEnvoi().toString());
        }
        if (!nonLus.isEmpty()) messageRepo.marquerCommeLus(currentUser.getId(), nonLus.get(0).getSender().getId());
    }

    private void exigerAuth() {
        if (currentUser == null) throw new IllegalArgumentException("Non authentifié (RG2)");
    }

    // Notifie tout le monde du statut en ligne
    private void diffuserStatus(Long userId, String username, String status) {
        String msg = Protocol.STATUS + Protocol.SEP + userId + Protocol.SEP + username + Protocol.SEP + status;
        for (ClientHandler h : clientsConnectes.values()) {
            if (h.currentUser != null && !h.currentUser.getId().equals(userId)) h.envoyer(msg);
        }
    }

    void envoyer(String message) {
        if (out != null) {
            out.println(message);
        }
    }

    private void deconnecter() {
        running = false;
        if (currentUser != null) {
            userRepo.updateStatus(currentUser.getId(), UserStatus.OFFLINE);
            clientsConnectes.remove(currentUser.getId());
            diffuserStatus(currentUser.getId(), currentUser.getUsername(), "OFFLINE");
            Server.log("Déconnexion: " + currentUser.getUsername());
            currentUser = null;
        }
        try { if (socket != null && !socket.isClosed()) socket.close(); } catch (IOException ignored) {}
    }

    private static String hashPassword(String password) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(password.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }
}
