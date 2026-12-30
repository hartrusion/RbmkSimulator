# Post Explosion Model

This document describes what remains of the plant after the reactor has exploded and how the simulator models it. The explosion ends the game, because the simulation can only be restarted or a save game can be loaded afterwards. A few systems outside of the reactor building still work in a limited way, so that the operator can still use them, although none of them can help the reactor anymore.

This document was generated with the LLM Claude Opus 5.5 from the specifications of the author.

## 1 Switch to the Replacement Model

The reactor core detects the explosion and sends the event `Explosion` to the GUI. In the same cycle, MainLoop replaces the reactor core and ThermalLayout with the class PostExplosionModel, so that neither of them is calculated afterwards or receives any user action. Because ThermalLayout no longer runs, the class does not have to check for the explosion anywhere, and PostExplosionModel contains its own copies of all definitions that it needs, such as pump characteristics, valve resistances and controller parameters.

PostExplosionModel is initialized with a snapshot that ThermalLayout writes into a SaveGame object at the moment of the explosion. The snapshot provides its state in three ways:

- Elements of the same class and with the same name as in ThermalLayout get their state by name from the snapshot, which applies to all pumps, valves and setpoints of the remaining systems and to the cold condensate storage.
- Vessels that replace a vessel of a different class, which are the hotwell, the deaerators and the pressure suppression pool, are initialized from their last measured level and temperature. They carry names with the prefix `PostExplosion#`, so that no initial condition of the other class is applied to them.
- The condenser pressure is taken from the vacuum integrator of ThermalLayout.

The explosion also breaks the burst disc of the reactor, which ThermalLayout otherwise breaks as soon as the first fuel channel ruptures. PostExplosionModel therefore raises the alarm `OverpressureRelief` with the state DAMAGED when it is initialized, and this alarm stays active until a save game is loaded.

MainLoop calls the Turbine before PostExplosionModel in each cycle, because the Turbine still writes its frozen temperatures and PostExplosionModel overwrites them with the values of its own thermal model.

## 2 Remaining Systems

The following table lists the systems that keep working and how PostExplosionModel models them.

**Table 2.1**: Systems of the post explosion model

| System | Model after the explosion |
|---|---|
| Main cooling water | The four main pumps keep their state and pump through the condenser path, which has the resistance of 7.6 Pa s/kg of ThermalLayout and a mass of 20 t. The auxiliary pump and the valve to the auxiliary node no longer exist. |
| Blowdown aftercooler | The destroyed aftercooler is a leak from the main cooling water node towards the debris and the pool (section 3). |
| Condenser and hotwell | The hotwell is a vessel of 60 m² without condensation. The vacuum is lost within one minute, because a linear ramp raises the absolute condenser pressure from its last value to 1 bar. The minimum flow return of the hotwell pumps and the fill valve lead into an inlet node that is separate from the suction node of the pumps, so that the returning water mixes with the content of the hotwell and the waste heat of the pumps goes into the whole vessel. |
| Hotwell and booster pumps | All six pumps lose their power and stop, but keep their valve positions. They can be restarted like a pump that was switched off in operation, by closing the discharge valve, starting the pump and opening the discharge valve again. A booster pump cavitates as in ThermalLayout when the absolute pressure at its suction node becomes negative, which happens when it runs without a hotwell pump that presses the condensate to it through an open ejector or the ejector bypass. Its cavitation alarm then reaches HIGH1 after about 3 s and trips the pump with MAX1 after 20 s. |
| Condensate path | The condensate side of the three main ejectors keeps its valves into and out of each ejector and the ejector bypass, so that the condensate can flow from the hotwell pumps through any of the ejectors or the bypass to the booster pumps. The heat exchangers of the ejectors get no more steam and are dropped, so that each ejector consists of its flow resistance of 95 Pa s/kg and 300 kg from ThermalLayout, increased by the 10 Pa s/kg of the dropped heat exchanger. The preheaters are replaced by a flow resistance with mass. The minimum flow valve, the booster bypass and both valves to the deaerators with their level control keep working. The steam, suction and condensate valves on the steam side of the ejectors are offline. |
| Deaerators | Only the vessels remain, as tanks with 40 m² without pressure. The condensate pumps can still fill them, and feed pump 3 can drain them (section 3). The vents can still be operated, but they carry no flow, because neither the deaerators nor the hotwell have any steam or gas pressure left. |
| Feed pump 3 | The spare feedwater pump, its suction valves from both deaerators and its valves into the third ECCS line of each side keep working, while its valves into the feedwater collectors no longer exist (section 3). |
| Cold condensate storage | The storage, its two pumps, the fill and drain valves and the hotwell fill and drain valves with their level control keep working, so that the hotwell can be filled again. |
| Pressure suppression pool | The pool is a tank of 400 m² without any outflow, which fills up and heats up slowly. |
| Turbine | The turbine gets no more steam and coasts down. Lube oil, turning gear, protection and generator breaker still work in the Turbine class. Its rotor and stator temperatures cool down towards the environment (section 4). |
| Startup ejectors | Both valves can be moved but have no effect, because there is no more steam. |

