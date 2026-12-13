package org.uni.lu;

import org.uni.lu.devices.AbstractSender;
import org.uni.lu.devices.Behaviour;
import org.uni.lu.devices.Client;
import org.uni.lu.devices.Drone;

import java.util.ArrayList;
import java.util.List;

public class Simulation {

    private final RandomChecker randomChecker;
    private final Network network;
    private final Cluster firstCluster;
    private final Cluster secondCluster;
    private final List<Drone> drones;
    private final Client client;

    public Simulation(long seed, ClusterSetup firstSetup, ClusterSetup secondSetup, double faultyChance, Timeouts timeouts) {
        this.randomChecker = new RandomChecker(seed);
        this.network = new Network();
        this.firstCluster = Cluster.withMinimumSize(firstSetup.name(), firstSetup.faultsTolerated(), 0);
        this.secondCluster = Cluster.withMinimumSize(secondSetup.name(), secondSetup.faultsTolerated(), firstCluster.size());
        firstCluster.linkDownstream(secondCluster);

        this.drones = new ArrayList<>();
        drones.addAll(createDrones(firstCluster, firstSetup, faultyChance, timeouts));
        drones.addAll(createDrones(secondCluster, secondSetup, faultyChance, timeouts));
        this.client = new Client(-1L, network, firstCluster, timeouts);

        List<AbstractSender> devices = new ArrayList<>(drones);
        devices.add(client);
        network.addSenders(devices);
    }

    private List<Drone> createDrones(Cluster cluster, ClusterSetup setup, double faultyChance, Timeouts timeouts) {
        List<Drone> created = new ArrayList<>();
        for (int index = 0; index < cluster.size(); index++) {
            Behaviour behaviour = new Behaviour(setup.behaviourFor(index), randomChecker, faultyChance);
            created.add(new Drone(cluster.getMemberIds().get(index), behaviour, network, cluster, timeouts));
        }
        return created;
    }

    public void submit(DualFunction function) {
        client.submit(function);
    }

    public boolean run(long maxRounds) {
        while (!client.isFinished() && network.getRound() < maxRounds) {
            network.step();
        }
        return client.isFinished();
    }

    public RandomChecker getRandomChecker() {
        return randomChecker;
    }

    public Network getNetwork() {
        return network;
    }

    public Cluster getFirstCluster() {
        return firstCluster;
    }

    public Cluster getSecondCluster() {
        return secondCluster;
    }

    public List<Drone> getDrones() {
        return List.copyOf(drones);
    }

    public List<Drone> getDrones(Cluster cluster) {
        return drones.stream().filter(drone -> drone.getCluster() == cluster).toList();
    }

    public Drone getDrone(Cluster cluster, int memberIndex) {
        Long id = cluster.getMemberIds().get(memberIndex);
        return drones.stream().filter(drone -> drone.getId().equals(id)).findFirst().orElseThrow();
    }

    public Client getClient() {
        return client;
    }
}
