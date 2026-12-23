# Konzept der Wasserchemie und der Aktivität

Dieses Dokument hält die Entscheidungen darüber fest, was der Simulator für die Wasserchemie und die Radioaktivität des Wasser-Dampf-Kreislaufs berechnet, welche Stellen der Anlage welche Besonderheit haben und welche Zahlenwerte für jede von ihnen veranschlagt werden. Das Konzept stützt sich auf die Stoffschicht von PhxNetMod, welche Konzentrationen entlang aller Ströme des Netzwerks transportiert, und auf das hydraulische Layout von ThermalLayout. Die Massen und Ströme wurden dem laufenden Modell bei Volllast, bei 50 % Last, bei einer extrem geringen Last und im Anfangszustand entnommen. Die Konzentrationen wurden in demselben Modell mit den Quellen und Entnahmen aus Kapitel 4 berechnet, sodass sie den realen Transport durch das Netzwerk bereits enthalten. Werte, die nur abgeschätzt wurden, sind als solche gekennzeichnet. Alle Quellstärken und Grenzwerte bleiben ein Vorschlag, der im laufenden Simulator abgestimmt wird.

Die Dinge, die im Simulator noch geändert werden müssen, und die Fragen, die noch entschieden werden müssen, sind in dem separaten Dokument [WaterChemistryOpenPoints.md](WaterChemistryOpenPoints.md) gesammelt.

Dieses Dokument ist eine Übersetzung von [WaterChemistryConcept.md](WaterChemistryConcept.md), welche mit dem LLM Claude Opus 5.5 erstellt wurde. Bei Abweichungen gilt das englische Original, das ebenfalls mit dem LLM Claude Opus 5.5 aus den Vorgaben des Autors erzeugt wurde.

## 1 Ziele und Grundsätze

Die Wasserchemie soll im Hintergrund arbeiten und nur durch wenige Messungen sichtbar werden, sodass der Operator den Zustand der Anlage wie in einer realen Anlage aus begrenzten Informationen erschließen muss. Dieses Kapitel nennt die Grundsätze, die aus diesem Ziel folgen.

### 1.1 Was der Operator sieht

Der Operator sieht Leitfähigkeitsanzeigen in µS/cm an einigen Stellen des Kreislaufs, die bereits als Anzeigefelder auf den Mnemonik-Tafeln vorhanden sind. Die Radioaktivität wird nicht als Wert angezeigt, sondern nur durch Alarme gemeldet, wenn an einer Stelle ein Grenzwert überschritten wird, sodass der Operator von einem Brennstoffschaden durch Alarme erfährt, die sich so durch die Anlage ausbreiten, wie es das kontaminierte Wasser tut. Ein Trend der Trommelleitfähigkeit zeigt zum Beispiel die Anreicherung, die aus einer vergessenen Reinigung des Abschlämmsystems folgt, während eine steigende Aktivität des Kondensationsbeckens erst durch dessen Alarm bekannt wird.

### 1.2 Was mit Stoffen berechnet wird

Jeder Stoff wird von der Stoffschicht mit idealer Durchmischung in allen Elementen transportiert, die eine Masse besitzen, sodass sich die Verzögerungen und die Verdünnung ohne zusätzlichen Code aus den vorhandenen Massen und Strömen ergeben. Die Besonderheiten einer Stelle wirken über die Funktionen der Stoffschicht, welche die folgende Tabelle auflistet, auf ein Element des Netzwerks. Die Klasse, der das Element gehört, wie etwa eine Pumpe oder eine Reinigungsstraße, setzt die Werte in jedem Zyklus aus ihrem eigenen Zustand, wodurch die Chemie bei der Komponente bleibt, die sie verursacht.

**Tabelle 1.2.1**: Funktionen der Stoffschicht, welche die Stellen verwenden

| Funktion | Bedeutung | Verwendet von |
|---|---|---|
| Virtueller Strom mit einem Zielwert | Der Inhalt eines Massenelements nähert sich der Zielkonzentration an, als würde ein Strom mit dieser Konzentration einen Teil davon ersetzen | Korrosion der Pumpen und der Turbine, Lufteinbruch, Gasentfernung, Abschlämmreinigung |
| Einspeisung | Eine konstante Menge pro Sekunde gelangt in ein Massenelement | Aktivierung, Spaltprodukte, Kondensatorleck |
| Anteil mit einem Zielwert | Ein Teil des durchströmenden Stoffs wird in einem Element ohne Masse entfernt | Kondensatreinigung |
| Ausflussanteil | Nur ein Teil der Konzentration des Inhalts verlässt ein Reservoir über einen bestimmten Knoten | Dampfaustritt der Trommeln |
| Halbwertszeit | Die Konzentration zerfällt in allen Elementen | Aktivierung |

Ein Stoff wird niemals durch eine direkte Änderung einer Konzentration von außen entfernt oder hinzugefügt, weil nur der Transport durch das Netzwerk die Stoffbilanz mit den Strömen in Einklang hält, die der Operator steuert.

### 1.3 Was programmatisch berechnet wird

Ein Vorgang, der nur innerhalb einer Komponente stattfindet und kein Wasser mit dem Kreislauf austauscht, wird nicht mit Stoffen berechnet. Er wird durch Zustandsgrößen in der Klasse der Komponente abgebildet, und zwar auf dieselbe Weise wie das Kondensatorvakuum, bei dem ein Integrator die angenommenen Effekte aufsummiert, statt dass die Luft berechnet wird. Dies betrifft die folgenden Vorgänge:

- Die Beladung einer Reinigungsstraße ist ein Integrator, der die von der Straße entfernte Menge aufsummiert.
- Die Regenerierung einer Reinigungsstraße ist eine zeitgesteuerte Abfolge, die denselben Integrator auf null zurücksetzt. Die Regenerierchemikalien, das Spülwasser und das Abwasser gibt es im Modell nicht.
- Die Aktivität des Harzes einer Reinigungsstraße ist ein zweiter Integrator, der zusammen mit der Beladung abgesenkt wird.

## 2 Stoffe

Es werden vier Stoffe transportiert, von denen zwei die Leitfähigkeit und zwei die Aktivität bilden. Der frühere Vorschlag mit fünf Gruppen (Gas, Salz, Korrosion, Aktivierung und Spaltung) wird auf vier reduziert, weil Salz und Korrosion beide nicht flüchtig sind, von denselben Ionenaustauschern entfernt werden und sich daher im Netzwerk niemals unterschiedlich verhalten. Die Radioaktivität der Korrosionsprodukte, die der Grund für ihre Trennung war, wird nicht benötigt, da die Aktivierung des Wassers durch den Brennstoff die Aktivität der Anlage im Betrieb liefert.

**Tabelle 2.1**: Stoffe der Wasserchemie

| Name | Stellt dar | Einheit | Halbwertszeit | Leitfähigkeit | Aktivität |
|---|---|---|---|---|---|
| `gas` | Gelöste Gase, hauptsächlich Luft aus dem Vakuum und aus undichten Dichtungen | µS/cm | keine | ja | nein |
| `ions` | Nicht flüchtige Verunreinigungen, nämlich Korrosionsprodukte von Pumpen und Turbine und das Salz eines Kondensatorlecks | µS/cm | keine | ja | nein |
| `activation` | Kurzlebige Aktivierungsprodukte, die der Brennstoff im umgebenden Wasser erzeugt | relative Aktivität | 120 s | nein | ja |
| `fission` | Spaltprodukte aus beschädigtem Brennstoff | relative Aktivität | keine | nein | ja |

Die Konzentrationen von `gas` und `ions` werden direkt als Überschussleitfähigkeit über reinem Wasser ausgedrückt, sodass keine Umrechnung nötig ist. Die Aktivität wird in einer relativen Einheit ausgedrückt, bei der 1,0 ungefähr der Aktivierung des Trommelwassers bei voller Leistung entspricht, weil keine absoluten Werte angezeigt werden und die Grenzwerte im Verhältnis zum Normalbetrieb angegeben werden können.

```
conductivity [µS/cm] = 0.055 + gas + ions
activity     [-]     = activation + fission
```

**Abbildung 2.1**: Auswertung einer Messstelle, wobei 0,055 µS/cm die Leitfähigkeit von reinem Wasser bei 25 °C ist

