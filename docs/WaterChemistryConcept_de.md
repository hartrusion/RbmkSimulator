# Konzept der Wasserchemie und der Aktivität

Dieses Dokument hält die Entscheidungen darüber fest, was der Simulator für die Wasserchemie und die Radioaktivität des Wasser-Dampf-Kreislaufs berechnet, an welchen Stellen welcher Stoff zugeführt, abgetrennt oder entfernt wird und wie groß diese Effekte sind. Das Konzept stützt sich auf die Stoffschicht von PhxNetMod, welche Konzentrationen entlang aller Ströme des Netzwerks transportiert, und auf das hydraulische Layout von ThermalLayout, dessen Ströme bei Volllast feststehen und den Auslegungsfall bilden. Alle Zahlen dieses Dokuments wurden dem laufenden Modell bei Volllast entnommen oder aus diesen Werten mit einer konzentrierten Bilanz des Kreislaufs berechnet, sodass sie einen Vorschlag für die erste Implementierung darstellen und im laufenden Simulator abgestimmt werden.

Die Dinge, welche die aktuelle Architektur noch nicht leisten kann, und die Fragen, die noch entschieden werden müssen, sind in dem separaten Dokument [WaterChemistryOpenPoints.md](WaterChemistryOpenPoints.md) gesammelt.

Dieses Dokument ist eine Übersetzung von [WaterChemistryConcept.md](WaterChemistryConcept.md), welche mit dem LLM Claude Opus 5.5 erstellt wurde. Bei Abweichungen gilt das englische Original, das ebenfalls mit dem LLM Claude Opus 5.5 aus den Vorgaben des Autors erzeugt wurde.

## 1 Ziele und Grundsätze

Die Wasserchemie soll im Hintergrund arbeiten und nur durch wenige Messungen sichtbar werden, sodass der Operator den Zustand der Anlage wie in einer realen Anlage aus begrenzten Informationen erschließen muss. Dieses Kapitel nennt die Grundsätze, die aus diesem Ziel folgen.

### 1.1 Was der Operator sieht

Der Operator sieht Leitfähigkeitsanzeigen in µS/cm an einigen Stellen des Kreislaufs, die bereits als Anzeigefelder auf den Mnemonik-Tafeln vorhanden sind. Die Radioaktivität wird nicht als Wert angezeigt, sondern nur durch Warnungen und Alarme gemeldet, wenn an einer Stelle ein Grenzwert überschritten wird, sodass der Operator von einem Brennstoffschaden durch Alarme erfährt, die sich so durch die Anlage ausbreiten, wie es das kontaminierte Wasser tut. Ein Trend der Trommelleitfähigkeit zeigt zum Beispiel die Anreicherung, die aus einer vergessenen Reinigung des Abschlämmsystems folgt, während eine steigende Aktivität des Kondensationsbeckens erst durch dessen Alarm bekannt wird.

### 1.2 Grundsätze der Berechnung

Jeder Stoff wird von der Stoffschicht mit idealer Durchmischung in allen Elementen transportiert, die eine Masse besitzen, sodass sich die Verzögerungen und die Verdünnung ohne zusätzlichen Code aus den vorhandenen Massen und Strömen ergeben. Quellen, Abtrennungen und Entnahmen wirken über die Stoffmanipulation, die Ausflussgrenzen der Reservoirs und die Halbwertszeit der Stoffschicht auf die Elemente des Netzwerks. Die Klassen, denen die Elemente gehören, wie etwa eine Pumpe oder eine neue Polierstrecke, setzen diese Parameter in jedem Zyklus aus ihrem eigenen Zustand, wodurch die Chemie bei der Komponente bleibt, die sie verursacht.

Ein Stoff wird niemals durch eine direkte Änderung einer Konzentration von außen entfernt oder hinzugefügt, weil nur der Transport durch das Netzwerk die Stoffbilanz mit den Strömen in Einklang hält, die der Operator steuert.

## 2 Stoffe

Es werden vier Stoffe transportiert, von denen zwei die Leitfähigkeit und zwei die Aktivität bilden. Der frühere Vorschlag mit fünf Gruppen (Gas, Salz, Korrosion, Aktivierung und Spaltung) wird auf vier reduziert, weil Salz und Korrosion beide nicht flüchtig sind, von denselben Ionenaustauschern entfernt werden und sich daher im Netzwerk niemals unterschiedlich verhalten. Die Radioaktivität der Korrosionsprodukte, die der Grund für ihre Trennung war, wird nicht benötigt, da die Aktivierung des Wassers durch den Brennstoff die Aktivität der Anlage im Betrieb liefert.

**Tabelle 2.1**: Stoffe der Wasserchemie

| Name | Stellt dar | Einheit | Halbwertszeit | Leitfähigkeit | Aktivität |
|---|---|---|---|---|---|
| `gas` | Gelöste Gase, hauptsächlich Luft aus dem Vakuum und aus undichten Dichtungen | µS/cm | keine | ja | nein |
| `ions` | Nicht flüchtige Verunreinigungen, nämlich Korrosionsprodukte von Pumpen, Turbine und Rohren, Salz eines Kondensatorlecks und Regenerierchemikalien | µS/cm | keine | ja | nein |
| `activation` | Kurzlebige Aktivierungsprodukte, die der Brennstoff im umgebenden Wasser erzeugt | relative Aktivität | 120 s | nein | ja |
| `fission` | Spaltprodukte aus beschädigtem Brennstoff | relative Aktivität | keine | nein | ja |

