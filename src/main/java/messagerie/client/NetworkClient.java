package messagerie.client;

import messagerie.protocol.Protocol;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

// Connexion au serveur et envoi / réception des messages
public class NetworkClient {

    private Socket socket;
    private BufferedReader in;
    private PrintWriter out;
    private Thread readerThread;
    private volatile boolean connected;
    /** Callback pour chaque ligne reçue (affichage dans l'UI) */
    private Consumer<String> onLineReceived;

    public void connect(String host, int port) throws IOException {
        socket = new Socket(host, port);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        connected = true;
        readerThread = new Thread(this::lectureLoop);
        readerThread.setDaemon(true);
        readerThread.start();
    }

    /** Boucle de lecture dans un thread dédié */
    private void lectureLoop() {
        try {
            String line;
            while (connected && (line = in.readLine()) != null) {
                String finalLine = line;
                if (onLineReceived != null) onLineReceived.accept(finalLine);
            }
        } catch (IOException e) {
            if (connected && onLineReceived != null)
                onLineReceived.accept(Protocol.ERROR + Protocol.SEP + "Connexion perdue (RG10)");
        } finally {
            connected = false;
        }
    }

    public void send(String message) {
        if (out != null) out.println(message);
    }

    public void disconnect() {
        connected = false;
        try {
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException ignored) {}
    }

    public boolean isConnected() { return connected; }

    public void setOnLineReceived(Consumer<String> onLineReceived) {
        this.onLineReceived = onLineReceived;
    }
}