Die Halbwertszeit von 120 s für `activation` ist ein Spielwert zwischen Stickstoff-16 mit 7 s, der im Kondensator vollständig zerfallen und das Speisewasser nie erreichen würde, und Stickstoff-13 mit 10 min. Sie lässt das Speisewasser bei Volllast etwa 57 % der Trommelaktivität tragen, während 10 min nach einer Schnellabschaltung nur noch etwa 3 % der Aktivität übrig sind. Die Spaltprodukte erhalten keine Halbwertszeit, weil die maßgeblichen Nuklide wie Iod-131 mit 8 Tagen oder Caesium-137 mit 30 Jahren während einer Sitzung nicht merklich zerfallen, sodass der Operator sie mit den Reinigungsanlagen entfernen muss.

## 3 Lastzustände der Anlage

Das hydraulische Netzwerk bestimmt, wie schnell sich ein Stoff ausbreitet und wie viel Wasser die Reinigungsanlagen durchströmt. Dieses Kapitel listet die Massen und Ströme von vier Zuständen auf, von denen Volllast und 50 % Last stationär sind und die Auslegungsfälle bilden. Die extrem geringe Last liegt weit unterhalb des Bereichs, in dem die Anlage betrieben werden darf. Die Anlage bleibt in diesem Zustand nicht von selbst, sodass seine Werte eine Momentaufnahme sind, die nur die Grenzen des Konzepts zeigt. Der Anfangszustand ist der kalte Stillstand, mit dem der Simulator startet.

### 3.1 Massen

Die folgende Tabelle listet die Wassermassen auf, welche die Zeitkonstanten der Chemie bestimmen. Der Reaktorkreislauf besteht aus beiden Dampftrommeln, den 48 Kanalgruppen mit ihren Kanalmassen und Verdampfern, den Fallrohren und den Hauptumwälzpumpen. Der Umlauf von mehr als 11 000 kg/s durchmischt ihn im Leistungsbetrieb innerhalb von etwa 9 s, sodass er wie eine einzige Masse wirkt.

**Tabelle 3.1.1**: Wassermassen in Tonnen

| Teil | Volllast | 50 % Last | Extrem geringe Last | Anfangszustand |
|---|---|---|---|---|
| Reaktorkreislauf insgesamt | 95,8 | 96,3 | 97,0 | 93,5 |
| davon beide Dampftrommeln | 36,1 | 36,1 | 36,4 | 28,0 |
| davon Kanalmassen und Verdampfer | 58,6 | 59,1 | 59,5 | 64,5 |
| Hotwell | 39,2 | 28,2 | 26,7 | 11,5 |
| Beide Entgaser | 75,3 | 76,0 | 76,8 | 20,0 |
| Primärreservoir des Überhitzers (Überhitzerkondensat) | 14,3 | 14,4 | 14,3 | 12,0 |
| Abschlämmreinigung | 0,6 | 0,6 | 0,6 | 0,6 |
| Strang eines Hauptejektors, je einer von drei | 0,3 | 0,3 | 0,3 | 0,3 |
| Zusatzwasserspeicher | 620 | 630 | 630 | 708 |
| Kondensationsbecken | 300 | 300 | 300 | 300 |
| Reinigungsstraße, je eine von zwei (neu) | 20 | 20 | 20 | 20 |

### 3.2 Ströme

Die folgende Tabelle listet die Ströme der vier Zustände auf. Bei Volllast kehren 29 % des Dampfes als Überhitzerkondensat und als Heizdampf zu den Entgasern zurück, ohne die Hotwell zu passieren, sodass dieser Teil des Wassers nicht durch die Kondensatreinigung läuft. Bei 50 % Last ist der Anteil derselbe.

**Tabelle 3.2.1**: Ströme in kg/s

| Strom | Volllast | 50 % Last | Extrem geringe Last | Anfangszustand |
|---|---|---|---|---|
| Dampf aus beiden Trommeln | 1241 | 605 | 63 | 0 |
| Umlauf durch die Kanäle | 11 336 | 11 336 | 8977 | 751 |
| Dampf durch die Niederdruckturbine | 721 | 377 | 49 | 0 |
| Kondensat von der Hotwell zu den Entgasern | 914 | 445 | 40 | 0 |
| Überhitzerkondensat in die Entgaser | 278 | 123 | 10 | 0 |
| Heizdampf der Entgaser | 80 | 54 | 0 | 0 |
| Brüdendampf beider Entgaser zur Hotwell | 30,2 | 16,6 | 0 | 0 |
| Dampf der Hauptejektoren | 15,2 | 7,2 | 0,8 | 0 |
| Abschlämmung durch die Reinigung | 95,7 | 95,7 | 95,7 | 0 |
| Abschlämmung, welche die Reinigung umgeht | 0 | 0 | 0 | 417 |

Auch die Anzahl der Komponenten in Betrieb unterscheidet sich, was den Durchfluss der einzelnen Komponente verändert. Die folgende Tabelle listet sie auf.

**Tabelle 3.2.2**: Komponenten in Betrieb

| Komponente | Volllast | 50 % Last | Extrem geringe Last | Anfangszustand |
|---|---|---|---|---|
| Hauptumwälzpumpen | 6 mit je 1889 kg/s | 6 mit je 1889 kg/s | 6 mit 1200 bis 2400 kg/s | 0 |
| Speisepumpen | 4 mit je 310 kg/s | 2 mit je 303 kg/s | 2 mit je 23 kg/s | 0 |
| Hotwellpumpen und Boosterpumpen, jeweils | 2 mit je 457 kg/s | 1 mit 445 kg/s | 1 mit 40 kg/s | 0 |
| Hauptejektoren | 2 | 1 | 1 | 0 |
| Reinigungsstraßen (neu) | 1 | 1 | 1 | 0 |
| Temperatur vor der Kondensatreinigung | 37 °C | 36 °C | 23 °C | 22 °C |

Ein Stoff, der in eine Trommel eingemischt wird, breitet sich innerhalb von etwa 10 Minuten durch den gesamten Kreislauf aus.

## 4 Stellen und ihre Besonderheiten

Dieses Kapitel beschreibt für jede Stelle des Kreislaufs, was sie mit den Stoffen macht. Der erste Abschnitt gibt eine Übersicht, und die folgenden Abschnitte erklären jede Stelle entlang des Wasserwegs von der Turbine bis zur Trommel.

### 4.1 Übersicht

Die folgende Tabelle listet jede Stelle auf, an der ein Stoff zugeführt, entfernt oder zurückgehalten wird. Alle anderen Elemente transportieren und mischen nur, wie Abschnitt 4.9 für die wichtigsten von ihnen beschreibt.

**Tabelle 4.1.1**: Stellen mit einer Besonderheit

| Stelle | Element des Modells | Besonderheit | Volllast | 50 % Last |
|---|---|---|---|---|
| Turbine | Austrittsmasse des Niederdruckteils | Führt `ions` durch Korrosion zu | 45 µS/cm·kg/s | 23,5 µS/cm·kg/s |
| Kondensator unter Vakuum | Hotwell-Reservoir | Führt `gas` durch den Lufteinbruch zu | 28 µS/cm·kg/s | 27 µS/cm·kg/s |
| Hauptejektoren und Anfahrejektoren | Hotwell-Reservoir | Entfernen `gas` | 50 % des eintretenden Gases | 49 % des eintretenden Gases |
| Kondensatorrohrleck (Störung) | Hotwell-Reservoir | Führt `ions` zu | 300 µS/cm·kg/s je kg/s Leck | 300 µS/cm·kg/s je kg/s Leck |
| Kondensatreinigung (neu) | Eintrittsventil jeder Straße | Entfernt `ions` und `fission` | 97,0 % und 95,0 % mit einer Straße | 99,9 % und 99,8 % mit einer Straße |
| Entgaser | Entgaserreservoirs | Entfernen `gas` mit dem Brüdendampf | 80 % | 82 % |
| Alle Pumpen | Wassermasse jeder Pumpe | Führen `ions` durch Korrosion zu | 2,8 µS/cm·kg/s je Hauptumwälzpumpe | 2,9 µS/cm·kg/s je Hauptumwälzpumpe |
| Dampftrommeln | Dampfaustritt beider Trommeln | Halten `ions` und `fission` zurück | 0,1 % und 5 % gehen mit dem Dampf | 0,1 % und 5 % gehen mit dem Dampf |
| Brennstoff | Verdampfer jeder Kanalgruppe | Führt `activation` zu | 1068 Einheiten·kg/s insgesamt | 534 Einheiten·kg/s insgesamt |
| Beschädigter Brennstoff | Verdampfer der betroffenen Kanalgruppe | Führt `fission` zu | Stoß von 9,6·10⁶ Einheiten·kg und 45 Einheiten·kg/s je Element | Derselbe Stoß und 22,5 Einheiten·kg/s je Element |
| Abschlämmreinigung | Reinigungselement | Entfernt `ions` und `fission` | 95 % | 95 % |