Die Konzentrationen von `gas` und `ions` werden direkt als Überschussleitfähigkeit über reinem Wasser ausgedrückt, sodass keine Umrechnung nötig ist. Die Aktivität wird in einer relativen Einheit ausgedrückt, bei der 1,0 der Aktivierung des Trommelwassers bei voller Leistung entspricht, weil keine absoluten Werte angezeigt werden und die Grenzwerte im Verhältnis zum Normalbetrieb angegeben werden können.

```
conductivity [µS/cm] = 0.055 + gas + ions
activity     [-]     = activation + fission
```

**Abbildung 2.1**: Auswertung einer Messstelle, wobei 0,055 µS/cm die Leitfähigkeit von reinem Wasser bei 25 °C ist

Die Halbwertszeit von 120 s für `activation` ist ein Spielwert zwischen Stickstoff-16 mit 7 s, der im Kondensator vollständig zerfallen und das Speisewasser nie erreichen würde, und Stickstoff-13 mit 10 min. Sie lässt das Speisewasser im Betrieb etwa 60 % der Trommelaktivität tragen, während 10 min nach einer Schnellabschaltung nur noch etwa 3 % der Aktivität übrig sind. Die Spaltprodukte erhalten keine Halbwertszeit, weil die maßgeblichen Nuklide wie Iod-131 mit 8 Tagen oder Caesium-137 mit 30 Jahren während einer Sitzung nicht merklich zerfallen, sodass der Operator sie mit den Reinigungsanlagen entfernen muss.

## 3 Auslegungsfall bei Volllast

Das hydraulische Netzwerk des Simulators ist vollständig, und sein stationärer Volllastzustand ist die Referenz für die Dimensionierung. Dieses Kapitel listet die Massen und Ströme auf, welche die Bilanzen der folgenden Kapitel verwenden.

### 3.1 Massen

Die folgende Tabelle listet die Wassermassen auf, welche die Zeitkonstanten der Chemie bestimmen. Der Reaktorkreislauf besteht aus beiden Dampftrommeln, den 48 Kanalgruppen mit ihren Kanalmassen und Verdampfern, den Fallrohren und den Hauptumwälzpumpen, die durch einen Umlauf von 11 400 kg/s innerhalb von etwa 8 s durchmischt werden und daher als eine Masse wirken.

**Tabelle 3.1.1**: Wassermassen bei Volllast

| Teil | Masse |
|---|---|
| Reaktorkreislauf insgesamt | 95,7 t |
| davon beide Dampftrommeln | 36,0 t |
| davon Kanalmassen und Verdampfer | 58,6 t |
| Hotwell | 39,2 t |
| Beide Entgaser | 75,4 t |
| Primärreservoir des Überhitzers (Zwischenüberhitzerkondensat) | 14,3 t |
| Abschlämmreinigung | 0,6 t |
| Widerstand der Hauptstrahlsauger, je einer von dreien | 0,3 t |
| Kondensationsbecken | 300 t |
| Zusatzwasserspeicher | 620 t |
| Vorgeschlagene Polierstrecke, je eine von zweien | 20 t |

### 3.2 Ströme

Die folgende Tabelle listet die Ströme des stationären Volllastzustands auf. Etwa 29 % des Dampfes kehren als Zwischenüberhitzerkondensat und als Heizdampf zu den Entgasern zurück, ohne die Hotwell zu durchlaufen, sodass dieser Teil des Wassers die Kondensatreinigung niemals passiert.

**Tabelle 3.2.1**: Ströme bei Volllast

| Strom | Wert |
|---|---|
| Dampf aus beiden Trommeln, Speisewasser in beide Trommeln | 1241,7 kg/s |
| Umlauf durch die Kanäle | 11 401 kg/s |
| Kondensat von der Hotwell durch die Hauptstrahlsauger zu den Entgasern | 914,3 kg/s |
| Zwischenüberhitzerkondensat in die Entgaser | 278,1 kg/s |
| Heizdampf der Entgaser | 79,5 kg/s |
| Brüdendampf beider Entgaser zur Hotwell | 30,2 kg/s |
| Abschlämmung durch die Reinigung, in den Kreislauf zurückgeführt | 95,7 kg/s |
| Kondensattemperatur hinter den Hauptstrahlsaugern | 37,2 °C |

Ein Stoff, der in eine Trommel eingemischt wird, verteilt sich innerhalb von etwa 10 Minuten über den ganzen Kreislauf, was das laufende Modell mit einem Tracer bestätigt hat.

## 4 Stellen und ihre Funktion

Dieses Kapitel beschreibt für jede Stelle des Kreislaufs, was sie mit den Stoffen macht. Die Stellen sind entlang des Wasserflusses vom Kondensator zur Trommel und zurück geordnet.

### 4.1 Kondensator, Turbine und Hotwell

Die Turbine gibt Korrosionsprodukte und die Luft ab, die in das Vakuum einströmt, und die Hauptstrahlsauger entfernen einen Teil des Gases aus der Hotwell. Die geplanten Turbinendichtungen mit Sperrdampf werden im hydraulischen Netzwerk nur durch Dampf dargestellt, der in den Kondensator geleitet wird, sodass ihre Wirkung auf die Chemie eine zusätzliche Luftquelle ist, solange die Dichtungen offen sind.

