# ECCS Dimensioning

This document describes for which accidents the emergency core cooling system (ECCS) of the RBMK-1000 was designed, which flows and pressures the original documents state, and how the ECCS of the simulator compares to them. It ends with a proposal for new characteristics of the pumps, valves and pressure vessels, which is not implemented yet.

This document was generated with the LLM Claude Opus 5.5 from the specifications of the author and from the sources listed in section 1.2.

## 1 Summary and Basis

This section gives the answers to the main questions first and then explains where the values come from.

### 1.1 Short Answers

The following table answers the questions that led to this document. The sections in the last column contain the details.

**Table 1.1.1**: Answers to the main questions

| Question | Answer | Section |
|---|---|---|
| Which case determines the ECCS? | The rupture of the pressure header of the main circulation pumps (MCP) at full power, and not the residual heat after a normal shutdown. | 2 |
| Which flows are required? | At least 750 t/h (208 kg/s) for the damaged half and 500 t/h (139 kg/s) for the undamaged half. After one hour, 230 t/h (64 kg/s) and 100 t/h (28 kg/s) are sufficient. | 2.2 |
| Can the pumps work against full reactor pressure? | Yes. They deliver 250 t/h (69 kg/s) at 82.7 kgf/cm² and reach at most 90 kgf/cm², while the drum has 69 kgf/cm². | 3.2 |
| Are they intended to work against full pressure? | Mostly not. In the design case, the pressure has already fallen when they are needed. | 3.2 |
| Are the pumps of the simulator too large? | Yes. One pump delivers 260 kg/s at 70 bar and 989 kg/s into an unpressurized drum, whereas one original pump is rated for 69 kg/s. | 5.1 |
| Why do the relief valves discharge too much? | The manual relief valve has no characteristic of its own and uses a default value, with which it would discharge 13800 kg/s at 69 bar. One original relief valve discharges 97 kg/s. | 5.2 |
| Is reducing the flow at the same pressure a good approach? | Yes. The original does the same with flow limiters at the pump outlets. | 6.1 |

### 1.2 Sources

The values of the original are taken from training documents for the operating personnel of the Smolensk nuclear power plant, which were written between 2003 and 2005. English translations of these documents carry the name of the Chernobyl plant on their title pages, but the Russian originals clearly belong to Smolensk. The values therefore describe the state of the Smolensk units after 2000 and must not be read as proven values of Chernobyl unit 4 in 1986, although the structure of the system is the same.

**Table 1.2.1**: Sources

| Number | Document |
|---|---|
| S1 | Emergency core cooling system (УМОс САОР), 2005 |
| S2 | Accident localization system (Иваничкина, СЛА), about 2004, with the time sequence of the design accident in its section 4.2 |
| S3 | Emergency steam discharge system (Иваничкина, САСП), about 2003 |
| S4 | Planned and emergency shutdown, emergency protections (УМОс План и Авар. останов) |
| S5 | Circulation circuit, composition and operating modes (Иваничкина, КМПЦ) |
| S6 | Thermal scheme of the unit (Иваничкина and Ильин, two documents) |

Values marked with "calculated" in this document were derived from these sources or from the resistances of the simulator. They are not stated in any source.

### 1.3 Units

The original documents use kgf/cm² above ambient pressure and t/h, while the simulator uses Pa and kg/s. One kgf/cm² equals 0.98 bar, so that both can be treated as equal for the dimensioning. A flow in t/h is divided by 3.6 to get kg/s, and 1 m³/h of cold water is treated as 1 t/h. All pressures in this document are given above ambient pressure.

## 2 Design Cases of the Original

This section describes the accidents for which the ECCS was designed, the required flows and the sequence in which the subsystems start.

### 2.1 Accidents that Start the ECCS

The ECCS has the task to supply the fuel channels with water when an accident disturbs the cooling of the core (S1). The most severe case, called the maximum design basis accident, is the instantaneous rupture of the MCP pressure header, which has an outer diameter of 1040 mm, at full power. This case determines the required speed and capacity of the ECCS, because the flow through all channels of one half stops at once, regardless of whether the pumps of this half still run (S2).

**Table 2.1.1**: Cases in which the ECCS is used