### 4.2 Turbine, Kondensator und Hotwell

Die Turbine setzt Korrosionsprodukte frei, das Vakuum saugt Luft an, und die Ejektoren entfernen einen Teil des Gases wieder. Alle diese Effekte erreichen die Hotwell, von der aus das Kondensat seinen Weg beginnt.

**Tabelle 4.2.1**: Quellen und Senken am Kondensator

| Stelle und Element | Stoff | Funktion | Wert |
|---|---|---|---|
| Turbine, Austrittsmasse des Niederdruckteils | `ions` | Virtueller Strom mit dem Zielwert 5 µS/cm | F = 9,1 kg/s bei 720,6 kg/s Dampf, proportional zum Dampfstrom |
| Hotwell, Lufteinbruch | `gas` | Virtueller Strom mit dem Zielwert 1,0 µS/cm | F = 28 kg/s · (1 − p / 1 bar) · f_seal, wobei p der absolute Kondensatordruck ist |
| Hotwell, Turbinendichtungen | `gas` | Faktor f_seal des Lufteinbruchs | 1 mit Sperrdampf, 5 mit offenen Turbinendichtungen |
| Hotwell, Hauptejektoren | `gas` | Virtueller Strom mit dem Zielwert 0 | F = 60 kg/s je kg/s Ejektordampf, also 910 kg/s bei Volllast und 435 kg/s bei 50 % Last |
| Hotwell, Anfahrejektoren | `gas` | Virtueller Strom mit dem Zielwert 0 | F = 457 kg/s je kg/s Ejektordampf, sodass ein Anfahrejektor einen Hauptejektor ersetzt |
| Hotwell, Kondensatorrohrleck | `ions` | Einspeisung während der Störung | 300 µS/cm mal Leckstrom, mit 1 kg/s als kleinem und 5 kg/s als großem Leck |

Der Lufteinbruch ist an das Vakuum gekoppelt und nähert sich der Leitfähigkeit von luftgesättigtem Wasser an, die etwa 1 µS/cm beträgt. Eine konstante Einspeisung würde die Leitfähigkeit der Hotwell im Stillstand um etwa 9 µS/cm pro Stunde erhöhen, weil dort weder ein Kondensatstrom noch ein Ejektor das Gas entfernt. Mit der Kopplung bleibt die Hotwell im Stillstand sauber, weil kein Vakuum vorhanden ist. Der Zielwert von 1 µS/cm begrenzt das Gas, falls das Vakuum noch besteht, während die Ejektoren abgestellt sind.

Die Entfernung durch die Ejektoren folgt deren Dampf, der bei einer extrem geringen Last auf 0,8 kg/s sinkt, sodass die Hauptejektoren dann nur noch sehr wenig Gas entfernen. Die Hotwell erreichte in diesem Zustand nach 5 min 0,26 µS/cm und stieg noch weiter, wobei eine Abschätzung des Endwerts 0,35 µS/cm ergibt. Ein Leitfähigkeitsalarm der Hotwell ist in diesem Bereich daher ein zutreffender Hinweis darauf, dass die Anfahrejektoren in Betrieb sein sollten.

Das Gas in der Hotwell begrenzt auch das Vakuum, weil es nicht kondensieren kann. Bis 0,04 µS/cm `gas` ist das volle Vakuum erreichbar. Oberhalb dieses Werts steigt der niedrigste absolute Kondensatordruck um 5 kPa je 0,01 µS/cm bis auf höchstens 25 kPa, sodass der Alarm LOW1 des Vakuums bei 10 kPa oberhalb von 0,06 µS/cm bestehen bleibt, während das Gas allein den Alarm LOW2 bei 30 kPa nie erreicht. Der Druck steigt höchstens um 100 Pa/s, weil die Niederdruckturbine sonst durch ihre Differenzdehnung abgeschaltet würde. Das Gas liegt bei Volllast bei etwa 0,016 µS/cm und bei 50 % Last bei 0,034 µS/cm, sodass die Hauptejektoren dort ausreichen. Bei etwa 20 % Last lassen die Hauptejektoren allein mehr als 0,06 µS/cm zurück, sodass das Vakuum auf LOW1 bleibt, bis ein Anfahrejektor in Betrieb ist.

### 4.3 Kondensatreinigung

Die Kondensatreinigung ist eine Ionenaustauschanlage mit zwei parallelen Reinigungsstraßen zwischen den Hauptejektoren und den Boosterpumpen. Die Kondensat-Mnemonik zeigt sie nur als einfaches Rechteck mit einem Bypassventil, während die Einzelheiten auf einer eigenen Mnemonik gezeigt werden. Zwei gemeinsame Ventile vor und hinter beiden Straßen sperren zusätzlich zu den Ventilen jeder Straße die gesamte Anlage ab.

#### 4.3.1 Hydraulische Abbildung

Jede Reinigungsstraße ist eine eigene Klasse, die ein Eintrittsventil, ein Massenelement mit einem Strömungswiderstand und ein Austrittsventil besitzt. Zwei Instanzen dieser Klasse bilden die Kondensatreinigung, und ein Bypassventil parallel zu beiden Straßen vervollständigt sie. Die Austrittsventile der Ejektoren und der Ejektorbypass führen in einen Sammelknoten vor der Kondensatreinigung. Von dort führt das gemeinsame Eintrittsventil zu beiden Straßen und das gemeinsame Austrittsventil von ihnen zur Saugseite der Boosterpumpen, während der Bypass der Kondensatreinigung parallel zu allen liegt. Der Boosterbypass liegt hinter der Kondensatreinigung parallel zu den Boosterpumpen, sodass das Kondensat auch dann gereinigt wird, wenn die Hotwellpumpen die Entgaser allein über ihn speisen. Laufende Boosterpumpen fördern einen Teil des Kondensats über den offenen Boosterbypass zurück zu ihrer Saugseite, wobei dieser Teil die Kondensatreinigung nicht durchläuft. Das Massenelement ist ein HeatVolumizedFlowResistance mit 20 t, das das Kondensat bei 914 kg/s um 22 s und bei 445 kg/s um 45 s verzögert.

Die Kondensatreinigung darf den Volllastzustand nicht verändern. Zwischen den beiden Pumpenstufen durchströmt das Kondensat derzeit nur die Stränge der Hauptejektoren, deren Ein- und Austrittsventile je 500 Pa·s/kg haben und deren Widerstand 95 Pa·s/kg beträgt. Die Kondensatreinigung übernimmt ihren Druckabfall deshalb von den Ejektorventilen.

**Tabelle 4.3.1.1**: Widerstände in Pa·s/kg bei voll geöffneten Ventilen

| Element | Derzeit | Neu |
|---|---|---|
| Ein- und Austrittsventil eines Ejektors, je | 500 | 150 |
| Ejektorstrang mit seinem Widerstand von 95 | 1095 | 395 |
| Zwei parallele Ejektorstränge | 547,5 | 197,5 |
| Gemeinsames Eintritts- und Austrittsventil der Kondensatreinigung, je | – | 25 |
| Eintrittsventil der Reinigungsstraße | – | 50 |
| Widerstand der Reinigungsstraße (Massenelement) | – | 200 |
| Austrittsventil der Reinigungsstraße | – | 50 |
| Eine Reinigungsstraße mit beiden gemeinsamen Ventilen | – | 350 |
| Bypassventil der Kondensatreinigung | – | 350 |
| Volllast, zwei Ejektoren und eine Reinigungsstraße | 547,5 | 547,5 |
| Volllast, zwei Ejektoren und zwei Reinigungsstraßen | – | 397,5 |
| 50 % Last, ein Ejektor und eine Reinigungsstraße | 1095 | 745 |
| 50 % Last, ein Ejektor und zwei Reinigungsstraßen | – | 595 |

