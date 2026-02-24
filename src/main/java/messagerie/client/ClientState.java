package messagerie.client;

import messagerie.model.Role;

/** État courant du client (utilisateur connecté) */
public class ClientState {
    private long userId;
    private String username;
    private Role role;

    public long getUserId() { return userId; }
    public void setUserId(long userId) { this.userId = userId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }

    public boolean isOrganisateur() { return role == Role.ORGANISATEUR; }
}
