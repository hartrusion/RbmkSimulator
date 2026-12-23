# Open Points of the Water Chemistry

This document collects everything that is missing to complete the concept of [WaterChemistryConcept.md](WaterChemistryConcept.md), of which a first stage is implemented. It covers the capabilities of the material layer of PhxNetMod, the changes of the simulator and the decisions that are still open.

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

The first stage of the concept is implemented with the materials `gas` and `ions`, so that the conductivity is calculated while the activity is not. This chapter describes what this stage contains and lists what is still missing.

### 2.1 Implemented First Stage

The following parts are part of the simulator.

- Both polishing lines lie in parallel between the two common valves of the polishing, behind the collector node of the main ejectors. When the simulator starts, the condensate passes the bypass of the polishing, while both lines are isolated. A line removes ions according to its flow and its load.
- The load of a line is integrated from the exchange rate of its removal and lowers the efficiency above 85 %. It starts with 12 % for line 1 and with 57 % for line 2, is part of the save game and is shown in percent on the two gauges of the panel.
- The regeneration takes about two minutes and can only be started while the intake and the outlet valve of the line are closed. It resets the load to 0 as soon as the spent resin has been flushed out, and the safe closed provider of both valves keeps them closed until the regeneration has finished. Its current step and the remaining time of this step are part of the save game, so that it continues at the same point after loading.
- The mnemonic of the polishing shows the state, the load, the outlet flow and the outlet temperature of each line. The state is OPERATIONAL while both valves of the line are open, READY while at least one of them is closed, and the name of the current step during the regeneration.
- The bypass of the polishing has the resistance of one line and leads around the common valves, so that the condensate flow stays the same when it replaces the line. A further valve leads the clean condensate into the makeup storage, so that one hotwell pump can circulate about 600 kg/s through the polishing.
- PanelPolishing operates all valves and starts the regeneration of a line whose valves are closed.
- The automatic regeneration is a step sequence in ThermalLayout. If one line has a load above 75 % and the other one a load below 20 %, it puts the fresh line into service, takes the spent line out of service and regenerates it. It switches itself off if no line or both lines are in service, or if both loads are above 75 %.
- The automatic regeneration has an intended limit, because it keeps waiting while the load of the other line lies between 20 % and 75 %, even if the line in service is exhausted. This happens from the initial state if line 1 with a load of 12 % is put into service first, because line 2 has a load of 57 %. The operator then has to regenerate line 2 by hand, after which the sequence continues on its own.
- The booster bypass lies in parallel to the booster pumps behind the polishing, so that the hotwell pumps alone can feed the deaerators through the polishing. Only the bypass of the polishing leads the condensate around the lines.
- The class WaterChemistry contains the corrosion of the turbine, the air in-leakage, the gas removal of the ejectors and the deaerators, the moisture of the drum steam and the treatment of the blowdown. The pumps calculate their corrosion themselves.
- The reactor circuit starts with 0.8 µS/cm of `ions`, all six conductivity readings of the mnemonics show their values, and the conductivity alarms of the hotwell, both polishing lines, the deaerators and the drums are registered.
- The concentrations and all valves of the polishing are part of the save game. A save game from before this stage contains neither of them, so that the valves and the concentrations keep the values they had before loading, and the conductivity reaches its stationary value after one to two hours.

### 2.2 Condensate Polishing

The following points are missing to complete the condensate polishing.

1. Both lines can be regenerated at the same time, although the plant has only one regeneration station.
2. The mnemonic of the polishing has no readings for the outlet conductivity of the lines, although the values `Polisher1#Conductivity` and `Polisher2#Conductivity` are available.
3. The alarm of a line has to be suppressed while the line is isolated, because its water keeps its last conductivity. ValueAlarmMonitor has no public method for this.
4. The dimensioning spreadsheet of the condensation still contains the old resistance of 500 Pa·s/kg for the ejector valves.

### 2.3 Other Components

The following points of the concept outside of the polishing are missing.

1. The materials `activation` and `fission` with their sources in the evaporator groups and in damaged fuel, their removal, readings and alarms are missing. The fuel needs a damaged state between the intact element and the rupture for this, which has to be saved.
2. The turbine seals have to raise the air in-leakage while they are open.
3. The condenser tube leak needs a malfunction and a decision whether it is only a material source or also a water flow into the hotwell, which would let the hotwell level rise as in RXMODEL. A water flow would need a flow source with a material origin of 300 µS/cm, because a connection to the coolant network would merge both networks in the material layer.

## 3 Decisions to Be Made

The first section records the decisions that the author has already made, and the second section lists the points that are still open.

### 3.1 Decisions That Have Been Made

The concept was revised according to the following decisions.

1. **Two parallel polishing lines.** The condensate polishing consists of two lines of the same kind and a bypass.
2. **Programmatic regeneration.** The regeneration is represented by state variables like the condenser vacuum and is not calculated with materials.
3. **Standstill and startup.** The enrichment in the reactor circuit is accepted in the initial state. The operator puts the treatment into service at some point of the startup, after which the conductivity has to improve, so that no fast cleanup and no separate startup limit are required.
4. **Circulation of the condensate after a fuel damage.** The clean condensate can be led into the makeup storage, so that it circulates completely. Chapter 7 of the concept lists the existing paths and the possible extensions, which are a separate purification of the cold condensate in the makeup storage or a pump from the bubbler pool to the makeup storage.
5. **Booster bypass without a check valve.** Running booster pumps press a part of the condensate through the open booster bypass back to their own suction. This is accepted, because it only matters during the startup, and the characteristics can be adjusted later if it turns out to be disturbing. Since the booster bypass was moved in parallel to the booster pumps behind the polishing, this circulation no longer passes the polishing. The bypass of the polishing is the intended way around the lines, and it can also be used to provoke a fault of the condensate polishing.
6. **Display of the polishing load.** The load of each line is shown on a gauge of the panel, in addition to the outlet conductivity.
7. **Short regeneration and start state.** The regeneration takes 60 s, and the load returns to 0 as soon as the spent resin has been flushed out. The simulator starts with the bypass of the polishing open and both lines isolated, where line 1 has a load of 12 % and line 2 a load of 57 %.

### 3.2 Open Decisions

The following points are not decided yet, and the concept contains a proposal for each of them where one was possible.

1. **Four materials.** The concept merges salt and corrosion into `ions` and gives corrosion no activity, which differs from the comment in ThermalLayout with five materials and has to be confirmed.
2. **Trigger of a fuel damage.** The damaged state needs a trigger, which could be a fuel temperature below the rupture temperature of 850 °C, a dependence on overpower as in RXMODEL, or a malfunction of the instructor.
3. **End of a condenser leak.** A real plant isolates the leaking half of the condenser, which the model does not have, so that it has to be decided how the operator stops a leak or whether the leak forces a shutdown.
4. **Consequences.** The concept only raises alarms, so that it has to be decided whether bad water chemistry shall have lasting consequences such as costs, deposits or a reduced lifetime, as in RXMODEL.
5. **Release to the environment.** Gas that the ejectors or the deaerators remove and material that leaves through the relief valves to the environment disappear, so that it has to be decided whether a stack or containment activity is wanted.
6. **Temperature limit of the resins.** Real ion exchangers are isolated above about 60 °C, which could be added to the polishing lines and the treatment as an operating limit.
7. **Values for tuning.** The half-life of 120 s, the steam fraction of 5 % for `fission`, the capacity of a polishing line, the burst of a damaged fuel element and all alarm thresholds are game values, which will be tuned in the running simulator.
