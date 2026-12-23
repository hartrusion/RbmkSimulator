# Water Chemistry and Activity Concept

This document records the decisions on what the simulator calculates for the water chemistry and the radioactivity of the water-steam circuit, which places of the plant have which special feature, and which numbers are assigned to each of them. The concept is based on the material layer of PhxNetMod, which transports concentrations along all flows of the network, and on the hydraulic layout of ThermalLayout. The masses and flows were taken from the running model at full load, at 50 % load, at an extremely low load and in the initial state. The concentrations were calculated in the same model with the sources and removals of chapter 4, so that they already contain the real transport through the network. Values that were only estimated are marked as such. All source strengths and thresholds remain a proposal that will be tuned in the running simulator.

The things that still have to be changed in the simulator, and the questions that still have to be decided, are collected in the separate document [WaterChemistryOpenPoints.md](WaterChemistryOpenPoints.md).

This document was generated with the LLM Claude Opus 5.5 from the specifications of the author.

## 1 Goals and Principles

The water chemistry shall work in the background and shall only become visible through a few measurements, so that the operator has to infer the state of the plant from limited information, as in a real plant. This chapter states the principles that follow from this goal.

### 1.1 What the Operator Sees

The operator sees conductivity readings in µS/cm at a few places of the circuit, which already exist as reading labels on the mnemonic panels. Radioactivity is not displayed as a value but only reported by alarms when a threshold is exceeded at a place, so that the operator learns about a fuel damage from alarms that spread through the plant as the contaminated water does. A trend of the drum conductivity, for example, shows the enrichment that follows from a forgotten treatment of the blowdown system, while a rising activity of the bubbler pool only becomes known through its alarm.

### 1.2 What Is Calculated with Materials

Every material is transported by the material layer with ideal mixing in all elements that have a mass, so that the delays and the dilution follow from the existing masses and flows without additional code. The special features of a place act on an element of the network through the functions of the material layer, which are listed in the following table. The class that owns the element, such as a pump or a polishing line, sets the values in each cycle from its own state, which keeps the chemistry next to the component that causes it.

**Table 1.2.1**: Functions of the material layer that the places use

| Function | Meaning | Used by |
|---|---|---|
| Virtual flow with a target | The content of a mass element approaches the target concentration as if a flow with this concentration replaced a part of it | Pump and turbine corrosion, air in-leakage, gas removal, blowdown treatment |
| Feed | A constant amount per second enters a mass element | Activation, fission products, condenser leak |
| Fraction with a target | A part of the passing material is removed in an element without a mass | Condensate polishing |
| Outflow fraction | Only a part of the concentration of the content leaves through one node of a reservoir | Steam outlet of the drums |
| Half-life | The concentration decays in all elements | Activation |

A material is never removed or added by a direct change of a concentration from outside, because only the transport through the network keeps the material balance consistent with the flows that the operator controls.

### 1.3 What Is Calculated Programmatically

A process that only takes place inside a component and exchanges no water with the circuit is not calculated with materials. It is represented by state variables in the class of the component, in the same way as the condenser vacuum, for which an integrator sums up the assumed effects instead of a calculation of the air. This applies to the following processes:

- The load of a polishing line is an integrator, which sums up the amount that the line has removed.
- The regeneration of a polishing line is a timed sequence that resets the same integrator to zero. The regeneration chemicals, the rinse water and the waste water do not exist in the model.
- The activity of the resin of a polishing line is a second integrator, which is lowered together with the load.

## 2 Materials

Four materials are transported, two of which form the conductivity and two of which form the activity. The earlier proposal with five groups (gas, salt, corrosion, activation and fission) is reduced to four, because salt and corrosion are both non-volatile, are removed by the same ion exchangers and therefore never behave differently in the network. The radioactivity of corrosion products, which was the reason to keep them apart, is not needed, since the activation of the water by the fuel provides the activity of the plant in operation.

**Table 2.1**: Materials of the water chemistry

| Name | Represents | Unit | Half-life | Conductivity | Activity |
|---|---|---|---|---|---|
| `gas` | Dissolved gases, mainly air from the vacuum and from leaking seals | µS/cm | none | yes | no |
| `ions` | Non-volatile impurities, which are corrosion products of pumps and turbine and the salt of a condenser leak | µS/cm | none | yes | no |
| `activation` | Short-lived activation products that the fuel creates in the water around it | relative activity | 120 s | no | yes |
| `fission` | Fission products from damaged fuel | relative activity | none | no | yes |

The concentrations of `gas` and `ions` are expressed directly as the excess conductivity above pure water, so that no conversion is necessary. The activity is expressed in a relative unit, where 1.0 is about the activation of the drum water at full power, because no absolute values are displayed and the thresholds can be stated in relation to the normal operation.

```
conductivity [µS/cm] = 0.055 + gas + ions
activity     [-]     = activation + fission
```

**Figure 2.1**: Evaluation of a measuring point, where 0.055 µS/cm is the conductivity of pure water at 25 °C

The half-life of 120 s for `activation` is a game value between nitrogen-16 with 7 s, which would decay completely in the condenser and never reach the feedwater, and nitrogen-13 with 10 min. It lets the feedwater carry about 57 % of the drum activity at full load, while 10 min after a scram only about 3 % of the activity remain. The fission products get no half-life, because the relevant nuclides such as iodine-131 with 8 days or caesium-137 with 30 years do not decay noticeably during a session, so that the operator has to remove them with the purification plants.

## 3 Load States of the Plant

The hydraulic network determines how fast a material spreads and how much water the purification plants see. This chapter lists the masses and flows of four states, of which full load and 50 % load are stationary and form the design cases. The extremely low load lies far below the range in which the plant may be operated. The plant does not stay in this state on its own, so that its values are a snapshot that only shows the limits of the concept. The initial state is the cold standstill with which the simulator starts.

