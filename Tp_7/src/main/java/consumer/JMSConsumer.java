package consumer;

import org.apache.activemq.ActiveMQConnectionFactory;
import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.JMSException;
import javax.jms.MessageConsumer;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.jms.Topic;

public class JMSConsumer {

    public static void main(String[] args) {
        try {
            // 4. ConnectionFactory avec l'URL du serveur JMS
            ConnectionFactory factory = new ActiveMQConnectionFactory("tcp://localhost:61616");

            // 5. Connexion
            Connection connection = factory.createConnection();

            // 6. Session (non transactionnelle, accusé automatique)
            Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);

            // 7. Destination : le même Topic que le producteur
            Topic topic = session.createTopic("TP7.TOPIC");

            // 8. Consommateur associé à la session et à la destination
            MessageConsumer consumer = session.createConsumer(topic);

            // 9. Démarrage de la connexion : la réception peut commencer
            connection.start();

            // 10. Listener : réception asynchrone, appelée à chaque nouveau message
            consumer.setMessageListener(message -> {
                try {
                    if (message instanceof TextMessage) {
                        String texte = ((TextMessage) message).getText();
                        System.out.println("Message reçu : " + texte);
                    } else {
                        System.out.println("Message de type inattendu : " + message);
                    }
                } catch (JMSException e) {
                    e.printStackTrace();
                }
            });

            System.out.println("Consumer en attente de messages sur TP7.TOPIC...");
            System.out.println("(appuyer sur Entrée pour arrêter)");
            System.in.read();   // garde le programme actif

            consumer.close();
            session.close();
            connection.close();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}