| Case | Start signal | What is fed |
|---|---|---|
| Rupture of a header or pipe of the circulation circuit | Room pressure above 0.02 kgf/cm², together with a drum level below -1000 mm or a difference of less than 3 kgf/cm² between MCP pressure header and drum | Damaged half: vessels, main feedwater pumps and PSP pumps. Undamaged half: CCS pumps |
| Rupture of a downcomer or feedwater pipe in the drum room | Same room pressure, together with a drum level below -1000 mm | Same as above |
| Rupture of a main steam pipe (unit 3) | Drum pressure below 42 kgf/cm² in one half, together with all four MCPs of a half being off | All subsystems into both halves |
| Loss of the feedwater pumps, without any rupture | Manual | CCS pumps may feed the reactor as a substitute |

A trip from full power without a rupture is not among these cases. The feedwater pumps remain responsible for the drum level then, and if they fail, three emergency feedwater pumps with 250 m³/h each take over, which belong to the feedwater system and not to the ECCS (S6). For tests of the relief valves with a falling drum level, S3 prescribes the following order of water sources:

1. The emergency feedwater pumps feed condensate from the CCS into the drums.
2. The CCS pumps of the ECCS feed condensate into the ECCS headers.
3. The PSP pumps of the ECCS feed pool water into the ECCS headers.

The clean condensate is therefore preferred, and the pool water is the last resort.

### 2.2 Required Flows

The following table lists the flows that S2 states for the rupture of the pressure header. These are the most important values for the dimensioning.

**Table 2.2.1**: Required flows of the long-term cooling

| Half of the reactor | Subsystem | First hour | After 60 minutes |
|---|---|---|---|
| Damaged | PSP pumps | at least 750 t/h (208 kg/s) | 230 t/h (64 kg/s) |
| Undamaged | CCS pumps | at least 500 t/h (139 kg/s) | 100 t/h (28 kg/s) |
| Sum | | 1250 t/h (347 kg/s) | 330 t/h (92 kg/s) |

Each subsystem consists of three independent channels, and one channel has to deliver 50 % of the required flow (S1). Two of three channels are therefore sufficient, and one may fail. For the CCS pumps this fits exactly, because two pumps with 250 t/h deliver the required 500 t/h. The PSP pumps have a larger reserve, because one channel consists of two pumps and delivers 500 t/h.

These flows are much larger than the residual heat requires, because most of the water in the damaged half leaves the break as liquid. The water has to refill and cool the channels, and only a part of it evaporates.

### 2.3 Time Sequence

The sequence below applies to the rupture of the pressure header together with a loss of the auxiliary power, so that the pumps have to wait for the diesel generators. Without the power loss, all pumps start at the same time.

**Table 2.3.1**: Sequence of the maximum design basis accident according to S2

| Time | Event |
|---|---|
| 0 s | The break discharges about 46 t/s. |
| 1.5 to 2 s | The accident signal is generated. |
| 2 to 2.5 s | The pressure vessels and the main feedwater pumps begin to feed the damaged half. |
| 4.5 s | Their flow reaches the required value. |
| 14 s | All water of the damaged half has left the circuit. From now on steam leaves the break and the drum pressure of this half falls rapidly, while the pressure of the undamaged half falls slowly. |
| 25 s | The CCS pumps start. They deliver at least 500 t/h within one minute and ensure the cooling after the drum pressure has fallen to 38 kgf/cm². |
| 30 s | The sprinkler pumps start to cool the pool. |
| 35 s | The PSP pumps start and deliver at least 750 t/h into the damaged half. |
| 90 to 120 s | The vessels are used up and their valves close. |
| 30 min | The drum level of the undamaged half is back to normal. |
| 60 min | The flows may be reduced to the values in table 2.2.1. |
| 10 h | Both halves are nearly at ambient pressure, after a total of 954 t has been discharged into the pool. |

## 3 Subsystems of the Original

This section describes the purpose and the data of each subsystem. The abbreviations PSP (pressure suppression pool) and CCS (cold condensate storage) are those of the simulator, because the original uses different names for the pumps.

### 3.1 Headers

Each half of the reactor has three ECCS headers. Every header is connected to each distribution group header with a pipe of 76 x 4.5 mm, which has a check valve and, on unit 3, an insert of 24.5 mm that evens out the flows (S1, S5). The water therefore enters behind the MCPs and behind the check valves of the distribution group headers, so that it cannot flow back to a broken pressure header and has to pass the channels.

