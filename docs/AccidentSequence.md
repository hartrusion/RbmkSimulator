# Accident Sequence

This document describes the sequence of operation that leads to the accident in the simulator, the effects in the reactor model that enforce this sequence and the test plot with which the sequence is developed and checked. The sequence is still being developed, so that this document describes the planned behavior as well as the state that the test plot shows today. The reactivity effects themselves are described in Reactivity.md.

## 1 Basic Concept

The accident is not caused by a single faulty effect, but by an operating state in which the operator has withdrawn nearly all control rods. This section describes how the model forces the operator into this state and how pressing AZ-5 in this state triggers the explosion.

### 1.1 Precondition

The accident can only happen if the reactor was held constantly at about 50 % load for a longer time before the power is reduced further. The reason for this precondition is the graphite effect, which is an artificial effect of the GraphiteEffectModel that eats up reactivity after a long hold at half load followed by a further power reduction, and which leaves the reactor undisturbed in all other situations. The graphite effect has two state variables, the hidden value xHidden (returned by getHiddenValue()) and the graphite effect output xGraphite (returned by getYGraphie()), which ReactorCore subtracts from the reactivity with the coefficient 0.41.

The hidden value is only accumulated while the neutron flux lies within the range of the flux filter, which is 20 %N to 70 %N with its full value between 30 %N and 60 %N. It decays with a fast time constant as soon as the neutron flux is above 40 %N and the flux filter returns zero, whereas it does not decay at all between 0.1 %N and 20 %N. Whenever the hidden value decays, its decay is accelerated or slowed down by a factor that depends on the total rod absorption, because a constant decay would either take too long to make the reactor critical again or release the reactivity too fast to control the reactor when it becomes critical. The factor is 3.0 up to a rod absorption of 10.0 %, which corresponds to all manual rods withdrawn, the automatic rods withdrawn by 70 % and the short rods inserted halfway, and it falls linearly to 0.2 at 20.96 %, which corresponds to the same position with four manual rods fully inserted in addition. The output only develops from the hidden value below 44 %N and gets its full weight at 15 %N and below. This combination has the following consequences:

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

- A reduction below 30 %N is still possible at the moment, so that the graphite effect does not yet consume enough reactivity in this range. The test plot of section 3 shows that the reduction to 22 %N leaves an ORM of at least 6.7 rods.
- The displacer boost is only active below 10 %N, whereas the planned power level of the reduction is about 22 %N. Either the neutron flux has to drop below 10 %N after the operator has run out of rods, or the flux limitation of the displacer boost has to be adapted.
- The coefficients and functions in Reactivity.md do not match the code any more. ReactorCore uses 0.50 for xenon and 0.41 for the graphite effect instead of 0.55 and 0.65, and the voiding contribution is calculated as 0.541 * (v - 8)^2 instead of 1.2 * (v - 12.5)^2.

## 3 Test Plot AccidentSequence

The test class AccidentSequence in the test folder runs the planned sequence on the xenon and graphite effect models and shows the operational reactivity margin (ORM) that is left for the operator. It is developed step by step together with the sequence, so this section describes its model and the results of the phases that it covers so far.

### 3.1 Model of the Test

The reactivity balance is calculated by the class ReactivityBalanceRun in the test folder, which is shared with the startup test of section 4, so that AccidentSequence and StartupSequence only set the initial state, the characteristics and the phases of their sequence. Each phase moves the neutron flux setpoint to its target with its power gradient and holds the target for its hold time. Unlike the test curves in GraphiteEffect, which only feed a neutron flux curve into the models, ReactivityBalanceRun also closes the reactivity balance of ReactorCore. It forms the reactivity with the coefficients of ReactorCore, whereas the global control loop is not simulated. Instead, the five automatic rods are assumed to stay in the middle of their range at 3.65 m insertion, and the operator balances the reactivity with the manual rods alone, so that the neutron flux follows its setpoint. Because it is the task of the operator to move as many manual rods at the same time as necessary, the test sets the manual rods immediately to the required absorption. It inserts as many manual rods fully as needed, inserts one rod partially and withdraws all others fully, where a fully withdrawn rod still absorbs 0.03 because of the rod tip effect.

When all manual rods are fully withdrawn and the reactivity still falls, the global control and the local control are assumed to counteract with all their rods, so that the automatic rods are withdrawn from above and the short rods from below until both have no absorption left. Only when all rods are fully withdrawn and the rod absorption is still higher than the reactivity, or when all manual rods are fully inserted and the absorption is still lower, the rod absorption can no longer follow the reactivity. The test then calculates the neutron flux with the NeutronFluxModel from the remaining reactivity difference, so that it shows whether the chain reaction collapses, and reports the first time of each limit and of a prompt excursion on the console together with the minimum and maximum ORM. As soon as the manual rods are back in their range, the control is assumed to bring the neutron flux back to its setpoint with the power gradient. The ORM is calculated like in ReactorCore as the absorption without the rod tip effect, scaled to the 37 rods of the core. As long as the manual rods balance the reactivity, the automatic and the short rods do not move, so that the ORM lies between 3.9 rods with all manual rods withdrawn and 33.1 rods with all manual rods inserted. Below 3.9 rods, the ORM consists only of the remaining absorption of the automatic and the short rods and reaches zero when they are fully withdrawn as well.

