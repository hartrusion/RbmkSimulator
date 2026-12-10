# Water Chemistry and Activity Concept

This document records the decisions on what the simulator calculates for the water chemistry and the radioactivity of the water-steam circuit, which places add, separate or remove which material, and how large these effects are. The concept is based on the material layer of PhxNetMod, which transports concentrations along all flows of the network, and on the hydraulic layout of ThermalLayout, whose flows at full load are final and form the design case. All numbers in this document were taken from the running model at full load or calculated from these values with a lumped balance of the circuit, so that they are a proposal for the first implementation and will be tuned in the running simulator.

The things that the current architecture cannot do yet, and the questions that still have to be decided, are collected in the separate document [WaterChemistryOpenPoints.md](WaterChemistryOpenPoints.md).

This document was generated with the LLM Claude Opus 5.5 from the specifications of the author.

## 1 Goals and Principles

The water chemistry shall work in the background and shall only become visible through a few measurements, so that the operator has to infer the state of the plant from limited information, as in a real plant. This chapter states the principles that follow from this goal.

### 1.1 What the Operator Sees

The operator sees conductivity readings in µS/cm at a few places of the circuit, which already exist as reading labels on the mnemonic panels. Radioactivity is not displayed as a value but only reported by warnings and alarms when a threshold is exceeded at a place, so that the operator learns about a fuel damage from alarms that spread through the plant as the contaminated water does. A trend of the drum conductivity, for example, shows the enrichment that follows from a forgotten treatment of the blowdown system, while a rising activity of the bubbler pool only becomes known through its alarm.

### 1.2 Calculation Principles

Every material is transported by the material layer with ideal mixing in all elements that have a mass, so that the delays and the dilution follow from the existing masses and flows without additional code. Sources, separations and removals act on the elements of the network through the material manipulation, the outflow limits of the reservoirs and the half-life of the material layer. The classes that own the elements, such as a pump or a new polishing line, set these parameters in each cycle from their own state, which keeps the chemistry next to the component that causes it.

A material is never removed or added by a direct change of a concentration from outside, because only the transport through the network keeps the material balance consistent with the flows that the operator controls.

## 2 Materials

Four materials are transported, two of which form the conductivity and two of which form the activity. The earlier proposal with five groups (gas, salt, corrosion, activation and fission) is reduced to four, because salt and corrosion are both non-volatile, are removed by the same ion exchangers and therefore never behave differently in the network. The radioactivity of corrosion products, which was the reason to keep them apart, is not needed, since the activation of the water by the fuel provides the activity of the plant in operation.

**Table 2.1**: Materials of the water chemistry

| Name | Represents | Unit | Half-life | Conductivity | Activity |
|---|---|---|---|---|---|
| `gas` | Dissolved gases, mainly air from the vacuum and from leaking seals | µS/cm | none | yes | no |
| `ions` | Non-volatile impurities, which are corrosion products of pumps, turbine and tubes, salt of a condenser leak and regeneration chemicals | µS/cm | none | yes | no |
| `activation` | Short-lived activation products that the fuel creates in the water around it | relative activity | 120 s | no | yes |
| `fission` | Fission products from damaged fuel | relative activity | none | no | yes |

The concentrations of `gas` and `ions` are expressed directly as the excess conductivity above pure water, so that no conversion is necessary. The activity is expressed in a relative unit, where 1.0 is the activation of the drum water at full power, because no absolute values are displayed and the thresholds can be stated in relation to the normal operation.

```
conductivity [µS/cm] = 0.055 + gas + ions
activity     [-]     = activation + fission
```

**Figure 2.1**: Evaluation of a measuring point, where 0.055 µS/cm is the conductivity of pure water at 25 °C

The half-life of 120 s for `activation` is a game value between nitrogen-16 with 7 s, which would decay completely in the condenser and never reach the feedwater, and nitrogen-13 with 10 min. It lets the feedwater carry about 60 % of the drum activity in operation, while 10 min after a scram only about 3 % of the activity remain. The fission products get no half-life, because the relevant nuclides such as iodine-131 with 8 days or caesium-137 with 30 years do not decay noticeably during a session, so that the operator has to remove them with the purification plants.

