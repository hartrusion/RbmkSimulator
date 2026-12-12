# Accident Sequence

This document describes the sequence of operation that leads to the accident in the simulator, the effects in the reactor model that enforce this sequence and the test plot with which the sequence is developed and checked. The sequence is still being developed, so that this document describes the planned behavior as well as the state that the test plot shows today. The reactivity effects themselves are described in Reactivity.md.

## 1 Basic Concept

The accident is not caused by a single faulty effect, but by an operating state in which the operator has withdrawn nearly all control rods. This section describes how the model forces the operator into this state and how pressing AZ-5 in this state triggers the explosion.

### 1.1 Precondition

The accident can only happen if the reactor was held constantly at about 50 % load for a longer time before the power is reduced further. The reason for this precondition is the graphite effect, which is an artificial effect of the GraphiteEffectModel that eats up reactivity after a long hold at half load followed by a further power reduction, and which leaves the reactor undisturbed in all other situations. The graphite effect has two state variables, the hidden value xHidden (returned by getHiddenValue()) and the graphite effect output xGraphite (returned by getYGraphie()), which ReactorCore subtracts from the reactivity with the coefficient 0.41.

The hidden value is only accumulated while the neutron flux lies within the range of the flux filter, which is 20 %N to 70 %N with its full value between 30 %N and 60 %N. It decays with a fast time constant as soon as the neutron flux is above 40 %N and the flux filter returns zero, whereas it does not decay at all between 0.1 %N and 20 %N. The output only develops from the hidden value below 44 %N and gets its full weight at 15 %N and below. This combination has the following consequences:

- A startup of the reactor is not disturbed, because the neutron flux passes through the range of the flux filter in a short time, so that only a small hidden value is accumulated.
- A power increase from a long period of partial load to full load is not disturbed either, because the output is zero above 44 %N and the hidden value decays above 60 %N.
- A long hold at 50 % load fills the hidden value, which then turns into a large negative reactivity as soon as the power is reduced below 44 %N, and which stays in the core below 20 %N because it no longer decays there.

### 1.2 Trigger

The explosion is triggered when the operator presses AZ-5 while nearly all manual rods are withdrawn, so that they all enter the core at the same time. The withdrawal of nearly all manual rods is enforced by the graphite effect, because the operator has to compensate its negative reactivity with the rods to keep the reactor critical. ReactorCore sums up the displacer boost of all manual rods, which is a spike of up to 1.0 per rod while the rod passes an insertion depth between 0.75 m and 1.25 m. The part of this sum above 16 reduces the rod absorption with the factor 3.5, so that the effect becomes visible with about 16 rods that enter the core together and is fatal with about 25 rods. The displacer boost acts fully below 5 %N and is faded out linearly between 5 %N and 10 %N, so that AZ-5 still works at half load and during a normal shutdown.

## 2 Planned Sequence

This section describes the sequence of operation that the simulator shall enforce. The values of the neutron flux refer to 100 %N, which corresponds to 3200 MWth.

### 2.1 Load Reduction and Hold at Half Load

The sequence starts from a balanced full load state, from which the power is reduced to 50 %N with the power gradient of 0.2 %N/s, which is the default gradient of the reactor control panel and lets the reduction take 250 s. The earlier test curves of GraphiteEffect assumed a reduction within 2 minutes, which is about twice as fast as this gradient allows. During and after the reduction, the xenon effect requires the operator to withdraw manual rods, because the automatic rods would otherwise leave their control range. The reactor is then held at 50 %N for a longer time, during which the xenon returns to its equilibrium at half load and the hidden value of the graphite effect is accumulated.

### 2.2 Further Reduction and AZ-5

From the hold at half load, the power is planned to be reduced to about 22 %N, which corresponds to about 700 MWth. Below 44 %N, the graphite effect develops and consumes reactivity, so that the operator has to withdraw nearly all manual rods. Generally, any reduction below 30 %N shall no longer be possible, because the operator runs out of rods that can be withdrawn. Pressing AZ-5 in this state shall then trigger the explosion.

