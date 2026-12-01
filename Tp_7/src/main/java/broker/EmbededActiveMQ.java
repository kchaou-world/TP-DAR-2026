package broker;

import org.apache.activemq.broker.BrokerService;

public class EmbededActiveMQ {

    public static void main(String[] args) {
        try {
            // a. Création de l'objet qui représente le broker
            BrokerService broker = new BrokerService();
            broker.setBrokerName("TP7Broker");
            broker.setPersistent(false);   // messages gardés en mémoire seulement
            broker.setUseJmx(false);       // pas de supervision JMX

            // b. Connecteur TCP : écoute sur toutes les interfaces, port 61616
            broker.addConnector("tcp://0.0.0.0:61616");

            // c. Démarrage du broker
            broker.start();
            System.out.println("Broker ActiveMQ démarré sur tcp://0.0.0.0:61616");

            // Garde le programme actif tant que le broker tourne
            broker.waitUntilStopped();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}