Bei Volllast mit einer Straße bleiben der Gesamtwiderstand und damit der hydraulische Zustand genau gleich. In den anderen Fällen sinkt der Widerstand, was die füllstandsgeregelten Ventile zu den Entgasern vollständig ausgleichen. Dies wurde im Modell bestätigt, in dem der Kondensatstrom innerhalb von 5 min auf seinen vorherigen Wert zurückkehrte. Die Öffnungen mit zwei Straßen wurden ohne die gemeinsamen Ventile bestimmt, deren Anteil am Widerstand sie geringfügig größer macht.

**Tabelle 4.3.1.2**: Öffnung der füllstandsgeregelten Ventile zu den Entgasern

| Zustand | Derzeit | Eine Reinigungsstraße | Zwei Reinigungsstraßen |
|---|---|---|---|
| Volllast, 914 kg/s | 88 % | 88 % | 80 % |
| 50 % Last, 447 kg/s | 43 % | 39 % | 38 % |

#### 4.3.2 Entfernung und Beladung

Die Entfernung einer Straße hängt von ihrem Durchfluss ab, sodass eine Straße weniger entfernt, wenn der volle Kondensatstrom sie durchströmt, als wenn sich zwei Straßen den Strom teilen oder die Last reduziert ist. Dies wird wie der Wirkungsgrad eines Wärmetauschers mit einer Anzahl von Übertragungseinheiten modelliert.

```
eta    = (1 - exp(-NTU * 914 kg/s / Q_line)) * f_load
NTU    = 3.5 for ions, 3.0 for fission, 0 for gas and activation
f_load = 1 up to a load of 85 %, then falling linearly to 0 at 100 %
```

**Abbildung 4.3.2.1**: Entfernungswirkungsgrad einer Reinigungsstraße, wobei `f_load` bis zu einer Beladung von 85 % gleich 1 ist und danach linear auf 0 bei 100 % fällt

**Tabelle 4.3.2.1**: Wirkungsgrad einer Straße, die zu weniger als 85 % beladen ist

| Durchfluss der Straße | `ions` | `fission` | Situation |
|---|---|---|---|
| 914 kg/s | 97,0 % | 95,0 % | Eine Straße bei Volllast |
| 457 kg/s | 99,9 % | 99,8 % | Zwei Straßen bei Volllast oder eine Straße bei 50 % Last |
| 229 kg/s | 100,0 % | 100,0 % | Zwei Straßen bei 50 % Last |

Der Wirkungsgrad wird als Anteil mit dem Zielwert 0 im Eintrittsventil der Straße gesetzt, das keine Masse hat. Er darf nicht im Massenelement wirken, weil der dafür nötige virtuelle Strom von etwa 29 500 kg/s in weniger als einer Sekunde auch den gesamten Inhalt von 20 t reinigen würde. Mit dem Anteil im Eintrittsventil wird der Inhalt stattdessen durch das strömende Kondensat ausgetauscht, sodass sich eine erschöpfte Straße mit der Verzögerung ihrer Masse an ihrem Austritt bemerkbar macht.

Das Gas wird nicht entfernt, weil der gelöste Sauerstoff und Stickstoff, die es hauptsächlich darstellt, einen Ionenaustauscher passieren. `activation` passiert ihn ebenfalls, weil sie von selbst zerfällt.

Die Beladung ist ein Integrator in der Klasse der Straße. Sein Eingang ist die Menge, die der Anteil im letzten Zyklus tatsächlich entfernt hat und welche die Stoffschicht als Austauschrate zurückgibt, sodass keine zweite Bilanz berechnet werden muss.

```
d(load)/dt = (removed ions + 0.3 * removed fission) / 2.7e5 µS/cm·kg
```

**Abbildung 4.3.2.2**: Beladung einer Reinigungsstraße, wobei 1,0 die erschöpfte Straße ist

**Tabelle 4.3.2.2**: Zeit, bis eine einzelne Straße in Betrieb eine Beladung von 85 % erreicht

| Situation | Entfernt bei Volllast | Zeit bei Volllast | Entfernt bei 50 % Last | Zeit bei 50 % Last |
|---|---|---|---|---|
| Normalbetrieb | 44,5 µS/cm·kg/s | 1,4 h | 24,3 µS/cm·kg/s | 2,6 h |
| Kondensatorleck von 1 kg/s | 336 µS/cm·kg/s | 11 min | 324 µS/cm·kg/s | 12 min |
| Kondensatorleck von 5 kg/s | 1500 µS/cm·kg/s | 2,5 min | 1500 µS/cm·kg/s (abgeschätzt) | 2,5 min |
| Brennstoffschaden mit einem Stoß | bis zu 2900 Einheiten·kg/s `fission` | 6 min | bis zu 1500 Einheiten·kg/s `fission` | 15 min |

Eine reduzierte Last hilft nicht gegen ein Leck, weil die eintretende Salzmenge nur vom Leck abhängt. Bei einem Leck von 1 kg/s kann der Operator durch Wechseln der Straßen mithalten, da eine Regenerierung weniger Zeit benötigt als die Erschöpfung der anderen Straße. Ein Leck von 5 kg/s erschöpft beide Straßen innerhalb von 5 min, selbst wenn sie sich den Strom teilen, sodass die Kondensatreinigung dem Operator nur die Zeit verschafft, das Leck zu beenden oder abzufahren.

#### 4.3.3 Regenerierung

Die Regenerierung wird programmatisch berechnet, wie Abschnitt 1.3 erklärt. Die Klasse der Straße führt einen Zustandsautomaten aus, der weder eine Konzentration ändert noch einen Strom benötigt. Der Inhalt des Massenelements von 20 t behält seine Konzentrationen, solange die Straße geschlossen ist, sodass nur seine `activation` zerfällt.

**Tabelle 4.3.3.1**: Zustände einer Reinigungsstraße

| Zustand | Bedingung | Wirkung |
|---|---|---|
| In Betrieb | Beide Ventile offen | Die Straße entfernt Stoffe gemäß ihrem Wirkungsgrad, die Beladung steigt |
| Abgesperrt | Mindestens ein Ventil geschlossen | Nichts geschieht |
| Regenerierung | Vom Operator gestartet, während beide Ventile geschlossen sind | Sechs Schritte von 8 bis 12 s ersetzen das verbrauchte Harz durch frisches Harz, wobei das Spülen den Abschluss bildet. Die Beladung und die Aktivität des Harzes werden auf 0 gesetzt, sobald das verbrauchte Harz ausgespült ist, was 20 s nach dem Start der Fall ist |
| Bereit | Folgt automatisch, nachdem die Ventile der Regenerierung geschlossen haben, 60 s nach dem Start | Die Straße ist geschlossen und kann in Betrieb genommen werden |

Die Regenerierung wurde auf 60 s verkürzt, damit der Operator nicht auf sie warten muss, während sie ihre Schritte trotzdem im Mnemonic zeigt. Die Ventile der Straße sind während der Regenerierung verriegelt, sodass sie geschlossen gehalten werden, bis die Straße bereit ist. Beide Straßen dürfen nicht gleichzeitig regeneriert werden, weil die Anlage nur eine Regenerierstation hat.

#### 4.3.4 Betrieb

Im Normalbetrieb führt eine Straße den vollen Kondensatstrom, während die andere Straße bereit ist oder regeneriert wird. Zwei parallele Straßen werden verwendet, wenn die Hotwell ein Leck anzeigt oder nachdem ein Brennstoffschaden aufgetreten ist. Der Bypass ist im Normalbetrieb geschlossen. Er wird für das Anfahren benötigt und immer dann, wenn beide Straßen außer Betrieb sind, weil der Kondensatweg sonst unterbrochen wäre.

Die Kondensatreinigung hat keine automatische Schutzfunktion, die den Bypass öffnet. Wenn der Operator beide Straßen schließt, ohne den Bypass zu öffnen, verlieren die Boosterpumpen ihren Zulauf, was die vorhandenen Alarme der Pumpen melden.

### 4.4 Entgaser

Eine Klasse für beide Entgaser kennt die beiden Entgaserreservoirs und ihre Brüdenventile, sodass sie das Gas mit dem Brüdenstrom entfernen kann. Der virtuelle Strom mit dem Zielwert 0 beträgt 167 kg/s je kg/s Brüdenstrom.

**Tabelle 4.4.1**: Gasentfernung eines Entgasers

| Zustand | Brüdenstrom | Virtueller Strom | Entfernung |
|---|---|---|---|
| Volllast, Brüdenventil offen | 15,2 kg/s | 2540 kg/s | 80 % |
| 50 % Last, Brüdenventil offen | 8,3 kg/s | 1390 kg/s | 82 % |
| Brüdenventil geschlossen oder kein Dampf | 0 | 0 | 0 % |

