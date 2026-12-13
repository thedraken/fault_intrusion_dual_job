package org.uni.lu;

import org.uni.lu.devices.AbstractSender;
import org.uni.lu.devices.Drone;
import org.uni.lu.messages.AbstractMessage;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;

public class Network {

    private final HashMap<AbstractSender, LinkedList<AbstractMessage>> queuedMessages;

    public Network() {
        this.queuedMessages = new HashMap<>();
    }

    public void addSenders(List<AbstractSender> senders) {
        senders.forEach(sender -> this.queuedMessages.putIfAbsent(sender, new LinkedList<>()));
    }

    public void send(AbstractSender fromDevice, AbstractSender sendToDevice, AbstractMessage message) {
        queuedMessages.putIfAbsent(sendToDevice, new LinkedList<>());
        if (fromDevice instanceof Drone drone) {
            drone.getBehaviour().apply(this, sendToDevice, message).ifPresent(optMessage -> queuedMessages.get(sendToDevice).add(optMessage));
        } else {
            queuedMessages.get(sendToDevice).add(message);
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
}
