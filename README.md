# RBMK Simulator
Operating power plants requires a detailed understanding on how different 
systems of the plant interact with each other, how water and steam are used to 
transfer energy and the limitation of control loops. This simulator allows you 
to try to start up and operate the Chernobyl RBMK reactor, sync it to the grid 
and  experience the complexity of power plant operation.
It is heavily inspired by the 
[Simgenics rxmodel simulator](https://github.com/gdzx/chernobyl-simulator) 
from about 30 years ago but with a lot more detailed systems and a more accurate 
representation of the chernobyl plant.

![Example](docs/images/screenshot-preview6.png)

This simulation focuses on the thermo-hydraulic systems and the general 
operation of power plants. It has no accurate neutron simulation and has many 
systems simplified to allow running even on low end hardware. The general 
approach is to show the connection between various systems, not an exact replica 
of the plant itself. This is about generating steam, condensing it and doing a 
turbine warmup with sync and ramp up to full power.

**Features**

* Two steam drum separators (instead of 4)
* Simplified reactor with 5 automatic, 28 manual and 4 short control rods 
  (instead of 170).
* One turbogenerator with steam reheater
* Mnemonic displays inspired by the actual control room
* Convenient line plots to monitor measurement time series
* Accident sequence (prompt neutron excursion) possible.
* Network support for connecting additional clients to the simulation

For details on the usage and some rudimentary documentation, refer to the 
[Project Page](https://hartrusion.com/en/rbmk-simulator/) for more details. The 
manuals are updated from time to time

## Installation and Usage
This is a java application so it runs on pretty much every popular operating 
system. To download the simulator, go to 
[Latest Release](https://github.com/hartrusion/RbmkSimulator/releases/latest)
here on Github. If you have no clue about Java and use a Windows computer, 
download the **RbmkSimulator-Windows-x64.zip** file there. It contains a .exe 
file that you can just run (no installation needed). If you have a different 
operating system or a Java runtime/JDK already installed, you can download the 
**RbmkSimulator.jar** file instead which is way smaller. Releases are built with 
Java 17 so you need at least that version.

Please not that save files are **NOT** compatible with newer versions.

## Getting involved
Please make yourself familiar with the rather unusual
[Code of Conduct](./CODE_OF_CONDUCT.md) first and read the
[Contributing](./CONTRIBUTING.md) guidelines.

There is a list of **missing features** and known problems in the 
[Issue](https://github.com/hartrusion/RbmkSimulator/issues) 
section, everything that is listed here is going to be fixed and implemented.

No Z supporters wanted.

## Licencing
I decided to publish this simulator with GPLv3 so this thing is free software. 
As I've also put in lots of thoughts on how to represent the plant with the 
GUI, I do want to keep the authorship and control over it and decided to use 
this more resticted licence. You can use and redistribute this software as you 
like, there are only some limitations if you would like to modify and publish 
the software again.

To make it possible to reuse the developed technology, large parts of the code 
in other repositories are published with the more permissive MIT licence so 
you're free to reuse those parts for whatever you like without such limitations.
