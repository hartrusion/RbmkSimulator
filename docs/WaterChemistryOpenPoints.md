# Open Points of the Water Chemistry

This document collects everything that is missing to implement the concept of [WaterChemistryConcept.md](WaterChemistryConcept.md), which are the extensions of the material layer of PhxNetMod, the changes of the simulator and the decisions that are still open. Each point states whether the concept can be implemented without it by a workaround, so that the extensions of the architecture can be decided before the implementation starts.

This document was generated with the LLM Claude Opus 5.5 from the specifications of the author.

## 1 Capabilities of the Material Layer

The material layer of PhxNetMod was checked against the concept in the running model at full load. This chapter first states what already works and then lists what is missing.

### 1.1 Available Capabilities

The following table lists the functions of the material layer that the concept uses without any change.

**Table 1.1.1**: Available functions of the material layer

| Function | Use in the concept |
|---|---|
| `MaterialLayer.add` from any node | One call from the hotwell reaches the whole water-steam circuit with about 180 mass elements, while the coolant network stays separate |
| Ideal mixing in every element with a mass | Delays and dilution in drums, hotwell, deaerators, pumps, polishing lines and treatment |
| Virtual flow with a target concentration (`MaterialLayer.addVirtualFlow`) | Approach of the pump and turbine corrosion to its target, air in-leakage, gas removal in the deaerators and the hotwell, treatment of the blowdown |
| Feed of a constant amount per second (`MaterialLayer.addFeed`) | Activation by the fuel, release of fission products and condenser leak |
| Fraction towards a target in an element without a mass (`MaterialLayer.addFraction`) | Removal of a polishing line in its inlet valve |
| Exchange rate of each virtual flow, feed and fraction | Load of a polishing line, which its class integrates from the removed amount per second |
| Outflow fraction and outflow limit of a PhasedClosedSteamedReservoir per node | Volatility at the steam outlet of the drums |
| Initial conditions | The concentrations are saved and loaded together with the state of each element, without a change of the save game |
| Half-life per material | Decay of `activation` |
| Origin concentration | Clean makeup water |
| Computing time | Four materials cost about 0.5 ms per cycle, which is 11 % of a cycle of 4.3 ms |

A tracer that was put into one drum spread through the whole plant within about 10 minutes, so that the transport works through all element types of ThermalLayout, including the evaporators, the turbine stages and the converters between heat fluid and phased fluid.

### 1.2 Missing Capabilities

The extensions that were listed here before, which are the initial conditions, the outflow fraction, the constant source, the removal by a flow-through element and the removed amount, are available now. The following points remain, but none of them blocks the implementation.

1. **Enriched outflow.** The steam of a deaerator vent cannot carry more gas than the content, because the splitter only lowers an outflow concentration. The concept removes the gas by a sink proportional to the vent flow, which is sufficient, so that an enrichment factor is not needed.
2. **Conservation in transients.** A step of a tracer in one drum lost 7.4 % of the inventory in the first second and kept a permanent deficit of 0.45 %, while stationary states are exact. The mixing formula divides by the mass plus the inflow of one step, whereas the outflow leaves with the concentration of the current run. With constant flows, the formula therefore conserves the inventory of slightly larger masses, which include the inflow of one step, so that the deviation is bounded and does not accumulate. The temperature is calculated with the same formula, so that it should not be changed for the materials alone.
3. **Concentration of a node without flow.** A node keeps its last concentration when its path is closed, and it returns 0.0 only until the first flow passes it, which is also the case after loading a save game. Readings should therefore use the concentration of a mass element.

## 2 Changes in the Simulator

This chapter lists the changes of the RbmkSimulator that the concept requires, ordered by the place of the circuit.

### 2.1 Condensate Polishing

The condensate polishing does not exist in the model yet, and the following points have to be done for it.

1. A new collector node behind the main ejectors is needed, into which the ejector outlet valves and the ejector bypass lead instead of the suction of the booster pumps.
2. A class for one polishing line owns its inlet valve, its mass element of 20 t with a resistance of 250 Pa·s/kg and its outlet valve, connects them between the new collector and the suction of the booster pumps, and runs the states in service, isolated, regenerating, rinsing and ready. The regeneration is calculated programmatically with a timed sequence and the integrators of the load and the resin activity, so that it neither uses materials nor water. Two parallel instances and a bypass valve of 350 Pa·s/kg form the polishing.
3. The ejector inlet and outlet valves have to be changed from 500 to 150 Pa·s/kg, so that the hydraulics of the full load state stay unchanged with one line in service. The level controlled valves to the deaerators compensate the lower resistance in all other states, which was confirmed in the model with equivalent resistances at full load and at 50 % load. The dimensioning spreadsheet of the condensation still contains the old values.
4. The class calculates the efficiency from the flow of the line and its load, sets it as fractions of `ions` and `fission` in the inlet valve, sums the load and the activity of the resin from their exchange rates, and saves its state. The valves have to be interlocked during the regeneration and the rinsing, and only one line can be regenerated at a time.
5. The condensate polishing has no mnemonic of its own yet, because the condensate mnemonic only reserves its place with a plain rectangle and a bypass valve. A new mnemonic has to be created that shows both lines with their four valves, the bypass, the states of the regeneration and the outlet conductivity of each line, and the rectangle on the condensate mnemonic remains the overview of the polishing. A panel to operate the lines and the regeneration is needed as well.