**Tabelle 4.1.1**: Quellen und Senken am Kondensator

| Stelle und Element | Stoff | Wirkung bei Volllast | Mechanismus |
|---|---|---|---|
| Turbine, Austrittsmasse des Niederdruckteils | `ions` | 45 µS/cm·kg/s, proportional zum Dampfstrom | Annäherung an 5 µS/cm mit einem virtuellen Strom von 9,1 kg/s |
| Turbine, Austrittsmasse des Niederdruckteils | `gas` | 28 µS/cm·kg/s normaler Lufteinbruch, das Fünffache bei offenen Turbinendichtungen | Konstante Quelle |
| Hotwell | `gas` | 50 % des Gases im Kondensat werden entfernt, solange die Hauptstrahlsauger laufen | Senke mit dem virtuellen Strom 914 kg/s, skaliert mit dem Betrieb der Strahlsauger |
| Hotwell, Kondensatorrohrleck | `ions` | Leckstrom mal 300 µS/cm, zum Beispiel 1 kg/s oder 5 kg/s | Quelle während der Störung |

Die Hotwell hat im Normalbetrieb eine Leitfähigkeit von 0,12 µS/cm, die bei einem Leck von 1 kg/s auf 0,45 µS/cm und bei einem Leck von 5 kg/s auf 1,75 µS/cm steigt, sodass ein Leck an der Hotwell sichtbar wird, bevor es die Trommel erreicht.

### 4.2 Kondensatreinigung

Die Kondensatreinigung liegt zwischen den Hauptstrahlsaugern und den Boosterpumpen, wo die Kondensat-Mnemonik ihren Platz bisher nur mit einem einfachen Rechteck und einem Bypassventil freihält. Die Einzelheiten der Kondensatreinigung werden auf einer eigenen Mnemonik dargestellt, die noch nicht existiert. Sie besteht aus zwei Polierstrecken, von denen normalerweise eine in Betrieb ist, während die andere regeneriert wird oder bereitsteht, und aus einem Bypass um beide Strecken.

#### 4.2.1 Hydraulische Darstellung

Jede Polierstrecke ist eine eigene Klasse, der ein Eintrittsventil, ein Massenelement mit einem Strömungswiderstand und ein Austrittsventil gehören und die diese mit den connect-Methoden der Elemente in ThermalLayout einbindet. Zwei Instanzen dieser Klasse bilden die Kondensatreinigung, die durch ein Bypassventil parallel zu beiden Strecken vervollständigt wird. Das Massenelement ist ein HeatVolumizedFlowResistance mit 20 t, sodass die Strecke das Kondensat um etwa 22 s verzögert und einen Inhalt hält, der während der Regeneration verändert werden kann.

Eine Strecke in Betrieb darf die Hydraulik des Volllastzustands nicht verändern. Zwischen den Hotwellpumpen und den Boosterpumpen durchläuft das Kondensat derzeit nur die Strecken der Hauptstrahlsauger mit ihren Eintritts- und Austrittsventilen von je 500 Pa·s/kg und ihrem Widerstand von 105 Pa·s/kg, sodass die beiden Strecken in Betrieb bei 914,3 kg/s einen Druckabfall von 5,05 bar haben, was einem Ersatzwiderstand von 552,5 Pa·s/kg entspricht. Da es keinen eigenen Ersatzwiderstand für die Kondensatreinigung gibt, muss die Kondensatreinigung ihren Druckabfall den Ventilen der Strahlsauger entnehmen.

**Tabelle 4.2.1.1**: Vorgeschlagene Widerstände, die den Volllastzustand erhalten (Pa·s/kg, Ventile vollständig offen)

| Element | Aktuell | Vorschlag |
|---|---|---|
| Eintritts- und Austrittsventil der Strahlsauger, je | 500 | 150 |
| Strahlsaugerstrecke mit ihrem Widerstand von 105 | 1105 | 405 |
| Zwei Strahlsaugerstrecken parallel | 552,5 | 202,5 |
| Eintrittsventil der Polierstrecke | – | 50 |
| Widerstand der Polierstrecke (Massenelement) | – | 250 |
| Austrittsventil der Polierstrecke | – | 50 |
| Eine Polierstrecke in Betrieb | – | 350 |
| Bypassventil der Kondensatreinigung | – | 350 |
| Summe zwischen den Pumpenstufen mit einer Strecke | 552,5 | 552,5 |

Die Austrittsventile der Strahlsauger und der Bypass der Strahlsauger führen dann in einen neuen Sammelknoten vor der Kondensatreinigung, von dem aus die Polierstrecken und der Bypass der Kondensatreinigung zur Saugseite der Boosterpumpen führen. Mit zwei Strecken in Betrieb fällt der Widerstand auf 377,5 Pa·s/kg, was den Kondensatstrom leicht erhöht, wobei die füllstandsgeregelten Ventile zu den Entgasern dies jedoch ausgleichen.

#### 4.2.2 Entfernung und Beladung

Die Entfernung einer Strecke hängt von ihrem Durchfluss ab, sodass eine Strecke weniger entfernt, wenn der volle Kondensatstrom sie durchläuft, als wenn sich zwei Strecken den Strom teilen oder die Last reduziert ist. Dies wird wie der Wirkungsgrad eines Wärmeübertragers mit einer Anzahl von Übertragungseinheiten modelliert, was eine spielerische Entscheidung ist, die es dem Operator erlaubt, ein größeres Leck entweder mit zwei Strecken oder mit reduzierter Last zu beherrschen.

