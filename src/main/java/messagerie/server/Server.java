package messagerie.server;

import messagerie.persistence.HibernateUtil;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

// Démarre le serveur sur le port 9000
public class Server {

    private static final int PORT = 9000;
    public static final Logger logger = Logger.getLogger(Server.class.getName());
    /** Map userId -> ClientHandler pour envoi ciblé */
    private static final ConcurrentHashMap<Long, ClientHandler> clientsConnectes = new ConcurrentHashMap<>();

    public static void log(String message) {
        logger.info(message);
    }

    public static void main(String[] args) {
        configurerJournal();
        HibernateUtil.getSessionFactory();
        try (ServerSocket serverSocket = new ServerSocket(PORT)) {
            logger.info("Serveur démarré sur le port " + PORT);
            while (true) {
                Socket clientSocket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(clientSocket, clientsConnectes);
                new Thread(handler).start();
            }
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Erreur serveur", e);
        }
    }

    // Journal des connexions et messages (RG12)
    private static void configurerJournal() {
        try {
            FileHandler fh = new FileHandler("server.log", true);
            fh.setFormatter(new SimpleFormatter());
            logger.addHandler(fh);
            logger.setLevel(Level.INFO);
        } catch (IOException e) {
            logger.warning("Impossible d'ouvrir server.log: " + e.getMessage());
        }
    }
}
