package messagerie.persistence;

import messagerie.model.Message;
import messagerie.model.MessageStatus;
import messagerie.model.User;
import org.hibernate.Session;
import org.hibernate.Transaction;
import org.hibernate.query.Query;

import java.util.List;

// Enregistrement et historique des messages
public class MessageRepository {

    /** Enregistre un message (envoi ou file d'attente) */
    public Message save(Message msg) {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            Transaction tx = s.beginTransaction();
            s.persist(msg);
            tx.commit();
            return msg;
        }
    }

    /** Historique entre deux utilisateurs, ordre chronologique */
    public List<Message> getConversation(Long userId1, Long userId2) {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            Query<Message> q = s.createQuery(
                "from Message m where (m.sender.id = :a and m.receiver.id = :b) or (m.sender.id = :b and m.receiver.id = :a) order by m.dateEnvoi",
                Message.class);
            q.setParameter("a", userId1);
            q.setParameter("b", userId2);
            return q.list();
        }
    }

    /** Messages non lus pour un destinataire */
    public List<Message> findNonLusPourDestinataire(Long receiverId) {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            Query<Message> q = s.createQuery(
                "from Message m where m.receiver.id = :rid and m.statut != :lu order by m.dateEnvoi",
                Message.class);
            q.setParameter("rid", receiverId);
            q.setParameter("lu", MessageStatus.LU);
            return q.list();
        }
    }

    /** Passe les messages à LU */
    public void marquerCommeLus(Long receiverId, Long senderId) {
        try (Session s = HibernateUtil.getSessionFactory().openSession()) {
            Transaction tx = s.beginTransaction();
            Query<?> q = s.createQuery(
                "update Message m set m.statut = 'LU' where m.receiver.id = :rid and m.sender.id = :sid");
            q.setParameter("rid", receiverId);
            q.setParameter("sid", senderId);
            q.executeUpdate();
            tx.commit();
        }
    }
}
