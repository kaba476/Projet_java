package messagerie.persistence;

import messagerie.model.Message;
import messagerie.model.User;
import org.hibernate.cfg.Configuration;

// Connexion à la base MySQL via Hibernate
public class HibernateUtil {

    private static final org.hibernate.SessionFactory sessionFactory;

    static {
        try {
            Configuration config = new Configuration();
            config.setProperty("hibernate.connection.driver_class", "com.mysql.cj.jdbc.Driver");
            config.setProperty("hibernate.connection.url", "jdbc:mysql://localhost:3306/messagerie_association?useSSL=false&serverTimezone=UTC");
            config.setProperty("hibernate.connection.username", "root");
            config.setProperty("hibernate.connection.password", "");
            config.setProperty("hibernate.dialect", "org.hibernate.dialect.MySQLDialect");
            config.setProperty("hibernate.hbm2ddl.auto", "update");
            config.setProperty("hibernate.show_sql", "false");
            config.addAnnotatedClass(User.class);
            config.addAnnotatedClass(Message.class);
            sessionFactory = config.buildSessionFactory();
        } catch (Throwable ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    public static org.hibernate.SessionFactory getSessionFactory() {
        return sessionFactory;
    }
}