### 3.1 Masses

The following table lists the water masses that determine the time constants of the chemistry. The reactor circuit consists of both steam drums, the 48 channel groups with their channel masses and evaporators, the downcomers and the main circulation pumps. The circulation of more than 11 000 kg/s mixes it within about 9 s in power operation, so that it acts as one mass.

**Table 3.1.1**: Water masses in tons

| Part | Full load | 50 % load | Extremely low load | Initial state |
|---|---|---|---|---|
| Reactor circuit in total | 95.8 | 96.3 | 97.0 | 93.5 |
| of which both steam drums | 36.1 | 36.1 | 36.4 | 28.0 |
| of which channel masses and evaporators | 58.6 | 59.1 | 59.5 | 64.5 |
| Hotwell | 39.2 | 28.2 | 26.7 | 11.5 |
| Both deaerators | 75.3 | 76.0 | 76.8 | 20.0 |
| Superheater primary reservoir (reheater condensate) | 14.3 | 14.4 | 14.3 | 12.0 |
| Blowdown treatment | 0.6 | 0.6 | 0.6 | 0.6 |
| Main ejector line, each of three | 0.3 | 0.3 | 0.3 | 0.3 |
| Makeup storage | 620 | 630 | 630 | 708 |
| Bubbler pool | 300 | 300 | 300 | 300 |
| Polishing line, each of two (new) | 20 | 20 | 20 | 20 |

### 3.2 Flows

The following table lists the flows of the four states. At full load, 29 % of the steam returns to the deaerators as reheater condensate and as heating steam without passing the hotwell, so that this part of the water does not pass the condensate polishing. The share is the same at 50 % load.

**Table 3.2.1**: Flows in kg/s

| Flow | Full load | 50 % load | Extremely low load | Initial state |
|---|---|---|---|---|
| Steam from both drums | 1241 | 605 | 63 | 0 |
| Circulation through the channels | 11 336 | 11 336 | 8977 | 751 |
| Steam through the low pressure turbine | 721 | 377 | 49 | 0 |
| Condensate from the hotwell to the deaerators | 914 | 445 | 40 | 0 |
| Reheater condensate into the deaerators | 278 | 123 | 10 | 0 |
| Heating steam of the deaerators | 80 | 54 | 0 | 0 |
| Vent steam of both deaerators to the hotwell | 30.2 | 16.6 | 0 | 0 |
| Steam of the main ejectors | 15.2 | 7.2 | 0.8 | 0 |
| Blowdown through the treatment | 95.7 | 95.7 | 95.7 | 0 |
| Blowdown that bypasses the treatment | 0 | 0 | 0 | 417 |

The number of components in operation also differs, which changes the flow of each single component. The following table lists them.

**Table 3.2.2**: Components in operation

| Component | Full load | 50 % load | Extremely low load | Initial state |
|---|---|---|---|---|
| Main circulation pumps | 6 with 1889 kg/s each | 6 with 1889 kg/s each | 6 with 1200 to 2400 kg/s | 0 |
| Feed pumps | 4 with 310 kg/s each | 2 with 303 kg/s each | 2 with 23 kg/s each | 0 |
| Hotwell pumps and booster pumps, each | 2 with 457 kg/s each | 1 with 445 kg/s | 1 with 40 kg/s | 0 |
| Main ejectors | 2 | 1 | 1 | 0 |
| Polishing lines (new) | 1 | 1 | 1 | 0 |
| Temperature in front of the polishing | 37 °C | 36 °C | 23 °C | 22 °C |

A material that is mixed into one drum spreads through the whole circuit within about 10 minutes.

## 4 Places and Their Special Features

This chapter describes for each place of the circuit what it does with the materials. The first section gives an overview, and the following sections explain each place along the flow of the water from the turbine to the drum.

### 4.1 Overview

The following table lists every place at which a material is added, removed or held back. All other elements only transport and mix, as section 4.9 describes for the most important of them.

**Table 4.1.1**: Places with a special feature

| Place | Element of the model | Special feature | Full load | 50 % load |
|---|---|---|---|---|
| Turbine | Low pressure outlet mass | Adds `ions` by corrosion | 45 µS/cm·kg/s | 23.5 µS/cm·kg/s |
| Condenser under vacuum | Hotwell reservoir | Adds `gas` by the air in-leakage | 28 µS/cm·kg/s | 27 µS/cm·kg/s |
| Main ejectors and startup ejectors | Hotwell reservoir | Remove `gas` | 50 % of the gas that enters | 49 % of the gas that enters |
| Condenser tube leak (malfunction) | Hotwell reservoir | Adds `ions` | 300 µS/cm·kg/s per kg/s of leak | 300 µS/cm·kg/s per kg/s of leak |
| Condensate polishing (new) | Inlet valve of each line | Removes `ions` and `fission` | 97.0 % and 95.0 % with one line | 99.9 % and 99.8 % with one line |
| Deaerators | Deaerator reservoirs | Remove `gas` with the vent steam | 80 % | 82 % |
| All pumps | Water mass of each pump | Add `ions` by corrosion | 2.8 µS/cm·kg/s per main circulation pump | 2.9 µS/cm·kg/s per main circulation pump |
| Steam drums | Steam outlet of both drums | Hold back `ions` and `fission` | 0.1 % and 5 % leave with the steam | 0.1 % and 5 % leave with the steam |
| Fuel | Evaporator of each channel group | Adds `activation` | 1068 units·kg/s in total | 534 units·kg/s in total |
| Damaged fuel | Evaporator of the affected channel group | Adds `fission` | Burst of 9.6·10⁶ units·kg and 45 units·kg/s per element | Same burst and 22.5 units·kg/s per element |
| Blowdown treatment | Treatment element | Removes `ions` and `fission` | 95 % | 95 % |