## 3 Design Case at Full Load

The hydraulic network of the simulator is complete, and its stationary full load state is the reference for the dimensioning. This chapter lists the masses and flows that the balances of the following chapters use.

### 3.1 Masses

The following table lists the water masses that determine the time constants of the chemistry. The reactor circuit consists of both steam drums, the 48 channel groups with their channel masses and evaporators, the downcomers and the main circulation pumps, which are mixed by a circulation of 11 400 kg/s within about 8 s and therefore act as one mass.

**Table 3.1.1**: Water masses at full load

| Part | Mass |
|---|---|
| Reactor circuit in total | 95.7 t |
| of which both steam drums | 36.0 t |
| of which channel masses and evaporators | 58.6 t |
| Hotwell | 39.2 t |
| Both deaerators | 75.4 t |
| Superheater primary reservoir (reheater condensate) | 14.3 t |
| Blowdown treatment | 0.6 t |
| Main ejector resistance, each of three | 0.3 t |
| Bubbler pool | 300 t |
| Makeup storage | 620 t |
| Proposed polishing line, each of two | 20 t |

### 3.2 Flows

The following table lists the flows of the stationary full load state. About 29 % of the steam returns to the deaerators as reheater condensate and as heating steam without passing the hotwell, so that this part of the water never passes the condensate polishing.

**Table 3.2.1**: Flows at full load

| Flow | Value |
|---|---|
| Steam from both drums, feedwater into both drums | 1241.7 kg/s |
| Circulation through the channels | 11 401 kg/s |
| Condensate from the hotwell through the main ejectors to the deaerators | 914.3 kg/s |
| Reheater condensate into the deaerators | 278.1 kg/s |
| Heating steam of the deaerators | 79.5 kg/s |
| Vent steam of both deaerators to the hotwell | 30.2 kg/s |
| Blowdown through the treatment, returned into the circuit | 95.7 kg/s |
| Condensate temperature behind the main ejectors | 37.2 °C |

A material that is mixed into one drum spreads through the whole circuit within about 10 minutes, which the running model confirmed with a tracer.

## 4 Places and Their Function

This chapter describes for each place of the circuit what it does with the materials. The places are ordered along the flow of the water from the condenser to the drum and back.

### 4.1 Condenser, Turbine and Hotwell

The turbine releases corrosion products and the air that leaks into the vacuum, and the main ejectors remove a part of the gas from the hotwell. The planned turbine seals with sealing steam will be represented in the hydraulic network only by steam that is led into the condenser, so that their effect on the chemistry is an additional air source when the seals are open.

**Table 4.1.1**: Sources and sinks at the condenser

| Place and element | Material | Effect at full load | Mechanism |
|---|---|---|---|
| Turbine, low pressure outlet mass | `ions` | 45 µS/cm·kg/s, proportional to the steam flow | Approach to 5 µS/cm with a virtual flow of 9.1 kg/s |
| Turbine, low pressure outlet mass | `gas` | 28 µS/cm·kg/s of normal air in-leakage, five times as much with open turbine seals | Constant source |
| Hotwell | `gas` | 50 % of the gas of the condensate removed while the main ejectors run | Sink with the virtual flow 914 kg/s, scaled by the ejector operation |
| Hotwell, condenser tube leak | `ions` | Leak flow times 300 µS/cm, for example 1 kg/s or 5 kg/s | Source during the malfunction |

The hotwell has a conductivity of 0.12 µS/cm in normal operation, which rises to 0.45 µS/cm with a leak of 1 kg/s and to 1.75 µS/cm with a leak of 5 kg/s, so that a leak is visible at the hotwell before it reaches the drum.

### 4.2 Condensate Polishing

The condensate polishing is placed between the main ejectors and the booster pumps, where the condensate mnemonic only reserves its place with a plain rectangle and a bypass valve. The details of the polishing will be shown on a mnemonic of its own, which does not exist yet. It consists of two polishing lines, of which one is normally in service and the other one is regenerated or ready, and of a bypass around both lines.