```
eta = (1 - exp(-NTU * Q_nominal / Q_line)) * f_load
NTU_ions = 3.5, NTU_fission = 3.0, NTU_gas = NTU_activation = 0, Q_nominal = 914 kg/s
f_load = 1 up to a load of 85 %, then falling linearly to 0 at 100 %
virtual sink flow F = Q_line * eta / (1 - eta), applied with the target 0
```

**Abbildung 4.2.2.1**: Entfernungswirkungsgrad einer Polierstrecke, wobei `f_load` bis zu einer Beladung von 85 % gleich 1 ist und danach linear auf 0 bei 100 % fällt und der virtuelle Senkenstrom F mit dem Zielwert 0 angewendet wird

**Tabelle 4.2.2.1**: Entfernung einer Strecke für `ions`

| Durchfluss der Strecke | Wirkungsgrad | Situation |
|---|---|---|
| 914 kg/s | 97,0 % | Eine Strecke bei Volllast |
| 457 kg/s | 99,9 % | Zwei Strecken bei Volllast oder eine Strecke bei halber Last |
| 229 kg/s | 100,0 % | Zwei Strecken bei halber Last |

Das Gas wird nicht entfernt, weil der gelöste Sauerstoff und Stickstoff, die es hauptsächlich darstellt, einen Ionenaustauscher passieren. Die Beladung einer Strecke wächst um die gewichtete Menge, die sie tatsächlich entfernt, wobei `ions` mit dem Gewicht 1,0 und `fission` mit dem Gewicht 0,3 aufsummiert werden, und ihre Kapazität von 6,3·10⁵ µS/cm·kg reicht im Normalbetrieb bei Volllast 4 h. Ein Leck von 1 kg/s erschöpft eine Strecke in etwa 31 min, sodass der Operator durch Wechseln der Strecken mithalten kann, während ein Leck von 5 kg/s eine Strecke in etwa 7 min erschöpft und beide Strecken benötigt, wodurch keine Strecke für die Regeneration übrig bleibt. Ein Brennstoffschaden belädt das Harz zusätzlich mit Spaltprodukten, sodass eine Strecke während der Reinigung nach etwa 15 min regeneriert werden muss.

Die Austrittsleitfähigkeit jeder Strecke ist das Anzeichen einer erschöpften Strecke, weil der Wirkungsgrad oberhalb von 85 % der Beladung sinkt und die Leitfähigkeit hinter der Strecke steigt. Die Beladung selbst wird nicht angezeigt.

#### 4.2.3 Regeneration

Die Klasse einer Polierstrecke führt die Regeneration als zeitgesteuerte Abfolge aus, die voraussetzt, dass beide Ventile der Strecke geschlossen sind, und die den Stoff des Inhalts direkt über die Manipulation ihres Massenelements verändert. Die folgende Tabelle listet die Zustände auf, deren Dauern Vorschläge sind.

**Tabelle 4.2.3.1**: Zustände einer Polierstrecke

| Zustand | Ventile | Wirkung |
|---|---|---|
| In Betrieb | offen | Entfernt `ions` und `fission`, die Beladung wächst |
| Abgesperrt | geschlossen | Es passiert nichts, der Inhalt behält seine Konzentrationen |
| Regenerieren | geschlossen, erforderlich | 10 min, am Ende wird die Beladung auf null gesetzt und der Inhalt erhält 50 µS/cm `ions` aus den Regenerierchemikalien |
| Spülen | geschlossen, erforderlich | 3 min, der Inhalt nähert sich mit einer Zeitkonstante von 1 min an 0 µS/cm an |
| Bereit | geschlossen | Die Strecke kann in Betrieb genommen werden |

Eine Strecke, die geöffnet wird, bevor das Spülen beendet ist, spült ihre Regenerierchemikalien in das Kondensat, was ohne weiteren Code die Trommelleitfähigkeit erhöht. Die Spaltprodukte, die das Harz entfernt hat, werden als Aktivität der Strecke festgehalten, die einen Alarm an der Kondensatreinigung auslöst und durch die Regeneration in den flüssigen Abfall überführt wird.

### 4.3 Entgaser

Eine Klasse für beide Entgaser kennt die beiden Entgaserreservoirs und ihre Brüdenventile, sodass sie das Gas mit dem Brüdenstrom entfernen kann. Der Entgaser entfernt 80 % des eintretenden Gases, solange das Brüdenventil vollständig offen ist und 15,2 kg/s durchlässt, was einem virtuellen Senkenstrom von 2540 kg/s oder 167 kg/s je kg/s Brüdenstrom entspricht. Die Senke ist proportional zum tatsächlichen Brüdenstrom, sodass ein teilweise geöffnetes Brüdenventil weniger und ein vergessenes Brüdenventil gar nichts entfernt.

Der Brüdenstrom selbst wird zur Hotwell geleitet, wo die Strahlsauger die Hälfte seines Gases entfernen, sodass das Gas im Brüdenstrom nicht zurückgehalten werden muss. Bei geschlossenen Brüdenventilen steigt das Gas des Speisewassers innerhalb von 20 min von 0,003 µS/cm auf etwa 0,032 µS/cm, sodass das Speisewasser 0,088 µS/cm erreicht, was nahe an seinem Grenzwert von 0,1 µS/cm liegt.

### 4.4 Pumpen