The test treats the choked state of the graphite effect model differently, because the neutron flux model can not raise the flux above 6 %N in this state. The graphite effect model sets the choked state when the flux falls below 0.1 %N while the graphite effect is at least 10 %, and it only releases the state when the graphite effect has fallen below 10 % at a flux below 0.1 %N. The global control in ReactorCore keeps withdrawing rods while the flux stays below its setpoint, but it limits the excess of the reactivity over the rod absorption to 6 % with the constant MAX_EXCESS_REACTIVITY, in the same way as it limits the neutron rate, so that the excess does not reach the 10 % of the prompt excursion. If the setpoint lies above the flux in the choked state, the test therefore positions the rods for a reactivity that is reduced by this excess and calculates the flux with the NeutronFluxModel, so that the flux ends at 6 %N while the ORM reflects the rods that are withdrawn for the excess. In the choked state, the XenonModel also slows down every decrease of the xenon by the factor 0.04, whereas a build-up of the xenon is not affected. The GraphiteEffectModel slows down the decrease of its output in the same way by a factor that is 1.0 up to 0.1 %N and falls linearly to 0.02 at 1 %N, so that the output still vanishes at its normal speed while the reactor is shut down, but stays nearly constant once the reactor runs again. This has no physical background but only serves the game play, because the choked reactor shall stay in its state for 10 to 20 minutes of simulation time without the operator having to insert rods all the time, so that the operator can work on other parts of the plant. Before this, the test assumed the ideal control as soon as the rods were back in their range, which raised the flux to its setpoint without ever asking the neutron flux model and therefore ignored the choke.

The thermal hydraulics are not simulated, so that the test makes the following simplifications for the load reduction:

- The voiding follows a static characteristic over the neutron flux with a first order delay of 10 s. The characteristic interpolates linearly between 21.68 %V at 100 %N, which is the voiding at full load with three main circulation pumps per loop, and 19.3 %V at 25 %N, which was observed at about 800 MWth. Below 25 %N, it falls to 8 %V at 0 %N, which is an assumption without reference.
- The core temperature keeps its full load value of 908 K, because its reactivity contribution changes by less than 0.2 % above 50 % load.
- The four short rods keep their full load positions, because the local control mainly redistributes the power within the core.

The functions that turn the voiding and the core temperature into reactivity contributions and the absorption characteristics of the rods are private in ReactorCore and ControlRod and are therefore repeated in ReactivityBalanceRun, so they have to be kept in line with those classes.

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

The test currently covers two phases. The first phase consists of 5 minutes at full load, the reduction to 50 %N with 0.2 %N/s and a hold of 20 minutes at 50 %N. The second phase reduces the power from 50 %N to 22 %N with 0.2 %N/s, which takes 140 s, and holds 22 %N for 10 minutes, so that the simulation ends after 41.5 minutes. Table 3.3.1 lists the values at characteristic points of both phases with the graphite effect time constant T_OUT of 60 s and the hidden value limited to 100 %, where the inserted manual rods include the partially inserted rod.

**Table 3.3.1**: Values of the accident sequence at characteristic points

| Time | Point of the sequence | Neutron flux | ORM | Inserted manual rods | Xenon | Graphite effect | Hidden value | Voiding |
|---|---|---|---|---|---|---|---|---|
| 0 min | Full load | 100 %N | 20.4 rods | 16 | 100 % | 0 % | 0 % | 21.68 %V |
| 5 min | Start of the first reduction | 100 %N | 20.4 rods | 16 | 100 % | 0 % | 0 % | 21.68 %V |
| 9.2 min | 50 %N reached | 50 %N | 15.1 rods | 11 | 127 % | 0 % | 17 % | 20.15 %V |
| 10 min | Xenon peak, minimum ORM at half load | 50 %N | 14.7 rods | 11 | 129 % | 0 % | 27 % | 20.09 %V |
| 20 min | Hold at half load | 50 %N | 21.0 rods | 17 | 92 % | 0 % | 84 % | 20.09 %V |
| 29.2 min | Start of the second reduction | 50 %N | 22.0 rods | 18 | 86 % | 0 % | 96 % | 20.09 %V |
| 31.5 min | 22 %N reached | 22 %N | 12.6 rods | 9 | 100 % | 41 % | 100 % | 18.65 %V |
| 33.9 min | Minimum ORM | 22 %N | 6.7 rods | 3 | 104 % | 73 % | 100 % | 17.94 %V |
| 41.5 min | End of the hold at 22 %N | 22 %N | 11.1 rods | 7 | 75 % | 76 % | 100 % | 17.94 %V |

### 3.4 Discussion of the Results