### 4.2 Turbine, Condenser and Hotwell

The turbine releases corrosion products, the vacuum draws in air, and the ejectors remove a part of the gas again. All these effects reach the hotwell, from which the condensate starts.

**Table 4.2.1**: Sources and sinks at the condenser

| Place and element | Material | Function | Value |
|---|---|---|---|
| Turbine, low pressure outlet mass | `ions` | Virtual flow with the target 5 µS/cm | F = 9.1 kg/s at 720.6 kg/s of steam, proportional to the steam flow |
| Hotwell, air in-leakage | `gas` | Virtual flow with the target 1.0 µS/cm | F = 28 kg/s · (1 − p / 1 bar) · f_seal, where p is the absolute condenser pressure |
| Hotwell, turbine seals | `gas` | Factor f_seal of the air in-leakage | 1 with sealing steam, 5 with open turbine seals |
| Hotwell, main ejectors | `gas` | Virtual flow with the target 0 | F = 60 kg/s per kg/s of ejector steam, which are 910 kg/s at full load and 435 kg/s at 50 % load |
| Hotwell, startup ejectors | `gas` | Virtual flow with the target 0 | F = 457 kg/s per kg/s of ejector steam, so that one startup ejector replaces one main ejector |
| Hotwell, condenser tube leak | `ions` | Feed during the malfunction | 300 µS/cm times the leak flow, with 1 kg/s as a small and 5 kg/s as a large leak |

The air in-leakage is coupled to the vacuum and approaches the conductivity of water that is saturated with air, which is about 1 µS/cm. A constant feed would raise the conductivity of the hotwell by about 9 µS/cm per hour at standstill, where neither a condensate flow nor an ejector removes the gas. With the coupling, the hotwell stays clean at standstill because there is no vacuum. The target of 1 µS/cm limits the gas if the vacuum still exists while the ejectors are stopped.

The removal by the ejectors follows their steam, which falls to 0.8 kg/s at an extremely low load, so that the main ejectors then remove very little gas. The hotwell reached 0.26 µS/cm after 5 min in this state and was still rising, where an estimate of its final value gives 0.35 µS/cm. A conductivity alarm of the hotwell in this range is therefore a correct indication that the startup ejectors should be in service.

The gas in the hotwell also limits the vacuum, because it can not condense. Up to 0.04 µS/cm of `gas`, the full vacuum can be reached. Above this value, the lowest absolute condenser pressure rises by 5 kPa for each 0.01 µS/cm up to 25 kPa, so that the alarm LOW1 of the vacuum at 10 kPa stays active above 0.06 µS/cm, while the gas alone never reaches the alarm LOW2 at 30 kPa. The pressure rises by at most 100 Pa/s, because the low pressure turbine would otherwise be tripped by its differential expansion. The gas is about 0.016 µS/cm at full load and 0.034 µS/cm at 50 % load, so that the main ejectors are sufficient there. At about 20 % load, the main ejectors alone leave more than 0.06 µS/cm, so that the vacuum stays at LOW1 until a startup ejector is in service.

### 4.3 Condensate Polishing

The condensate polishing is an ion exchange plant with two parallel polishing lines between the main ejectors and the booster pumps. The condensate mnemonic only shows it as a plain rectangle with a bypass valve, while the details are shown on a mnemonic of its own. Two common valves in front of and behind both lines isolate the whole plant in addition to the valves of each line.

#### 4.3.1 Hydraulic Representation

Each polishing line is a class of its own that owns an inlet valve, a mass element with a flow resistance and an outlet valve. Two instances of this class form the polishing, and a bypass valve in parallel to both lines completes it. The ejector outlet valves and the ejector bypass lead into a collector node in front of the polishing. From there, the common intake valve leads to both lines, and the common outlet valve leads from them to the suction of the booster pumps, while the bypass of the polishing lies in parallel to all of them. The booster bypass lies in parallel to the booster pumps behind the polishing, so that the condensate is also cleaned when the hotwell pumps alone feed the deaerators through it. Running booster pumps circulate a part of the condensate through the open booster bypass back to their suction, which does not pass the polishing. The mass element is a HeatVolumizedFlowResistance with 20 t, which delays the condensate by 22 s at 914 kg/s and by 45 s at 445 kg/s.

The polishing must not change the full load state. The condensate currently passes only the main ejector lines between the two pump stages, whose inlet and outlet valves have 500 Pa·s/kg each and whose resistance has 95 Pa·s/kg. The polishing therefore takes its pressure drop from the ejector valves.

**Table 4.3.1.1**: Resistances in Pa·s/kg with fully open valves

| Element | Current | New |
|---|---|---|
| Ejector inlet and outlet valve, each | 500 | 150 |
| Ejector line with its resistance of 95 | 1095 | 395 |
| Two ejector lines in parallel | 547.5 | 197.5 |
| Common intake and outlet valve of the polishing, each | – | 25 |
| Polishing line inlet valve | – | 50 |
| Polishing line resistance (mass element) | – | 200 |
| Polishing line outlet valve | – | 50 |
| One polishing line with both common valves | – | 350 |
| Polishing bypass valve | – | 350 |
| Full load, two ejectors and one polishing line | 547.5 | 547.5 |
| Full load, two ejectors and two polishing lines | – | 397.5 |
| 50 % load, one ejector and one polishing line | 1095 | 745 |
| 50 % load, one ejector and two polishing lines | – | 595 |

