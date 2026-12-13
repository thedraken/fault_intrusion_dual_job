package org.uni.lu;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.uni.lu.devices.AbstractSender;
import org.uni.lu.devices.Behaviour;
import org.uni.lu.devices.Client;
import org.uni.lu.devices.Drone;
import org.uni.lu.messages.ClientRequestMessage;

import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.LongStream;


public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private static final long faultyDevicesAllowed = 1;
    private static final double faultyChance = 0.5;
    private static final long maxRounds = 1000;

    static void main(String[] args) {

        long numberOfDrones = (3 * faultyDevicesAllowed) + 1;

        //Pass a seed as the first argument to repeat a run exactly
        long seed = args.length > 0 ? Long.parseLong(args[0]) : new Random().nextLong();
        log.info("Using seed {}", seed);
        RandomChecker randomChecker = new RandomChecker(seed);

        Network network = new Network();

        //Each device needs a unique ID, including the client
        List<AbstractSender> devices = LongStream.range(0, numberOfDrones)
                .mapToObj(i -> new Drone(i, new Behaviour(Behaviour.BehaviourType.HONEST, randomChecker, faultyChance), network))
                .collect(Collectors.toList());

        Client client = new Client(-1L, network);
        devices.add(client);

        network.addSenders(devices);

        Function function = new Function(Function.FUNCTION_TYPE.ADD, randomChecker.randomIntValue(10), randomChecker.randomIntValue(10));
        log.debug("Generated function {} for client to send", function);
        client.broadcast(new ClientRequestMessage(client.getNextMessageId(), client.getId(), function, client.incrementSequenceNumber()));

        while (network.hasPendingMessages() && network.getRound() < maxRounds) {
            network.step();
        }

        if (network.hasPendingMessages()) {
            log.warn("Stopped after {} rounds with messages still queued", network.getRound());
        } else {
            log.info("Network idle after {} rounds", network.getRound());
        }
    }
}