### 2.3 Open Points of the Sequence

The planned sequence is not yet reached by the model. The following points are known to be open:

- A reduction below 30 %N is still possible at the moment, so that the graphite effect does not yet consume enough reactivity in this range. The test plot of section 3 shows that the reduction to 22 %N leaves an ORM of at least 5.6 rods.
- The displacer boost is only active below 10 %N, whereas the planned power level of the reduction is about 22 %N. Either the neutron flux has to drop below 10 %N after the operator has run out of rods, or the flux limitation of the displacer boost has to be adapted.
- The coefficients and functions in Reactivity.md do not match the code any more. ReactorCore uses 0.50 for xenon and 0.41 for the graphite effect instead of 0.55 and 0.65, and the voiding contribution is calculated as 0.541 * (v - 8)^2 instead of 1.2 * (v - 12.5)^2.

## 3 Test Plot AccidentSequence

The test class AccidentSequence in the test folder runs the planned sequence on the xenon and graphite effect models and shows the operational reactivity margin (ORM) that is left for the operator. It is developed step by step together with the sequence, so this section describes its model and the results of the phases that it covers so far.

### 3.1 Model of the Test

Unlike the test curves in GraphiteEffect, which only feed a neutron flux curve into the models, the test plot also closes the reactivity balance of ReactorCore. It forms the reactivity with the same coefficients as ReactorCore, whereas the global control loop is not simulated. Instead, the five automatic rods are assumed to stay in the middle of their range at 3.65 m insertion, and the operator balances the reactivity with the manual rods alone, so that the neutron flux follows its setpoint. Because it is the task of the operator to move as many manual rods at the same time as necessary, the test sets the manual rods immediately to the required absorption. It inserts as many manual rods fully as needed, inserts one rod partially and withdraws all others fully, where a fully withdrawn rod still absorbs 0.03 because of the rod tip effect.

Only when all manual rods are fully withdrawn and the rod absorption is still higher than the reactivity, or when all are fully inserted and the absorption is still lower, the rod absorption can no longer follow the reactivity. The test then calculates the neutron flux with the NeutronFluxModel from the remaining reactivity difference, so that it shows whether a reduction is still possible, and reports the first time of each limit and of a prompt excursion on the console. As soon as the manual rods are back in their range, the control is assumed to bring the neutron flux back to its setpoint with the power gradient. The ORM is calculated like in ReactorCore as the absorption without the rod tip effect, scaled to the 37 rods of the core. Because the automatic and the short rods do not move, the ORM cannot fall below 3.9 rods, which is their share at full withdrawal of all manual rods.

The thermal hydraulics are not simulated, so that the test makes the following simplifications:

- The voiding follows a static characteristic over the neutron flux with a first order delay of 10 s. The characteristic interpolates linearly between 21.68 %V at 100 %N, which is the voiding at full load with three main circulation pumps per loop, and 19.3 %V at 25 %N, which was observed at about 800 MWth. Below 25 %N, it falls to 8 %V at 0 %N, which is an assumption without reference.
- The core temperature keeps its full load value of 908 K, because its reactivity contribution changes by less than 0.2 % above 50 % load.
- The four short rods keep their full load positions, because the local control mainly redistributes the power within the core.

The reactivity coefficients and the absorption characteristics of the rods are private in ReactorCore and ControlRod and are therefore repeated in the test, so they have to be kept in line with those classes.

### 3.2 Initial State

The test starts from a balanced full load state of the simulator, in which the rod absorption equals the reactivity, so that the neutron flux is stationary. Table 3.2.1 lists the values of this state that the test uses. The automatic rods stand at 3.32 m in the saved state, whereas the test places them at 3.65 m, so that the manual rods take a slightly smaller absorption, which results in 15 fully and one partially inserted manual rod.