At full load with one line, the total resistance and therefore the hydraulic state stay exactly the same. In the other cases the resistance falls, which the level controlled valves to the deaerators compensate completely. This was confirmed in the model, in which the condensate flow returned to its previous value within 5 min. The openings with two lines were determined without the common valves, whose share in the resistance makes them slightly larger.

**Table 4.3.1.2**: Opening of the level controlled valves to the deaerators

| State | Current | One polishing line | Two polishing lines |
|---|---|---|---|
| Full load, 914 kg/s | 88 % | 88 % | 80 % |
| 50 % load, 447 kg/s | 43 % | 39 % | 38 % |

#### 4.3.2 Removal and Load

The removal of a line depends on its flow, so that a line removes less when the full condensate flow passes it than when two lines share the flow or the load is reduced. This is modelled like the efficiency of a heat exchanger with a number of transfer units.

```
eta    = (1 - exp(-NTU * 914 kg/s / Q_line)) * f_load
NTU    = 3.5 for ions, 3.0 for fission, 0 for gas and activation
f_load = 1 up to a load of 85 %, then falling linearly to 0 at 100 %
```

**Figure 4.3.2.1**: Removal efficiency of a polishing line

**Table 4.3.2.1**: Efficiency of a line that is loaded by less than 85 %

| Flow of the line | `ions` | `fission` | Situation |
|---|---|---|---|
| 914 kg/s | 97.0 % | 95.0 % | One line at full load |
| 457 kg/s | 99.9 % | 99.8 % | Two lines at full load or one line at 50 % load |
| 229 kg/s | 100.0 % | 100.0 % | Two lines at 50 % load |

The efficiency is set as a fraction with the target 0 in the inlet valve of the line, which has no mass. It must not act in the mass element, because the necessary virtual flow of about 29 500 kg/s would also clean the whole content of 20 t within less than a second. With the fraction in the inlet valve, the content is exchanged by the passing condensate instead, so that an exhausted line shows itself at its outlet with the delay of its mass.

The gas is not removed, because the dissolved oxygen and nitrogen that it mainly represents pass an ion exchanger. `activation` passes as well, because it decays on its own.

The load is an integrator in the class of the line. Its input is the amount that the fraction has actually removed in the last cycle, which the material layer returns as the exchange rate, so that no second balance has to be calculated.

```
d(load)/dt = (removed ions + 0.3 * removed fission) / 2.7e5 µS/cm·kg
```

**Figure 4.3.2.2**: Load of a polishing line, where 1.0 is the exhausted line

**Table 4.3.2.2**: Time until one line in service reaches a load of 85 %

| Situation | Removed at full load | Time at full load | Removed at 50 % load | Time at 50 % load |
|---|---|---|---|---|
| Normal operation | 44.5 µS/cm·kg/s | 1.4 h | 24.3 µS/cm·kg/s | 2.6 h |
| Condenser leak of 1 kg/s | 336 µS/cm·kg/s | 11 min | 324 µS/cm·kg/s | 12 min |
| Condenser leak of 5 kg/s | 1500 µS/cm·kg/s | 2.5 min | 1500 µS/cm·kg/s (estimated) | 2.5 min |
| Fuel damage with a burst | up to 2900 units·kg/s of `fission` | 6 min | up to 1500 units·kg/s of `fission` | 15 min |

A reduced load does not help against a leak, because the amount of salt that enters depends only on the leak. With a leak of 1 kg/s, the operator can keep up by alternating the lines, since a regeneration takes less time than the exhaustion of the other line. A leak of 5 kg/s exhausts both lines within 5 min even if they share the flow, so that the polishing only gives the operator the time to stop the leak or to shut down.

#### 4.3.3 Regeneration

The regeneration is calculated programmatically, as section 1.3 explains. The class of the line runs a state machine, which neither changes a concentration nor needs a flow. The content of the 20 t mass element keeps its concentrations while the line is closed, so that only its `activation` decays.

**Table 4.3.3.1**: States of a polishing line

| State | Condition | Effect |
|---|---|---|
| In service | Both valves open | The line removes material according to its efficiency, the load rises |
| Isolated | At least one valve closed | Nothing happens |
| Regenerating | Started by the operator while both valves are closed | Six steps of 8 to 12 s replace the spent resin by fresh resin, which ends with the rinsing. The load and the activity of the resin are set to 0 as soon as the spent resin has been flushed out, which is the case 20 s after the start |
| Ready | Follows automatically after the valves of the regeneration have closed, 60 s after the start | The line is closed and can be put into service |

The regeneration was shortened to 60 s, so that the operator does not have to wait for it, while it still shows its steps on the mnemonic. The valves of the line are interlocked during the regeneration, so that they are kept closed until the line is ready. Both lines must not be regenerated at the same time, because the plant has only one regeneration station.

#### 4.3.4 Operation

One line carries the full condensate flow in normal operation, while the other line is ready or is being regenerated. Two lines in parallel are used if the hotwell shows a leak or after a fuel damage. The bypass is closed in normal operation. It is needed for the startup and whenever both lines are out of service, because the condensate path would otherwise be interrupted.

The polishing has no automatic protection that opens the bypass. If the operator closes both lines without opening the bypass, the booster pumps lose their suction, which the existing alarms of the pumps report.

### 4.4 Deaerators

A class for both deaerators knows the two deaerator reservoirs and their vent valves, so that it can remove the gas with the vent flow. The virtual flow with the target 0 is 167 kg/s per kg/s of vent flow.

**Table 4.4.1**: Gas removal of one deaerator

| State | Vent flow | Virtual flow | Removal |
|---|---|---|---|
| Full load, vent open | 15.2 kg/s | 2540 kg/s | 80 % |
| 50 % load, vent open | 8.3 kg/s | 1390 kg/s | 82 % |
| Vent closed or no steam | 0 | 0 | 0 % |

