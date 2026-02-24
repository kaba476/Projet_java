package messagerie.persistence;

import messagerie.model.Role;
import messagerie.model.User;
import messagerie.model.UserStatus;
import org.hibernate.Session;
import org.hibernate.Transaction;
import org.hibernate.query.Query;

import java.util.List;
import java.util.Optional;

// Lecture / écriture des utilisateurs en base
public class UserRepository {

    /** Cherche un utilisateur par son login */
    public Optional<User> findByUsername(String username) {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            Query<User> q = s.createQuery("from User u where u.username = :name", User.class);
            q.setParameter("name", username);
            return q.uniqueResultOptional();
        }
    }

    /** Enregistre un nouvel utilisateur (inscription) */
    public User save(User user) {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            Transaction tx = s.beginTransaction();
            s.persist(user);
            tx.commit();
            return user;
        }
    }

    /** Met à jour le statut en base */
    public void updateStatus(Long userId, UserStatus status) {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            Transaction tx = s.beginTransaction();
            User u = s.get(User.class, userId);
            if (u != null) {
                u.setStatus(status);
                s.merge(u);
            }
            tx.commit();
        }
    }

    /** Liste tous les utilisateurs (pour ORGANISATEUR) */
    public List<User> findAll() {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            return s.createQuery("from User order by username", User.class).list();
        }
    }

    /** Liste des utilisateurs actuellement en ligne */
    public List<User> findOnline() {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            Query<User> q = s.createQuery("from User u where u.status = :st", User.class);
            q.setParameter("st", UserStatus.ONLINE);
            return q.list();
        }
    }

    /** Récupère un utilisateur par id */
    public Optional<User> findById(Long id) {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            return Optional.ofNullable(s.get(User.class, id));
        }
    }
}
