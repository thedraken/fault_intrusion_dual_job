package org.uni.lu.devices;

import org.uni.lu.Network;
import org.uni.lu.SenderType;
import org.uni.lu.messages.AbstractMessage;

public class Client extends AbstractSender {

    public Client(Long id, Network network) {
        super(id, SenderType.CLIENT, network);
    }

    @Override
    public void receive(AbstractMessage message) {
        // TODO: collect ReplyMessages and accept a result once f+1 replicas agree on it
    }
}