Die Senke ist proportional zum tatsächlichen Brüdenstrom, sodass ein teilweise geöffnetes Brüdenventil weniger und ein vergessenes Brüdenventil nichts entfernt. Der Brüdenstrom selbst wird zur Hotwell geführt, wo die Ejektoren die Hälfte seines Gases entfernen. Mit geschlossenen Brüdenventilen erreicht das Speisewasser 0,087 µS/cm bei Volllast und 0,116 µS/cm bei 50 % Last. Der Fehler wirkt sich bei 50 % Last stärker aus, weil derselbe Lufteinbruch nur auf die Hälfte des Kondensats trifft.

### 4.5 Pumpen

Jede Pumpe gibt Korrosionsprodukte an ihre Wassermasse ab, die sich einer Zielkonzentration von 5 µS/cm annähert, statt unbegrenzt zu steigen. Der virtuelle Strom wächst mit dem geförderten Strom, der Temperatur des Wassers und dem gelösten Gas, weil heißes und sauerstoffreiches Wasser schneller korrodiert. Der Gasfaktor wirkt erst oberhalb von 0,01 µS/cm, was dem Vierfachen des normalen Gases im Speisewasser bei Volllast und dem Doppelten des normalen Werts bei 50 % Last entspricht, sodass er ein vergessenes Brüdenventil der Entgaser mit der Trommelleitfähigkeit koppelt. Das Kondensat vor den Entgasern enthält mehr Gas als diesen Wert, weshalb die kalten Kondensatpumpen bei 50 % Last etwas schneller korrodieren.

```
F_pump = 1.0e-4 * Q_pump * f_T * f_gas
f_T    = 1 + max(T - 60 °C, 0) / 100 K, at most 5
f_gas  = 1 + max(gas / 0.01 µS/cm - 1, 0)
```

**Abbildung 4.5.1**: Virtueller Strom der Korrosion einer Pumpe mit dem Zielwert 5 µS/cm, wobei `f_T` auf höchstens 5 begrenzt ist

**Tabelle 4.5.1**: Korrosion der Pumpen im Normalbetrieb

| Pumpe | Virtueller Strom bei Volllast | Virtueller Strom bei 50 % Last | `ions` aller laufenden Pumpen bei Volllast |
|---|---|---|---|
| Hauptumwälzpumpe | je 0,59 kg/s, 270 °C | je 0,60 kg/s, 276 °C | 16,8 µS/cm·kg/s |
| Speisepumpe | je 0,064 kg/s, 166 °C | je 0,055 kg/s, 143 °C | 1,3 µS/cm·kg/s |
| Hotwellpumpe und Boosterpumpe | je 0,076 kg/s | je 0,147 kg/s | 1,5 µS/cm·kg/s |

Die Hauptumwälzpumpen sind daher bei jeder Last die Hauptquelle der Trommelleitfähigkeit, und der Reaktorkreislauf nähert sich langsam mehr als 4 µS/cm an, wenn seine Reinigung außer Betrieb bleibt. Eine stehende Pumpe hat keinen Durchfluss und gibt daher nichts ab.

### 4.6 Dampftrommeln

Die Dampftrommeln trennen die Stoffe nach ihrer Flüchtigkeit, weil ein Stoff nur mit dem Anteil mit dem Dampf austritt, den der Dampf mitführt. Der Ausflussanteil wird für den Dampfaustritt jeder Trommel gesetzt, und der übrige Stoff bleibt im Trommelwasser und reichert sich dort an.

**Tabelle 4.6.1**: Anteil der Konzentration des Trommelwassers, der mit dem Dampf austritt

| Stoff | Anteil | Grund |
|---|---|---|
| `gas` | 100 % | Gase verlassen die Trommel vollständig mit dem Dampf |
| `ions` | 0,1 % | Feuchte des Dampfes |
| `activation` | 100 % | Verhält sich wie die gasförmigen Aktivierungsprodukte |
| `fission` | 5 % | Flüchtiges Iod und Edelgase, ein Spielwert, der die Kondensatreinigung an der Reinigung teilnehmen lässt |

### 4.7 Brennstoff und Reaktorkern

Die Brennelemente erzeugen die Aktivierung des umgebenden Wassers, und beschädigter Brennstoff setzt Spaltprodukte frei. Beides wirkt als Einspeisung auf den Verdampfer der Kanalgruppe, zu der ein Brennelement gehört, sodass der Stoff dort in den Kreislauf gelangt, wo die Leistung entsteht.

Die Aktivierung einer Gruppe ist proportional zur Spaltleistung ihrer Brennelemente. Alle 48 Gruppen zusammen setzen bei voller Leistung 1068 Einheiten·kg/s frei, was 22,3 Einheiten·kg/s je Gruppe entspricht und eine Aktivität von 0,95 im Trommelwasser ergibt. Bei 50 % Leistung erreicht die Trommel 0,56, weil der geringere Dampfstrom auch weniger `activation` aus dem Reaktorkreislauf trägt.

Ein beschädigtes Brennelement ist ein neuer Zustand des Brennstoffs, der zwischen dem intakten Element und dem gerissenen Kanal liegt und sich nur durch die Freisetzung von Spaltprodukten zeigt. Seine Freisetzung besteht aus einem Stoß des Spaltinventars und aus einer kontinuierlichen Freisetzung unter Leistung.

**Tabelle 4.7.1**: Freisetzung eines beschädigten Brennelements

| Teil | Wert | Wirkung |
|---|---|---|
| Stoß | 9,6·10⁶ Einheiten·kg, freigesetzt mit einer Zeitkonstante von 2 min, was 100 Einheiten im Wasser des Reaktorkreislaufs entspricht | Bis zu 137 Einheiten in der Trommel nach 4 min, weil der Stoß zunächst nur eine Gruppe erreicht |
| Kontinuierliche Freisetzung | 45 Einheiten·kg/s je beschädigtem Element bei voller Leistung, proportional zu seiner Leistung | Etwa 0,3 Einheiten in der Trommel je beschädigtem Element, sodass mehrere beschädigte Elemente die Alarme aktiv halten |

Der Auslöser des Schadens ist noch offen und in den offenen Punkten aufgeführt. Ein gerissener Kanal, der bei einer Brennstofftemperatur von 850 °C entsteht, setzt seine Spaltprodukte auf dieselbe Weise frei, und sein Wasser erreicht das Kondensationsbecken über den bestehenden Leckpfad.

### 4.8 Abschlämmreinigung

Die Reinigung des Abschlämmsystems ist das bestehende Massenelement von 600 kg mit seinem Bypassventil. Sie entfernt 95 % der durchströmenden `ions` und `fission`, wofür der virtuelle Strom mit dem Zielwert 0 das 19-fache ihres Durchflusses beträgt. Sie wird nicht regeneriert und hat keine Kapazität, sodass sie arbeitet, solange Wasser sie durchströmt. Der Durchfluss von 95,7 kg/s hängt nicht von der Last ab, sodass die Abschlämmreinigung den Reaktorkreislauf bei jeder Last mit einer Zeitkonstante von etwa 17,5 min reinigt.

Die vorhandenen Alarme der Abschlämmreinigung, die für den Durchfluss bei 65 und 140 kg/s und für die Temperatur bei 40 und 60 °C liegen, bleiben die Betriebsgrenzen. Die Abschlämmreinigung reagiert nicht besonders, wenn sie überschritten werden.

### 4.9 Weitere Stellen und Anfangswerte

Die folgenden Stellen benötigen keinen Chemiecode, weil der Transport der Stoffschicht sie bereits abdeckt. Sie werden aufgeführt, damit ihr Verhalten ein bekannter Teil des Konzepts ist.

**Tabelle 4.9.1**: Stellen ohne Chemiecode

| Stelle | Verhalten |
|---|---|
| Kondensationsbecken | Nimmt das Wasser eines Kanalrisses und den Dampf der Entlastungsventile der Trommeln auf, sodass seine Aktivität steigt, wenn kontaminiertes Wasser oder kontaminierter Dampf dorthin geleitet wird |
| Zusatzwasserspeicher (Kaltkondensat) | Nimmt die Entleerungen der Trommeln, des Abschlämmsystems, der Entgaser und der Hotwell auf und versorgt die Hotwell, sodass abgelassenes kontaminiertes Wasser in den Kreislauf zurückkehrt |
| Zusatzwasserquelle | Liefert sauberes Wasser mit der Konzentration 0 |
| Umgebung | Ein Stoff, der das Modell über eine offene Grenze verlässt, verschwindet |
| ECCS-Behälter | Behalten ihre Anfangskonzentration, bis sie eingespeist werden |
| Vorwärmer und Überhitzer | Nur Transport und Verzögerung |