All other systems are no longer available: the recirculation with the main circulation pumps, the feedwater system apart from feed pump 3, the blowdown system, the auxiliary condensers, the turbine bypass and the emergency core cooling system with its pumps, valves and pressure vessels apart from the valves from feed pump 3 and the feed valves of the third line (section 3.2). Their pumps are shown as switched off and their valves with the state `OFFLINE`, and they do not react to any user action. A valve in this state shows neither the closed nor the open state on the panels, like a valve in an intermediate position, and it is shown dark on the mnemonics, so that it does not look as if it were closed and could still be opened. The valve of the blowdown aftercooler is offline as well, and only its flow value shows the leaking cooling water. Flows and pressures of these systems are set to zero once, while their temperatures keep their last value. The drum level shows -115 cm. On the reactor side, the fission power of all fuel elements shows zero, while the positions of the control rods stay frozen, which shows that the rods cannot be moved anymore. All control rods are deselected at the explosion and cannot be selected afterwards, so that no rod stays highlighted as if it were still available.

The turbine trip closes the steam valves of the turbine. The trip valves are closed immediately, and all other steam valves move from their last position to closed with their usual speed. Their control loops are shown on manual operation.

## 3 Flows into the Pressure Suppression Pool

Two flows reach the pressure suppression pool, which are the cooling water that leaks through the destroyed aftercooler and the feedwater that feed pump 3 pumps into the ECCS lines. This section describes both of them and the protection of the deaerators.

### 3.1 Aftercooler Leak

The leaking cooling water passes the hot debris of the destroyed reactor before it reaches the pool. The debris is modeled as a heat exchanger with 2 t of water, whose inner temperature is connected to 500 °C through a thermal conductance. The following table shows the design of the leak and the debris.

**Table 3.1.1**: Design of the aftercooler leak

| Element | Value | Design |
|---|---|---|
| Aftercooler leak | 2070 Pa s/kg | The two main cooling water pumps that run at low power give about 4.1 bar on the main node, so that about 200 kg/s leak. With all four pumps running, about 300 kg/s leak. |
| Debris conductance | 1.6e5 W/K | Heating 200 kg/s from 22 °C to 100 °C takes 65.3 MW, and with 100 °C at the outlet, 400 K remain between the debris and the water. |

### 3.2 Feed Pump 3 and the ECCS Feed Valves

Feed pump 3 models the attempt to feed water from the deaerators into the core. The pump takes its suction from one or both deaerators and pumps through the valves `ECCS1#FPFillValve` and `ECCS2#FPFillValve` into the third line of each ECCS side. The feed valves `ECCS13#FeedValve` and `ECCS23#FeedValve` at the end of both lines keep the position that they had at the moment of the explosion, whereas the feed valves of the other ECCS lines no longer exist. As the core does not exist anymore, the water flows from there directly into the pool. The feedwater is warm already, so that it does not pass the debris heater. Feed pump 3 loses its power at the explosion and keeps its valve positions, so that it has to be started again like the condensate pumps.

After the explosion, the buttons of the ECCS panel have no effect on both feed valves. The valves can only be opened with the menu entry "Manually Open ECCS Feeds 3" in the File menu, which sends the action `ECCS#ManuallyOpenFeeds3` and represents someone who walks to the valves in the reactor building and opens them by hand. Both valves therefore begin to open 8 seconds after the action, and a repeated action does not restart this delay. The menu entry also works in normal operation, for which ThermalLayout has its own implementation of the action and the delay. If the reactor explodes during the delay, the action is lost and has to be repeated. Loading a save game cancels the delay as well.