#### 4.2.1 Hydraulic Representation

Each polishing line is a class of its own that owns an inlet valve, a mass element with a flow resistance and an outlet valve, and connects them into ThermalLayout with the connect methods of the elements. Two instances of this class form the condensate polishing, and a bypass valve in parallel to both lines completes it. The mass element is a HeatVolumizedFlowResistance with 20 t, so that the line delays the condensate by about 22 s and holds a content that can be changed during the regeneration.

A line in service must not change the hydraulics of the full load state. Between the hotwell pumps and the booster pumps, the condensate currently passes only the main ejector lines with their inlet and outlet valves of 500 Pa·s/kg each and their resistance of 105 Pa·s/kg, so that the two lines in service drop 5.05 bar at 914.3 kg/s, which is an equivalent resistance of 552.5 Pa·s/kg. No separate equivalent resistance for the polishing exists, so that the polishing has to take its pressure drop from the ejector valves.

**Table 4.2.1.1**: Proposed resistances that keep the full load state (Pa·s/kg, valves fully open)

| Element | Current | Proposed |
|---|---|---|
| Ejector inlet and outlet valve, each | 500 | 150 |
| Ejector line with its resistance of 105 | 1105 | 405 |
| Two ejector lines in parallel | 552.5 | 202.5 |
| Polishing line inlet valve | – | 50 |
| Polishing line resistance (mass element) | – | 250 |
| Polishing line outlet valve | – | 50 |
| One polishing line in service | – | 350 |
| Polishing bypass valve | – | 350 |
| Total between the pump stages with one line | 552.5 | 552.5 |

The ejector outlet valves and the ejector bypass then lead into a new collector node in front of the polishing, from which the polishing lines and the polishing bypass lead to the suction of the booster pumps. With two lines in service, the resistance falls to 377.5 Pa·s/kg, which raises the condensate flow slightly, but the level controlled valves to the deaerators compensate this.

#### 4.2.2 Removal and Load

The removal of a line depends on its flow, so that a line removes less when the full condensate flow passes it than when two lines share the flow or the load is reduced. This is modelled like the efficiency of a heat exchanger with a number of transfer units, which is a game choice that allows the operator to handle a larger leak either with two lines or with a reduced load.

```
eta = (1 - exp(-NTU * Q_nominal / Q_line)) * f_load
NTU_ions = 3.5, NTU_fission = 3.0, NTU_gas = NTU_activation = 0, Q_nominal = 914 kg/s
f_load = 1 up to a load of 85 %, then falling linearly to 0 at 100 %
virtual sink flow F = Q_line * eta / (1 - eta), applied with the target 0
```

**Figure 4.2.2.1**: Removal efficiency of a polishing line

**Table 4.2.2.1**: Removal of one line for `ions`

| Flow of the line | Efficiency | Situation |
|---|---|---|
| 914 kg/s | 97.0 % | One line at full load |
| 457 kg/s | 99.9 % | Two lines at full load, or one line at half load |
| 229 kg/s | 100.0 % | Two lines at half load |

The gas is not removed, because the dissolved oxygen and nitrogen that it mainly represents pass an ion exchanger. The load of a line grows by the weighted amount that it actually removes, summed over `ions` with the weight 1.0 and `fission` with the weight 0.3, and its capacity of 6.3·10⁵ µS/cm·kg lasts 4 h at full load in normal operation. A leak of 1 kg/s exhausts a line in about 31 min, so that the operator can keep up by alternating the lines, whereas a leak of 5 kg/s exhausts a line in about 7 min and needs both lines, which leaves no line for the regeneration. A fuel damage loads the resin with fission products in addition, so that a line has to be regenerated after about 15 min during the cleanup.

The outlet conductivity of each line is the indication of an exhausted line, because the efficiency drops above 85 % of the load and the conductivity behind the line rises. The load itself is not displayed.

#### 4.2.3 Regeneration