Jede Pumpe gibt Korrosionsprodukte in ihre Wassermasse ab, die sich einer Zielkonzentration von 5 µS/cm annähert, anstatt unbegrenzt zu wachsen. Eine Pumpe hat eine eigene Wassermasse, welche die Stoffschicht als Massenelement behandelt, sodass jede Pumpenklasse die Manipulation ihres eigenen Elements setzen kann. Der virtuelle Strom wächst mit dem Förderstrom, der Temperatur des Wassers und dem gelösten Gas, weil heißes und sauerstoffreiches Wasser schneller korrodiert. Der Gasfaktor wirkt erst oberhalb von 0,01 µS/cm, was etwa dem Dreifachen des normalen Gases im Speisewasser entspricht, sodass er ein vergessenes Brüdenventil des Entgasers oder offene Turbinendichtungen an die Trommelleitfähigkeit koppelt.

```
F_pump = 1.0e-4 * Q_pump * f_T * f_gas
f_T    = 1 + max(T - 60 °C, 0) / 100 K, at most 5
f_gas  = 1 + max(gas / 0.01 µS/cm - 1, 0)
```

**Abbildung 4.4.1**: Virtueller Strom der Korrosion einer Pumpe mit dem Zielwert 5 µS/cm, wobei `f_T` auf höchstens 5 begrenzt ist

Mit diesen Werten hat jede der sechs laufenden Hauptumwälzpumpen bei 270 °C einen virtuellen Strom von etwa 0,59 kg/s und die vier Speisepumpen haben je etwa 0,06 kg/s, während die kalten Kondensatpumpen wenig beitragen. Die Hauptumwälzpumpen sind daher die Hauptquelle der Trommelleitfähigkeit, und der Reaktorkreislauf nähert sich etwa 4,4 µS/cm an, wenn seine Reinigung lange außer Betrieb ist. Eine stillstehende Pumpe hat keinen Durchfluss und gibt daher nichts ab.

### 4.5 Dampftrommeln

Die Dampftrommeln trennen die Stoffe nach ihrer Flüchtigkeit, weil ein Stoff die Trommel mit dem Dampf nur in dem Anteil verlässt, den der Dampf mitführt. Der Anteil wird für den Dampfaustritt jeder Trommel gesetzt, und der verbleibende Stoff bleibt im Trommelwasser und reichert sich dort an.

**Tabelle 4.5.1**: Anteil der Konzentration im Trommelwasser, der mit dem Dampf austritt

| Stoff | Anteil | Begründung |
|---|---|---|
| `gas` | 100 % | Gase verlassen die Trommel vollständig mit dem Dampf |
| `ions` | 0,1 % | Feuchte des Dampfes |
| `activation` | 100 % | Verhält sich wie die gasförmigen Aktivierungsprodukte |
| `fission` | 5 % | Flüchtiges Iod und Edelgase, ein Spielwert, der die Kondensatreinigung an der Reinigung teilhaben lässt |

### 4.6 Brennstoff und Kern

Die Brennelemente erzeugen die Aktivierung des umgebenden Wassers, und beschädigter Brennstoff setzt Spaltprodukte frei. Beides wirkt auf die Wassermasse der Verdampfergruppe, zu der ein Brennelement gehört, sodass der Stoff dort in den Kreislauf gelangt, wo die Leistung erzeugt wird.

Die Aktivierungsquelle einer Gruppe ist proportional zur Spaltleistung ihrer Brennelemente, und alle Gruppen zusammen setzen bei voller Leistung 1068 Aktivitätseinheiten·kg/s frei, was im Trommelwasser die Aktivität 1,0 ergibt. Die Aktivität folgt der Leistung mit einer Verzögerung von etwa einer Halbwertszeit, sodass sie nach einer Schnellabschaltung rasch abfällt.

Ein beschädigtes Brennelement ist ein neuer Zustand des Brennstoffs, der zwischen dem intakten Element und dem gerissenen Kanal liegt und sich nur durch die Freisetzung von Spaltprodukten zeigt. Seine Freisetzung besteht aus einem Stoß des Spaltinventars und aus einer kontinuierlichen Freisetzung unter Leistung.

**Tabelle 4.6.1**: Vorgeschlagene Freisetzung eines beschädigten Brennelements

| Teil | Wert | Wirkung |
|---|---|---|
| Stoß | 100 Aktivitätseinheiten verteilt im Kreislaufwasser, was 9,6·10⁶ Einheiten·kg entspricht, freigesetzt mit einer Zeitkonstante von 2 min | Schwere Alarme an der Trommel, der Reinigung und der Hotwell, Warnungen an den Entgasern |
| Kontinuierliche Freisetzung | 45 Einheiten·kg/s je beschädigtem Element bei voller Leistung, proportional zu seiner Leistung | Etwa 0,3 Aktivitätseinheiten in der Trommel je beschädigtem Element, sodass mehrere beschädigte Elemente die Alarme aktiv halten |

Der Auslöser des Schadens ist noch offen und in den offenen Punkten aufgeführt. Ein gerissener Kanal setzt seine Spaltprodukte auf dieselbe Weise frei, und sein Wasser erreicht das Kondensationsbecken über den bestehenden Leckpfad.

### 4.7 Abschlämmreinigung