Der Simulator startet überall mit sauberem Wasser außer im Reaktorkreislauf, in dem sich die Korrosionsprodukte des Stillstands angesammelt haben.

**Tabelle 4.9.2**: Anfangskonzentrationen des Kaltstarts

| Stelle | `ions` | Andere Stoffe |
|---|---|---|
| Dampftrommeln, Kanäle, Fallrohre, Hauptumwälzpumpen und Abschlämmsystem | 0,8 µS/cm | 0 |
| Alle anderen Stellen | 0 | 0 |

## 5 Messstellen und Alarme

Der Operator erhält Leitfähigkeitsanzeigen an den Stellen, an denen die Mnemonik-Tafeln bereits Anzeigefelder haben, und die Aktivität nur als Alarme. Dieses Kapitel listet beides mit den Normalwerten und den Alarmgrenzwerten auf. HIGH1 ist die Warnung und HIGH2 der Alarm des vorhandenen Alarmsystems. Die Stufen MAX1 und MAX2 werden nicht verwendet, weil sie im Simulator mit Schutzaktionen verbunden sind und die Wasserchemie keine auslöst.

### 5.1 Leitfähigkeit

Die folgende Tabelle ordnet die Anzeigen den Stellen des Modells zu und gibt ihre Normalwerte mit einer Reinigungsstraße und der Abschlämmreinigung in Betrieb an.

**Tabelle 5.1.1**: Leitfähigkeitsanzeigen und Alarmgrenzwerte in µS/cm

| Anzeige | Stelle im Modell | Volllast | 50 % Last | HIGH1 | HIGH2 |
|---|---|---|---|---|---|
| Hotwell (Kondensat-Mnemonik) | Hotwell-Reservoir | 0,121 | 0,141 | 0,30 | 1,00 |
| Austritt der Reinigungsstraße 1 und 2 (neu) | Massenelement der Straße | 0,073 | 0,090 | 0,100 | 0,115 |
| Kondensat (Vorwärmer-Mnemonik) | Masse hinter dem ersten Vorwärmer, die das Kondensat auch über den Boosterbypass erreicht | 0,074 | 0,090 | – | – |
| Entgaser 1 und 2 | Entgaserreservoirs | 0,059 | 0,061 | 0,080 | 0,100 |
| Trommel 1 und 2 (Schleifen-Mnemonik) | Wasser der Dampftrommel | 0,278 | 0,263 | 0,50 | 1,00 |
| Rücklauf (Abschlämm-Mnemonik) | Reinigungselement | 0,069 | 0,070 | – | – |

Die HIGH2-Grenzwerte von 0,1 µS/cm für das Speisewasser in den Entgasern und von 1,0 µS/cm für das Trommelwasser sind die dokumentierten Grenzwerte von RBMK-1000-Anlagen, während alle anderen Grenzwerte Entwurfsentscheidungen sind. Sie wurden durch die folgenden Gründe bestimmt:

- Die Warnung der Hotwell bei 0,30 µS/cm liegt oberhalb der Werte bei offenen Turbinendichtungen, die zu 0,18 µS/cm bei Volllast und 0,25 µS/cm bei 50 % Last führen, und unterhalb des kleinsten Kondensatorlecks mit 0,45 µS/cm.
- Die Grenzwerte am Austritt der Reinigungsstraßen liegen oberhalb des Normalwerts bei 50 % Last. Sie sind höher als im früheren Vorschlag, dessen Warnung bei 0,08 µS/cm bei 50 % Last dauerhaft aktiv gewesen wäre, weil der einzelne Ejektor doppelt so viel Gas im Kondensat zurücklässt. Bei Volllast löst eine erschöpfte Straße HIGH1 bei einer Beladung von 93 % und HIGH2 bei 98 % aus.
- Das Gas passiert die Kondensatreinigung, sodass ein Gasproblem auch deren Austritt ansteigen lässt. Der Operator erkennt eine erschöpfte Straße daran, dass der Austritt steigt, während die Hotwell auf ihrem Normalwert bleibt.

Die Anzeige einer Reinigungsstraße ist nur gültig, solange die Straße in Betrieb ist, sodass ihre Alarme in allen anderen Zuständen unterdrückt werden.

### 5.2 Aktivität

Die Aktivität wird an den Stellen der folgenden Tabelle ausgewertet und löst nur Alarme aus. Alle Grenzwerte liegen oberhalb der Aktivierung bei voller Leistung, sodass die Aktivierung allein sie nie auslöst.

**Tabelle 5.2.1**: Aktivitätsalarme in relativen Einheiten

| Stelle | Stelle im Modell | Volllast | 50 % Last | HIGH1 | HIGH2 | Höchster Wert nach einem Stoß bei Volllast |
|---|---|---|---|---|---|---|
| Trommel 1 und 2 | Wasser der Dampftrommel | 0,95 | 0,56 | 1,5 | 3,0 | 137 |
| Abschlämmreinigung | Reinigungselement | 0,91 | 0,54 | 1,5 | 3,0 | 4,3 |
| Hotwell | Hotwell-Reservoir | 0,72 | 0,38 | 1,2 | 2,0 | 3,9 |
| Entgaser 1 und 2 | Entgaserreservoirs | 0,54 | 0,22 | 1,0 | 2,0 | 1,5 mit Kondensatreinigung, 4,0 ohne Kondensatreinigung |
| Harz der Reinigungsstraße 1 und 2 (neu) | Integrator der Straße | 0 | 0 | 5 | 50 | etwa 100 bei einer erschöpften Straße |
| Kondensationsbecken | Reservoir des Kondensationsbeckens | 0 | 0 | 0,1 | 1,0 | abhängig vom Leck |
| Zusatzwasserspeicher | Tank des Zusatzwasserspeichers | 0 | 0 | 0,1 | 1,0 | abhängig vom abgelassenen Wasser |

Die Aktivität des Harzes ist die entfernte Menge an `fission` geteilt durch die Masse der Straße von 20 t, sodass sie dieselbe Einheit wie die Aktivität des Wassers hat. Ihr Alarm zeigt dem Operator, dass die Straße Spaltprodukte enthält, und er verschwindet erst mit der Regenerierung.

## 6 Erwartetes Verhalten

Die folgenden Werte wurden im Modell mit den Zahlen aus Kapitel 4 berechnet und sind die Grundlage für die Abstimmung. Der Wirkungsgrad der Kondensatreinigung wurde in diesen Berechnungen konstant gehalten, sodass sie die Erschöpfung einer Straße nicht enthalten.

### 6.1 Stationäre Zustände

Die folgenden Tabellen zeigen die Leitfähigkeit an den Messstellen für den Normalbetrieb und für jeden Fehler. Eine Reinigungsstraße und die Abschlämmreinigung sind in Betrieb, sofern nichts anderes angegeben ist. Werte, die HIGH1 auslösen, sind mit einem Stern gekennzeichnet und Werte, die HIGH2 auslösen, mit zwei Sternen.

**Tabelle 6.1.1**: Leitfähigkeit bei Volllast in µS/cm

| Fall | Hotwell | Nach der Kondensatreinigung | Entgaser | Trommel |
|---|---|---|---|---|
| Normal, eine Straße | 0,121 | 0,074 | 0,059 | 0,278 |
| Zwei Straßen | 0,121 | 0,073 | 0,058 | 0,265 |
| Kondensatreinigung umgangen oder erschöpft | 0,123 | 0,124 ** | 0,096 * | 0,753 * |
| Brüdenventile der Entgaser geschlossen, nach 1 h | 0,137 | 0,088 | 0,087 * | 0,651 * |
| Offene Turbinendichtungen | 0,181 | 0,137 ** | 0,071 | 0,35 |
| Leck von 1 kg/s, eine Straße | 0,450 * | 0,084 | 0,066 | 0,372 |
| Leck von 5 kg/s, eine Straße | 1,763 ** | 0,123 ** | 0,095 * | 0,743 * |
| Leck von 5 kg/s, zwei Straßen | 1,762 ** | 0,074 | 0,059 | 0,279 |
| Abschlämmreinigung außer Betrieb, nach 2 h | 0,122 | 0,074 | 0,060 | 1,586 ** |