The class of a polishing line runs the regeneration as a timed sequence, which requires both valves of the line to be closed and changes the material of the content directly through the manipulation of its mass element. The following table lists the states, whose durations are proposals.

**Table 4.2.3.1**: States of a polishing line

| State | Valves | Effect |
|---|---|---|
| In service | open | Removes `ions` and `fission`, the load grows |
| Isolated | closed | Nothing happens, the content keeps its concentrations |
| Regenerating | closed, required | 10 min, the load is set to zero at the end and the content gets 50 µS/cm `ions` of the regeneration chemicals |
| Rinsing | closed, required | 3 min, the content approaches 0 µS/cm with a time constant of 1 min |
| Ready | closed | The line can be put into service |

A line that is opened before the rinsing has finished washes its regeneration chemicals into the condensate, which raises the drum conductivity without any further code. The fission products that the resin has removed are kept as an activity of the line, which raises an alarm at the polishing and is moved into the liquid waste by the regeneration.

### 4.3 Deaerators

A class for both deaerators knows the two deaerator reservoirs and their vent valves, so that it can remove the gas with the vent flow. The deaerator removes 80 % of the gas that enters it, while the vent is fully open and passes 15.2 kg/s, which corresponds to a virtual sink flow of 2540 kg/s or 167 kg/s per kg/s of vent flow. The sink is proportional to the actual vent flow, so that a partly opened vent removes less and a forgotten vent removes nothing.

The vent flow itself is led to the hotwell, where the ejectors remove half of its gas, so that the gas does not have to be held back in the vent flow. With closed vents, the gas of the feedwater rises from 0.003 µS/cm to about 0.032 µS/cm within 20 min, so that the feedwater reaches 0.088 µS/cm, close to its limit of 0.1 µS/cm.

### 4.4 Pumps

Every pump releases corrosion products into its water mass, which approaches a target concentration of 5 µS/cm instead of growing without limit. A pump has a water mass of its own, which the material layer treats as a mass element, so that each pump class can set the manipulation of its own element. The virtual flow grows with the pumped flow, the temperature of the water and the dissolved gas, because hot and oxygen-rich water corrodes faster. The gas factor only acts above 0.01 µS/cm, which is about three times the normal gas of the feedwater, so that it couples a forgotten deaerator vent or open turbine seals to the drum conductivity.

```
F_pump = 1.0e-4 * Q_pump * f_T * f_gas
f_T    = 1 + max(T - 60 °C, 0) / 100 K, at most 5
f_gas  = 1 + max(gas / 0.01 µS/cm - 1, 0)
```

**Figure 4.4.1**: Virtual flow of the corrosion of a pump with the target 5 µS/cm

With these values, each of the six running main circulation pumps has a virtual flow of about 0.59 kg/s at 270 °C, and the four feed pumps have about 0.06 kg/s each, while the cold condensate pumps contribute little. The main circulation pumps are therefore the main source of the drum conductivity, and the reactor circuit approaches about 4.4 µS/cm if its treatment is out of service for a long time. A stopped pump has no flow and therefore releases nothing.

### 4.5 Steam Drums

The steam drums separate the materials by their volatility, because a material leaves with the steam only in the fraction that the steam carries. The fraction is set for the steam outlet of each drum, and the remaining material stays in the drum water and enriches there.

**Table 4.5.1**: Fraction of the drum water concentration that leaves with the steam

| Material | Fraction | Reason |
|---|---|---|
| `gas` | 100 % | Gases leave with the steam completely |
| `ions` | 0.1 % | Moisture of the steam |
| `activation` | 100 % | Behaves like the gaseous activation products |
| `fission` | 5 % | Volatile iodine and noble gases, a game value that lets the condensate polishing take part in the cleanup |

### 4.6 Fuel and Core

The fuel elements create the activation of the water around them, and damaged fuel releases fission products. Both act on the water mass of the evaporator group to which a fuel element belongs, so that the material enters the circuit where the power is produced.

