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
    private final List<DropRule> dropRules = new ArrayList<>();
    private long round = 0;
    private long droppedMessages = 0;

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
            drone.getBehaviour().apply(this, sendToDevice, message).ifPresent(m -> enqueue(fromDevice, sendToDevice, m, queue));
        } else {
            enqueue(fromDevice, sendToDevice, message, queue);
        }
    }

    public void broadcast(AbstractSender fromDevice, Cluster cluster, AbstractMessage message) {
        queuedMessages.forEach((k, v) -> {
            if (k.getSenderType() == SenderType.DRONE && cluster.contains(k.getId())) {
                if (fromDevice instanceof Drone drone) {
                    //Only add the message if it exists, do not add null values
                    drone.getBehaviour().apply(this, k, message).ifPresent(m -> enqueue(fromDevice, k, m, v));
                } else {
                    enqueue(fromDevice, k, message, v);
                }
            }
        });
    }

    public void addDropRule(DropRule rule) {
        dropRules.add(rule);
    }

    public void clearDropRules() {
        dropRules.clear();
    }

    public long getDroppedMessages() {
        return droppedMessages;
    }

    private void enqueue(AbstractSender from, AbstractSender to, AbstractMessage message, LinkedList<AbstractMessage> queue) {
        if (dropRules.stream().anyMatch(rule -> rule.drop(from, to, message, round))) {
            droppedMessages++;
            log.trace("Round {}: dropped {} from {} {} to {} {}", round, message.getClass().getSimpleName(),
                    from.getSenderType(), from.getId(), to.getSenderType(), to.getId());
            return;
        }
        queue.add(message);
    }

    public boolean step() {
        round++;
        List<Map.Entry<AbstractSender, AbstractMessage>> deliveries = new ArrayList<>();
        queuedMessages.forEach((device, queue) -> {
            AbstractMessage message = queue.poll();
            if (message != null) {
                deliveries.add(Map.entry(device, message));
            }
        });

        if (!deliveries.isEmpty()) {
            log.debug("Round {}: delivering {} message(s)", round, deliveries.size());
        }
        deliveries.forEach(delivery -> delivery.getKey().receive(delivery.getValue()));
        new ArrayList<>(queuedMessages.keySet()).forEach(device -> device.tick(round));
        return !deliveries.isEmpty();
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