Die Reinigung des Abschlämmsystems ist das bestehende Massenelement von 600 kg mit seinem Bypassventil, und sie entfernt 95 % der durchströmenden `ions` und `fission`, was einem virtuellen Senkenstrom vom 19-fachen ihres Durchflusses entspricht. Sie wird nicht regeneriert und hat keine Kapazität, sodass sie arbeitet, solange Wasser sie durchströmt. Mit 95,7 kg/s reinigt die Abschlämmreinigung den Reaktorkreislauf mit einer Zeitkonstante von 17,5 min.

Im Anfangszustand des Simulators kühlt das Abschlämmsystem zwar, sein Strom umgeht jedoch die Reinigung, sodass der Operator ihn durch die Reinigung leiten muss, bevor die Korrosionsprodukte des Stillstands entfernt werden können.

### 4.8 Weitere Stellen

Die folgenden Stellen benötigen keinen eigenen Code, weil der Transport der Stoffschicht sie bereits abdeckt. Sie werden aufgeführt, damit ihr Verhalten ein bekannter Teil des Konzepts ist.

**Tabelle 4.8.1**: Stellen ohne eigenen Chemiecode

| Stelle | Verhalten |
|---|---|
| Kondensationsbecken | Nimmt das Wasser eines Kanalrisses und der Trommelentleerung auf, sodass seine Aktivität steigt, wenn kontaminiertes Wasser dorthin geleitet wird |
| Zusatzwasserspeicher | Nimmt alle Entleerungen auf und versorgt die Hotwell, sodass abgelassenes kontaminiertes Wasser in den Kreislauf zurückkehrt |
| Zusatzwasserquelle | Liefert sauberes Wasser mit der Konzentration 0 |
| Umgebung | Ein Stoff, der über die Sicherheitsventile austritt, verlässt das Modell |
| ECCS-Behälter | Behalten ihre Anfangskonzentration, bis sie eingespeist werden |

## 5 Messstellen und Alarme

Der Operator erhält Leitfähigkeitsanzeigen an den Stellen, an denen die Mnemonik-Tafeln bereits Anzeigefelder haben, und die Aktivität nur als Alarme. Dieses Kapitel listet beides auf.

### 5.1 Leitfähigkeitsanzeigen

Die folgende Tabelle ordnet die bestehenden Anzeigefelder den Stellen des Modells zu und gibt ihre Werte im Normalbetrieb an.

**Tabelle 5.1.1**: Leitfähigkeitsanzeigen

| Anzeigefeld | Stelle im Modell | Normal bei Volllast | Warnung | Grenzwert |
|---|---|---|---|---|
| Leitfähigkeit der Hotwell (Kondensat-Mnemonik) | Hotwell-Reservoir | 0,12 µS/cm | 0,3 µS/cm | 1,0 µS/cm |
| Austritt jeder Polierstrecke (neu) | Massenelement der Strecke | 0,07 µS/cm | 0,08 µS/cm | 0,1 µS/cm |
| Kondensatleitfähigkeit (Vorwärmer-Mnemonik) | Saugseite der Boosterpumpen | 0,07 µS/cm | – | – |
| Leitfähigkeit von Entgaser 1 und 2 | Entgaserreservoirs | 0,06 µS/cm | 0,08 µS/cm | 0,1 µS/cm |
| Trommelleitfähigkeit (Schleifen-Mnemonik) | Wasser der Dampftrommel | 0,28 µS/cm | 0,5 µS/cm | 1,0 µS/cm |
| Rücklaufleitfähigkeit (Abschlämm-Mnemonik) | Hinter der Reinigung | 0,07 µS/cm | – | – |

Die Grenzwerte von 0,1 µS/cm für das Speisewasser und 1,0 µS/cm für das Trommelwasser sind die dokumentierten Grenzwerte von RBMK-1000-Anlagen, während die Warnungen Entwurfsentscheidungen sind. Der Trommelwert von 0,28 µS/cm liegt etwas höher als die gemessenen 0,08 bis 0,23 µS/cm realer Anlagen, damit ein Fehler früher sichtbar wird.

### 5.2 Aktivitätsalarme

Die Aktivität wird an den Stellen der folgenden Tabelle ausgewertet und löst nur Warnungen und Alarme aus, deren Schwellen oberhalb der Aktivierung bei voller Leistung liegen, sodass die Aktivierung allein sie nie auslöst. Die Schwellen sind Vorschläge.

**Tabelle 5.2.1**: Aktivitätsalarme

| Stelle | Aktivierung bei voller Leistung | Warnung | Schwerer Alarm |
|---|---|---|---|
| Reaktorkreislauf, Dampfleitungen und Turbine | 1,0 | 1,5 | 3,0 |
| Eintritt der Abschlämmreinigung | 1,0 | 1,5 | 3,0 |
| Hotwell und Kondensat | 0,79 | 1,2 | 2,0 |
| Harz der Polierstrecke (neu) | – | beladungsabhängig | beladungsabhängig |
| Entgaser und Speisewasser | 0,59 | 1,0 | 2,0 |
| Kondensationsbecken | 0 | 0,1 | 1,0 |
| Zusatzwasserspeicher | 0 | 0,1 | 1,0 |

## 6 Erwartetes Verhalten

Die konzentrierte Bilanz des Kreislaufs mit den Werten der Kapitel 3 und 4 ergibt das folgende Verhalten, das die Grundlage für die Abstimmung im laufenden Simulator ist.

### 6.1 Stationäre Zustände