The sink is proportional to the actual vent flow, so that a partly opened vent removes less and a forgotten vent removes nothing. The vent flow itself is led to the hotwell, where the ejectors remove half of its gas. With closed vents, the feedwater reaches 0.087 µS/cm at full load and 0.116 µS/cm at 50 % load. The error is more severe at 50 % load, because the same air in-leakage meets only half of the condensate.

### 4.5 Pumps

Every pump releases corrosion products into its water mass, which approaches a target concentration of 5 µS/cm instead of growing without limit. The virtual flow grows with the pumped flow, the temperature of the water and the dissolved gas, because hot and oxygen-rich water corrodes faster. The gas factor only acts above 0.01 µS/cm, which is four times the normal gas of the feedwater at full load and twice the normal value at 50 % load, so that it couples a forgotten deaerator vent to the drum conductivity. The condensate in front of the deaerators contains more gas than this, which is the reason why the cold condensate pumps corrode slightly faster at 50 % load.

```
F_pump = 1.0e-4 * Q_pump * f_T * f_gas
f_T    = 1 + max(T - 60 °C, 0) / 100 K, at most 5
f_gas  = 1 + max(gas / 0.01 µS/cm - 1, 0)
```

**Figure 4.5.1**: Virtual flow of the corrosion of a pump with the target 5 µS/cm

**Table 4.5.1**: Corrosion of the pumps in normal operation

| Pump | Virtual flow at full load | Virtual flow at 50 % load | `ions` of all running pumps at full load |
|---|---|---|---|
| Main circulation pump | 0.59 kg/s each, 270 °C | 0.60 kg/s each, 276 °C | 16.8 µS/cm·kg/s |
| Feed pump | 0.064 kg/s each, 166 °C | 0.055 kg/s each, 143 °C | 1.3 µS/cm·kg/s |
| Hotwell pump and booster pump | 0.076 kg/s each | 0.147 kg/s each | 1.5 µS/cm·kg/s |

The main circulation pumps are therefore the main source of the drum conductivity at every load, and the reactor circuit slowly approaches more than 4 µS/cm if its treatment stays out of service. A stopped pump has no flow and therefore releases nothing.

### 4.6 Steam Drums

The steam drums separate the materials by their volatility, because a material leaves with the steam only in the fraction that the steam carries. The outflow fraction is set for the steam outlet of each drum, and the remaining material stays in the drum water and enriches there.

**Table 4.6.1**: Fraction of the drum water concentration that leaves with the steam

| Material | Fraction | Reason |
|---|---|---|
| `gas` | 100 % | Gases leave with the steam completely |
| `ions` | 0.1 % | Moisture of the steam |
| `activation` | 100 % | Behaves like the gaseous activation products |
| `fission` | 5 % | Volatile iodine and noble gases, a game value that lets the condensate polishing take part in the cleanup |

### 4.7 Fuel and Core

The fuel elements create the activation of the water around them, and damaged fuel releases fission products. Both act as a feed on the evaporator of the channel group to which a fuel element belongs, so that the material enters the circuit where the power is produced.

The activation of a group is proportional to the fission power of its fuel elements. All 48 groups together release 1068 units·kg/s at full power, which are 22.3 units·kg/s per group and give an activity of 0.95 in the drum water. At 50 % power, the drum reaches 0.56, because the lower steam flow also carries less `activation` out of the reactor circuit.

A damaged fuel element is a new state of the fuel, which lies between the intact element and the ruptured channel, and which only shows by the release of fission products. Its release consists of a burst of the gap inventory and of a continuous release at power.

**Table 4.7.1**: Release of a damaged fuel element

| Part | Value | Effect |
|---|---|---|
| Burst | 9.6·10⁶ units·kg, released with a time constant of 2 min, which are 100 units in the water of the reactor circuit | Up to 137 units in the drum after 4 min, because the burst first reaches only one group |
| Continuous release | 45 units·kg/s per damaged element at full power, proportional to its power | About 0.3 units in the drum per damaged element, so that several damaged elements keep the alarms active |

The trigger for the damage is still open and is listed in the open points. A ruptured channel, which occurs at a fuel temperature of 850 °C, releases its fission products in the same way, and its water reaches the bubbler pool through the existing leak path.

### 4.8 Blowdown Treatment

The treatment of the blowdown system is the existing mass element of 600 kg with its bypass valve. It removes 95 % of the `ions` and the `fission` that pass it, for which the virtual flow with the target 0 is 19 times the flow through it. It is not regenerated and has no capacity, so that it works as long as water passes it. The flow of 95.7 kg/s does not depend on the load, so that the treatment cleans the reactor circuit with a time constant of about 17.5 min at every load.

The existing alarms of the treatment, which are 65 and 140 kg/s for the flow and 40 and 60 °C for the temperature, remain the operating limits. The treatment has no special reaction if they are exceeded.

### 4.9 Other Places and Initial Values

The following places need no chemistry code, because the transport of the material layer already covers them. They are listed so that their behaviour is a known part of the concept.

**Table 4.9.1**: Places without chemistry code

| Place | Behaviour |
|---|---|
| Bubbler pool | Receives the water of a channel rupture and the steam of the drum relief valves, so that its activity rises when contaminated water or steam is led there |
| Makeup storage (cold condensate) | Receives the drains of the drums, the blowdown system, the deaerators and the hotwell and supplies the hotwell, so that drained contaminated water returns into the circuit |
| Makeup origin | Delivers clean water with the concentration 0 |
| Environment | Material that leaves the model through an open boundary disappears |
| ECCS vessels | Keep their initial concentration until they are fed |
| Preheaters and superheater | Transport and delay only |