**Table 3.1.1**: Assignment of the sources to the three headers

| Header | Fast subsystem | PSP pumps | CCS pump |
|---|---|---|---|
| 1 | Vessel group 1 | 11 and 12 | 1 |
| 2 | Vessel group 2 | 21 and 22 | 2 |
| 3 | Main feedwater pumps | 31 and 32 | 3 |

Each source has one selection valve per half, so that every channel can feed either half. These valves decide which half is treated as the damaged one.

### 3.2 PSP and CCS Pumps

The PSP pumps circulate the pool water through the damaged half. The water leaves through the break, returns to the pool and is cooled to at most 40 °C by one heat exchanger per channel, which has 843 m² and lies on the suction side of the pumps. The CCS pumps feed clean condensate from the storage into the undamaged half. Both subsystems use the same pump type PEA-250-75.

**Table 3.2.1**: Data of the pump PEA-250-75 according to S1

| Parameter | Value |
|---|---|
| Number | 6 PSP pumps (two per channel), 3 CCS pumps |
| Flow | 250 m³/h (about 69 kg/s) |
| Head | 830 m |
| Outlet pressure at this flow | 82.7 kgf/cm² |
| Highest outlet pressure | 90 kgf/cm² |
| Power | 686 kW |

With these values the pumps can feed against the drum pressure of 69 kgf/cm² in normal operation. The margin is small, however, as long as the MCPs run, because the pressure header then has about 84 kgf/cm² (S6), so that the pumps work between their rated point and their highest pressure and deliver less than their rated flow.

The design case does not need this capability. The damaged half has lost its pressure when the PSP pumps start, and the sources describe the CCS pumps as the guaranteed cooling after the pressure has fallen to 38 kgf/cm². The high pressure is useful for the cases without a large break, such as the loss of the feedwater pumps.

Flow limiters are installed at the outlets of the pumps. The sources name no values for them, but such limiters prevent a pump from delivering far more than its rated flow when the counter pressure is missing.

### 3.3 Pressure Vessels

The vessels bridge the time until the diesel generators and pumps run. They feed only the damaged half, unless a main steam pipe has ruptured.

**Table 3.3.1**: Data of the pressure vessels according to S1

| Parameter | Value |
|---|---|
| Number | 2 groups with 6 vessels each |
| Volume of one vessel | 25.3 m³ |
| Water in one vessel | 12.9 m³, of which 12.0 m³ are usable |
| Usable water | 72 m³ per group, 144 m³ in total (calculated) |
| Air pressure | 100 kgf/cm² |
| Discharge time | 90 to 120 s |
| Average flow | 600 to 800 kg/s per group (calculated) |
| Pressure after the discharge | 39 to 51 kgf/cm², depending on how fast the air expands (calculated) |
| Refill pumps | 6.3 m³/h at 160 kgf/cm² |

The valves close at a low water level, and each vessel has a float valve as a second protection, because the air must not enter the reactor.

### 3.4 Feedwater Supply of Header 3

The third channel of the fast subsystem has no vessel. Instead, the main feedwater pumps are switched from the drums to the third ECCS header, where the switching begins 1.2 s after the accident signal. The unit has five of these pumps with 1650 m³/h each, and the flow instrument of this connection is specified with 3600 t/h (1000 kg/s).

### 3.5 Relief Valves and Pool

Eight main relief valves with 350 t/h (97 kg/s) each discharge steam from the main steam pipes into the pool. There is no relief valve to the environment. All eight valves together discharge 2800 t/h (778 kg/s), which is about half of the steam production of 5500 t/h (1528 kg/s) at full power.

**Table 3.5.1**: Groups of the main relief valves according to S3

| Group | Number of valves | Flow (calculated) | Opens at | Closes at |
|---|---|---|---|---|
| 1 | 2 | 194 kg/s | 75 kgf/cm² | 72 kgf/cm² |
| 2 | 4 | 389 kg/s | 76 kgf/cm² | 73 kgf/cm² |
| 3 | 2 | 194 kg/s | 77 kgf/cm² | 74 kgf/cm² |

The operator can open each valve individually with a key. Two valves that remain open after a trip from full power reduce the drum pressure to 42 kgf/cm² within 25 minutes, and from a power of 6 % the pressure falls with 3.5 kgf/cm² per minute (S3).