Die folgende Tabelle zeigt die Leitfähigkeit an den Messstellen für den Normalbetrieb und für den stationären Zustand jedes Fehlers.

**Tabelle 6.1.1**: Stationäre Leitfähigkeit in µS/cm

| Fall | Hotwell | Nach der Kondensatreinigung | Entgaser | Trommel |
|---|---|---|---|---|
| Normal, eine Strecke | 0,121 | 0,073 | 0,059 | 0,277 |
| Zwei Strecken | 0,121 | 0,072 | 0,058 | 0,263 |
| Kondensatreinigung umgangen | 0,123 | 0,123 | 0,094 | 0,739 |
| Brüdenventile der Entgaser geschlossen | 0,135 | 0,087 | 0,088 | 0,697 |
| Fünffacher Lufteinbruch (offene Dichtungen) | 0,241 | 0,193 | 0,077 | 0,497 |
| Leck 1 kg/s, eine Strecke | 0,449 | 0,083 | 0,066 | 0,369 |
| Leck 1 kg/s, zwei Strecken | 0,449 | 0,072 | 0,058 | 0,266 |
| Leck 5 kg/s, eine Strecke | 1,754 | 0,122 | 0,094 | 0,736 |
| Leck 5 kg/s, zwei Strecken | 1,752 | 0,073 | 0,059 | 0,277 |
| Leck 5 kg/s, eine Strecke, 50 % Last | 3,383 | 0,091 | 0,062 | 0,280 |
| Abschlämmreinigung außer Betrieb | 0,125 | 0,073 | 0,060 | 4,431 |

Die Tabelle enthält nicht die Erschöpfung des Harzes, welche die Zeit verkürzt, in der eine Strecke ein Leck beherrschen kann, wie Kapitel 4.2.2 beschreibt.

### 6.2 Zeitverhalten

Die folgende Tabelle listet die Zeiten auf, die der Operator erleben wird, und zwar alle bei Volllast, sofern nichts anderes angegeben ist.

**Tabelle 6.2.1**: Zeitverhalten

| Ereignis | Verhalten |
|---|---|
| Abschlämmreinigung außer Betrieb | Trommel nach 30 min bei 0,64 µS/cm, nach 1 h bei 0,96 µS/cm, nach 2 h bei 1,5 µS/cm |
| Brüdenventile der Entgaser geschlossen | Speisewasser nach 10 min bei 0,082 µS/cm, Trommel nach 20 min bei 0,51 µS/cm und nach 80 min bei 0,69 µS/cm |
| Polierstrecke im Normalbetrieb | Nach 4 h erschöpft |
| Leck 1 kg/s | Eine Strecke nach 31 min erschöpft, die Regeneration dauert 13 min |
| Reinigung des Kreislaufs mit der Abschlämmreinigung ab 2,0 µS/cm | Nach 14 min unter 1,0 µS/cm, nach 31 min unter 0,5 µS/cm |
| Schnellabschaltung | Aktivität nach 2 min bei 40 %, nach 5 min bei 14 % und nach 10 min bei 3 % |
| Brennstoffschaden mit einem Stoß von 100 Einheiten, Abschlämmreinigung und eine Strecke in Betrieb | Trommel nach etwa 47 min unter dem schweren Alarm und nach etwa 65 min unter der Warnung, eine Polierstrecke nach etwa 15 min erschöpft |
| Derselbe Brennstoffschaden nur mit der Abschlämmreinigung | Trommel nach etwa 70 min unter dem schweren Alarm und nach mehr als 90 min unter der Warnung |

Die Reinigung nach einem Brennstoffschaden dauert mit beiden Reinigungsanlagen etwa 45 bis 65 min Spielzeit, was nahe an dem beabsichtigten Aufwand von einer halben bis einer dreiviertel Stunde liegt, während sie deutlich länger dauert, wenn eine der Anlagen nicht genutzt wird. Die Größe des Stoßes und die Alarmschwellen sind die Parameter, um sie zu verkürzen.

### 6.3 Anfahren

Der Simulator startet in einem kalten Zustand, in dem der Reaktorkreislauf Korrosionsprodukte des Stillstands enthält, sodass der Operator zuerst die Abschlämmreinigung in Betrieb nehmen muss. Die Abschlämmreinigung kann den Kreislauf nicht schneller reinigen als mit ihrer Zeitkonstante von etwa 17,5 min, die sich aus der Masse des Kreislaufs und dem Durchfluss der Reinigung ergibt, und der kalte Kreislauf enthält mehr Wasser als bei Volllast. Eine Reinigung in 2 bis 3 Minuten ist daher nur möglich, wenn der Anfangswert knapp über dem Grenzwert liegt, zum Beispiel bei 1,2 µS/cm mit einem Anfahrgrenzwert von 1,0 µS/cm, der nach etwa 3,5 min erreicht wird, während die weitere Reinigung auf den Normalwert während des Aufheizens fortgesetzt wird.

## 7 Vergleich mit RXMODEL

RXMODEL, der Simulator von Simgenics aus den 1990er Jahren, ist das Vorbild dieses Projekts, und seine Wasserchemie wurde im Detail analysiert. Dieses Kapitel vergleicht das Konzept damit, weil RXMODEL mit sehr wenigen Gleichungen ein überzeugendes Erlebnis für den Operator erreicht, obwohl es mehrere Defizite hat, die das Konzept vermeidet.

### 7.1 Wo der Simulator detaillierter wird

