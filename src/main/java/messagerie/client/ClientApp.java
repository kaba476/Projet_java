package messagerie.client;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import messagerie.model.Role;
import messagerie.protocol.Protocol;

import java.util.Optional;

// Interface graphique : connexion puis chat
public class ClientApp extends Application {

    private static final String HOST = "localhost";
    private static final int PORT = 9000;

    private NetworkClient network;
    private ClientState state = new ClientState();
    private Stage stage;
    private ListView<String> listMembres;
    private TextArea zoneChat;
    private TextField champMessage;
    private Label labelStatut;
    private long destinataireSelectionne = -1;

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        afficherEcranConnexion();
        primaryStage.setTitle("Messagerie Association");
        primaryStage.show();
    }

    /** Premier écran : connexion ou inscription */
    private void afficherEcranConnexion() {
        VBox root = new VBox(15);
        root.setPadding(new Insets(20));
        root.setStyle("-fx-font-size: 14px;");

        Label titre = new Label("Messagerie Association");
        titre.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        TextField user = new TextField();
        user.setPromptText("Nom d'utilisateur");
        user.setPrefWidth(250);
        PasswordField pass = new PasswordField();
        pass.setPromptText("Mot de passe");
        pass.setPrefWidth(250);

        Button btnConnexion = new Button("Connexion");
        Button btnInscription = new Button("Inscription");
        ComboBox<Role> roleCombo = new ComboBox<>();
        roleCombo.getItems().addAll(Role.values());
        roleCombo.setValue(Role.MEMBRE);
        HBox boxInscription = new HBox(10, new Label("Rôle :"), roleCombo);

        btnConnexion.setOnAction(e -> {
            String u = user.getText().trim();
            String p = pass.getText();
            if (u.isEmpty() || p.isEmpty()) { alerter("Remplissez login et mot de passe"); return; }
            connecterPuisLogin(u, p, null, btnConnexion, root);
        });

        btnInscription.setOnAction(e -> {
            String u = user.getText().trim();
            String p = pass.getText();
            if (u.isEmpty() || p.isEmpty()) { alerter("Remplissez tout"); return; }
            connecterPuisLogin(u, p, roleCombo.getValue(), btnInscription, root);
        });

        root.getChildren().addAll(titre, user, pass, btnConnexion, new Label("— ou —"), boxInscription, btnInscription);
        stage.setScene(new Scene(root, 400, 320));
    }

    private void connecterPuisLogin(String username, String password, Role roleInscription, Button bouton, VBox root) {
        bouton.setDisable(true);
        try {
            network = new NetworkClient();
            network.connect(HOST, PORT);
            preparerReception();
            if (roleInscription != null) {
                network.send(Protocol.REGISTER + Protocol.SEP + username + Protocol.SEP + password + Protocol.SEP + roleInscription.name());
            } else {
                network.send(Protocol.LOGIN + Protocol.SEP + username + Protocol.SEP + password);
            }
        } catch (Exception ex) {
            bouton.setDisable(false);
            alerter("Impossible de joindre le serveur : " + ex.getMessage());
        }
    }

    /** Traite les réponses du serveur (OK, ERROR, USER_LIST, MSG, STATUS) */
    private void preparerReception() {
        network.setOnLineReceived(line -> Platform.runLater(() -> traiterLigne(line)));
    }

    private void traiterLigne(String line) {
        if (line == null || line.isBlank()) return;
        String[] p = line.split("\\" + Protocol.SEP, -1);
        String cmd = p[0];
        switch (cmd) {
            case Protocol.OK -> {
                if (p.length >= 4 && state.getUsername() == null) {
                    state.setUserId(Long.parseLong(p[1]));
                    state.setUsername(p[2]);
                    state.setRole(Role.valueOf(p[3]));
                    ouvrirEcranMessagerie();
                }
                if (p.length >= 2 && "Inscription OK".equals(p[1])) {
                    alerter("Inscription réussie. Connectez-vous.");
                }
            }
            case Protocol.ERROR -> mettreStatut("Erreur: " + (p.length > 1 ? p[1] : line));
            case Protocol.USER_LIST -> mettreAJourListeMembres(p);
            case Protocol.MSG -> ajouterMessageDansChat(p);
            case Protocol.STATUS -> rafraichirListeMembres();
        }
    }

    private void ouvrirEcranMessagerie() {
        BorderPane root = new BorderPane();
        root.setPadding(new Insets(10));
        root.setStyle("-fx-font-size: 13px;");

        listMembres = new ListView<>();
        listMembres.setPrefWidth(220);
        listMembres.getSelectionModel().selectedItemProperty().addListener((o, old, neu) -> selectionnerMembre(neu));
        VBox left = new VBox(5, new Label("Membres connectés"), listMembres);
        Button btnListeTous = new Button("Voir tous (organisateur)");
        btnListeTous.setVisible(state.isOrganisateur());
        btnListeTous.setOnAction(e -> network.send(Protocol.LIST_ALL));
        left.getChildren().add(btnListeTous);

        zoneChat = new TextArea();
        zoneChat.setEditable(false);
        zoneChat.setWrapText(true);
        champMessage = new TextField();
        champMessage.setPromptText("Votre message (max 1000 caractères)");
        champMessage.setOnAction(e -> envoyerMessage());
        Button btnEnvoyer = new Button("Envoyer");
        btnEnvoyer.setOnAction(e -> envoyerMessage());
        HBox bottom = new HBox(10, champMessage, btnEnvoyer);
        bottom.setPadding(new Insets(5, 0, 0, 0));

        labelStatut = new Label("Connecté : " + state.getUsername());
        VBox center = new VBox(5, labelStatut, zoneChat, bottom);
        VBox.setVgrow(zoneChat, Priority.ALWAYS);

        root.setLeft(left);
        root.setCenter(center);
        stage.setScene(new Scene(root, 700, 500));
        network.send(Protocol.LIST_USERS);
    }

    private void selectionnerMembre(String selected) {
        if (selected == null) return;
        String[] parts = selected.split(" \\(");
        if (parts.length < 2) return;
        String idStr = parts[1].replace(")", "").trim();
        try {
            destinataireSelectionne = Long.parseLong(idStr);
            zoneChat.clear();
            network.send(Protocol.HISTORY + Protocol.SEP + destinataireSelectionne);
        } catch (NumberFormatException ignored) {}
    }

    private void mettreAJourListeMembres(String[] p) {
        listMembres.getItems().clear();
        for (int i = 1; i < p.length; i += 2) {
            if (i + 1 < p.length)
                listMembres.getItems().add(p[i + 1] + " (" + p[i] + ")");
        }
    }

    private void ajouterMessageDansChat(String[] p) {
        if (p.length < 5) return;
        String from = p[3];
        String contenu = p[4];
        String date = p.length > 5 ? p[5] : "";
        zoneChat.appendText("[" + date + "] " + from + " : " + contenu + "\n");
    }

    private void rafraichirListeMembres() {
        network.send(state.isOrganisateur() ? Protocol.LIST_ALL : Protocol.LIST_USERS);
    }

    private void envoyerMessage() {
        if (destinataireSelectionne <= 0) { alerter("Choisissez un destinataire"); return; }
        String texte = champMessage.getText();
        if (texte == null || texte.trim().isEmpty()) return;
        if (texte.length() > 1000) { alerter("Max 1000 caractères"); return; }
        network.send(Protocol.SEND + Protocol.SEP + destinataireSelectionne + Protocol.SEP + texte);
        champMessage.clear();
    }

    private void mettreStatut(String msg) {
        if (labelStatut != null) labelStatut.setText(msg);
        if (msg.contains("Connexion perdue")) {
            Optional<ButtonType> r = new Alert(Alert.AlertType.WARNING, "Connexion perdue. Fermer ?", ButtonType.OK, ButtonType.CANCEL).showAndWait();
            if (r.orElse(ButtonType.CANCEL) == ButtonType.OK) stage.close();
        }
    }

    private void alerter(String msg) {
        Platform.runLater(() -> new Alert(Alert.AlertType.WARNING, msg).showAndWait());
    }

    @Override
    public void stop() {
        if (network != null) {
            network.send(Protocol.LOGOUT);
            network.disconnect();
        }
    }

    public static void main(String[] args) {
        Application.launch(args);
    }
}
