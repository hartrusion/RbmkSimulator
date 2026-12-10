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
| Manipulation with a target concentration and a virtual flow | Removal with target 0, approach of the pump corrosion to its target, regeneration and rinsing of a polishing line |
| Outflow limit of a PhasedClosedSteamedReservoir per node | Volatility at the steam outlet of the drums, but only as an absolute value |
| Half-life per material | Decay of `activation` |
| Origin concentration | Clean makeup water |
| Computing time | Four materials cost about 0.5 ms per cycle, which is 11 % of a cycle of 4.3 ms |

A tracer that was put into one drum spread through the whole plant within about 10 minutes, so that the transport works through all element types of ThermalLayout, including the evaporators, the turbine stages and the converters between heat fluid and phased fluid.

### 1.2 Missing Capabilities

The following points are missing in the material layer. The workaround describes how the concept could be implemented without the extension, and the recommendation says whether the extension is worth it.

1. **Save games.** The concentrations of the mass elements are not part of the initial conditions, so that a save game loses the whole water chemistry and every loaded state starts with zero. `MaterialElementMass` or the elements themselves have to save the concentration of each material, and the classes of the simulator have to save their own states, such as the load of a polishing line. There is no workaround, so this extension is required.
2. **Relative outflow fraction.** The splitter of a reservoir limits the outflow concentration only to an absolute value, whereas the concept needs a fraction of the content, such as 0.1 % of the drum water for `ions`. The owner of the drum could set the absolute limit in each cycle to the fraction times the current concentration, but a fraction per node and material in `MaterialElementMassSplitter` is a small extension and is recommended.
3. **Constant source.** A constant amount per second, such as the air in-leakage or the activation of a fuel group, can only be expressed as a manipulation with a very high target and a very small virtual flow, which hides the meaning of the value. An additive source term per material in `MaterialElementMass` is recommended.
4. **Removal by a flow-through element.** A removal efficiency of an element with a flow requires the owner to calculate the virtual flow F = Q·η/(1 − η) in each cycle from the flow of the element. This works with the existing manipulation, and a convenience method that does this inside the material element is optional.
5. **Removed amount.** The load of a polishing line needs the amount that the manipulation removed in a cycle. The owner can calculate it from the virtual flow and the concentration of the element, and an exact getter for the removed amount of the last run is optional.
6. **Enriched outflow.** The steam of a deaerator vent cannot carry more gas than the content, because the splitter only lowers an outflow concentration. The concept removes the gas by a sink proportional to the vent flow, which is sufficient, so that an enrichment factor is not needed.
7. **Conservation in transients.** A step of a tracer in one drum lost 7.4 % of the inventory in the first second and kept a permanent deficit of 0.45 %, while stationary states are exact. A plausible cause is that an outflow leaves with the concentration of the current run, whereas the mixing formula divides by the mass plus the inflow, which assumes that the outflow leaves with the new concentration. This should be investigated, but it does not block the implementation.
8. **Concentration of a node without flow.** `MaterialLayer.getConcentration` returns 0.0 for a node without flow, so that a reading on a node falls to zero when its path is closed. Readings should therefore use the concentration of a mass element, or the display has to keep the last value.

## 2 Changes in the Simulator

This chapter lists the changes of the RbmkSimulator that the concept requires, ordered by the place of the circuit.

### 2.1 Condensate Polishing

The condensate polishing does not exist in the model yet, and the following points have to be done for it.

1. A new collector node behind the main ejectors is needed, into which the ejector outlet valves and the ejector bypass lead instead of the suction of the booster pumps.
2. A class for one polishing line owns its inlet valve, its mass element of 20 t with a resistance of 250 Pa·s/kg and its outlet valve, connects them between the new collector and the suction of the booster pumps, and runs the states in service, isolated, regenerating, rinsing and ready. Two instances and a bypass valve of 350 Pa·s/kg form the polishing.
3. The ejector inlet and outlet valves have to be changed from 500 to 150 Pa·s/kg, so that the hydraulics of the full load state stay unchanged with one line in service. This has to be confirmed in the running model, because the dimensioning spreadsheet of the condensation still contains the old values.
4. The class calculates the efficiency from the flow of the line and its load, sets the virtual sink flows of `ions` and `fission`, sums the load and the activity of the resin, and saves its state.
5. The condensate polishing has no mnemonic of its own yet, because the condensate mnemonic only reserves its place with a plain rectangle and a bypass valve. A new mnemonic has to be created that shows both lines with their four valves, the bypass, the states of the regeneration and the outlet conductivity of each line, and the rectangle on the condensate mnemonic remains the overview of the polishing. A panel to operate the lines and the regeneration is needed as well.

