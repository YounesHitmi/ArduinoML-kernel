# Scénarios d'acceptation

Code Arduino (`.ino`) généré pour chaque scénario, avec les deux DSL.
Chaque `.ino` est rangé dans un dossier du même nom, comme l'exige l'IDE Arduino.

| # | Scénario | Source externe (ANTLR) | Source interne (Groovy) | Code généré |
|---|---|---|---|---|
| 1 | Alarme très simple : appuyer sur le bouton allume la LED et le buzzer, le relâcher les éteint | [`very_simple_alarm.arduinoml`](../externals/antlr/src/main/resources/very_simple_alarm.arduinoml) | [`VerySimpleAlarm.groovy`](../embeddeds/groovy/GroovuinoML/scripts/VerySimpleAlarm.groovy) | [externe](external/very_simple_alarm/very_simple_alarm.ino) · [interne](internal/VerySimpleAlarm/VerySimpleAlarm.ino) |
| 2 | Alarme à double vérification : le buzzer sonne si et seulement si les deux boutons sont pressés ; relâcher au moins un bouton coupe le son | [`dual_check_alarm.arduinoml`](../externals/antlr/src/main/resources/dual_check_alarm.arduinoml) | [`DualCheckAlarm.groovy`](../embeddeds/groovy/GroovuinoML/scripts/DualCheckAlarm.groovy) | [externe](external/dual_check_alarm/dual_check_alarm.ino) · [interne](internal/DualCheckAlarm/DualCheckAlarm.ino) |
| 2 (not) | Alarme à double vérification, écrite avec la négation : même comportement, le retour au repos s'écrit `not (button1 is HIGH and button2 is HIGH)` | [`dual_check_alarm_not.arduinoml`](../externals/antlr/src/main/resources/dual_check_alarm_not.arduinoml) | [`DualCheckAlarmNot.groovy`](../embeddeds/groovy/GroovuinoML/scripts/DualCheckAlarmNot.groovy) | [externe](external/dual_check_alarm_not/dual_check_alarm_not.ino) · [interne](internal/DualCheckAlarmNot/DualCheckAlarmNot.ino) |
| 3 | Alarme à états : un appui sur le bouton allume la LED, l'appui suivant l'éteint, et ainsi de suite | [`state_based_alarm.arduinoml`](../externals/antlr/src/main/resources/state_based_alarm.arduinoml) | [`StateBasedAlarm.groovy`](../embeddeds/groovy/GroovuinoML/scripts/StateBasedAlarm.groovy) | [externe](external/state_based_alarm/state_based_alarm.ino) · [interne](internal/StateBasedAlarm/StateBasedAlarm.ino) |
| 3 (fronts) | Alarme à états, enrichie par les fronts (edge events) : même comportement, en 2 états (`button pressed`) | [`state_based_alarm_edges.arduinoml`](../externals/antlr/src/main/resources/state_based_alarm_edges.arduinoml) | [`StateBasedAlarmEdges.groovy`](../embeddeds/groovy/GroovuinoML/scripts/StateBasedAlarmEdges.groovy) | [externe](external/state_based_alarm_edges/state_based_alarm_edges.ino) · [interne](internal/StateBasedAlarmEdges/StateBasedAlarmEdges.ino) |
| 4 | Alarme multi-états : un appui démarre le buzzer ; l'appui suivant coupe le buzzer et allume la LED ; l'appui suivant éteint la LED, et le système est prêt à sonner de nouveau | [`multi_state_alarm.arduinoml`](../externals/antlr/src/main/resources/multi_state_alarm.arduinoml) | [`MultiStateAlarm.groovy`](../embeddeds/groovy/GroovuinoML/scripts/MultiStateAlarm.groovy) | [externe](external/multi_state_alarm/multi_state_alarm.ino) · [interne](internal/MultiStateAlarm/MultiStateAlarm.ino) |
| Ext. 1 | Transitions temporelles : appuyer sur le bouton allume la LED, qui s'éteint 800 ms plus tard ; le système attend ensuite un nouvel appui (garder le bouton enfoncé ne la rallume pas) | [`temporal_alarm.arduinoml`](../externals/antlr/src/main/resources/temporal_alarm.arduinoml) | [`TemporalAlarm.groovy`](../embeddeds/groovy/GroovuinoML/scripts/TemporalAlarm.groovy) | [externe](external/temporal_alarm/temporal_alarm.ino) · [interne](internal/TemporalAlarm/TemporalAlarm.ino) |
| Ext. 1 (fenêtre) | Transition temporelle conditionnelle : un appui arme le système (LED allumée) ; un nouvel appui entre 800 et 1300 ms le confirme (buzzer), sinon retour au repos | [`time_window.arduinoml`](../externals/antlr/src/main/resources/time_window.arduinoml) | [`TimeWindow.groovy`](../embeddeds/groovy/GroovuinoML/scripts/TimeWindow.groovy) | [externe](external/time_window/time_window.ino) · [interne](internal/TimeWindow/TimeWindow.ino) |
| Ext. 1 (clignotement) | Action temporelle `blinks` (minuterie d'escalier) : un appui allume la lumière 10 s ; elle clignote ensuite 3 s (toutes les 250 ms) pour prévenir, puis s'éteint ; un appui pendant qu'elle est allumée ou qu'elle clignote relance les 10 s | [`stair_light.arduinoml`](../externals/antlr/src/main/resources/stair_light.arduinoml) | [`StairLight.groovy`](../embeddeds/groovy/GroovuinoML/scripts/StairLight.groovy) | [externe](external/stair_light/stair_light.ino) · [interne](internal/StairLight/StairLight.ino) |
| Ext. 2 | Levée d'exception (double porte) : les deux boutons doivent être utilisés exclusivement ; un appui ouvre sa porte (LED allumée), relâcher la referme ; appuyer sur les deux en même temps bloque le système dans l'erreur 3, où la LED rouge clignote 3 fois, s'éteint, et ainsi de suite | [`double_door.arduinoml`](../externals/antlr/src/main/resources/double_door.arduinoml) | [`DoubleDoor.groovy`](../embeddeds/groovy/GroovuinoML/scripts/DoubleDoor.groovy) | [externe](external/double_door/double_door.ino) · [interne](internal/DoubleDoor/DoubleDoor.ino) |
| Ext. 2 (récupérable) | Levée d'exception avec erreurs récupérables (sas sécurisé) : même double porte ; une porte laissée ouverte plus de 10 s déclenche l'erreur récupérable 2 (la LED rouge clignote 2 fois, et ainsi de suite) ; refermer les portes fait revenir à la normale (la LED rouge s'éteint) ; ouvrir la seconde porte entre-temps aggrave l'incident en erreur fatale 3 | [`airlock.arduinoml`](../externals/antlr/src/main/resources/airlock.arduinoml) | [`Airlock.groovy`](../embeddeds/groovy/GroovuinoML/scripts/Airlock.groovy) | [externe](external/airlock/airlock.ino) · [interne](internal/Airlock/Airlock.ino) |

## Câblage

| Scénario | Capteurs | Actionneurs |
|---|---|---|
| 1 | bouton : pin 8 | LED : pin 11 · buzzer : pin 12 |
| 2 | bouton 1 : pin 8 · bouton 2 : pin 9 | buzzer : pin 12 |
| 3 | bouton : pin 8 | LED : pin 11 |
| 4 | bouton : pin 8 | LED : pin 11 · buzzer : pin 12 |
| Ext. 1 | bouton : pin 8 | LED : pin 11 |
| Ext. 1 (fenêtre) | bouton : pin 8 | LED : pin 11 · buzzer : pin 12 |
| Ext. 1 (clignotement) | bouton : pin 8 | lumière : pin 11 |
| Ext. 2 | porte 1 : pin 8 · porte 2 : pin 9 | LED « porte ouverte » : pin 11 · LED rouge d'erreur : pin 12 |
| Ext. 2 (récupérable) | porte 1 : pin 8 · porte 2 : pin 9 | LED « porte ouverte » : pin 11 · LED rouge d'erreur : pin 12 |

Chaque bouton est branché entre sa pin et le 5V, avec une résistance de pull-down (10 kΩ) vers GND : relâché = `LOW`, appuyé = `HIGH`.

## Scénarios 3 et 4 : un appui = appuyer puis relâcher

Une condition lit le **niveau** du bouton (`button is HIGH`), pas le moment où il est enfoncé. Avec un seul état par
étape, garder le bouton enfoncé ferait donc changer d'état toutes les 200 ms (le délai d'anti-rebond) : la LED du
scénario 3 clignoterait tant que le bouton est tenu.

Chaque étape a donc deux états : le premier applique les sorties dès l'appui et attend que le bouton soit relâché
(`button is LOW`), le second attend l'appui suivant. Les sorties changent dès l'appui, et un appui long compte pour un
seul appui.

| Scénario 3 | LED | Attend |
|---|---|---|
| `off` (initial) | éteinte | un appui |
| `turningOn` | allumée | le relâchement |
| `on` | allumée | un appui |
| `turningOff` | éteinte | le relâchement |

| Scénario 4 | Buzzer | LED | Attend |
|---|---|---|---|
| `ready` (initial) | coupé | éteinte | un appui |
| `startBuzzing` | sonne | éteinte | le relâchement |
| `buzzing` | sonne | éteinte | un appui |
| `startLighting` | coupé | allumée | le relâchement |
| `lighting` | coupé | allumée | un appui |
| `resetting` | coupé | éteinte | le relâchement |

## Scénario 3 enrichi : les fronts (edge events)

Un **front** teste un événement : `button pressed` (ANTLR) ou `button becomes pressed` (Groovy) est vrai **une seule
fois**, au tour de `loop()` où le bouton vient d'être enfoncé, alors que `button is HIGH` reste vrai tant qu'on le tient.
Le scénario 3 s'écrit alors comme l'utilisateur le pense, en 2 états :

```
-> off { led <= LOW   button pressed => on }
on     { led <= HIGH  button pressed => off }
```

Le code généré lit le bouton une fois au début de chaque tour de `loop()` et filtre les rebonds du contact : une
nouvelle valeur n'est acceptée qu'après 50 ms de stabilité. Simulation des deux versions avec un bouton qui rebondit
(5 appuis, dont un appui long de 1,5 s et deux appuis à 150 ms d'intervalle) :

| Version | Changements de la LED | Remarque |
|---|---|---|
| Fronts, 2 états | 5 sur 5 | la LED change 50 ms après l'appui (filtre des rebonds) |
| Niveaux, 4 états | 4 sur 5 | l'appui fait 150 ms après le précédent est perdu (anti-rebond de 200 ms) |

## Extension 1 enrichie : condition dans une fenêtre de temps

Une transition temporelle peut porter une condition, testée seulement pendant une fenêtre qui s'ouvre après le délai :

```
armed {
    led <= HIGH
    after 800 ms, button pressed within 500 ms => confirmed   # ANTLR
    after 1300 ms => idle                                     # repli obligatoire
}
```

En Groovy : `from armed to confirmed after 800.ms when button becomes pressed within 500.ms`.

La condition est testée tant que `800 ms <= temps passé dans l'état < 1300 ms`. Un état qui porte une telle transition
doit avoir un **repli** (une transition temporelle sans condition) après au moins `délai + fenêtre`, sinon le validateur
refuse le programme. Sans condition, `after` se comporte comme avant.

Un front n'est vu qu'après 50 ms de stabilité : avec `pressed` / `released`, la fenêtre est en pratique avancée de 50 ms.

| Appui après l'entrée dans `armed` | Résultat |
|---|---|
| aucun | retour à `idle` à 1300 ms |
| avant la fenêtre | ignoré, retour à `idle` à 1300 ms |
| dans la fenêtre | `confirmed` |
| après 1300 ms | trop tard : le système est déjà revenu à `idle`, cet appui l'arme à nouveau |

## Extension 1 enrichie : faire clignoter un actionneur (`blinks`)

Une action peut faire clignoter un actionneur tant que le système est dans l'état :

```
warning {
    light blinks every 250 ms     # ANTLR : allumée 250 ms, éteinte 250 ms, et ainsi de suite
    button pressed => on          # un appui relance la minuterie
    after 3 s => off              # compté depuis l'entrée dans l'état, malgré le clignotement
}
```

En Groovy : `state "warning" means light blinks 250.ms`.

Le clignotement est calculé à partir du temps passé dans l'état (`stateEntryTime`), sans `delay()` : la carte continue
de lire le bouton, et le clignotement ne remet pas le chronomètre de l'état à zéro. Sans `blinks`, il fallait un état
par demi-période : la minuterie d'escalier demandait 14 états au lieu de 3, car chaque changement d'état relançait le
chronomètre et empêchait de mesurer les 3 s.

| Temps depuis l'appui | Lumière | État |
|---|---|---|
| 0 à 10 s | allumée | `on` |
| 10 à 13 s | clignote 6 fois (250 ms allumée, 250 ms éteinte) | `warning` |
| après 13 s | éteinte | `off` |
| appui pendant `on` ou `warning` | allumée, les 10 s repartent de zéro | `on` |

Le validateur refuse une période nulle ou négative, et avertit si l'actionneur qui clignote est aussi fixé dans le même
état, ou si l'état suivant ne le fixe pas (il resterait sur le niveau qu'il avait au moment de partir, allumé ou éteint).

## Scénario 2 avec la négation (`not`)

`not` est la seule condition unaire : elle nie un niveau, un groupe ou une autre négation.

```
alarm { buzzer <= HIGH   not (button1 is HIGH and button2 is HIGH) => idle }   # ANTLR
```

En Groovy : `from alarm to idle when not(allOf(button1: high, button2: high))`.

Avec des capteurs à deux valeurs, `not` n'ajoute pas d'expressivité (`not (a is HIGH)` équivaut à `a is LOW`, lois de
De Morgan) : il évite de réécrire à la main le contraire d'une condition. `not` ne peut pas porter sur un front
(`not button pressed` serait presque toujours vrai) : le validateur refuse le programme.

## Générer les `.ino`

```bash
scenarios/generate.sh                      # génère tous les programmes trouvés (DSL déjà compilés)
scenarios/generate.sh --build              # compile d'abord le noyau et les deux DSL
scenarios/generate.sh mon_prog.arduinoml MonScript.groovy   # seulement ces fichiers (n'importe où)
```

Sans fichier en argument, le script génère **tous** les programmes des deux DSL, sans liste à tenir à jour :
- `externals/antlr/src/main/resources/*.arduinoml` → `scenarios/external/<nom>/<nom>.ino`
- `embeddeds/groovy/GroovuinoML/scripts/*.groovy` → `scenarios/internal/<nom>/<nom>.ino`

Pour ajouter un scénario, il suffit donc de déposer son fichier source dans l'un de ces dossiers.

Le DSL est choisi d'après l'extension du fichier. Un programme qui ne compile pas est signalé avec la raison de l'erreur, et aucun `.ino` n'est écrit pour lui ; les autres sont quand même générés. Le script se termine avec le code 1 si au moins un programme a échoué. C'est normalement le cas de `syntax_error.arduinoml`, qui contient une erreur volontaire.

Les deux DSL produisent le même code ; seul le nom de l'application, dans le commentaire d'en-tête, diffère.