The pool of unit 3 contains 3370 m³ of water. For the tests of the relief valves, 2000 m³ of condensate have to be available in the CCS (S3), which is the only value for the CCS in the sources.

### 3.6 Cooldown without a Rupture

Reducing the pressure to lower the temperature is the regular procedure. The steam is discharged in a controlled way while the drum level is kept, with a limit of 10 °C/h for a normal cooldown and 30 °C/h for an emergency cooldown (S4). The steam first goes to the turbine condensers and, when their vacuum is lost, to the auxiliary condensers with 100 t/h per valve. The pool is the last option.

Below about 180 °C and 10 kgf/cm², the discharge of steam is no longer effective, because the steam flow becomes too small. From then on, the blowdown and cooldown system pumps up to 500 m³/h from the drums of each half through a cooler and back. Below 100 °C, when the MCPs are off, this water is returned through the ECCS headers, because it cools the channels better on this way.

## 4 Residual Heat

The residual heat is the second reference for the dimensioning, because it determines how much water is needed when there is no break. It is not stated in the sources and was calculated with the Way-Wigner formula for 3200 MW after a long operation. This simple formula gives values that are up to about a third too low in the first minutes, so that the table shows the order of magnitude only.

**Table 4.1**: Residual heat and the feed flow that has to evaporate at 70 bar (calculated)

| Time after shutdown | Residual heat | Feed flow from 20 °C |
|---|---|---|
| 1 s | 193 MW | 72 kg/s |
| 1 min | 81 MW | 30 kg/s |
| 10 min | 49 MW | 18 kg/s |
| 1 h | 32 MW | 12 kg/s |
| 1 day | 14 MW | 5 kg/s |

A power of 200 MW therefore represents only the first seconds after the shutdown. It is a suitable load for a test with a large margin, but it is four to six times the residual heat that remains after ten minutes to one hour. The simulator does not model the residual heat so far, because only the constant idle heat of 5.6 MW remains after a shutdown.

The test with 200 MW and two steam flows of 23 kg/s each does not balance completely. With the water properties of the simulator, which are 4200 J/(kg K) and an evaporation heat of 2.1 MJ/kg, 46 kg/s carry away about 148 MW if they are fed with 20 °C and leave at 285 °C. The full 200 MW would require about 62 kg/s. The missing 50 MW are either still heating up the water and the core, or they leave through another path such as the blowdown system or the drum drain.

## 5 Comparison with the Simulator

This section evaluates the present ECCS of ThermalLayout. All elements of the simulator are linear, so that the flow of a path is the pressure difference divided by the sum of its resistances.

### 5.1 Flows of the Pumps

The PSP and CCS pumps are defined with a head of 95 bar at zero flow and 65 bar at 350 kg/s. This gives an internal resistance of 8571 Pa s/kg, to which the valves and the feed line only add about 1030 Pa s/kg. A run of the simulator with one CCS pump and a cold, unpressurized drum confirmed this calculation with 987 kg/s.

**Table 5.1.1**: Present flow of the pumps in the simulator compared to the original (calculated)

| Drum pressure | One pump | All six pumps |
|---|---|---|
| 70 bar | 260 kg/s | 1560 kg/s |
| 38 bar | 594 kg/s | 3560 kg/s |
| 5 bar | 937 kg/s | 5620 kg/s |
| 0 bar | 989 kg/s | 5940 kg/s |
| Original, required sum of both halves | | 347 kg/s |
| Original, rated sum of all nine pumps | 69 kg/s | 625 kg/s |

The sum of all pumps of the simulator is 2.5 times the rated original sum at full pressure and more than nine times at low pressure. The increase towards low pressure is a property of the linear pump model, which has no flow limiter.

### 5.2 Valves without a Characteristic

The following valves are never dimensioned in ThermalLayout, so that they use the default resistance of 500 Pa s/kg. This is harmless for the valves in the pump paths, but not for the two valves that connect the drum with the pool.

**Table 5.2.1**: Valves with the default resistance

| Valve | Flow at 69 bar, fully open | Assessment |
|---|---|---|
| ECCS1/2#PRValve (manual relief valve) | 13800 kg/s | About 140 times one original relief valve. A flow of 23 kg/s needs an opening of only 0.2 %. |
| ECCS1/2#DrainValve (drum drain) | 13800 kg/s | Empties the drum within seconds. |
| ECCS#FeedValve, PspPumpValve, CcsPumpValve, PvFillValve | | Small compared to the pumps, so that no change is needed. |