**Tabelle 6.1.2**: Leitfähigkeit bei 50 % Last in µS/cm

| Fall | Hotwell | Nach der Kondensatreinigung | Entgaser | Trommel |
|---|---|---|---|---|
| Normal, eine Straße | 0,141 | 0,090 | 0,061 | 0,263 |
| Kondensatreinigung umgangen oder erschöpft | 0,144 | 0,148 ** | 0,102 ** | 0,520 * |
| Brüdenventile der Entgaser geschlossen, nach 1 h | 0,169 | 0,117 ** | 0,116 ** | 1,027 ** |
| Offene Turbinendichtungen | 0,255 | 0,209 ** | 0,081 * | 0,478 |
| Leck von 1 kg/s, eine Straße | 0,812 * | 0,090 | 0,061 | 0,267 |

### 6.2 Zeitverhalten

Die folgende Tabelle listet die Zeiten auf, die der Operator erleben wird.

**Tabelle 6.2.1**: Zeitverhalten

| Ereignis | Volllast | 50 % Last |
|---|---|---|
| Abschlämmreinigung außer Betrieb, Trommel bei HIGH1 | nach 18 min | nach 20 min |
| Abschlämmreinigung außer Betrieb, Trommel bei HIGH2 | nach 62 min | nach etwa 70 min (abgeschätzt) |
| Kondensatreinigung umgangen, Trommel bei HIGH1 | nach 13 min | nach 46 min |
| Brüdenventile der Entgaser geschlossen, Entgaser bei HIGH1 | nach 10 min | nach 6 min, gefolgt von HIGH2 nach 18 min |
| Brüdenventile der Entgaser geschlossen, Trommel bei HIGH1 | nach 24 min | nach 18 min, gefolgt von HIGH2 nach 55 min |
| Leck von 1 kg/s, Hotwell bei HIGH1 | nach weniger als 1 min | nach weniger als 1 min |
| Reinigungsstraße im Normalbetrieb erschöpft | 85 % nach 1,4 h, HIGH1 nach 1,6 h | 85 % nach 2,6 h |
| Schnellabschaltung | Aktivität nach 2 min bei 40 %, nach 5 min bei 14 % und nach 10 min bei 3 % | dasselbe Verhältnis |

Die folgende Tabelle zeigt, wie lange die Aktivitätsalarme nach einem Brennstoffschaden mit einem Stoß bestehen bleiben. Ohne die Kondensatreinigung dauert die Reinigung länger, und das kontaminierte Kondensat erreicht auch das Speisewasser, sodass die Entgaser ihre Alarme ebenfalls auslösen.

**Tabelle 6.2.2**: Dauer der Aktivitätsalarme nach einem Stoß

| Stelle und Alarm | Volllast, zwei Straßen | Volllast, Kondensatreinigung umgangen | 50 % Last, zwei Straßen |
|---|---|---|---|
| Trommel, HIGH2 | 52 min | 74 min | 63 min |
| Trommel, HIGH1 | 67 min | etwa 90 min | 77 min |
| Hotwell, HIGH2 | 18 min | 27 min | 19 min |
| Hotwell, HIGH1 | 30 min | 45 min | 29 min |
| Entgaser, HIGH2 | nicht erreicht | 25 min | nicht erreicht |
| Entgaser, HIGH1 | 16 min | 47 min | 12 min |

Der Stoß bringt eine einzelne Straße bei Volllast nach 6 min auf eine Beladung von 85 %. Zwei Straßen teilen sich die Beladung, sind aber in weniger als 1 h erschöpft, sodass die Reinigung zwischenzeitliche Regenerierungen benötigt. Wenn der Reaktor abgeschaltet wird, trägt kein Dampf mehr Spaltprodukte zur Hotwell, sodass nur die Abschlämmreinigung den Reaktorkreislauf reinigt. Die Trommel bleibt dann etwa 60 min oberhalb von HIGH2 und etwa 75 min oberhalb von HIGH1, was aus der Zeitkonstante der Abschlämmreinigung abgeschätzt ist.

### 6.3 Stillstand und Anfahren

Der Simulator startet in einem kalten Stillstand, in dem das Abschlämmsystem den Reaktor kühlt, während sein Strom von 417 kg/s die Reinigung umgeht. Der Reaktorkreislauf enthält 0,8 µS/cm `ions`, sodass die Trommeln 0,86 µS/cm anzeigen und der HIGH1-Alarm der Trommelleitfähigkeit von Anfang an aktiv ist. Dieser Zustand wird akzeptiert, weil nichts die Korrosionsprodukte entfernt, solange die Reinigung umgangen wird.

Die Aufkonzentrierung im Stillstand ist sehr gering, da nur eine kalte Abschlämmpumpe läuft, die weniger als 0,01 µS/cm pro Stunde zuführt. Sie wird bemerkbar, sobald die Hauptumwälzpumpen laufen. Sechs von ihnen führen in kaltem Wasser etwa 0,2 µS/cm pro Stunde und bei 270 °C etwa 0,55 µS/cm pro Stunde zu, sodass die Trommel während des Aufheizens ihren HIGH2-Grenzwert von 1,0 µS/cm überschreitet, wenn der Operator die Reinigung vergisst.

Der Operator nimmt die Reinigung zu einem beliebigen Zeitpunkt des Anfahrens in Betrieb, indem er ihren Bypass schließt und den Weg durch den Regenerator zu den Trommeln öffnet, wonach der Abschlämmstrom von 417 auf 98 kg/s sinkt. Die Leitfähigkeit muss sich danach sichtbar verbessern, wie die folgende Tabelle für den kalten Kreislauf zeigt.

**Tabelle 6.3.1**: Trommelleitfähigkeit, nachdem die Reinigung im Stillstand in Betrieb genommen wurde

| Zeit | Trommelleitfähigkeit |
|---|---|
| 0 min | 0,86 µS/cm |
| 5 min | 0,74 µS/cm |
| 10 min | 0,58 µS/cm |
| 14 min | 0,48 µS/cm, der HIGH1-Alarm verschwindet |
| 20 min | 0,37 µS/cm |
| 30 min | 0,24 µS/cm |

Die Hotwell und die Entgaser starten mit sauberem Wasser und bleiben sauber, bis das Vakuum gezogen wird und die Turbine Dampf erhält. Die Kondensatreinigung wird nicht benötigt, bevor das Kondensat zu den Entgasern strömt. Der Simulator startet deshalb mit offenem Bypass der Kondensatreinigung und mit beiden Straßen abgesperrt, wobei Straße 1 eine Beladung von 12 % und Straße 2 eine Beladung von 57 % hat, sodass der Operator Straße 2 regenerieren sollte, bevor er sie in Betrieb nimmt.

## 7 Fehlende Wege der Anlage

Der Transport der Stoffe kann nur entlang von Strömen funktionieren, die es in der Anlage gibt. Dieses Kapitel beschreibt die Wege, die das Konzept nach einem Brennstoffschaden benötigt. Den Umlauf des Kondensats gibt es, während das hydraulische Layout die Wege aus Abschnitt 7.2 noch nicht bietet, über die der Autor gesondert entscheidet.

### 7.1 Umlauf des Kondensats

Das Kondensat kann durch die Kondensatreinigung umgewälzt werden, ohne dass die Entgaser gespeist werden, weil ein Ventil das gereinigte Kondensat vom Austritt der Straßen in den Zusatzwasserspeicher führt. Die folgende Tabelle listet diesen Weg zusammen mit den anderen Wegen an der Hotwell auf.

**Tabelle 7.1.1**: Vorhandene Wege des Kondensats an der Hotwell

| Weg | Abzweig | Folge |
|---|---|---|
| Mindestmengenventil zur Hotwell | Hinter den Hotwellpumpen | Wälzt das Wasser der Hotwell um, ohne es zu reinigen |
| Entleerungsventil der Hotwell zum Zusatzwasserspeicher | Hinter den Hotwellpumpen | Führt ungereinigtes und möglicherweise kontaminiertes Kondensat in den Zusatzwasserspeicher |
| Ablaufventil der Kondensatreinigung zum Zusatzwasserspeicher | Hinter den Reinigungsstraßen, vor dem gemeinsamen Austrittsventil | Führt gereinigtes Kondensat in den Zusatzwasserspeicher |
| Füllventil der Hotwell aus dem Zusatzwasserspeicher | Hinter den Zusatzwasserpumpen | Führt das Wasser des Zusatzwasserspeichers in die Hotwell |