The simulator starts with clean water everywhere except for the reactor circuit, in which the corrosion products of the standstill have accumulated.

**Table 4.9.2**: Initial concentrations of the cold start

| Place | `ions` | Other materials |
|---|---|---|
| Steam drums, channels, downcomers, main circulation pumps and blowdown system | 0.8 µS/cm | 0 |
| All other places | 0 | 0 |

## 5 Measuring Points and Alarms

The operator gets conductivity readings at the places where the mnemonic panels already have labels, and activity only as alarms. This chapter lists both with their normal values and their alarm limits. HIGH1 is the warning and HIGH2 the alarm of the existing alarm system. The levels MAX1 and MAX2 are not used, because they are connected to protective actions in the simulator and the water chemistry triggers none.

### 5.1 Conductivity

The following table assigns the readings to the places of the model and gives their normal values with one polishing line and the blowdown treatment in service.

**Table 5.1.1**: Conductivity readings and alarm limits in µS/cm

| Reading | Place in the model | Full load | 50 % load | HIGH1 | HIGH2 |
|---|---|---|---|---|---|
| Hotwell (condensate mnemonic) | Hotwell reservoir | 0.121 | 0.141 | 0.30 | 1.00 |
| Outlet of polishing line 1 and 2 (new) | Mass element of the line | 0.073 | 0.090 | 0.100 | 0.115 |
| Condensate (preheater mnemonic) | Mass behind the first preheater, which the condensate also reaches through the booster bypass | 0.074 | 0.090 | – | – |
| Deaerator 1 and 2 | Deaerator reservoirs | 0.059 | 0.061 | 0.080 | 0.100 |
| Drum 1 and 2 (loop mnemonic) | Steam drum water | 0.278 | 0.263 | 0.50 | 1.00 |
| Return (blowdown mnemonic) | Treatment element | 0.069 | 0.070 | – | – |

The HIGH2 limits of 0.1 µS/cm for the feedwater in the deaerators and of 1.0 µS/cm for the drum water are the documented limits of RBMK-1000 plants, whereas all other limits are design choices. The following reasons determined them:

- The hotwell warning of 0.30 µS/cm lies above open turbine seals, which lead to 0.18 µS/cm at full load and 0.25 µS/cm at 50 % load, and below the smallest condenser leak with 0.45 µS/cm.
- The limits of the polishing outlet lie above the normal value at 50 % load. They are higher than in the earlier proposal, whose warning of 0.08 µS/cm would have been active permanently at 50 % load, because the single ejector leaves twice as much gas in the condensate. At full load, an exhausted line raises HIGH1 at a load of 93 % and HIGH2 at 98 %.
- The gas passes the polishing, so that a gas problem raises the outlet of the polishing as well. The operator recognizes an exhausted line by the fact that the outlet rises while the hotwell stays at its normal value.

The reading of a polishing line is only valid while the line is in service, so that its alarms are suppressed in all other states.

### 5.2 Activity

The activity is evaluated at the places of the following table and only raises alarms. All limits lie above the activation at full power, so that the activation alone never raises them.

**Table 5.2.1**: Activity alarms in relative units

| Place | Place in the model | Full load | 50 % load | HIGH1 | HIGH2 | Highest value after a burst at full load |
|---|---|---|---|---|---|---|
| Drum 1 and 2 | Steam drum water | 0.95 | 0.56 | 1.5 | 3.0 | 137 |
| Blowdown treatment | Treatment element | 0.91 | 0.54 | 1.5 | 3.0 | 4.3 |
| Hotwell | Hotwell reservoir | 0.72 | 0.38 | 1.2 | 2.0 | 3.9 |
| Deaerator 1 and 2 | Deaerator reservoirs | 0.54 | 0.22 | 1.0 | 2.0 | 1.5 with polishing, 4.0 without polishing |
| Resin of polishing line 1 and 2 (new) | Integrator of the line | 0 | 0 | 5 | 50 | about 100 for an exhausted line |
| Bubbler pool | Bubbler pool reservoir | 0 | 0 | 0.1 | 1.0 | depends on the leak |
| Makeup storage | Makeup storage tank | 0 | 0 | 0.1 | 1.0 | depends on the drained water |

The activity of the resin is the removed amount of `fission` divided by the mass of 20 t of the line, so that it has the same unit as the activity of the water. Its alarm tells the operator that the line holds fission products, and it only disappears with the regeneration.

## 6 Expected Behaviour

The following values were calculated in the model with the numbers of chapter 4 and are the basis for the tuning. The efficiency of the polishing was kept constant in these calculations, so that they do not contain the exhaustion of a line.

### 6.1 Stationary States

The following tables show the conductivity at the measuring points in normal operation and for each failure. One polishing line and the treatment are in service unless stated otherwise. Values that raise HIGH1 are marked with one asterisk and values that raise HIGH2 with two.

**Table 6.1.1**: Conductivity at full load in µS/cm

| Case | Hotwell | After polishing | Deaerator | Drum |
|---|---|---|---|---|
| Normal, one line | 0.121 | 0.074 | 0.059 | 0.278 |
| Two lines | 0.121 | 0.073 | 0.058 | 0.265 |
| Polishing bypassed or exhausted | 0.123 | 0.124 ** | 0.096 * | 0.753 * |
| Deaerator vents closed, after 1 h | 0.137 | 0.088 | 0.087 * | 0.651 * |
| Open turbine seals | 0.181 | 0.137 ** | 0.071 | 0.35 |
| Leak of 1 kg/s, one line | 0.450 * | 0.084 | 0.066 | 0.372 |
| Leak of 5 kg/s, one line | 1.763 ** | 0.123 ** | 0.095 * | 0.743 * |
| Leak of 5 kg/s, two lines | 1.762 ** | 0.074 | 0.059 | 0.279 |
| Treatment out of service, after 2 h | 0.122 | 0.074 | 0.060 | 1.586 ** |