### 2.2 Deaerators and Hotwell

The deaerators and the hotwell need the gas sinks of the concept.

1. A class for both deaerators knows the reservoirs and the vent valves and sets the gas sink proportional to the vent flow.
2. The hotwell needs the air in-leakage, which follows the condenser vacuum and the position of the turbine seals, and a gas sink that is proportional to the steam of the main ejectors and the startup ejectors.
3. The condenser tube leak needs a malfunction and a decision whether it is only a material source or also a water flow into the hotwell, which would let the hotwell level rise as in RXMODEL. A water flow would need a flow source with a material origin of 300 µS/cm, because a connection to the coolant network would merge both networks in the material layer.

### 2.3 Pumps, Turbine and Core

The sources of the concept belong to the components that cause them.

1. The thermal pumps of the package `com.hartrusion.rbmksim.pump` need access to the material element of their water mass, so that they set the virtual corrosion flow from their flow, their temperature and the gas of their water.
2. The turbine needs the corrosion source on its low pressure outlet mass, and the planned turbine seals have to raise the air in-leakage of the hotwell while they are open.
3. The evaporator groups need the activation source proportional to their fission power.
4. The fuel needs a new damaged state between the intact element and the rupture, which has to be saved in the fuel state and which releases the burst and the continuous fission products into its evaporator group. A ruptured channel should release fission products as well.

### 2.4 Treatment, Drums and Initial Conditions

The remaining changes concern the existing elements and the states of the simulator.

1. The treatment of the blowdown system needs the removal of `ions` and `fission` with 95 %, calculated from its flow.
2. The steam outlets of both drums need the fractions of the concept for each material.
3. The materials have to be added in ThermalLayout after the network is complete and before a save game is loaded, with the step time of the solver and the half-life of `activation`, and the comment that still names five materials has to be updated.
4. The cold initial state needs the corrosion products of the standstill in the reactor circuit, which are 0.8 µS/cm of `ions`. Existing save games contain no material state, so that they start with clean water and reach their stationary values after about one hour. The serialVersionUID of SaveGame has to be changed when the save format changes.
5. The conductivity values have to be sent to the six existing reading labels and to the new readings of the polishing lines, and the conductivity and activity alarms of chapter 5 of the concept have to be registered for each place.

## 3 Decisions to Be Made

The first section records the decisions that the author has already made, and the second section lists the points that are still open.

### 3.1 Decisions That Have Been Made

The concept was revised according to the following decisions.

1. **Two parallel polishing lines.** The condensate polishing consists of two lines of the same kind and a bypass.
2. **Programmatic regeneration.** The regeneration is represented by state variables like the condenser vacuum and is not calculated with materials.
3. **Standstill and startup.** The enrichment in the reactor circuit is accepted in the initial state. The operator puts the treatment into service at some point of the startup, after which the conductivity has to improve, so that no fast cleanup and no separate startup limit are required.
4. **Circulation of the condensate after a fuel damage.** The author adds a path with which the condensate can be circulated completely. Chapter 7 of the concept lists the existing paths and the possible extensions, which are a separate purification of the cold condensate in the makeup storage or a pump from the bubbler pool to the makeup storage.

### 3.2 Open Decisions

The following points are not decided yet, and the concept contains a proposal for each of them where one was possible.

1. **Four materials.** The concept merges salt and corrosion into `ions` and gives corrosion no activity, which differs from the comment in ThermalLayout with five materials and has to be confirmed.
2. **Trigger of a fuel damage.** The damaged state needs a trigger, which could be a fuel temperature below the rupture temperature of 850 °C, a dependence on overpower as in RXMODEL, or a malfunction of the instructor.
3. **End of a condenser leak.** A real plant isolates the leaking half of the condenser, which the model does not have, so that it has to be decided how the operator stops a leak or whether the leak forces a shutdown.
4. **Consequences.** The concept only raises alarms, so that it has to be decided whether bad water chemistry shall have lasting consequences such as costs, deposits or a reduced lifetime, as in RXMODEL.
5. **Release to the environment.** Gas that the ejectors or the deaerators remove and material that leaves through the relief valves to the environment disappear, so that it has to be decided whether a stack or containment activity is wanted.
6. **Temperature limit of the resins.** Real ion exchangers are isolated above about 60 °C, which could be added to the polishing lines and the treatment as an operating limit.
7. **Display of the polishing load.** The concept hides the load and shows only the outlet conductivity of each line, which has to be confirmed against the more direct display of RXMODEL.
8. **Values for tuning.** The half-life of 120 s, the steam fraction of 5 % for `fission`, the capacity of a polishing line, the burst of a damaged fuel element and all alarm thresholds are game values, which will be tuned in the running simulator.
