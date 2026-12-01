package producer;

import org.apache.activemq.ActiveMQConnectionFactory;
import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.DeliveryMode;
import javax.jms.MessageProducer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;

public class JMSProducer {

    private static final String EXPEDITEUR = "Kchaou";   // remplace par ton nom

    public static void main(String[] args) {
        try {
            // 2-4. ConnectionFactory : URL du broker (protocole TCP, adresse IP, port)
            ConnectionFactory factory = new ActiveMQConnectionFactory("tcp://localhost:61616");

            // 5. Connexion vers le broker, puis démarrage
            Connection connection = factory.createConnection();
            connection.start();

            // 6. Session transactionnelle, accusé de réception AUTO_ACKNOWLEDGE
            Session session = connection.createSession(true, Session.AUTO_ACKNOWLEDGE);

            // 7. Destination : un Topic
            Topic topic = session.createTopic("TP7.TOPIC");

            // 8. Producteur sur ce Topic, messages non persistants
            MessageProducer producer = session.createProducer(topic);
            producer.setDeliveryMode(DeliveryMode.NON_PERSISTENT);

            // 9. Création et envoi du message
            TextMessage message = session.createTextMessage("Hello World! From: " + EXPEDITEUR);
            producer.send(message);

            // Session transactionnelle : le message n'est réellement envoyé qu'au commit
            session.commit();
            System.out.println("Message envoyé : " + message.getText());

            // 10-11. Fermeture de la session puis de la connexion
            session.close();
            connection.close();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}