**Table 6.1.2**: Conductivity at 50 % load in µS/cm

| Case | Hotwell | After polishing | Deaerator | Drum |
|---|---|---|---|---|
| Normal, one line | 0.141 | 0.090 | 0.061 | 0.263 |
| Polishing bypassed or exhausted | 0.144 | 0.148 ** | 0.102 ** | 0.520 * |
| Deaerator vents closed, after 1 h | 0.169 | 0.117 ** | 0.116 ** | 1.027 ** |
| Open turbine seals | 0.255 | 0.209 ** | 0.081 * | 0.478 |
| Leak of 1 kg/s, one line | 0.812 * | 0.090 | 0.061 | 0.267 |

### 6.2 Time Behaviour

The following table lists the times that the operator will experience.

**Table 6.2.1**: Time behaviour

| Event | Full load | 50 % load |
|---|---|---|
| Treatment out of service, drum at HIGH1 | after 18 min | after 20 min |
| Treatment out of service, drum at HIGH2 | after 62 min | after about 70 min (estimated) |
| Polishing bypassed, drum at HIGH1 | after 13 min | after 46 min |
| Deaerator vents closed, deaerators at HIGH1 | after 10 min | after 6 min, followed by HIGH2 after 18 min |
| Deaerator vents closed, drum at HIGH1 | after 24 min | after 18 min, followed by HIGH2 after 55 min |
| Leak of 1 kg/s, hotwell at HIGH1 | after less than 1 min | after less than 1 min |
| Polishing line exhausted in normal operation | 85 % after 1.4 h, HIGH1 after 1.6 h | 85 % after 2.6 h |
| Scram | Activity at 40 % after 2 min, 14 % after 5 min and 3 % after 10 min | same relation |

The following table lists how long the activity alarms remain after a fuel damage with one burst. Without the polishing, the cleanup takes longer and the contaminated condensate also reaches the feedwater, so that the deaerators raise their alarms as well.

**Table 6.2.2**: Duration of the activity alarms after a burst

| Place and alarm | Full load, two lines | Full load, polishing bypassed | 50 % load, two lines |
|---|---|---|---|
| Drum, HIGH2 | 52 min | 74 min | 63 min |
| Drum, HIGH1 | 67 min | about 90 min | 77 min |
| Hotwell, HIGH2 | 18 min | 27 min | 19 min |
| Hotwell, HIGH1 | 30 min | 45 min | 29 min |
| Deaerators, HIGH2 | not reached | 25 min | not reached |
| Deaerators, HIGH1 | 16 min | 47 min | 12 min |

The burst brings a single line to a load of 85 % after 6 min at full load. Two lines share the load, but they are exhausted within less than 1 h, so that the cleanup needs regenerations in between. If the reactor is shut down, no steam carries fission products to the hotwell, so that only the treatment cleans the reactor circuit. The drum then stays above HIGH2 for about 60 min and above HIGH1 for about 75 min, which is an estimate from the time constant of the treatment.

### 6.3 Standstill and Startup

The simulator starts in a cold standstill, in which the blowdown system cools the reactor while its flow of 417 kg/s bypasses the treatment. The reactor circuit contains 0.8 µS/cm of `ions`, so that the drums show 0.86 µS/cm and the HIGH1 alarm of the drum conductivity is active from the beginning. This state is accepted, because nothing removes the corrosion products as long as the treatment is bypassed.

The enrichment at standstill is very small, since only one cold blowdown pump is running, which adds less than 0.01 µS/cm per hour. It becomes noticeable as soon as the main circulation pumps run. Six of them add about 0.2 µS/cm per hour in cold water and about 0.55 µS/cm per hour at 270 °C, so that the drum exceeds its HIGH2 limit of 1.0 µS/cm during the heat-up if the operator forgets the treatment.

The operator puts the treatment into service at some point of the startup by closing its bypass and opening the path through the regenerator to the drums, after which the blowdown flow falls from 417 to 98 kg/s. The conductivity then has to improve visibly, as the following table shows for the cold circuit.

**Table 6.3.1**: Drum conductivity after the treatment was put into service at standstill

| Time | Drum conductivity |
|---|---|
| 0 min | 0.86 µS/cm |
| 5 min | 0.74 µS/cm |
| 10 min | 0.58 µS/cm |
| 14 min | 0.48 µS/cm, the HIGH1 alarm disappears |
| 20 min | 0.37 µS/cm |
| 30 min | 0.24 µS/cm |

The hotwell and the deaerators start with clean water and stay clean until the vacuum is drawn and the turbine gets steam. The condensate polishing is not needed before the condensate flows to the deaerators. The simulator therefore starts with the bypass of the polishing open and with both lines isolated, where line 1 has a load of 12 % and line 2 a load of 57 %, so that the operator should regenerate line 2 before it is put into service.

## 7 Missing Paths of the Plant

The transport of the materials can only work along flows that exist in the plant. This chapter describes the paths that the concept needs after a fuel damage. The circulation of the condensate exists, while the paths of section 7.2 are not offered by the hydraulic layout yet, and the author decides on them separately.

### 7.1 Circulation of the Condensate

The condensate can be circulated through the polishing without feeding the deaerators, because a valve leads the clean condensate from the outlet of the lines into the makeup storage. The following table lists this path together with the other paths around the hotwell.

**Table 7.1.1**: Existing paths of the condensate around the hotwell