The automatic relief valves PRV1/2#ToPool have a resistance of their own and discharge 300 kg/s each at 74 bar. Their sum of 600 kg/s is close to the original groups 1 and 2 with 583 kg/s, but they open in a single step, whereas the original begins with 194 kg/s. The linear model suits these valves well, because the flow of a relief valve really is approximately proportional to the steam pressure.

### 5.3 Structure

The following table compares the assumptions behind the simulator with the original.

**Table 5.3.1**: Agreement and differences

| Element of the simulator | Original | Result |
|---|---|---|
| Three headers per half that end behind the MCPs | Same | Matches |
| PSP pumps for the damaged half with a cooler before the pump | Same, with two pumps per channel | Matches. One simulator pump represents two original pumps. |
| CCS pumps for the undamaged half | Same | Matches |
| Each pump can feed both halves with its own valve | Same | Matches |
| Vessels on headers 1 and 2, feed pump 3 on header 3 | Same assignment | Matches. Feed pump 3 represents the third channel of the fast subsystem. |
| Leakage of a channel flows into the pool | Same | Matches |
| Sprinkler pumps cool the pool | Same | Matches |
| Vessels hold the drum level after a trip from full power | Vessels only bridge the first 90 to 120 s of a rupture | Different purpose. The feedwater and emergency feedwater pumps hold the level in the original. |
| ECCS valves follow the drum level with a two-point controller | Valves open on the accident signal and stay open, and the operator reduces the flow later | Simplification |
| Drum drain with a cooler | Does not exist. The cooling without a rupture uses the blowdown and cooldown system. | Addition of the simulator |
| PRV1/2#ToEnvironment | Does not exist. All relief valves lead to the pool. | Addition of the simulator |
| Pressure reduction to lower the temperature | Regular procedure, with 10 °C/h or 30 °C/h | Matches |

The drum drain of ThermalLayout leads through its cooler into the pool and not into the CCS. If it is meant to return the water to the CCS, the connection has to be changed. The present connection is closer to the original, because the water then follows the same way as the leakage of a rupture: it reaches the pool and returns through the PSP pumps.

### 5.4 Scale of the Water Inventories

The simulator uses the full power and the full steam flow of the original but smaller vessels, so that processes take less time. The water inventories therefore have to be compared as a ratio.

**Table 5.4.1**: Water inventories

| Inventory | Original | Simulator | Ratio |
|---|---|---|---|
| Surface of the drums per half | about 160 m² (calculated) | 20 m² | 1/8 |
| Usable vessel water per group | 72 t | about 11 t between 90 and 32 bar | 1/7 |
| Pool | 3370 t | 300 t | 1/11 |
| CCS | 2000 t | 708 t | 1/3 |

The two vessels of 25 m³ therefore already have the right size in relation to the drums, although they look too small at first. Their 11 t raise the level of one drum by about 55 cm, but only if the drum pressure has fallen. Against 70 bar, a vessel filled to 90 bar delivers only about 2 t until the pressures are equal, which is 10 cm of drum level. The same limit exists in the original, because the vessels start at 100 kgf/cm². The pool is small for its load, because 200 MW heat it up by about 10 °C per minute, compared to less than 1 °C per minute in the original.

## 6 Proposal

This section proposes rounded values. The aim is that two of three channels deliver the required flows of table 2.2.1 at the pressure at which they are needed, and that all pumps together can still cover the 200 MW test at full pressure.

### 6.1 Pumps

Keeping the pressures and reducing the flow is the right approach. The linear model has no separate flow limiter, but a lower design flow raises the internal resistance and has the same effect. The same characteristic suits both subsystems, as in the original:

`initCharacteristic(95e5, 65e5, 40)` for eccsPspPump and eccsCcsPump

**Table 6.1.1**: Flow with the proposed characteristic (calculated)