The reduction to half load is possible without any problem, because the ORM does not fall below 14.7 rods, which the operator reaches by withdrawing five of the 16 inserted manual rods until the xenon peak. While the xenon returns to its equilibrium at half load, the operator inserts the manual rods again, so that the ORM rises above its full load value, because the xenon equilibrium at half load is lower than at full load. The graphite effect output stays at zero during the first phase, because the neutron flux never falls below 44 %N, whereas the hidden value approaches 100 % within 20 minutes at half load.

The second reduction is still possible as well, although the graphite effect develops below 44 %N and rises to 73 % within about five minutes, so that the operator has to withdraw 15 of the 18 inserted manual rods. The ORM reaches its minimum of 6.7 rods at 33.9 min, which is 2.8 rods above the limit of 3.9 rods, and then rises again, because the xenon decays faster at 22 %N than the graphite effect still grows. To make a reduction below 30 %N impossible, the graphite effect has to consume about three more rods of reactivity in the range of the minimum ORM, which is about 8 % of reactivity, or it has to develop faster than the xenon decays.

## 4 Test Plot StartupSequence

The test class StartupSequence uses the same ReactivityBalanceRun as the accident sequence to check whether the reactivity coefficients allow a startup to full load without running out of manual rods, and whether the graphite effect stays out of the way during the startup, as section 1.1 requires. The coefficients are not adapted to the result, because the test shall show the behavior of the reactor with the chosen coefficients.

### 4.1 Sequence and Assumptions

The startup begins in the start state at 5 %N without xenon, without iodine and without a hidden value of the graphite effect. The reactor holds 5, 7, 9, 11, 13 and 15 %N for 5 minutes each, then rises to 100 %N and holds full load for 20 minutes, so that the xenon builds up, all with the power gradient of 0.2 %N/s. The ramp from 15 %N to 100 %N takes 425 s, and the simulation ends after 57.9 minutes. Because the thermal hydraulics of a startup differ from those of a load reduction, the test uses the following characteristics:

- The voiding stays at 0 %V up to 5 %N and rises linearly to 19.3 %V at 25 %N and to 21.68 %V at 100 %N, which are the same values as for the load reduction. Below 8 %V, the voiding does not contribute to the reactivity.
- The core temperature rises linearly from 490.5 K at 5 %N, which is the temperature at the start of the turbine warmup, to 908 K at 100 %N with a delay of 30 s. This is an assumption, because the temperature depends on the heatup of the plant and not only on the neutron flux, but the whole temperature contribution changes the reactivity by only 1.4 % between these points.
- The automatic rods and the short rods keep the positions of the load reduction.

### 4.2 Results of the Startup

The startup does not reach any limit of the manual rods, so the neutron flux follows its setpoint during the whole sequence. Table 4.2.1 lists the values at characteristic points of the startup.

**Table 4.2.1**: Values of the startup sequence at characteristic points

| Time | Point of the sequence | Neutron flux | ORM | Inserted manual rods | Xenon | Graphite effect | Hidden value | Voiding | Core temperature |
|---|---|---|---|---|---|---|---|---|---|
| 0 min | Start state | 5 %N | 27.9 rods | 23 | 0 % | 0 % | 0 % | 0 %V | 491 K |
| 30.8 min | End of the hold at 15 %N | 15 %N | 25.9 rods | 22 | 46 % | 0 % | 0 % | 9.65 %V | 535 K |
| 33.0 min | Maximum of the graphite effect | 41 %N | 28.3 rods | 24 | 43 % | 2 % | 19 % | 19.74 %V | 623 K |
| 34.8 min | Maximum ORM | 63 %N | 28.7 rods | 24 | 44 % | 0.4 % | 37 % | 20.43 %V | 718 K |
| 37.9 min | 100 %N reached | 100 %N | 27.8 rods | 23 | 56 % | 0 % | 26 % | 21.61 %V | 882 K |
| 57.9 min | End of the hold at full load | 100 %N | 20.4 rods | 16 | 100 % | 0 % | 1 % | 21.68 %V | 908 K |

At 5 %N without xenon, the operator needs 23 inserted manual rods, which gives an ORM of 27.9 rods. During the holds up to 15 %N, the ORM falls slowly to 25.9 rods, because the xenon builds up to 46 % and the rising core temperature removes reactivity, whereas the voiding stays below 8 %V up to about 13 %N and adds only little reactivity at 15 %N. During the ramp to full load, the voiding rises quickly to about 20 %V and adds reactivity, so that the operator has to insert manual rods, and the ORM reaches its maximum of 28.7 rods at 63 %N, which is 4.4 rods below the limit of 33.1 rods with all manual rods inserted. The hidden value of the graphite effect rises to 37 % while the neutron flux passes the range of the flux filter, but the graphite effect itself reaches only 2 % at 41 %N, because its output weighting is zero above 44 %N, and the hidden value decays again at full load. While the xenon builds up to its full load equilibrium, the ORM falls to 20.4 rods, which matches the balanced full load state of section 3.2.
