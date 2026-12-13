# Fault Intrusion via Two Distributed Systems

This project uses the PBFT framework to try and share a function over two different distributed systems. Inside the
`main` function, a user can define the following variables:

- `firstClusterFaultsAllowed` - How many faults are allowed in the first distributed system
- `secondClusterFaultsAllowed` - How many faults are allowed in the second distributed system
- `faultyChance` - How likely a device is to either send wrong data or drop the packet. However, does not affect the
  other faulty types.
- `numberOfRequests` - How many functions to run for the tests to complete
- `maxRounds` - The maximum number of rounds the test will run, if this value is reached by the network, the system is
  stopped and the test is reported as a failure

Main results from the test runs, is that up to 30% loss and we can still get a valid result, but when faults go 40% and
above, no value is ever returned.

Other results include that using things like colluding devices can return bad data when ran inside the distributed
system 2, either because they inform distributed system 1 first ($f+1$) or because they override the actual result ($
2f+1$).