| Drum pressure | One pump | Two pumps | Three pumps | Required |
|---|---|---|---|---|
| 70 bar | 33 kg/s | 66 kg/s | 99 kg/s | 62 to 74 kg/s for 200 MW |
| 38 bar | 75 kg/s | 150 kg/s | 225 kg/s | 139 kg/s (undamaged half) |
| 5 bar | 118 kg/s | 237 kg/s | 355 kg/s | 208 kg/s (damaged half) |
| 0 bar | 125 kg/s | 250 kg/s | 375 kg/s | |

The original ratio between both halves results by itself, because the damaged half has the lower counter pressure. One pump delivers less than its original at full pressure and more at low pressure, since a linear characteristic cannot be as steep as a pump with a flow limiter. This supports the intended way of operation, because a pressure reduction from 70 to 38 bar more than doubles the feed flow.

With 33 kg/s, the level of one drum rises by 10 cm per minute, compared to 78 cm per minute at present, so that the two-point controllers with their hysteresis of 16 cm switch much less often. If the PSP pumps shall have the larger reserve of the original, their design flow can be set to 60 kg/s.

Both values assume that the MCPs are off. While they run, the pressure behind them is higher than the drum pressure and the flow decreases accordingly, which is also the case in the original.

### 6.2 Relief Valves and Drum Drain

The following values turn the manual relief valve into one original relief valve per half and adjust the drum drain to the flow of the cooldown system.

**Table 6.2.1**: Proposed resistances of the valves at the drum

| Valve | Present | Proposed | Flow at 70 bar |
|---|---|---|---|
| ECCS1/2#PRValve | 500 (default) | 70000 | 100 kg/s |
| ECCS1/2#DrainValve | 500 (default) | 50000 | 140 kg/s |
| PRV1/2#ToPool | 24667 | unchanged, or 75000 for a first stage | 284 or 93 kg/s |
| PRV1/2#ToEnvironment | 19750 | unchanged, or 25000 as the second stage | 354 or 280 kg/s |

Both manual relief valves together then carry the 200 MW at 70 bar with an opening of about one third. Fully open, they still discharge 14 kg/s each at 10 bar, so that the residual heat after one hour leads to an equilibrium at about 4 bar. The drum drain only has to take over below this pressure, which resembles the original change from steam discharge to the cooldown system.

The staged variant of the automatic valves reproduces the three groups better, because only 190 kg/s instead of 600 kg/s are discharged in the first step. It requires that the second stage opens at about 76 to 77 bar instead of 78 bar, and that it leads into the pool if the original is to be followed.

### 6.3 Pressure Vessels

The volume of 25 m³ can stay, as section 5.4 shows. The following changes bring the vessels closer to the original without making the model more complex.

**Table 6.3.1**: Proposed values of the pressure vessels

| Parameter | Present | Proposed | Reason |
|---|---|---|---|
| Resistance of ECCS#PvValve | 2000 | 10000 | A vessel at 90 bar begins with about 190 kg/s into a drum at 70 bar instead of 800 kg/s, and with about 810 kg/s into a drum at 5 bar, which is close to the 600 to 800 kg/s of one original group. |
| Pressure of the empty vessel | 25 bar | 37 bar | Pressure that the original air would have if it filled the whole vessel |
| Closing pressure of the valve | 32 bar | 40 bar | The original is used up at 39 to 51 kgf/cm² |

With the present resistance, a filled vessel is used up after about 6 s in a drum at 5 bar, and after 10 s the pressures are equal in a drum at 70 bar. The higher resistance extends these times to about 20 s and one minute. The two pressures must be changed together, because the closing pressure has to stay above the pressure of the empty vessel, and the initial mass of the vessels, which is calculated from both 25 and 35 bar, has to be adapted as well. The usable water then hardly changes and is about 10 t.

Using the vessels to hold the level after a trip is a deliberate deviation from the original. It can be kept, because the simulator has no emergency feedwater pumps that would take over this task, but the vessels only contribute the 10 cm of drum level named in section 5.4 as long as the pressure stays high. The CCS pumps therefore have to hold the level after the first seconds.

### 6.4 Open Decisions

The following points have to be decided before the values are implemented:

1. The relief to the environment can be kept as a feature of the simulator or be replaced by a second stage into the pool.
2. The drum drain can lead into the pool as it does now, or into the CCS as intended at first.
3. The pool can stay small, which makes its cooling an important task, or be enlarged to come closer to the original heating rate.
4. The residual heat can be modelled as a function of time, so that the required flow falls within the first hour as in the original.
