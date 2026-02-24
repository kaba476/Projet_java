package messagerie.protocol;

// Préfixes des commandes client-serveur
public final class Protocol {
    private Protocol() {}

    public static final String LOGIN = "LOGIN";
    public static final String REGISTER = "REGISTER";
    public static final String LOGOUT = "LOGOUT";
    public static final String LIST_USERS = "LIST_USERS";
    public static final String LIST_ALL = "LIST_ALL";
    public static final String SEND = "SEND";
    public static final String HISTORY = "HISTORY";
    public static final String MSG = "MSG";
    public static final String USER_LIST = "USER_LIST";
    public static final String STATUS = "STATUS";
    public static final String OK = "OK";
    public static final String ERROR = "ERROR";
    public static final String SEP = "|";
}