**Table 3.2.1**: Balanced full load state

| Value | Full load state |
|---|---|
| Neutron flux | 100 %N |
| Rod absorption and reactivity | 56.05 % |
| Manual rods | 16 fully inserted, 12 fully withdrawn |
| Automatic rods | 3.32 m insertion |
| Short rods | 4.7 m to 6.0 m, absorption 1.21 of 2.4 |
| ORM | 20.4 rods |
| Iodine and xenon | 99.98 % and 99.99 % |
| Hidden value of the graphite effect | 0.01 % |
| Core temperature | 908 K |
| Voiding | 21.68 %V |

### 3.3 Results of the Phases

The test currently covers two phases. The first phase consists of 5 minutes at full load, the reduction to 50 %N with 0.2 %N/s and a hold of 20 minutes at 50 %N. The second phase reduces the power from 50 %N to 22 %N with 0.2 %N/s, which takes 140 s, and holds 22 %N for 10 minutes, so that the simulation ends after 41.5 minutes. Table 3.3.1 lists the values at characteristic points of both phases, where the inserted manual rods include the partially inserted rod.

**Table 3.3.1**: Values of the sequence at characteristic points

| Time | Point of the sequence | Neutron flux | ORM | Inserted manual rods | Xenon | Graphite effect | Hidden value | Voiding |
|---|---|---|---|---|---|---|---|---|
| 0 min | Full load | 100 %N | 20.4 rods | 16 | 100 % | 0 % | 0 % | 21.68 %V |
| 5 min | Start of the first reduction | 100 %N | 20.4 rods | 16 | 100 % | 0 % | 0 % | 21.68 %V |
| 9.2 min | 50 %N reached | 50 %N | 15.1 rods | 11 | 127 % | 0 % | 17 % | 20.15 %V |
| 10 min | Xenon peak, minimum ORM at half load | 50 %N | 14.7 rods | 11 | 129 % | 0 % | 27 % | 20.09 %V |
| 20 min | Hold at half load | 50 %N | 21.0 rods | 17 | 92 % | 0 % | 84 % | 20.09 %V |
| 29.2 min | Start of the second reduction | 50 %N | 22.0 rods | 18 | 86 % | 0 % | 96 % | 20.09 %V |
| 31.5 min | 22 %N reached | 22 %N | 11.0 rods | 7 | 100 % | 51 % | 103 % | 18.65 %V |
| 33.7 min | Minimum ORM | 22 %N | 5.6 rods | 2 | 104 % | 79 % | 106 % | 17.94 %V |
| 41.5 min | End of the hold at 22 %N | 22 %N | 9.4 rods | 6 | 75 % | 88 % | 116 % | 17.94 %V |

### 3.4 Discussion of the Results

The reduction to half load is possible without any problem, because the ORM does not fall below 14.7 rods, which the operator reaches by withdrawing five of the 16 inserted manual rods until the xenon peak. While the xenon returns to its equilibrium at half load, the operator inserts the manual rods again, so that the ORM rises above its full load value, because the xenon equilibrium at half load is lower than at full load. The graphite effect output stays at zero during the first phase, because the neutron flux never falls below 44 %N, whereas the hidden value approaches 100 % within 20 minutes at half load.

The second reduction is still possible as well, although the graphite effect develops below 44 %N and rises to 79 % within about four minutes, so that the operator has to withdraw 16 of the 18 inserted manual rods. The ORM reaches its minimum of 5.6 rods at 33.7 min, which is only 1.7 rods above the limit of 3.9 rods, and then rises again, because the xenon decays faster at 22 %N than the graphite effect still grows. The hidden value keeps rising at 22 %N, because the flux filter still returns 20 there while the feedback weighting is only 0.1, so that its equilibrium at this neutron flux would be 200 %. To make a reduction below 30 %N impossible, the graphite effect has to consume about two more rods of reactivity in the range of the minimum ORM, or it has to develop faster than the xenon decays.
