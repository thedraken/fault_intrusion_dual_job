package org.uni.lu;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.uni.lu.devices.CompletedRequest;

import java.util.Random;


public class Main {

    private static final Logger log = LoggerFactory.getLogger(Main.class);

    private static final long firstClusterFaultsAllowed = 1;
    private static final long secondClusterFaultsAllowed = 1;
    private static final double faultyChance = 0.5;
    private static final int numberOfRequests = 3;
    private static final long maxRounds = 20000;

    static void main(String[] args) {

        //Pass a seed as the first argument to repeat a run exactly
        long seed = args.length > 0 ? Long.parseLong(args[0]) : new Random().nextLong();
        log.info("Using seed {}", seed);

        ClusterSetup firstSetup = ClusterSetup.honest("DS1", firstClusterFaultsAllowed);
        ClusterSetup secondSetup = ClusterSetup.honest("DS2", secondClusterFaultsAllowed);

        Simulation simulation = new Simulation(seed, firstSetup, secondSetup, faultyChance, Timeouts.defaults());
        RandomChecker randomChecker = simulation.getRandomChecker();

        for (int i = 0; i < numberOfRequests; i++) {
            Function first = new Function(Function.FUNCTION_TYPE.ADD, randomChecker.randomIntValue(10), randomChecker.randomIntValue(10));
            Function.FUNCTION_TYPE secondType = randomChecker.randomIntValue(2) == 0 ? Function.FUNCTION_TYPE.ADD : Function.FUNCTION_TYPE.SUBTRACT;
            DualFunction function = new DualFunction(first, secondType, randomChecker.randomIntValue(10));
            log.debug("Generated function {} for client to send", function);
            simulation.submit(function);
        }

        boolean finished = simulation.run(maxRounds);

        if (finished) {
            log.info("Client finished all requests after {} rounds", simulation.getNetwork().getRound());
        } else {
            log.warn("Stopped after {} rounds with requests still outstanding", simulation.getNetwork().getRound());
        }
        for (CompletedRequest completed : simulation.getClient().getCompleted()) {
            log.info("t={} {} -> {} ({})", completed.timestamp(), completed.function(), completed.result(),
                    completed.isCorrect() ? "correct" : "WRONG");
        }
        simulation.getDrones().forEach(drone -> log.info("{} drone {} [{}]: view {}, executed {}, stable checkpoint {}",
                drone.getCluster(), drone.getId(), drone.getBehaviour().getBehaviourType(), drone.getView(),
                drone.getLastExecuted(), drone.getStableSequence()));
    }
}