### 2.2 Deaerators and Hotwell

The deaerators and the hotwell need the gas sinks of the concept.

1. A class for both deaerators knows the reservoirs and the vent valves and sets the gas sink proportional to the vent flow.
2. The hotwell needs a gas sink that depends on the operation of the main ejectors, which should be coupled to the existing vacuum model instead of the valve positions alone.
3. The condenser tube leak needs a malfunction and a decision whether it is only a material source or also a water flow into the hotwell, which would let the hotwell level rise as in RXMODEL. A water flow would need a flow source with a material origin of 300 µS/cm, because a connection to the coolant network would merge both networks in the material layer.

### 2.3 Pumps, Turbine and Core

The sources of the concept belong to the components that cause them.

1. The thermal pumps of the package `com.hartrusion.rbmksim.pump` need access to the material element of their water mass, so that they set the virtual corrosion flow from their flow, their temperature and the gas of their water.
2. The turbine needs the corrosion source and the air in-leakage on its low pressure outlet mass, and the planned turbine seals have to raise the air in-leakage while they are open.
3. The evaporator groups need the activation source proportional to their fission power.
4. The fuel needs a new damaged state between the intact element and the rupture, which has to be saved in the fuel state and which releases the burst and the continuous fission products into its evaporator group. A ruptured channel should release fission products as well.

### 2.4 Treatment, Drums and Initial Conditions

The remaining changes concern the existing elements and the states of the simulator.

1. The treatment of the blowdown system needs the removal of `ions` and `fission` with 95 %, calculated from its flow.
2. The steam outlets of both drums need the fractions of the concept for each material.
3. The materials have to be added in ThermalLayout after the network is complete, with the step time of the solver and the half-life of `activation`, and the comment that still names five materials has to be updated.
4. The cold initial state needs the corrosion products of the standstill in the reactor circuit, and the existing save games contain no material state, so that they either start with sensible stationary values or have to be replaced. The serialVersionUID of SaveGame has to be changed when the save format changes.
5. The conductivity values have to be sent to the six existing reading labels and to the new readings of the polishing lines, and the activity alarms of the concept have to be registered for each place.

## 3 Decisions to Be Made

The following points are not decided yet, and the concept contains a proposal for each of them where one was possible.

1. **Four materials.** The concept merges salt and corrosion into `ions` and gives corrosion no activity, which differs from the comment in ThermalLayout with five materials and has to be confirmed.
2. **Startup time.** The treatment cannot clean the circuit faster than its time constant of about 17.5 min, so that a cleanup of 2 to 3 minutes is only possible if the initial value lies just above the startup limit. The alternatives are a higher treatment flow during startup or accepting a longer cleanup during the heat-up.
3. **Cleanup after a shutdown.** Without steam, no water reaches the hotwell, so that the condensate polishing does not take part in the cleanup after a scram. It has to be decided whether a circulation path through the polishing is needed, for example from the drum drain through the makeup storage and the hotwell, or whether the treatment alone is accepted in this case.
4. **Trigger of a fuel damage.** The damaged state needs a trigger, which could be a fuel temperature below the rupture temperature of 850 °C, a dependence on overpower as in RXMODEL, or a malfunction of the instructor.
5. **End of a condenser leak.** A real plant isolates the leaking half of the condenser, which the model does not have, so that it has to be decided how the operator stops a leak or whether the leak forces a shutdown.
6. **Consequences.** The concept only raises alarms, so that it has to be decided whether bad water chemistry shall have lasting consequences such as costs, deposits or a reduced lifetime, as in RXMODEL.
7. **Release to the environment.** Material that leaves through the relief valves or the deaerator vent disappears, so that it has to be decided whether a stack or containment activity is wanted.
8. **Temperature limit of the resins.** Real ion exchangers are isolated above about 60 °C, which could be added to the polishing lines and the treatment as an operating limit.
9. **Display of the polishing load.** The concept hides the load and shows only the outlet conductivity of each line, which has to be confirmed against the more direct display of RXMODEL.
10. **Values for tuning.** The half-life of 120 s, the steam fraction of 5 % for `fission`, the capacity of a polishing line, the burst of a damaged fuel element and all alarm thresholds are game values, which will be tuned in the running simulator.