Eine Hotwellpumpe wälzt auf diese Weise etwa 600 kg/s um, wofür das Ablaufventil einen Widerstand von 750 Pa·s/kg hat. Das gemeinsame Austrittsventil ist dabei geschlossen, und die Füllstandsregelung der Hotwell betätigt das Füllventil, sodass es denselben Strom aus dem Zusatzwasserspeicher zurückführt. Das Wasser der Hotwell und des Zusatzwasserspeichers wird dadurch unabhängig vom Reaktor gereinigt. Der Strom lag im Modell je nach Weg durch die Hauptejektoren zwischen 580 und 626 kg/s.

### 7.2 Reinigung des Kaltkondensats und des Kondensationsbeckens

Kontaminiertes Wasser sammelt sich in dem Zusatzwasserspeicher mit seinen 620 t und nach einem Kanalriss in dem Kondensationsbecken mit seinen 300 t. Keines von beiden hat eine eigene Reinigung. Der Zusatzwasserspeicher kann nur gereinigt werden, indem sein Wasser durch den Kreislauf geführt wird, und der einzige Weg für das Wasser des Kondensationsbeckens führt über die Notkühlung in den Reaktorkreislauf und von dort über eine Entleerung in den Zusatzwasserspeicher. Zwei Erweiterungen sind möglich:

1. Der Zusatzwasserspeicher erhält eine getrennte Reinigungsanlage. Mit einem Strom von 200 kg/s, welcher der Auslegungsstrom einer Zusatzwasserpumpe ist, und einem Wirkungsgrad von 95 % würde sie den Speicher mit einer Zeitkonstante von 54 min reinigen.
2. Eine Pumpe vom Kondensationsbecken zum Zusatzwasserspeicher erlaubt es dem Operator, das Wasser passend hin- und herzupumpen, sodass das kontaminierte Wasser des Beckens im Speicher oder mit der Rückführung aus Abschnitt 7.1 in der Kondensatreinigung gereinigt werden kann.

Das Konzept deckt beide Erweiterungen bereits ab, weil die Stoffe jedem neuen Strom ohne zusätzlichen Code folgen. Eine getrennte Reinigungsanlage würde dieselbe Funktion wie die Abschlämmreinigung verwenden.

## 8 Vergleich mit RXMODEL

RXMODEL, der Simulator von Simgenics aus den 1990er Jahren, ist das Vorbild dieses Projekts, und seine Wasserchemie wurde im Detail analysiert. Dieses Kapitel vergleicht das Konzept damit, weil RXMODEL mit sehr wenigen Gleichungen ein überzeugendes Erlebnis für den Operator erreicht, obwohl es mehrere Defizite hat, die das Konzept vermeidet.

### 8.1 Wo der Simulator detaillierter wird

Das Konzept transportiert jeden Stoff mit jedem Strom des Netzwerks und hält die Stoffbilanz ein, während RXMODEL nur drei Inventare in der Trommel, der Hotwell und den Polierern führt und die meisten Ströme, einschließlich des Dampfes, der Entleerungen und der Notspeisung, nichts mitführen lässt. Die folgende Tabelle vergleicht die wichtigsten Punkte.

**Tabelle 8.1.1**: Vergleich der Modelle

| Thema | RXMODEL | Dieses Konzept |
|---|---|---|
| Transport | Drei Inventare, die meisten Ströme führen nichts mit, keine Erhaltung | Alle Ströme des Wasser-Dampf-Kreislaufs, etwa 180 Massenelemente, Erhaltung durch das Netzwerk |
| Einheit der Leitfähigkeit | Dimensionslos, in % angezeigt | µS/cm mit den dokumentierten RBMK-Grenzwerten |
| Kondensatreinigung | 10 % des Kondensats, Zweipunktregelung um ein Zehntel der Erschöpfung | Voller Strom zwischen den Pumpenstufen in zwei parallelen Straßen, Wirkungsgrad nach Durchfluss, Erschöpfung nach der entfernten Menge |
| Regeneration | 475 s, ein Knopf, kein Spülen | Ebenfalls programmatisch, zwei Straßen, die abgesperrt, in 10 min regeneriert und in 3 min gespült werden, mit verriegelten Ventilen |
| Reinigung des Reaktorwassers | Keine | Abschlämmreinigung als einzige Senke der Kreislaufkorrosion |
| Entgaser | Heizdampf reduziert einen Sauerstoffterm | Brüdenstrom entfernt das Gas, das die Korrosion der Pumpen antreibt |
| Flüchtigkeit an der Trommel | Keine | Anteil je Stoff am Dampfaustritt |
| Korrosion | Eine Quelle proportional zu Umlauf und Temperatur | Jede Pumpe und die Turbine, mit Annäherung an einen Zielwert |
| Aktivität im Betrieb | Keine, der Dampf führt keine Aktivität | Aktivierung des Wassers mit einer Halbwertszeit, die Turbine und das Speisewasser sind aktiv |
| Spaltprodukte | Inventar in der Trommel, von den Polierern entfernt, in die Leitfähigkeit eingerechnet | Überall transportiert, von beiden Reinigungsanlagen entfernt, getrennt von der Leitfähigkeit |
| Anfahren | Keine Anfangskontamination | Korrosionsprodukte des Stillstands, welche die Abschlämmreinigung während des Anfahrens entfernt |

### 8.2 Wo RXMODEL noch besser ist

Mehrere Aspekte von RXMODEL bleiben besser als dieses Konzept, obwohl ihre Implementierung einfach ist. Sie werden hier aufgeführt, weil es sich lohnen könnte, einige davon später zu übernehmen.

1. RXMODEL hat einen Pfad für gasförmige Freisetzungen mit einer Containment-Aktivität, einem HEPA-Filter, der beladen wird und ausgetauscht oder umgangen werden kann, und einer Kaminaktivität mit Alarmen, die vom Brüdenventil des Entgasers, der Trommelentlastung und der Containment-Abluft gespeist werden. Das Konzept lässt einen Stoff, der über die Umgebungsquelle austritt, einfach verschwinden und kennt keine Freisetzung nach außen.
2. Der Brennstoffschaden von RXMODEL wächst je Zone in zwei Stufen mit einer Temperaturschwelle, die bei Überleistung sinkt, sodass die Spaltquelle allmählich ansteigt, bevor ein Kanal reißt. Der Simulator kennt nur den Riss bei 850 °C, und der Auslöser des neuen beschädigten Zustands ist noch offen.
3. Schlechte Wasserchemie hat in RXMODEL Folgen, weil eine hohe Trommelleitfähigkeit die Wartungskosten und die Containment-Aktivität erhöht. Das Konzept löst nur Alarme aus und hat keine dauerhafte Folge wie Kosten, Ablagerungen oder Schäden.
4. RXMODEL zählt fallengelassene frische und abgebrannte Brennelemente der Brennelementhandhabung, welche die Containment-Aktivität erhöhen, und wertet einen Heliumterm als Leckindikator aus.
5. RXMODEL zeigt die Erschöpfung eines Polierers direkt an und löst bei 80 % einen Alarm aus, was die Aufgabe leicht verständlich macht. Das Bedienpanel der Kondensatreinigung hat für jede Straße eine Anzeige der Beladung, die diese zeigen wird, sobald die Beladung berechnet wird.
6. Das Kondensatorrohrleck existiert in RXMODEL als fertige Störung mit einem sichtbaren Füllstandsanstieg in der Hotwell, während der Simulator noch keine Störung dafür hat.
7. Ein überfluteter Entgaser belädt in RXMODEL den HEPA-Filter, was einen Bedienfehler in einem System mit der Folge in einem anderen System verknüpft, und das Konzept hat keine vergleichbare Querverbindung.

Die Zeitskalen von RXMODEL sind außerdem kürzer, weil seine Trommel den Alarm 20 min nach dem Ende der Nutzung der Polierer erreicht, während das Konzept ohne die Abschlämmreinigung etwa 1 h benötigt. Dies ist eine bewusste Entscheidung, weil das Konzept dem realen Verhältnis zwischen den Reinigungsanlagen folgt und dennoch innerhalb einer Sitzung einen sichtbaren Effekt liefert.