The activation source of a group is proportional to the fission power of its fuel elements, and all groups together release 1068 activity units·kg/s at full power, which gives the activity 1.0 in the drum water. The activity follows the power with a delay of about one half-life, so that it falls quickly after a scram.

A damaged fuel element is a new state of the fuel, which lies between the intact element and the ruptured channel, and which only shows by the release of fission products. Its release consists of a burst of the gap inventory and of a continuous release at power.

**Table 4.6.1**: Proposed release of a damaged fuel element

| Part | Value | Effect |
|---|---|---|
| Burst | 100 activity units distributed in the circuit water, which are 9.6·10⁶ units·kg, released with a time constant of 2 min | Fatal alarms at the drum, the treatment and the hotwell, warnings at the deaerators |
| Continuous release | 45 units·kg/s per damaged element at full power, proportional to its power | About 0.3 activity units in the drum per damaged element, so that several damaged elements keep the alarms active |

The trigger for the damage is still open and is listed in the open points. A ruptured channel releases its fission products in the same way, and its water reaches the bubbler pool through the existing leak path.

### 4.7 Blowdown Treatment

The treatment of the blowdown system is the existing mass element of 600 kg with its bypass valve, and it removes 95 % of `ions` and `fission` that pass it, which is a virtual sink flow of 19 times the flow through it. It is not regenerated and has no capacity, so that it works as long as water passes it. With 95.7 kg/s, the treatment cleans the reactor circuit with a time constant of 17.5 min.

In the initial state of the simulator, the blowdown system cools, but its flow bypasses the treatment, so that the operator has to route it through the treatment before the corrosion products of the standstill can be removed.

### 4.8 Other Places

The following places need no own code, because the transport of the material layer already covers them. They are listed so that their behaviour is a known part of the concept.

**Table 4.8.1**: Places without own chemistry code

| Place | Behaviour |
|---|---|
| Bubbler pool | Receives the water of a channel rupture and of the drum drain, so that its activity rises when contaminated water is led there |
| Makeup storage | Receives all drains and supplies the hotwell, so that drained contaminated water returns into the circuit |
| Makeup origin | Delivers clean water with the concentration 0 |
| Environment | Material that leaves through the relief valves leaves the model |
| ECCS vessels | Keep their initial concentration until they are fed |

## 5 Measuring Points and Alarms

The operator gets conductivity readings at the places where the mnemonic panels already have labels, and activity only as alarms. This chapter lists both.

### 5.1 Conductivity Readings

The following table assigns the existing reading labels to the places of the model and gives their values in normal operation.

**Table 5.1.1**: Conductivity readings

| Reading label | Place in the model | Normal at full load | Warning | Limit |
|---|---|---|---|---|
| Hotwell conductivity (condensate mnemonic) | Hotwell reservoir | 0.12 µS/cm | 0.3 µS/cm | 1.0 µS/cm |
| Outlet of each polishing line (new) | Mass element of the line | 0.07 µS/cm | 0.08 µS/cm | 0.1 µS/cm |
| Condensate conductivity (preheater mnemonic) | Suction of the booster pumps | 0.07 µS/cm | – | – |
| Deaerator 1 and 2 conductivity | Deaerator reservoirs | 0.06 µS/cm | 0.08 µS/cm | 0.1 µS/cm |
| Drum conductivity (loop mnemonic) | Steam drum water | 0.28 µS/cm | 0.5 µS/cm | 1.0 µS/cm |
| Return conductivity (blowdown mnemonic) | Behind the treatment | 0.07 µS/cm | – | – |

The limits of 0.1 µS/cm for the feedwater and 1.0 µS/cm for the drum water are the documented limits of RBMK-1000 plants, whereas the warnings are design choices. The drum value of 0.28 µS/cm is slightly higher than the measured 0.08 to 0.23 µS/cm of real plants, so that a failure becomes visible earlier.

### 5.2 Activity Alarms

The activity is evaluated at the places of the following table and only raises warnings and alarms, whose thresholds lie above the activation at full power, so that the activation alone never raises them. The thresholds are proposals.

**Table 5.2.1**: Activity alarms

