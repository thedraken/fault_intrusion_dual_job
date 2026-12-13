package org.uni.lu;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.uni.lu.devices.AbstractSender;
import org.uni.lu.devices.Drone;
import org.uni.lu.messages.AbstractMessage;

import java.util.*;

public class Network {

    private static final Logger log = LoggerFactory.getLogger(Network.class);

    private final LinkedHashMap<AbstractSender, LinkedList<AbstractMessage>> queuedMessages;
    private long round = 0;

    public Network() {
        this.queuedMessages = new LinkedHashMap<>();
    }

    public void addSenders(List<AbstractSender> senders) {
        senders.forEach(sender -> this.queuedMessages.putIfAbsent(sender, new LinkedList<>()));
    }

    public void send(AbstractSender fromDevice, AbstractSender sendToDevice, AbstractMessage message) {
        LinkedList<AbstractMessage> queue = queuedMessages.computeIfAbsent(sendToDevice, k -> new LinkedList<>());
        if (fromDevice instanceof Drone drone) {
            //Only add the message if it exists, do not add null values
            drone.getBehaviour().apply(this, sendToDevice, message).ifPresent(queue::add);
        } else {
            queue.add(message);
        }
    }

    public void broadcast(AbstractSender fromDevice, AbstractMessage message) {
        queuedMessages.forEach((k, v) -> {
            if (k.getSenderType() == SenderType.DRONE) {
                if (fromDevice instanceof Drone drone) {
                    //Only add the message if it exists, do not add null values
                    drone.getBehaviour().apply(this, k, message).ifPresent(v::add);
                } else {
                    v.add(message);
                }
            }
        });
    }

    public boolean step() {
        List<Map.Entry<AbstractSender, AbstractMessage>> deliveries = new ArrayList<>();
        queuedMessages.forEach((device, queue) -> {
            AbstractMessage message = queue.poll();
            if (message != null) {
                deliveries.add(Map.entry(device, message));
            }
        });

        if (deliveries.isEmpty()) {
            return false;
        }

        round++;
        log.debug("Round {}: delivering {} message(s)", round, deliveries.size());
        deliveries.forEach(delivery -> delivery.getKey().receive(delivery.getValue()));
        return true;
    }

    public boolean hasPendingMessages() {
        return queuedMessages.values().stream().anyMatch(queue -> !queue.isEmpty());
    }

    public long getRound() {
        return round;
    }

    public Optional<AbstractSender> getDevice(SenderType senderType, Long id) {
        return queuedMessages.keySet().stream()
                .filter(device -> device.getSenderType() == senderType && device.getId().equals(id))
                .findFirst();
    }
}