| Path | Branch | Consequence |
|---|---|---|
| Minimum flow valve to the hotwell | Behind the hotwell pumps | Circulates the water of the hotwell without cleaning it |
| Hotwell drain valve to the makeup storage | Behind the hotwell pumps | Leads unpolished and possibly contaminated condensate into the makeup storage |
| Storage valve of the polishing to the makeup storage | Behind the polishing lines, in front of the common outlet valve | Leads clean condensate into the makeup storage |
| Hotwell fill valve from the makeup storage | Behind the makeup pumps | Leads the water of the makeup storage into the hotwell |

One hotwell pump circulates about 600 kg/s in this way, for which the storage valve has a resistance of 750 Pa·s/kg. The common outlet valve is closed and the level control of the hotwell operates the fill valve, so that it returns the same flow from the makeup storage. The water of the hotwell and of the makeup storage is therefore cleaned independently of the reactor. The flow was between 580 and 626 kg/s in the model, depending on the path through the main ejectors.

### 7.2 Purification of the Cold Condensate and the Bubbler Pool

Contaminated water collects in the makeup storage with its 620 t and, after a channel rupture, in the bubbler pool with its 300 t. Neither of them has a purification of its own. The makeup storage can only be cleaned by leading its water through the circuit, and the only way for the water of the bubbler pool leads through the emergency core cooling into the reactor circuit and from there through a drain into the makeup storage. Two extensions are possible:

1. The makeup storage gets a separate purification plant. With a flow of 200 kg/s, which is the design flow of one makeup pump, and an efficiency of 95 %, it would clean the storage with a time constant of 54 min.
2. A pump from the bubbler pool to the makeup storage allows the operator to move the water back and forth, so that the contaminated water of the pool can be cleaned in the storage or, with the return path of section 7.1, in the condensate polishing.

The concept already covers both extensions, because the materials follow every new flow without additional code. A separate purification plant would use the same function as the blowdown treatment.

## 8 Comparison with RXMODEL

RXMODEL, the simulator of Simgenics from the 1990s, is the model of this project, and its water chemistry was analysed in detail. This chapter compares the concept with it, because RXMODEL reaches a convincing operator experience with very few equations, while it has several deficits that the concept avoids.

### 8.1 Where the Simulator Becomes More Detailed

The concept transports every material with every flow of the network and keeps the material balance, whereas RXMODEL holds only three inventories in the drum, the hotwell and the polishers and lets most flows, including the steam, the drains and the emergency feed, carry nothing. The following table compares the most important points.

**Table 8.1.1**: Comparison of the models

| Subject | RXMODEL | This concept |
|---|---|---|
| Transport | Three inventories, most flows carry nothing, no conservation | All flows of the water-steam circuit, about 180 mass elements, conservation through the network |
| Unit of the conductivity | Dimensionless, displayed in % | µS/cm with the documented RBMK limits |
| Condensate polishing | 10 % of the condensate, two-point control around a tenth of the exhaustion | Full flow between the pump stages in two parallel lines, efficiency by flow, exhaustion by the removed amount |
| Regeneration | 475 s, one button, no rinsing | Also programmatic, two lines that are isolated, regenerated in 10 min and rinsed in 3 min with interlocked valves |
| Reactor water cleanup | None | Treatment of the blowdown system as the only sink of the circuit corrosion |
| Deaerator | Heating steam reduces an oxygen term | Vent flow removes the gas, which drives the corrosion of the pumps |
| Volatility at the drum | None | Fraction per material at the steam outlet |
| Corrosion | One source proportional to circulation and temperature | Every pump and the turbine, approaching a target |
| Activity in operation | None, the steam carries no activity | Activation of the water with a half-life, the turbine and the feedwater are active |
| Fission products | Inventory in the drum, removed by the polishers, counted into the conductivity | Transported everywhere, removed by both purification plants, separate from the conductivity |
| Startup | No initial contamination | Corrosion products of the standstill, which the treatment removes during the startup |

### 8.2 Where RXMODEL Is Still Better

Several aspects of RXMODEL remain better than this concept, although their implementation is simple. They are listed here, because some of them may be worth taking over later.

1. RXMODEL has a path for gaseous releases with a containment activity, a HEPA filter that is loaded and can be replaced or bypassed, and a stack activity with alarms, which the deaerator vent, the drum relief and the containment exhaust feed. The concept lets material that leaves through the environment origin simply disappear and has no release to the outside.
2. The fuel damage of RXMODEL grows in two stages per zone with a temperature threshold that decreases with overpower, so that the fission source rises gradually before a channel ruptures. The simulator only knows the rupture at 850 °C, and the trigger of the new damaged state is still open.
3. Bad water chemistry has consequences in RXMODEL, because a high drum conductivity raises the maintenance costs and the containment activity. The concept only raises alarms and has no lasting consequence such as costs, deposits or damage.
4. RXMODEL counts dropped fresh and spent fuel assemblies of the fuel handling, which raise the containment activity, and evaluates a helium term as a leak indicator.
5. RXMODEL shows the exhaustion of a polisher directly and raises an alarm at 80 %, which makes the task easy to understand. The panel of the polishing has a gauge for the load of each line, which will show it as soon as the load is calculated.
6. The condenser tube leak exists in RXMODEL as a ready malfunction with a visible level rise in the hotwell, whereas the simulator has no malfunction for it yet.
7. A flooded deaerator loads the HEPA filter in RXMODEL, which links an operating error of one system with the consequence in another system, and the concept has no comparable cross link.

The time scales of RXMODEL are also shorter, because its drum reaches the alarm 20 min after the polishers were left unused, whereas the concept needs about 1 h without the treatment. This is a deliberate choice, because the concept follows the real ratio between the purification plants and still gives a visible effect within a session.