| Place | Activation at full power | Warning | Fatal alarm |
|---|---|---|---|
| Reactor circuit, steam lines and turbine | 1.0 | 1.5 | 3.0 |
| Blowdown treatment inlet | 1.0 | 1.5 | 3.0 |
| Hotwell and condensate | 0.79 | 1.2 | 2.0 |
| Polishing line resin (new) | – | load dependent | load dependent |
| Deaerators and feedwater | 0.59 | 1.0 | 2.0 |
| Bubbler pool | 0 | 0.1 | 1.0 |
| Makeup storage | 0 | 0.1 | 1.0 |

## 6 Expected Behaviour

The lumped balance of the circuit with the values of chapters 3 and 4 gives the following behaviour, which is the basis for the tuning in the running simulator.

### 6.1 Stationary States

The following table shows the conductivity at the measuring points for normal operation and for the stationary state of each failure.

**Table 6.1.1**: Stationary conductivity in µS/cm

| Case | Hotwell | After polishing | Deaerator | Drum |
|---|---|---|---|---|
| Normal, one line | 0.121 | 0.073 | 0.059 | 0.277 |
| Two lines | 0.121 | 0.072 | 0.058 | 0.263 |
| Polishing bypassed | 0.123 | 0.123 | 0.094 | 0.739 |
| Deaerator vents closed | 0.135 | 0.087 | 0.088 | 0.697 |
| Air in-leakage five times (open seals) | 0.241 | 0.193 | 0.077 | 0.497 |
| Leak 1 kg/s, one line | 0.449 | 0.083 | 0.066 | 0.369 |
| Leak 1 kg/s, two lines | 0.449 | 0.072 | 0.058 | 0.266 |
| Leak 5 kg/s, one line | 1.754 | 0.122 | 0.094 | 0.736 |
| Leak 5 kg/s, two lines | 1.752 | 0.073 | 0.059 | 0.277 |
| Leak 5 kg/s, one line, 50 % load | 3.383 | 0.091 | 0.062 | 0.280 |
| Treatment out of service | 0.125 | 0.073 | 0.060 | 4.431 |

The table does not contain the exhaustion of the resin, which shortens the time during which a line can handle a leak, as chapter 4.2.2 describes.

### 6.2 Time Behaviour

The following table lists the times that the operator will experience, all at full load unless stated otherwise.

**Table 6.2.1**: Time behaviour

| Event | Behaviour |
|---|---|
| Treatment out of service | Drum at 0.64 µS/cm after 30 min, 0.96 µS/cm after 1 h, 1.5 µS/cm after 2 h |
| Deaerator vents closed | Feedwater at 0.082 µS/cm after 10 min, drum at 0.51 µS/cm after 20 min and 0.69 µS/cm after 80 min |
| Polishing line in normal operation | Exhausted after 4 h |
| Leak 1 kg/s | One line exhausted after 31 min, regeneration takes 13 min |
| Cleanup of the circuit with the treatment from 2.0 µS/cm | Below 1.0 µS/cm after 14 min, below 0.5 µS/cm after 31 min |
| Scram | Activity at 40 % after 2 min, 14 % after 5 min and 3 % after 10 min |
| Fuel damage with a burst of 100 units, treatment and one line in service | Drum below the fatal alarm after about 47 min and below the warning after about 65 min, one polishing line exhausted after about 15 min |
| Same fuel damage with the treatment only | Drum below the fatal alarm after about 70 min and below the warning after more than 90 min |

The cleanup after a fuel damage takes about 45 to 65 min of play with both purification plants, which is close to the intended effort of half an hour to three quarters of an hour, while it takes clearly longer if one of the plants is not used. The burst size and the alarm thresholds are the parameters to shorten it.

### 6.3 Startup

The simulator starts in a cold state in which the reactor circuit contains corrosion products of the standstill, so that the operator has to put the treatment into service first. The treatment cannot clean the circuit faster than its time constant of about 17.5 min, which follows from the circuit mass and the treatment flow, and the cold circuit has more water than at full load. A cleanup in 2 to 3 minutes is therefore only possible if the initial value lies just above the limit, for example 1.2 µS/cm with a startup limit of 1.0 µS/cm, which is reached after about 3.5 min, while the further cleanup to the normal value continues during the heat-up.