Das Konzept transportiert jeden Stoff mit jedem Strom des Netzwerks und hält die Stoffbilanz ein, während RXMODEL nur drei Inventare in der Trommel, der Hotwell und den Polierern führt und die meisten Ströme, einschließlich des Dampfes, der Entleerungen und der Notspeisung, nichts mitführen lässt. Die folgende Tabelle vergleicht die wichtigsten Punkte.

**Tabelle 7.1.1**: Vergleich der Modelle

| Thema | RXMODEL | Dieses Konzept |
|---|---|---|
| Transport | Drei Inventare, die meisten Ströme führen nichts mit, keine Erhaltung | Alle Ströme des Wasser-Dampf-Kreislaufs, etwa 180 Massenelemente, Erhaltung durch das Netzwerk |
| Einheit der Leitfähigkeit | Dimensionslos, in % angezeigt | µS/cm mit den dokumentierten RBMK-Grenzwerten |
| Kondensatreinigung | 10 % des Kondensats, Zweipunktregelung um ein Zehntel der Erschöpfung | Voller Strom zwischen den Pumpenstufen, Wirkungsgrad nach Durchfluss, Erschöpfung nach der entfernten Menge |
| Regeneration | 475 s, ein Knopf, kein Spülen | Abgesperrte Abfolge mit Spülen, ein vergessenes Spülen kontaminiert das Kondensat |
| Reinigung des Reaktorwassers | Keine | Abschlämmreinigung als einzige Senke der Kreislaufkorrosion |
| Entgaser | Heizdampf reduziert einen Sauerstoffterm | Brüdenstrom entfernt das Gas, das die Korrosion der Pumpen antreibt |
| Flüchtigkeit an der Trommel | Keine | Anteil je Stoff am Dampfaustritt |
| Korrosion | Eine Quelle proportional zu Umlauf und Temperatur | Jede Pumpe und die Turbine, mit Annäherung an einen Zielwert |
| Aktivität im Betrieb | Keine, der Dampf führt keine Aktivität | Aktivierung des Wassers mit einer Halbwertszeit, die Turbine und das Speisewasser sind aktiv |
| Spaltprodukte | Inventar in der Trommel, von den Polierern entfernt, in die Leitfähigkeit eingerechnet | Überall transportiert, von beiden Reinigungsanlagen entfernt, getrennt von der Leitfähigkeit |
| Anfahren | Keine Anfangskontamination | Korrosionsprodukte des Stillstands müssen durch die Abschlämmreinigung entfernt werden |

### 7.2 Wo RXMODEL noch besser ist

Mehrere Aspekte von RXMODEL bleiben besser als dieses Konzept, obwohl ihre Implementierung einfach ist. Sie werden hier aufgeführt, weil es sich lohnen könnte, einige davon später zu übernehmen.

1. RXMODEL hat einen Pfad für gasförmige Freisetzungen mit einer Containment-Aktivität, einem HEPA-Filter, der beladen wird und ausgetauscht oder umgangen werden kann, und einer Kaminaktivität mit Alarmen, die vom Brüdenventil des Entgasers, der Trommelentlastung und der Containment-Abluft gespeist werden. Das Konzept lässt einen Stoff, der über die Umgebungsquelle austritt, einfach verschwinden und kennt keine Freisetzung nach außen.
2. Der Brennstoffschaden von RXMODEL wächst je Zone in zwei Stufen mit einer Temperaturschwelle, die bei Überleistung sinkt, sodass die Spaltquelle allmählich ansteigt, bevor ein Kanal reißt. Der Simulator kennt nur den Riss bei 850 °C, und der Auslöser des neuen beschädigten Zustands ist noch offen.
3. Schlechte Wasserchemie hat in RXMODEL Folgen, weil eine hohe Trommelleitfähigkeit die Wartungskosten und die Containment-Aktivität erhöht. Das Konzept löst nur Alarme aus und hat keine dauerhafte Folge wie Kosten, Ablagerungen oder Schäden.
4. RXMODEL zählt fallengelassene frische und abgebrannte Brennelemente der Brennelementhandhabung, welche die Containment-Aktivität erhöhen, und wertet einen Heliumterm als Leckindikator aus.
5. RXMODEL zeigt die Erschöpfung eines Polierers direkt an und löst bei 80 % einen Alarm aus, was die Aufgabe leicht verständlich macht. Das Konzept verbirgt die Beladung bewusst und zeigt nur die Austrittsleitfähigkeit, was einer realen Anlage näher kommt, aber schwerer zu erlernen ist.
6. Das Kondensatorrohrleck existiert in RXMODEL als fertige Störung mit einem sichtbaren Füllstandsanstieg in der Hotwell, während der Simulator noch keine Störung dafür hat.
7. Ein überfluteter Entgaser belädt in RXMODEL den HEPA-Filter, was einen Bedienfehler in einem System mit der Folge in einem anderen System verknüpft, und das Konzept hat keine vergleichbare Querverbindung.

Die Zeitskalen von RXMODEL sind außerdem kürzer, weil seine Trommel den Alarm 20 min nach dem Ende der Nutzung der Polierer erreicht, während das Konzept ohne die Abschlämmreinigung etwa 1 h benötigt. Dies ist eine bewusste Entscheidung, weil das Konzept dem realen Verhältnis zwischen den Reinigungsanlagen folgt und dennoch innerhalb einer Sitzung einen sichtbaren Effekt liefert.
