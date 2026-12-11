# Post Explosion Model

This document describes what remains of the plant after the reactor has exploded and how the simulator models it. The explosion ends the game, because the simulation can only be restarted or a save game can be loaded afterwards. A few systems outside of the reactor building still work in a limited way, so that the operator can still use them, although none of them can help the reactor anymore.

This document was generated with the LLM Claude Opus 5.5 from the specifications of the author.

## 1 Switch to the Replacement Model

The reactor core detects the explosion and sends the event `Explosion` to the GUI. In the same cycle, MainLoop replaces the reactor core and ThermalLayout with the class PostExplosionModel, so that neither of them is calculated afterwards or receives any user action. Because ThermalLayout no longer runs, the class does not have to check for the explosion anywhere, and PostExplosionModel contains its own copies of all definitions that it needs, such as pump characteristics, valve resistances and controller parameters.

PostExplosionModel is initialized with a snapshot that ThermalLayout writes into a SaveGame object at the moment of the explosion. The snapshot provides its state in three ways:

- Elements of the same class and with the same name as in ThermalLayout get their state by name from the snapshot, which applies to all pumps, valves and setpoints of the remaining systems and to the cold condensate storage.
- Vessels that replace a vessel of a different class, which are the hotwell, the deaerators and the pressure suppression pool, are initialized from their last measured level and temperature. They carry names with the prefix `PostExplosion#`, so that no initial condition of the other class is applied to them.
- The condenser pressure is taken from the vacuum integrator of ThermalLayout.

MainLoop calls the Turbine before PostExplosionModel in each cycle, because the Turbine still writes its frozen temperatures and PostExplosionModel overwrites them with the values of its own thermal model.

## 2 Remaining Systems

The following table lists the systems that keep working and how PostExplosionModel models them.

**Table 2.1**: Systems of the post explosion model

| System | Model after the explosion |
|---|---|
| Main cooling water | The four main pumps keep their state and pump through the condenser path, which has the resistance of 7.6 Pa s/kg of ThermalLayout and a mass of 20 t. The auxiliary pump and the valve to the auxiliary node no longer exist. |
| Blowdown aftercooler | The destroyed aftercooler is a leak from the main cooling water node towards the debris and the pool (section 3). |
| Condenser and hotwell | The hotwell is a vessel of 60 m² without condensation. The vacuum is lost within one minute, because a linear ramp raises the absolute condenser pressure from its last value to 1 bar. |
| Hotwell and booster pumps | All six pumps lose their power and stop, but keep their valve positions. They can be restarted like a pump that was switched off in operation, by closing the discharge valve, starting the pump and opening the discharge valve again. |
| Condensate path | The main ejectors and the preheaters, which get no more steam, are replaced by flow resistances with masses. The minimum flow valve, the booster bypass and both valves to the deaerators with their level control keep working. |
| Deaerators | Only the vessels remain, as tanks with 40 m² without pressure. The condensate pumps can still fill them. |
| Cold condensate storage | The storage, its two pumps, the fill and drain valves and the hotwell fill and drain valves with their level control keep working, so that the hotwell can be filled again. |
| Pressure suppression pool | The pool is a tank of 400 m² without any outflow, which fills up and heats up slowly. |
| Turbine | The turbine gets no more steam and coasts down. Lube oil, turning gear, protection and generator breaker still work in the Turbine class. Its rotor and stator temperatures cool down towards the environment (section 4). |
| Startup ejectors | Both valves can be moved but have no effect, because there is no more steam. |

All other systems are no longer available: the recirculation with the main circulation pumps, the feedwater system, the blowdown system, the auxiliary condensers, the turbine bypass and the complete emergency core cooling system with its pumps, valves and pressure vessels. Their pumps are shown as switched off and their valves as closed, and they do not react to any user action. Flows and pressures of these systems are set to zero once, while their temperatures keep their last value. The drum level shows -115 cm. On the reactor side, the fission power of all fuel elements shows zero, while the positions of the control rods stay frozen, which shows that the rods cannot be moved anymore.

The turbine trip closes the steam valves of the turbine. The trip valves are closed immediately, and all other steam valves move from their last position to closed with their usual speed. Their control loops are shown on manual operation.

## 3 Leak and Hand Valves

Two flows reach the pressure suppression pool, and both pass the hot debris of the destroyed reactor before they get there. The debris is modeled as a heat exchanger with 2 t of water, whose inner temperature is connected to 500 °C through a thermal conductance. The following table shows the design of the leak, the debris and the hand valves.

**Table 3.1**: Design of the flows into the pressure suppression pool

| Element | Value | Design |
|---|---|---|
| Aftercooler leak | 2070 Pa s/kg | The two main cooling water pumps that run at low power give about 4.1 bar on the main node, so that about 200 kg/s leak. With all four pumps running, about 300 kg/s leak. |
| Debris conductance | 1.6e5 W/K | Heating 200 kg/s from 22 °C to 100 °C takes 65.3 MW, and with 100 °C at the outlet, 400 K remain between the debris and the water. |
| Height of the deaerators | 2e5 Pa | The deaerators stand about 20 m above the pool. |
| Hand valves | 4000 Pa s/kg | A fully open hand valve drains about 50 kg/s from its deaerator. |

The hand valves model the attempt to feed water from the deaerators into the reactor, which no longer exists. The menu entry "Open Deaerator Hand Valves" in the File menu is enabled by the explosion, and it opens the hand valves of both deaerators at once. From then on, a two-point control closes the hand valve of a deaerator when its level falls below 30 cm and opens it again when the level rises above 80 cm, so that the deaerators are never drained completely. The water only shows up as a rising level and temperature of the pool.

## 4 Turbine Temperatures

The thermal model of the turbine is part of the network of ThermalLayout, because its steam temperatures are coupled to the steam elements of the turbine stages. As this network is no longer solved, PostExplosionModel contains a copy of the thermal model for the four sections of the turbine. Each section has the rotor and stator capacities of the Turbine class. The two former conductances of 5e4 W/K from the steam to the rotor and to the stator now form a series connection of 2.5e4 W/K between rotor and stator through the remaining gas, while the stator keeps its conductance of 3e3 W/K to 24 °C. The expansions of the turbine are calculated with the formulas of the Turbine class from these temperatures.

## 5 Saving and Loading

The explosion ends the game, so the state after the explosion cannot be saved. MainLoop refuses the save action, and the GUI disables the save menu item when it receives the event `Explosion`. Loading a save game switches back to the normal model. Because the pumps and valves of ThermalLayout send their states to the GUI only on change, PostExplosionModel first shows the states from before the explosion again for all states that it changed. MainLoop then sends the event `PostExplosionModelEnded`, upon which the GUI enables the save menu item and the alarm sound again and disables the menu entry of the hand valves.