## 7 Comparison with RXMODEL

RXMODEL, the simulator of Simgenics from the 1990s, is the model of this project, and its water chemistry was analysed in detail. This chapter compares the concept with it, because RXMODEL reaches a convincing operator experience with very few equations, while it has several deficits that the concept avoids.

### 7.1 Where the Simulator Becomes More Detailed

The concept transports every material with every flow of the network and keeps the material balance, whereas RXMODEL holds only three inventories in the drum, the hotwell and the polishers and lets most flows, including the steam, the drains and the emergency feed, carry nothing. The following table compares the most important points.

**Table 7.1.1**: Comparison of the models

| Subject | RXMODEL | This concept |
|---|---|---|
| Transport | Three inventories, most flows carry nothing, no conservation | All flows of the water-steam circuit, about 180 mass elements, conservation through the network |
| Unit of the conductivity | Dimensionless, displayed in % | µS/cm with the documented RBMK limits |
| Condensate polishing | 10 % of the condensate, two-point control around a tenth of the exhaustion | Full flow between the pump stages, efficiency by flow, exhaustion by the removed amount |
| Regeneration | 475 s, one button, no rinsing | Isolated sequence with rinsing, a forgotten rinse contaminates the condensate |
| Reactor water cleanup | None | Treatment of the blowdown system as the only sink of the circuit corrosion |
| Deaerator | Heating steam reduces an oxygen term | Vent flow removes the gas, which drives the corrosion of the pumps |
| Volatility at the drum | None | Fraction per material at the steam outlet |
| Corrosion | One source proportional to circulation and temperature | Every pump and the turbine, approaching a target |
| Activity in operation | None, the steam carries no activity | Activation of the water with a half-life, the turbine and the feedwater are active |
| Fission products | Inventory in the drum, removed by the polishers, counted into the conductivity | Transported everywhere, removed by both purification plants, separate from the conductivity |
| Startup | No initial contamination | Corrosion products of the standstill must be removed by the treatment |

### 7.2 Where RXMODEL Is Still Better

Several aspects of RXMODEL remain better than this concept, although their implementation is simple. They are listed here, because some of them may be worth taking over later.

1. RXMODEL has a path for gaseous releases with a containment activity, a HEPA filter that is loaded and can be replaced or bypassed, and a stack activity with alarms, which the deaerator vent, the drum relief and the containment exhaust feed. The concept lets material that leaves through the environment origin simply disappear and has no release to the outside.
2. The fuel damage of RXMODEL grows in two stages per zone with a temperature threshold that decreases with overpower, so that the fission source rises gradually before a channel ruptures. The simulator only knows the rupture at 850 °C, and the trigger of the new damaged state is still open.
3. Bad water chemistry has consequences in RXMODEL, because a high drum conductivity raises the maintenance costs and the containment activity. The concept only raises alarms and has no lasting consequence such as costs, deposits or damage.
4. RXMODEL counts dropped fresh and spent fuel assemblies of the fuel handling, which raise the containment activity, and evaluates a helium term as a leak indicator.
5. RXMODEL shows the exhaustion of a polisher directly and raises an alarm at 80 %, which makes the task easy to understand. The concept deliberately hides the load and only shows the outlet conductivity, which is closer to a real plant but harder to learn.
6. The condenser tube leak exists in RXMODEL as a ready malfunction with a visible level rise in the hotwell, whereas the simulator has no malfunction for it yet.
7. A flooded deaerator loads the HEPA filter in RXMODEL, which links an operating error of one system with the consequence in another system, and the concept has no comparable cross link.

The time scales of RXMODEL are also shorter, because its drum reaches the alarm 20 min after the polishers were left unused, whereas the concept needs about 1 h without the treatment. This is a deliberate choice, because the concept follows the real ratio between the purification plants and still gives a visible effect within a session.