The ECCS panel and the ECCS mnemonic show a feed valve after the explosion only when it is fully open. As long as it is closed or moving, PostExplosionModel sends the state `OFFLINE` instead of the real state, so that the GUI does not reveal that the valve is closed and could still be opened. The feed flow of each loop on the ECCS mnemonic and on the loop mnemonics (`Loop1#EccsFeedFlow` and `Loop2#EccsFeedFlow`) shows the flow through the feed valve of the third line, because no other ECCS line is left.

**Table 3.2.1**: Design of the feedwater path into the pool

| Element | Value | Design |
|---|---|---|
| Feed pump 3 | 95 bar at zero flow, 65 bar at 388 kg/s | Same characteristic as in ThermalLayout, with an internal resistance of 7732 Pa s/kg. |
| Suction valves | 200 Pa s/kg | Same as in ThermalLayout. |
| FP fill valves | 5000 Pa s/kg | Same as in ThermalLayout. |
| ECCS feed valves | 28500 Pa s/kg | In ThermalLayout, the ECCS lines end in the core against the drum pressure. Without that counter pressure, the feed valves get a higher resistance than in ThermalLayout to limit the flow, so that the pump delivers its design flow of 388 kg/s with both lines open, which requires (5000 + R) / 2 = 65e5 / 388. With one line open, the pump delivers 230 kg/s. |

The FP fill valves have a two-point controller, which follows the level of the steam drums in ThermalLayout and only opens while the outlet pressure of feed pump 3 is higher than the pressure in the ECCS line. As the drums do not exist anymore in the post explosion model, the controller gets the level of the deaerator from which feed pump 3 takes its suction, and of the lower one if the pump takes its suction from both. On automatic, it closes both valves when this level falls below 30 cm and opens them again when it rises above 80 cm, so that the condensate pumps can refill the deaerator. Feed pump 3 is switched off when this level falls below 10 cm, which is the MIN2 alarm limit of the deaerator levels in ThermalLayout.

While the FP fill valves are closed, feed pump 3 runs without flow, because its valves into the feedwater collectors and thereby the minimum flow valves no longer exist. The pump then heats up by its own waste heat and is tripped by its temperature protection after about two minutes, before the deaerator can be refilled.

### 3.3 Interlock of the Suction Valves

Both suction valves of feed pump 3 together connect the two deaerators with each other, so that a pressure difference between them pushes water from one deaerator into the other. Both valves may therefore only be open at the same time while this cross flow would stay below 20 kg/s. As each valve has 200 Pa s/kg when it is fully open, the limit is a pressure difference of 8000 Pa. In ThermalLayout, this pressure difference contains the steam pressure of the deaerators. In the post explosion model, it only comes from the levels, so that it corresponds to a level difference of about 82 cm. The interlock applies in ThermalLayout and in the post explosion model in the same way.

If the pressure difference is too large while the other valve is open, the valve that is less open is closed and kept closed, which is the valve that was opened last. If both valves are equally open, the valve of the deaerator with the lower pressure, which receives the cross flow, is closed. An open command that was suppressed by the interlock is not repeated, so that the valve has to be opened again after the other valve was closed.

## 4 Turbine Temperatures

The thermal model of the turbine is part of the network of ThermalLayout, because its steam temperatures are coupled to the steam elements of the turbine stages. As this network is no longer solved, PostExplosionModel contains a copy of the thermal model for the four sections of the turbine. Each section has the rotor and stator capacities of the Turbine class. The two former conductances of 5e4 W/K from the steam to the rotor and to the stator now form a series connection of 2.5e4 W/K between rotor and stator through the remaining gas, while the stator keeps its conductance of 3e3 W/K to 24 °C. The expansions of the turbine are calculated with the formulas of the Turbine class from these temperatures.

## 5 Saving and Loading

The explosion ends the game, so the state after the explosion cannot be saved. MainLoop refuses the save action, and the GUI disables the save menu item when it receives the event `Explosion`. Loading a save game switches back to the normal model. Because the pumps and valves of ThermalLayout send their states to the GUI only on change, PostExplosionModel first shows the states from before the explosion again for all states that it changed. MainLoop then sends the event `PostExplosionModelEnded`, upon which the GUI enables the save menu item and the alarm sound again.
